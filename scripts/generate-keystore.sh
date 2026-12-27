#!/usr/bin/env bash
# Generates the private release keystore + keystore.properties (both git-ignored).
# Keep the keystore and passwords backed up: Android will not accept updates signed
# with a different key.
set -euo pipefail
cd "$(dirname "$0")/.."

if [ -f keystore/calcvault-release.jks ]; then
  echo "keystore/calcvault-release.jks already exists; refusing to overwrite." >&2
  exit 1
fi

if ! command -v keytool >/dev/null 2>&1; then
  echo "keytool not found (install a JDK first)." >&2
  exit 1
fi

mkdir -p keystore
PASSWORD="$(openssl rand -hex 24)"

keytool -genkeypair \
  -keystore keystore/calcvault-release.jks \
  -storetype PKCS12 \
  -alias calcvault \
  -keyalg RSA \
  -keysize 4096 \
  -validity 10000 \
  -storepass "$PASSWORD" \
  -keypass "$PASSWORD" \
  -dname "CN=CalcVault, OU=Open Source, O=CalcVault, L=Internet, ST=Internet, C=US"

umask 077
cat > keystore.properties <<EOF
storeFile=keystore/calcvault-release.jks
storePassword=$PASSWORD
keyAlias=calcvault
keyPassword=$PASSWORD
EOF
chmod 600 keystore.properties keystore/calcvault-release.jks

echo "Created keystore/calcvault-release.jks and keystore.properties."
echo "Back them up now; they are required for every future release."
