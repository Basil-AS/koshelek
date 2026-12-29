"""Exercise release retry/immutability rules without contacting GitHub."""

import hashlib
import json
import os
from pathlib import Path
import subprocess
import tempfile
import unittest


PUBLISH = Path(__file__).with_name("publish-prerelease.sh").resolve()
SHA = "a" * 40
APK = "koshelek-v0.1.0.apk"
CERT = hashlib.sha256(b"test certificate").hexdigest()
STUB = r'''#!/usr/bin/env python3
import json, os, shutil, sys
from pathlib import Path

command = Path(sys.argv[0]).name
args = sys.argv[1:]
if command == "git":
    if args[0] == "show-ref":
        sys.exit(0 if os.environ.get("TEST_TAG_SHA") else 1)
    if args[0] == "rev-parse":
        print(os.environ["TEST_TAG_SHA"])
elif command == "keytool":
    sys.stdout.write("test certificate")
elif command == "apksigner":
    print("Signer #1 certificate SHA-256 digest: " + os.environ["TEST_CERT"])
elif command == "gh":
    if args[:2] == ["release", "view"]:
        snapshot = Path(os.environ["TEST_SNAPSHOT"])
        if not snapshot.exists():
            print("release not found", file=sys.stderr)
            sys.exit(1)
        print(snapshot.read_text())
    elif args[:2] == ["release", "download"]:
        dest = Path(args[args.index("--dir") + 1])
        for i, arg in enumerate(args):
            if arg == "--pattern":
                shutil.copyfile(Path(os.environ["TEST_ASSETS"]) / args[i+1], dest / args[i+1])
    else:
        with open(os.environ["TEST_MUTATIONS"], "a") as log:
            log.write(json.dumps(args) + "\n")
else:
    raise SystemExit("Unexpected command: " + command)
'''


class PublishPrereleaseTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        bin_path = self.root / "bin"
        bin_path.mkdir()
        for name in ("git", "gh", "keytool"):
            path = bin_path / name
            path.write_text(STUB)
            path.chmod(0o755)
        signer = self.root / "sdk/build-tools/36.0.0/apksigner"
        signer.parent.mkdir(parents=True)
        signer.write_text(STUB)
        signer.chmod(0o755)
        self.assets = self.root / "assets"
        self.assets.mkdir()
        content = b"synthetic APK fixture"
        (self.assets / APK).write_bytes(content)
        (self.assets / (APK + ".sha256")).write_text(hashlib.sha256(content).hexdigest() + "  " + APK + "\n")
        (self.assets / "koshelek-v0.1.0.signature.txt").write_text("synthetic certificate report")
        self.snapshot = self.root / "release.json"
        self.mutations = self.root / "mutations.jsonl"
        self.env = dict(os.environ, PATH=str(bin_path) + os.pathsep + os.environ["PATH"],
                        RELEASE_TAG="v0.1.0", GITHUB_SHA=SHA, RUNNER_TEMP=str(self.root),
                        ANDROID_HOME=str(self.root / "sdk"), ANDROID_SIGNING_KEYSTORE_PATH="unused-test-key",
                        ANDROID_SIGNING_KEY_ALIAS="synthetic", ANDROID_SIGNING_STORE_PASSWORD="synthetic",
                        TEST_SNAPSHOT=str(self.snapshot), TEST_ASSETS=str(self.assets),
                        TEST_MUTATIONS=str(self.mutations), TEST_TAG_SHA="", TEST_CERT=CERT)
        self.env.pop("BASH_ENV", None)

    def existing_release(self, *, draft=False, missing=None, target=SHA):
        self.env["TEST_TAG_SHA"] = SHA
        self.snapshot.write_text(json.dumps({
            "isDraft": draft, "targetCommitish": target,
            "assets": [{"name": p.name} for p in self.assets.iterdir() if p.name != missing],
        }))

    def run_publish(self):
        return subprocess.run(["bash", str(PUBLISH)], cwd=self.assets, env=self.env,
                              text=True, capture_output=True, timeout=20)

    def actions(self):
        return [json.loads(line) for line in self.mutations.read_text().splitlines()] if self.mutations.exists() else []

    def test_new_release_uploads_as_draft_then_publishes(self):
        result = self.run_publish()
        self.assertEqual(0, result.returncode, result.stderr)
        actions = self.actions()
        self.assertEqual(["release", "create", "v0.1.0"], actions[0][:3])
        self.assertIn("SHA256SUMS.txt", actions[0])
        self.assertIn("--draft", actions[0])
        self.assertEqual(SHA, actions[0][actions[0].index("--target") + 1])
        self.assertEqual(["release", "edit", "v0.1.0", "--draft=false", "--prerelease"], actions[1])
        self.assertTrue((self.assets / "SHA256SUMS.txt").exists())

    def test_new_release_attaches_sbom_and_lists_it_in_sha256sums(self):
        sbom_name = "koshelek-v0.1.0.cdx.json"
        (self.assets / sbom_name).write_text('{"bomFormat":"CycloneDX","specVersion":"1.5"}\n', encoding="utf-8")
        result = self.run_publish()
        self.assertEqual(0, result.returncode, result.stderr)
        actions = self.actions()
        self.assertIn(sbom_name, actions[0])
        self.assertIn("SHA256SUMS.txt", actions[0])
        sums_content = (self.assets / "SHA256SUMS.txt").read_text(encoding="utf-8")
        self.assertIn(sbom_name, sums_content)

    def test_release_notes_are_extracted_from_changelog(self):
        (self.assets / "CHANGELOG.md").write_text(
            "# Changelog\n\n## [0.1.0] - 2026-12-01\n- Synthetic note\n\n## [0.0.9]\n- Old note\n",
            encoding="utf-8",
        )
        result = self.run_publish()
        self.assertEqual(0, result.returncode, result.stderr)
        actions = self.actions()
        notes = actions[0][actions[0].index("--notes") + 1]
        self.assertEqual("- Synthetic note", notes)

    def test_published_release_is_verified_without_mutation(self):
        self.existing_release()
        result = self.run_publish()
        self.assertEqual(0, result.returncode, result.stderr)
        self.assertEqual([], self.actions())

    def test_complete_draft_can_finish_publication(self):
        self.existing_release(draft=True)
        result = self.run_publish()
        self.assertEqual(0, result.returncode, result.stderr)
        self.assertEqual([["release", "edit", "v0.1.0", "--draft=false", "--prerelease"]], self.actions())

    def test_existing_tag_on_another_commit_is_not_moved(self):
        self.env["TEST_TAG_SHA"] = "b" * 40
        result = self.run_publish()
        self.assertNotEqual(0, result.returncode)
        self.assertIn("another commit", result.stdout)
        self.assertEqual([], self.actions())

    def test_incomplete_release_is_not_overwritten(self):
        self.existing_release(draft=True, missing=APK + ".sha256")
        result = self.run_publish()
        self.assertNotEqual(0, result.returncode)
        self.assertIn("incomplete", result.stderr)
        self.assertEqual([], self.actions())

    def test_draft_from_other_commit_is_not_published(self):
        self.existing_release(draft=True, target="b" * 40)
        self.env["TEST_TAG_SHA"] = ""
        result = self.run_publish()
        self.assertNotEqual(0, result.returncode)
        self.assertIn("another commit", result.stderr)
        self.assertEqual([], self.actions())

    def test_invalid_checksum_is_not_accepted(self):
        self.existing_release()
        (self.assets / APK).write_bytes(b"corrupt")
        self.assertNotEqual(0, self.run_publish().returncode)
        self.assertEqual([], self.actions())

    def test_different_signing_key_is_not_accepted(self):
        self.existing_release()
        self.env["TEST_CERT"] = "0" * 64
        result = self.run_publish()
        self.assertNotEqual(0, result.returncode)
        self.assertIn("different signing certificate", result.stdout)
        self.assertEqual([], self.actions())


if __name__ == "__main__":
    unittest.main()
