#!/usr/bin/env bash
# Collects split & universal APKs built by Gradle (`-PsplitApks=true`),
# renames them to `Hasuap-<tag>-<abi>.apk`, generates `SHA256SUMS.txt`,
# and optionally writes formatted Markdown release notes.
set -euo pipefail

TAG="v1.0.0"
VARIANT="release"
OUT_DIR=""
NOTES_FILE=""
SIGNING_MODE="release"
VERSION_CODE="1"

while [ "$#" -gt 0 ]; do
  case "$1" in
    --tag) TAG="$2"; shift 2 ;;
    --variant) VARIANT="$2"; shift 2 ;;
    --out) OUT_DIR="$2"; shift 2 ;;
    --notes) NOTES_FILE="$2"; shift 2 ;;
    --signing-mode) SIGNING_MODE="$2"; shift 2 ;;
    --version-code) VERSION_CODE="$2"; shift 2 ;;
    -h|--help)
      echo "Usage: $0 --tag v1.0.0 [--variant release|debug] [--out dist/v1.0.0] [--notes release-notes.md]"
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
  "ARM64 / ARMv8 (современные смартфоны Android — рекомендуется)"
  "ARM32 / ARMv7 (старые устройства и Android TV)"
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

  SRC=""
  for candidate in \
    "$APK_DIR/app-${ABI}-${VARIANT}.apk" \
    "$APK_DIR/app-${ABI}-${VARIANT}-unsigned.apk"; do
    if [ -f "$candidate" ]; then
      SRC="$candidate"
      break
    fi
  done

  if [ -z "$SRC" ]; then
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

  SHA="$(hash_file "$DEST_PATH")"
  SIZE="$(human_size "$DEST_PATH")"
  printf '%s  %s\n' "$SHA" "$DEST_NAME" >> "$SUMS_FILE"

  SHORT_SHA="${SHA:0:12}"
  TABLE_ROWS="${TABLE_ROWS}| \`${DEST_NAME}\` | ${LABEL} | ${SIZE} | \`${SHORT_SHA}…\` |\n"
  COPIED_COUNT=$((COPIED_COUNT + 1))
done

echo "Packaged $COPIED_COUNT APKs into $OUT_DIR"
cat "$SUMS_FILE"

if [ -n "$NOTES_FILE" ]; then
  mkdir -p "$(dirname "$NOTES_FILE")"
  {
    echo "## Hasuap ${TAG}"
    echo ""
    echo "**Движки:** \`sing-box\` (\`libbox\`) + \`Xray-core 26.11.9\` · **Android:** 7.0+ (API 24–36) · **versionCode:** \`${VERSION_CODE}\`"
    echo ""
    if [ "$SIGNING_MODE" = "adhoc" ]; then
      echo "> [!WARNING]"
      echo "> Этот релиз подписан временным CI-ключом, так как в репозитории не заданы секреты \`KEYSTORE_BASE64\`, \`STORE_PASSWORD\` и \`KEY_PASSWORD\`. Для обновления поверх предыдущих версий без переустановки добавьте собственный upload-keystore в **Settings → Secrets and variables → Actions**."
      echo ""
    fi
    echo "### Сборки APK"
    echo ""
    echo "| Файл | Архитектура | Размер | SHA-256 |"
    echo "| :--- | :--- | ---: | :--- |"
    printf '%b' "$TABLE_ROWS"
    echo ""
    echo "> Полные контрольные суммы доступны в файле \`SHA256SUMS.txt\`."
    echo "> Если не знаете архитектуру вашего телефона, выбирайте **\`arm64-v8a\`** (99% современных устройств) или **\`universal\`**."
    echo ""
  } > "$NOTES_FILE"
fi
