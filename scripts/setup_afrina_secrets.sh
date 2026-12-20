#!/usr/bin/env bash
# ==============================================================================
# AFRINA Secure Release Signing & Backend Secrets Automation Script
# Works directly from Google Cloud Shell (mobile browser), Termux, Linux, macOS.
#
# Usage:
#   bash scripts/setup_afrina_secrets.sh          # Interactive secure setup
#   bash scripts/setup_afrina_secrets.sh --check  # Read-only readiness check
#
# Security guarantees:
# - Never uses `|| true` or ignores failing commands.
# - Never prints secret values or passwords to terminal output.
# - Sets restrictive file permissions (chmod 600) on keystores and .env files.
# - Never commits keystores or .env files to Git.
# - Optionally uploads signing secrets directly via `gh secret set` (zero
#   manual Base64 copy/paste on mobile!).
# ==============================================================================

set -euo pipefail
umask 077

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"
KEYSTORE_FILE="${REPO_ROOT}/my-upload-key.jks"
BACKEND_ENV_FILE="${REPO_ROOT}/backend/.env"
BACKEND_ENV_EXAMPLE="${REPO_ROOT}/backend/.env.example"
BACKUP_DIR="${REPO_ROOT}/.private-backup"

require_cmd() {
  local cmd="$1"
  if ! command -v "$cmd" >/dev/null 2>&1; then
    echo "ERROR: Required command not found: $cmd" >&2
    exit 1
  fi
}

check_only() {
  echo "=== AFRINA Local Secrets Check (Redacted) ==="
  if [ -f "$KEYSTORE_FILE" ]; then
    echo "Release keystore (my-upload-key.jks): PRESENT"
  else
    echo "Release keystore (my-upload-key.jks): MISSING"
  fi
  if [ -f "$BACKEND_ENV_FILE" ]; then
    echo "Backend env (backend/.env): PRESENT"
  else
    echo "Backend env (backend/.env): MISSING"
  fi
  if command -v gh >/dev/null 2>&1 && gh auth status >/dev/null 2>&1; then
    echo "GitHub CLI (gh): AUTHENTICATED (ready for direct secret upload)"
  else
    echo "GitHub CLI (gh): NOT AUTHENTICATED (optional)"
  fi
  exit 0
}

if [ "${1:-}" = "--check" ]; then
  check_only
fi

require_cmd keytool
require_cmd openssl
require_cmd base64

echo "=== AFRINA Secure Signing & Environment Setup ==="
echo "Repository root: $REPO_ROOT"
echo ""

# 1. Generate or reuse upload keystore
KEY_ALIAS="afrina-upload"
STORE_PASS=""
KEY_PASS=""

if [ -f "$KEYSTORE_FILE" ]; then
  echo "Existing keystore detected: $KEYSTORE_FILE"
  read -r -p "Use existing keystore? (y/N): " USE_EXISTING
  if [ "$USE_EXISTING" = "y" ] || [ "$USE_EXISTING" = "Y" ]; then
    read -r -p "Enter keystore alias [afrina-upload]: " INPUT_ALIAS
    KEY_ALIAS="${INPUT_ALIAS:-afrina-upload}"
    read -r -s -p "Enter store password: " STORE_PASS
    echo ""
    read -r -s -p "Enter key password (press Enter if same as store password): " KEY_PASS
    echo ""
    if [ -z "$KEY_PASS" ]; then
      KEY_PASS="$STORE_PASS"
    fi
    export AFRINA_TEMP_STOREPASS="$STORE_PASS"
    keytool -list -keystore "$KEYSTORE_FILE" -storepass:env AFRINA_TEMP_STOREPASS -alias "$KEY_ALIAS" >/dev/null
    unset AFRINA_TEMP_STOREPASS
    echo "Verified existing keystore and alias."
  else
    echo "Aborting so existing keystore is never overwritten accidentally."
    exit 1
  fi
else
  echo "Generating a new 4096-bit RSA upload keystore (valid 25 years)..."
  STORE_PASS="$(openssl rand -base64 24 | tr -d '\n/+=' | cut -c1-28)"
  KEY_PASS="$STORE_PASS"
  DNAME="${AFRINA_CERT_DNAME:-CN=AFRINA,OU=Engineering,O=AFRINA,C=IR}"

  export AFRINA_TEMP_STOREPASS="$STORE_PASS"
  export AFRINA_TEMP_KEYPASS="$KEY_PASS"
  keytool -genkeypair \
    -v \
    -keystore "$KEYSTORE_FILE" \
    -alias "$KEY_ALIAS" \
    -keyalg RSA \
    -keysize 4096 \
    -validity 9125 \
    -storepass:env AFRINA_TEMP_STOREPASS \
    -keypass:env AFRINA_TEMP_KEYPASS \
    -dname "$DNAME" >/dev/null 2>&1
  unset AFRINA_TEMP_STOREPASS AFRINA_TEMP_KEYPASS
  chmod 600 "$KEYSTORE_FILE"
  echo "Created keystore: $KEYSTORE_FILE (chmod 600)"
fi

