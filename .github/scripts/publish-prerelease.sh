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
snapshot="$RUNNER_TEMP/existing-release.json"
error="$RUNNER_TEMP/existing-release-error.txt"

if gh release view "$RELEASE_TAG" --json isDraft,assets,targetCommitish > "$snapshot" 2> "$error"; then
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
  "$ANDROID_HOME/build-tools/36.0.0/apksigner" verify --verbose --print-certs "$existing/$apk" > "$RUNNER_TEMP/existing-signature.txt"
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
  gh release create "$RELEASE_TAG" "$apk" "$checksum" "$signature" \
    --target "$GITHUB_SHA" \
    --title "Koshelek $RELEASE_TAG" \
    --draft --prerelease \
    --notes "Тестовый Android-кошелёк: локальные карты, офлайн-штрихкоды и сканирование камерой. Начиная с v0.1.5 — импорт QR и штрихкодов из скриншотов PNG/JPEG через системный диалог, локальное распознавание и явное подтверждение сохранения; динамический QR магазина может устареть, это не нативная интеграция. В v0.1.6 добавлены 4 локальных официальных значка магазинов, выбор из 13 программ или собственная карта, системная галерея, компактный список и полноэкранный код с восстановлением яркости. В v0.1.7 при повороте экрана редактор сохраняет несохранённый код, а выбор магазина не открывается повторно. В v0.1.8 локальные значки доступны для всех 13 магазинов. В v0.1.9 карты из избранного показываются первыми. В альбомной ориентации полноэкранный код целиком помещается рядом с доступной кнопкой закрытия, включая режим крупного шрифта. Архив v3 сохраняет магазин и избранное, читает прежние архивы v1 и v2. В v0.1.10 экспорт сохраняет архив при повороте системного диалога, а при прерывании сообщает, что экспорт нужно повторить. Android получает подписи нижних вкладок и доступное действие перехода. Перенос защищён паролем, сессии магазинов и ключи устройства в архив не входят. APK подписан постоянным ключом; SHA-256 и сведения о подписи приложены. Автоматические проверки сборки, unit-тестов и Room/Keystore на Android 10 пройдены. Подтверждённых полноценных интеграций магазинов пока нет: native-вход, загрузка данных и приём в кассе указываются только после фактической проверки."
  gh release edit "$RELEASE_TAG" --draft=false --prerelease
fi
