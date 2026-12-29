#!/usr/bin/env bash
set -euo pipefail

# Called by android-release.yml after build, version and signing checks.
: "${RELEASE_TAG:?}"
: "${GITHUB_SHA:?}"
: "${RUNNER_TEMP:?}"
: "${ANDROID_HOME:?}"
: "${ANDROID_SIGNING_KEYSTORE_PATH:?}"
: "${ANDROID_SIGNING_KEY_ALIAS:?}"

git fetch origin --tags
if git show-ref --verify --quiet "refs/tags/$RELEASE_TAG"; then
  if [[ "$(git rev-parse "$RELEASE_TAG^{commit}")" != "$GITHUB_SHA" ]]; then
    echo "::error::Tag $RELEASE_TAG already points to another commit. Increase the version; existing releases are immutable."
    exit 1
  fi
fi

apk="koshelek-${RELEASE_TAG}.apk"
checksum="${apk}.sha256"
signature="koshelek-${RELEASE_TAG}.signature.txt"
sbom="koshelek-${RELEASE_TAG}.cdx.json"
sums="SHA256SUMS.txt"
snapshot="$RUNNER_TEMP/existing-release.json"
error="$RUNNER_TEMP/existing-release-error.txt"

extract_release_notes() {
  local tag="$1"
  local version="${tag#v}"
  if [[ -f "CHANGELOG.md" ]]; then
    local extracted
    extracted="$(python3 - "$version" <<'PY'
import re
import sys
from pathlib import Path

version = sys.argv[1]
text = Path("CHANGELOG.md").read_text(encoding="utf-8")
pattern = re.compile(rf"^##\s+\[?{re.escape(version)}\]?.*$", re.MULTILINE)
match = pattern.search(text)
if not match:
    raise SystemExit(0)
start = match.end()
next_heading = re.search(r"^##\s+", text[start:], re.MULTILINE)
section = text[start:start + next_heading.start()] if next_heading else text[start:]
print(section.strip())
PY
)"
    if [[ -n "$extracted" ]]; then
      printf '%s\n' "$extracted"
      return 0
    fi
  fi
  printf 'Выпуск Koshelek %s. Подписанный Android APK, контрольная сумма SHA-256 и сведения о подписи приложены.\n' "$tag"
}

if gh release view "$RELEASE_TAG" --json isDraft,assets,targetCommitish >"$snapshot" 2>"$error"; then
  # A retry must never replace a published APK. Verify the retained files instead.
  python3 - "$snapshot" "$apk" "$checksum" "$signature" <<'PY'
import json
import os
import sys
from pathlib import Path

release = json.loads(Path(sys.argv[1]).read_text())
if release["isDraft"] and release["targetCommitish"] != os.environ["GITHUB_SHA"]:
    raise SystemExit("Existing draft targets another commit; refusing to publish it")
names = {asset["name"] for asset in release["assets"]}
missing = set(sys.argv[2:]) - names
if missing:
    raise SystemExit("Existing release is incomplete; refusing to overwrite artifacts. Missing: " + ", ".join(sorted(missing)))
PY
  existing="$RUNNER_TEMP/existing-release"
  mkdir -p "$existing"
  gh release download "$RELEASE_TAG" --pattern "$apk" --pattern "$checksum" --pattern "$signature" --dir "$existing"
  (cd "$existing" && sha256sum --check "$checksum")
  "$ANDROID_HOME/build-tools/36.0.0/apksigner" verify --verbose --print-certs "$existing/$apk" >"$RUNNER_TEMP/existing-signature.txt"
  expected="$(keytool -exportcert -keystore "$ANDROID_SIGNING_KEYSTORE_PATH" -storepass:env ANDROID_SIGNING_STORE_PASSWORD -alias "$ANDROID_SIGNING_KEY_ALIAS" | sha256sum | cut -d ' ' -f 1)"
  actual="$(sed -n 's/^Signer #1 certificate SHA-256 digest: //p' "$RUNNER_TEMP/existing-signature.txt")"
  if [[ "$expected" != "$actual" ]]; then
    echo '::error::Existing release has a different signing certificate; refusing to overwrite it.'
    exit 1
  fi
  if [[ "$(python3 -c 'import json,sys; print(json.load(open(sys.argv[1]))["isDraft"])' "$snapshot")" == True ]]; then
    gh release edit "$RELEASE_TAG" --draft=false --prerelease
  fi
  echo "Release $RELEASE_TAG already contains a verified APK. No artifacts were replaced."
else
  if ! grep -Eq 'release not found|HTTP 404' "$error"; then
    cat "$error" >&2
    exit 1
  fi
  notes="$(extract_release_notes "$RELEASE_TAG")"
  assets=("$apk" "$checksum" "$signature")
  hash_targets=("$apk" "$signature")
  if [[ -f "$sbom" ]]; then
    assets+=("$sbom")
    hash_targets+=("$sbom")
  fi
  if [[ ! -f "$sums" ]]; then
    sha256sum "${hash_targets[@]}" >"$sums"
  fi
  assets+=("$sums")
  gh release create "$RELEASE_TAG" "${assets[@]}" \
    --target "$GITHUB_SHA" \
    --title "Koshelek $RELEASE_TAG" \
    --draft --prerelease \
    --notes "$notes"
  gh release edit "$RELEASE_TAG" --draft=false --prerelease
fi