# 2. Generate backend/.env with strong random signing secrets (never overwrites)
if [ ! -f "$BACKEND_ENV_FILE" ]; then
  if [ ! -f "$BACKEND_ENV_EXAMPLE" ]; then
    echo "ERROR: Missing template $BACKEND_ENV_EXAMPLE" >&2
    exit 1
  fi
  TOKEN_SECRET="$(openssl rand -base64 32 | tr -d '\n')"
  OWNER_BOOTSTRAP="$(openssl rand -base64 32 | tr -d '\n')"
  WEBHOOK_SECRET="$(openssl rand -hex 24)"

  cp "$BACKEND_ENV_EXAMPLE" "$BACKEND_ENV_FILE"
  python3 - "$BACKEND_ENV_FILE" "$TOKEN_SECRET" "$OWNER_BOOTSTRAP" "$WEBHOOK_SECRET" << 'PY'
import sys
path, token_secret, owner_bootstrap, webhook_secret = sys.argv[1:5]
with open(path, "r", encoding="utf-8") as f:
    text = f.read()
text = text.replace("AFRINA_TOKEN_SIGNING_SECRET=", f"AFRINA_TOKEN_SIGNING_SECRET={token_secret}", 1)
text = text.replace("AFRINA_OWNER_BOOTSTRAP_SECRET=", f"AFRINA_OWNER_BOOTSTRAP_SECRET={owner_bootstrap}", 1)
text = text.replace("AFRINA_TELEGRAM_WEBHOOK_SECRET=", f"AFRINA_TELEGRAM_WEBHOOK_SECRET={webhook_secret}", 1)
with open(path, "w", encoding="utf-8") as f:
    f.write(text)
PY
  chmod 600 "$BACKEND_ENV_FILE"
  unset TOKEN_SECRET OWNER_BOOTSTRAP WEBHOOK_SECRET
  echo "Created $BACKEND_ENV_FILE with fresh random signing/bootstrap/webhook secrets (chmod 600)."
else
  echo "Existing $BACKEND_ENV_FILE preserved untouched."
fi

# 3. Create an AES-256 encrypted backup archive (never plaintext!)
mkdir -p "$BACKUP_DIR"
chmod 700 "$BACKUP_DIR"
BACKUP_ENC="${BACKUP_DIR}/afrina-release-credentials-$(date -u +%Y%m%d).tar.gz.enc"
echo ""
echo "Create a strong backup passphrase to encrypt your keystore + metadata backup."
echo "(Store this passphrase in a password manager like Bitwarden / 1Password.)"
read -r -s -p "Backup passphrase (min 12 chars): " BACKUP_PASS
echo ""
if [ "${#BACKUP_PASS}" -lt 12 ]; then
  echo "ERROR: Backup passphrase must be at least 12 characters." >&2
  exit 1
fi
read -r -s -p "Confirm backup passphrase: " BACKUP_PASS_CONFIRM
echo ""
if [ "$BACKUP_PASS" != "$BACKUP_PASS_CONFIRM" ]; then
  echo "ERROR: Passphrases do not match." >&2
  exit 1
fi

META_FILE="${BACKUP_DIR}/signing-meta.txt"
cat > "$META_FILE" << EOF
KEY_ALIAS=$KEY_ALIAS
STORE_PASSWORD=$STORE_PASS
KEY_PASSWORD=$KEY_PASS
EOF
chmod 600 "$META_FILE"

export AFRINA_BACKUP_PASS="$BACKUP_PASS"
tar -C "$REPO_ROOT" -cf - "my-upload-key.jks" "backend/.env" -C "$BACKUP_DIR" "signing-meta.txt" \
  | gzip -9 \
  | openssl enc -aes-256-cbc -pbkdf2 -iter 200000 -salt -out "$BACKUP_ENC" -pass env:AFRINA_BACKUP_PASS
unset AFRINA_BACKUP_PASS BACKUP_PASS BACKUP_PASS_CONFIRM
rm -f "$META_FILE"
chmod 600 "$BACKUP_ENC"
echo "Encrypted backup saved to: $BACKUP_ENC"
echo "Download this .enc file to your Google Drive / safe backup, then delete local copies if desired."

# 4. Optional direct upload to GitHub Actions Secrets (best for mobile!)
echo ""
if command -v gh >/dev/null 2>&1 && gh auth status >/dev/null 2>&1; then
  read -r -p "Upload signing secrets directly to GitHub Actions Secrets now? (y/N): " UPLOAD_GH
  if [ "$UPLOAD_GH" = "y" ] || [ "$UPLOAD_GH" = "Y" ]; then
    if base64 -w 0 "$KEYSTORE_FILE" >/dev/null 2>&1; then
      base64 -w 0 "$KEYSTORE_FILE" | gh secret set ANDROID_KEYSTORE_BASE64
    else
      base64 "$KEYSTORE_FILE" | tr -d '\n' | gh secret set ANDROID_KEYSTORE_BASE64
    fi
    printf '%s' "$STORE_PASS" | gh secret set ANDROID_KEYSTORE_PASSWORD
    printf '%s' "$KEY_ALIAS" | gh secret set ANDROID_KEY_ALIAS
    printf '%s' "$KEY_PASS" | gh secret set ANDROID_KEY_PASSWORD
    echo "All 4 Android signing secrets uploaded securely to GitHub Actions!"
    echo "You can now open GitHub Mobile -> Actions -> AFRINA Android CI/CD -> Run workflow."
  fi
else
  echo "Tip: Install & login to GitHub CLI ('gh auth login') to auto-upload all 4 secrets"
  echo "     without manually copying Base64 on your mobile phone."
fi

unset STORE_PASS KEY_PASS
echo ""
echo "=== DONE: Zero secrets were printed or committed to Git. ==="
