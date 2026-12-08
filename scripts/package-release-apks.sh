#!/usr/bin/env bash
# Collects split & universal APKs built by Gradle (`-PsplitApks=true`),
# verifies alignment & APK signatures, renames them to `Hasuap-<tag>-<abi>.apk`,
# generates `SHA256SUMS.txt`, and optionally writes formatted Markdown release notes.
set -euo pipefail

TAG="v1.0.0"
VARIANT="release"
OUT_DIR=""
NOTES_FILE=""
SIGNING_MODE="release"
VERSION_CODE="1"
CERT_SHA1=""
CERT_SHA256=""
REQUIRE_VERIFY="false"

while [ "$#" -gt 0 ]; do
  case "$1" in
    --tag) TAG="$2"; shift 2 ;;
    --variant) VARIANT="$2"; shift 2 ;;
    --out) OUT_DIR="$2"; shift 2 ;;
    --notes) NOTES_FILE="$2"; shift 2 ;;
    --signing-mode) SIGNING_MODE="$2"; shift 2 ;;
    --version-code) VERSION_CODE="$2"; shift 2 ;;
    --cert-sha1) CERT_SHA1="$2"; shift 2 ;;
    --cert-sha256) CERT_SHA256="$2"; shift 2 ;;
    --require-verify) REQUIRE_VERIFY="true"; shift 1 ;;
    -h|--help)
      echo "Usage: $0 --tag v1.0.0 [--variant release|debug] [--out dist/v1.0.0] [--notes release-notes.md] [--signing-mode release|adhoc] [--version-code 10000] [--cert-sha1 ...] [--cert-sha256 ...] [--require-verify]"
      exit 0
      ;;
    *)
      echo "Unknown argument: $1" >&2
      exit 1
      ;;
  esac
done

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
APK_DIR="$REPO_ROOT/app/build/outputs/apk/$VARIANT"
OUT_DIR="${OUT_DIR:-$REPO_ROOT/dist/$TAG}"

if [ ! -d "$APK_DIR" ]; then
  echo "ERROR: APK output directory not found: $APK_DIR" >&2
  exit 1
fi

find_sdk_tool() {
  local tool="$1"
  if command -v "$tool" >/dev/null 2>&1; then
    command -v "$tool"
    return 0
  fi
  local sdk_root="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
  if [ -n "$sdk_root" ] && [ -d "$sdk_root/build-tools" ]; then
    local latest_dir
    latest_dir="$(find "$sdk_root/build-tools" -mindepth 1 -maxdepth 1 -type d | sort -V | tail -n 1 || true)"
    if [ -n "$latest_dir" ] && [ -x "$latest_dir/$tool" ]; then
      printf '%s\n' "$latest_dir/$tool"
      return 0
    fi
  fi
  return 1
}

APKSIGNER="$(find_sdk_tool apksigner || true)"
ZIPALIGN="$(find_sdk_tool zipalign || true)"

if [ "$REQUIRE_VERIFY" = "true" ]; then
  if [ -z "$APKSIGNER" ] || [ -z "$ZIPALIGN" ]; then
    echo "ERROR: --require-verify set, but apksigner or zipalign was not found in PATH or ANDROID_SDK_ROOT/build-tools." >&2
    exit 1
  fi
fi

rm -rf "$OUT_DIR"
mkdir -p "$OUT_DIR"

hash_file() {
  if command -v sha256sum >/dev/null 2>&1; then
    sha256sum "$1" | awk '{print $1}'
  elif command -v shasum >/dev/null 2>&1; then
    shasum -a 256 "$1" | awk '{print $1}'
  else
    openssl dgst -sha256 "$1" | awk '{print $NF}'
  fi
}

human_size() {
  local bytes
  bytes="$(wc -c < "$1" | tr -d ' ')"
  awk -v b="$bytes" 'BEGIN { printf "%.2f MB", b / 1048576.0 }'
}

ABIS=("arm64-v8a" "armeabi-v7a" "x86" "x86_64" "universal")
ABI_LABELS=(
  "ARM64 / ARMv8 (современные смартфоны Android, Pixel 7+ — рекомендуется)"
  "ARM32 / ARMv7 (старые устройства и Android TV; не для 64-bit-only)"
  "x86 32-bit (эмуляторы и старые Intel-планшеты)"
  "x86_64 64-bit (эмуляторы, Chromebook, WSA)"
  "Universal (все архитектуры в одном файле)"
)

COPIED_COUNT=0
TABLE_ROWS=""
SUMS_FILE="$OUT_DIR/SHA256SUMS.txt"
: > "$SUMS_FILE"

