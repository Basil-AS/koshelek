"""Unit tests for the deterministic CycloneDX 1.5 SBOM generator."""

import hashlib
import importlib.util
import json
from pathlib import Path
import tempfile
import unittest


SCRIPT_PATH = Path(__file__).with_name("generate-sbom.py").resolve()
SPEC = importlib.util.spec_from_file_location("generate_sbom", SCRIPT_PATH)
assert SPEC is not None and SPEC.loader is not None
generate_sbom = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(generate_sbom)


class GenerateSbomTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        self.app_dir = self.root / "app"
        self.app_dir.mkdir()
        (self.root / "version.properties").write_text("versionName=1.2.3\nversionCode=42\n", encoding="utf-8")
        self.lockfile = self.app_dir / "gradle.lockfile"
        self.lockfile.write_text(
            "\n".join(
                [
                    "# Gradle lockfile",
                    "com.example:zeta:2.0.0=debugRuntimeClasspath,releaseRuntimeClasspath",
                    "com.example:alpha:1.0.0=releaseRuntimeClasspath",
                    "com.example:debug-only:0.5.0=debugRuntimeClasspath",
                    "empty=testRuntimeClasspath",
                ]
            )
            + "\n",
            encoding="utf-8",
        )
        self.licenses = self.root / "licenses.json"
        self.licenses.write_text(
            json.dumps(
                {
                    "dependencies": [
                        {
                            "moduleName": "com.example:alpha",
                            "moduleVersion": "1.0.0",
                            "moduleUrls": ["https://example.com/alpha"],
                            "moduleLicenses": [{"moduleLicense": "Apache-2.0"}],
                        },
                        {
                            "moduleName": "com.example:zeta",
                            "moduleVersion": "2.0.0",
                            "moduleUrls": ["https://example.com/zeta", "https://example.com/zeta"],
                            "moduleLicenses": [
                                {"moduleLicense": "MIT"},
                                {"moduleLicense": "BSD-3-Clause"},
                            ],
                        },
                    ]
                }
            ),
            encoding="utf-8",
        )

    def test_filters_release_classpath_and_enriches_licenses_and_urls(self):
        apk = self.root / "koshelek.apk"
        apk_bytes = b"synthetic apk payload"
        apk.write_bytes(apk_bytes)
        output = self.root / "out" / "sbom.cdx.json"

        rc = generate_sbom.main(
            [
                "--lockfile",
                str(self.lockfile),
                "--licenses",
                str(self.licenses),
                "--apk",
                str(apk),
                "--output",
                str(output),
            ]
        )
        self.assertEqual(0, rc)
        doc = json.loads(output.read_text(encoding="utf-8"))
        self.assertEqual("CycloneDX", doc["bomFormat"])
        self.assertEqual("1.5", doc["specVersion"])
        self.assertEqual(1, doc["version"])
        self.assertEqual("1.2.3", doc["metadata"]["component"]["version"])
        self.assertEqual(
            [{"alg": "SHA-256", "content": hashlib.sha256(apk_bytes).hexdigest()}],
            doc["metadata"]["component"]["hashes"],
        )

        names = [f'{c["group"]}:{c["name"]}@{c["version"]}' for c in doc["components"]]
        self.assertEqual(["com.example:alpha@1.0.0", "com.example:zeta@2.0.0"], names)
        self.assertEqual("pkg:maven/com.example/alpha@1.0.0", doc["components"][0]["purl"])
        self.assertEqual([{"license": {"id": "Apache-2.0"}}], doc["components"][0]["licenses"])
        self.assertEqual([{"type": "website", "url": "https://example.com/alpha"}], doc["components"][0]["externalReferences"])
        self.assertEqual(
            [{"license": {"id": "BSD-3-Clause"}}, {"license": {"id": "MIT"}}],
            doc["components"][1]["licenses"],
        )
        self.assertEqual(1, len(doc["components"][1]["externalReferences"]))

    def test_output_is_deterministic_and_supports_version_override(self):
        out1 = self.root / "sbom1.json"
        out2 = self.root / "sbom2.json"
        args = ["--lockfile", str(self.lockfile), "--version", "9.9.9"]
        self.assertEqual(0, generate_sbom.main(args + ["--output", str(out1)]))
        self.assertEqual(0, generate_sbom.main(args + ["--output", str(out2)]))
        content1 = out1.read_text(encoding="utf-8")
        content2 = out2.read_text(encoding="utf-8")
        self.assertEqual(content1, content2)
        self.assertEqual("9.9.9", json.loads(content1)["metadata"]["component"]["version"])

    def test_empty_or_unmatched_lockfile_fails(self):
        empty_lock = self.root / "empty.lockfile"
        empty_lock.write_text("# comment only\nempty=releaseRuntimeClasspath\n", encoding="utf-8")
        with self.assertRaises(SystemExit):
            generate_sbom.build_sbom(lockfile_path=empty_lock, configuration="releaseRuntimeClasspath")


if __name__ == "__main__":
    unittest.main()
