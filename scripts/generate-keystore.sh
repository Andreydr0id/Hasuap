#!/usr/bin/env bash
# Generates an RSA-4096 PKCS12 upload keystore (`alias = upload`) for signing Hasuap release APKs
# and prints the exact commands to populate GitHub Actions Secrets.
set -euo pipefail

OUTPUT_FILE="${1:-my-upload-key.jks}"

if [ -f "$OUTPUT_FILE" ]; then
  echo "ERROR: File already exists: $OUTPUT_FILE" >&2
  echo "Remove it manually or pass a different path: $0 /path/to/new-key.jks" >&2
  exit 1
fi

if ! command -v keytool >/dev/null 2>&1; then
  echo "ERROR: 'keytool' not found. Install JDK 17 or JDK 21 first." >&2
  exit 1
fi

read -r -s -p "Keystore password (min 6 chars): " STORE_PASS
echo ""
read -r -s -p "Confirm password: " STORE_PASS_CONFIRM
echo ""

if [ "$STORE_PASS" != "$STORE_PASS_CONFIRM" ]; then
  echo "ERROR: Passwords do not match." >&2
  exit 1
fi

if [ "${#STORE_PASS}" -lt 6 ]; then
  echo "ERROR: Password must be at least 6 characters." >&2
  exit 1
fi

read -r -p "Certificate CN (default: Hasuap): " CERT_CN
CERT_CN="${CERT_CN:-Hasuap}"

keytool -genkeypair -v \
  -keystore "$OUTPUT_FILE" \
  -storetype PKCS12 \
  -keyalg RSA \
  -keysize 4096 \
  -validity 10000 \
  -alias upload \
  -storepass "$STORE_PASS" \
  -keypass "$STORE_PASS" \
  -dname "CN=${CERT_CN}, O=Hasuap, C=RU"

chmod 600 "$OUTPUT_FILE"

echo ""
echo "Keystore created: $OUTPUT_FILE (alias: upload)"
echo "IMPORTANT: Keep this file backed up privately. NEVER commit it to Git!"
echo ""
echo "To configure GitHub Actions automatic signing, add these repository secrets"
echo "(Settings -> Secrets and variables -> Actions -> New repository secret):"
echo "  1. KEYSTORE_BASE64  <- output of: base64 -w 0 \"$OUTPUT_FILE\"   (macOS: base64 -i \"$OUTPUT_FILE\" | tr -d '\\n')"
echo "  2. STORE_PASSWORD   <- the password you entered above"
echo "  3. KEY_PASSWORD     <- the same password (or key password if different)"
echo ""
echo "Or using GitHub CLI (gh):"
echo "  base64 -w 0 \"$OUTPUT_FILE\" | gh secret set KEYSTORE_BASE64"
echo "  gh secret set STORE_PASSWORD"
echo "  gh secret set KEY_PASSWORD"
