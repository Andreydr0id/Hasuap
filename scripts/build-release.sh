#!/usr/bin/env bash
# Local release build script for Hasuap Android VPN client.
# Builds arm64-v8a (ARMv8), armeabi-v7a (ARMv7), x86, x86_64, and universal APKs
# plus SHA256SUMS.txt inside dist/<tag>/.
#
# Usage:
#   ./scripts/build-release.sh                # uses git tag or v1.0.0, release variant
#   ./scripts/build-release.sh v1.2.0         # explicit version tag
#   ./scripts/build-release.sh v1.2.0 --debug # debug-signed split APKs (no keystore needed)
#   ./scripts/build-release.sh v1.2.0 --aab   # also builds universal .aab bundle
#
# Environment variables for release signing (matches app/build.gradle.kts):
#   KEYSTORE_PATH   Path to .jks/.p12 keystore (default: ./my-upload-key.jks, alias: upload)
#   STORE_PASSWORD  Keystore password
#   KEY_PASSWORD    Key password (defaults to STORE_PASSWORD if unset)
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
cd "$REPO_ROOT"

TAG=""
VARIANT="release"
BUILD_AAB="false"

for arg in "$@"; do
  case "$arg" in
    --debug) VARIANT="debug" ;;
    --release) VARIANT="release" ;;
    --aab) BUILD_AAB="true" ;;
    -h|--help)
      sed -n '2,17p' "$0" | sed 's/^# \{0,1\}//'
      exit 0
      ;;
    *)
      if [ -z "$TAG" ]; then
        TAG="$arg"
      else
        echo "Unexpected argument: $arg" >&2
        exit 1
      fi
      ;;
  esac
done

if [ -z "$TAG" ]; then
  TAG="$(git describe --tags --exact-match 2>/dev/null || echo "v1.0.0")"
fi
[[ "$TAG" == v* ]] || TAG="v$TAG"
VERSION_NAME="${TAG#v}"

# Calculate monotonic versionCode from semver (major*10000 + minor*100 + patch)
if [[ "$VERSION_NAME" =~ ^([0-9]+)\.([0-9]+)\.([0-9]+) ]]; then
  VERSION_CODE=$((10#${BASH_REMATCH[1]} * 10000 + 10#${BASH_REMATCH[2]} * 100 + 10#${BASH_REMATCH[3]}))
elif [[ "$VERSION_NAME" =~ ^([0-9]+)\.([0-9]+) ]]; then
  VERSION_CODE=$((10#${BASH_REMATCH[1]} * 10000 + 10#${BASH_REMATCH[2]} * 100))
else
  VERSION_CODE=1
fi
[ "$VERSION_CODE" -ge 1 ] || VERSION_CODE=1

# Prefer Gradle wrapper when available, fallback to system gradle
if [ -x "./gradlew" ]; then
  GRADLE_CMD="./gradlew"
elif [ -f "./gradlew" ]; then
  chmod +x ./gradlew
  GRADLE_CMD="./gradlew"
elif command -v gradle >/dev/null 2>&1; then
  GRADLE_CMD="gradle"
else
  echo "ERROR: Neither ./gradlew nor system gradle was found." >&2
  exit 1
fi

if [ "$VARIANT" = "release" ]; then
  KS_PATH="${KEYSTORE_PATH:-$REPO_ROOT/my-upload-key.jks}"
  if [ ! -f "$KS_PATH" ]; then
    echo "ERROR: Release keystore not found at: $KS_PATH" >&2
    echo "Run ./scripts/generate-keystore.sh first, or pass --debug for unsigned/debug split APKs." >&2
    exit 1
  fi
  if [ -z "${STORE_PASSWORD:-}" ]; then
    read -r -s -p "Enter keystore password (STORE_PASSWORD): " STORE_PASSWORD
    echo ""
  fi
  export KEYSTORE_PATH="$KS_PATH"
  export STORE_PASSWORD
  export KEY_PASSWORD="${KEY_PASSWORD:-$STORE_PASSWORD}"
  TASK=":app:assembleRelease"
else
  if [ ! -f "$REPO_ROOT/debug.keystore" ] && [ -f "$REPO_ROOT/debug.keystore.base64" ]; then
    tr -d '\r\n' < "$REPO_ROOT/debug.keystore.base64" | base64 --decode > "$REPO_ROOT/debug.keystore"
  fi
  TASK=":app:assembleDebug"
fi

echo "==> Building Hasuap $TAG ($VARIANT, versionCode=$VERSION_CODE)"
echo "==> Targets: arm64-v8a, armeabi-v7a, x86, x86_64, universal"

"$GRADLE_CMD" "$TASK" \
  -PsplitApks=true \
  -PreleaseVersionName="$VERSION_NAME" \
  -PreleaseVersionCode="$VERSION_CODE" \
  --no-configuration-cache \
  --no-daemon

OUT_DIR="$REPO_ROOT/dist/$TAG"
chmod +x "$SCRIPT_DIR/package-release-apks.sh"
"$SCRIPT_DIR/package-release-apks.sh" \
  --tag "$TAG" \
  --variant "$VARIANT" \
  --out "$OUT_DIR" \
  --notes "$OUT_DIR/RELEASE_NOTES.md" \
  --version-code "$VERSION_CODE"

if [ "$BUILD_AAB" = "true" ] && [ "$VARIANT" = "release" ]; then
  echo "==> Building universal Android App Bundle (.aab)"
  "$GRADLE_CMD" :app:bundleRelease \
    -PsplitApks=false \
    -PreleaseVersionName="$VERSION_NAME" \
    -PreleaseVersionCode="$VERSION_CODE" \
    --no-configuration-cache \
    --no-daemon
  cp "$REPO_ROOT/app/build/outputs/bundle/release/app-release.aab" "$OUT_DIR/Hasuap-${TAG}-universal.aab"
  (cd "$OUT_DIR" && sha256sum *.apk *.aab > SHA256SUMS.txt 2>/dev/null || shasum -a 256 *.apk *.aab > SHA256SUMS.txt)
fi

echo ""
echo "Done! Artifacts saved to: $OUT_DIR"
ls -lh "$OUT_DIR"