for i in "${!ABIS[@]}"; do
  ABI="${ABIS[$i]}"
  LABEL="${ABI_LABELS[$i]}"

  SIGNED_PATH="$APK_DIR/app-${ABI}-${VARIANT}.apk"
  UNSIGNED_PATH="$APK_DIR/app-${ABI}-${VARIANT}-unsigned.apk"
  SRC=""

  if [ -f "$SIGNED_PATH" ]; then
    SRC="$SIGNED_PATH"
  elif [ -f "$UNSIGNED_PATH" ]; then
    echo "ERROR: Refusing to package unsigned APK: $UNSIGNED_PATH" >&2
    echo "Android cannot install unsigned APKs. Check release signing secrets (KEYSTORE_BASE64, STORE_PASSWORD, KEY_PASSWORD, KEY_ALIAS)." >&2
    exit 1
  else
    echo "ERROR: Missing expected APK for ABI '$ABI' in $APK_DIR" >&2
    ls -la "$APK_DIR" >&2 || true
    exit 1
  fi

  SUFFIX=""
  if [ "$VARIANT" = "debug" ]; then
    SUFFIX="-debug"
  fi
  DEST_NAME="Hasuap-${TAG}-${ABI}${SUFFIX}.apk"
  DEST_PATH="$OUT_DIR/$DEST_NAME"
  cp "$SRC" "$DEST_PATH"

  if [ -n "$ZIPALIGN" ]; then
    if ! "$ZIPALIGN" -c 4 "$DEST_PATH" >/dev/null 2>&1; then
      echo "ERROR: zipalign verification failed for $DEST_NAME" >&2
      exit 1
    fi
  fi

  if [ -n "$APKSIGNER" ]; then
    if ! "$APKSIGNER" verify --min-sdk-version 24 "$DEST_PATH" >/dev/null 2>&1; then
      echo "ERROR: apksigner verification failed for $DEST_NAME" >&2
      "$APKSIGNER" verify --verbose --min-sdk-version 24 "$DEST_PATH" >&2 || true
      exit 1
    fi
  fi

  SHA="$(hash_file "$DEST_PATH")"
  SIZE="$(human_size "$DEST_PATH")"
  printf '%s  %s\n' "$SHA" "$DEST_NAME" >> "$SUMS_FILE"

  SHORT_SHA="${SHA:0:12}"
  TABLE_ROWS="${TABLE_ROWS}| \`${DEST_NAME}\` | ${LABEL} | ${SIZE} | \`${SHORT_SHA}…\` |\n"
  COPIED_COUNT=$((COPIED_COUNT + 1))
done

if [ -n "$APKSIGNER" ] && [ -n "$ZIPALIGN" ]; then
  echo "Verified zipalign (4-byte) and apksigner signatures (minSdk 24) for all $COPIED_COUNT APKs."
else
  echo "WARNING: Skipped apksigner/zipalign verification because Android build-tools were not found." >&2
fi

echo "Packaged $COPIED_COUNT APKs into $OUT_DIR"
cat "$SUMS_FILE"

if [ -n "$NOTES_FILE" ]; then
  mkdir -p "$(dirname "$NOTES_FILE")"
  {
    echo "## Hasuap ${TAG}"
    echo ""
    echo "**Пакет:** \`app.hasuap.com\` · **Движки:** \`sing-box\` (\`libbox\`) + \`Xray-core 26.11.9\` · **Android:** 7.0+ (API 24–36) · **versionCode:** \`${VERSION_CODE}\`"
    echo ""
    if [ "$SIGNING_MODE" = "adhoc" ]; then
      echo "> [!WARNING]"
      echo "> Этот релиз подписан временным CI-ключом, так как в репозитории не заданы секреты \`KEYSTORE_BASE64\` и \`STORE_PASSWORD\`. Для обновления поверх предыдущих версий без переустановки добавьте собственный upload-keystore в **Settings → Secrets and variables → Actions**."
      echo ""
    fi
    echo "### Сборки APK"
    echo ""
    echo "| Файл | Архитектура | Размер | SHA-256 |"
    echo "| :--- | :--- | ---: | :--- |"
    printf '%b' "$TABLE_ROWS"
    echo ""
    if [ -n "$CERT_SHA256" ] || [ -n "$CERT_SHA1" ]; then
      echo "### Подпись APK (сертификат)"
      echo ""
      if [ -n "$CERT_SHA256" ]; then
        echo "- **SHA-256:** \`${CERT_SHA256}\`"
      fi
      if [ -n "$CERT_SHA1" ]; then
        echo "- **SHA-1:** \`${CERT_SHA1}\`"
      fi
      echo ""
    fi
    echo "### Установка"
    echo ""
    echo "- Если не знаете архитектуру устройства, скачивайте **\`arm64-v8a\`** (Pixel 7/8/9 и большинство современных смартфонов) или **\`universal\`**. Сборка \`armeabi-v7a\` не установится на 64-bit-only устройствах (например, Pixel 7+)."
    echo "- Если Android пишет о конфликте пакета или «Приложение не установлено», сначала **удалите предыдущую версию Hasuap** (debug-сборку или релиз, подписанный другим ключом)."
    echo "- Если **Google Play Защита** предупреждает о новом разработчике — нажмите **«Подробнее → Всё равно установить»**."
    echo "- Скачивайте готовый \`.apk\` прямо из этого раздела **Releases**. Полные контрольные суммы находятся в файле \`SHA256SUMS.txt\`."
    echo ""
  } > "$NOTES_FILE"
fi
