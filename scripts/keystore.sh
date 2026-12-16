#!/usr/bin/env bash
# Creates the release keystore outside the repo and prints the ~/.gradle/gradle.properties lines.
# Env overrides (for non-interactive use): SAAKSHI_KEYSTORE, SAAKSHI_KEY_ALIAS, SAAKSHI_KEYSTORE_PASSWORD, SAAKSHI_DNAME.
set -euo pipefail

repo=$(realpath "$(dirname "$0")/..")
store=$(realpath -m "${SAAKSHI_KEYSTORE:-$HOME/.saakshi/saakshi-release.jks}")
alias=${SAAKSHI_KEY_ALIAS:-saakshi}
dname=${SAAKSHI_DNAME:-CN=Saakshi, OU=Team Horizon, O=Saakshi, C=IN}

command -v keytool >/dev/null || { echo "keytool not found: install JDK 17 or set JAVA_HOME/bin on PATH" >&2; exit 1; }

case "$store" in
  "$repo"/*) echo "Refusing to create a keystore inside the repo: $store" >&2; exit 1 ;;
esac
[[ -e $store ]] && { echo "Already exists, not overwriting: $store" >&2; exit 1; }
mkdir -p "$(dirname "$store")"

if [[ -z ${SAAKSHI_KEYSTORE_PASSWORD:-} ]]; then
  read -rsp "Keystore password (min 6 chars): " SAAKSHI_KEYSTORE_PASSWORD; echo
  read -rsp "Repeat password: " again; echo
  [[ $SAAKSHI_KEYSTORE_PASSWORD == "$again" ]] || { echo "Passwords differ" >&2; exit 1; }
fi
(( ${#SAAKSHI_KEYSTORE_PASSWORD} >= 6 )) || { echo "Password must be at least 6 characters" >&2; exit 1; }
export SAAKSHI_KEYSTORE_PASSWORD

# PKCS12 keystores use one password for the store and the key.
keytool -genkeypair -noprompt -keystore "$store" -storetype PKCS12 -alias "$alias" \
  -keyalg RSA -keysize 3072 -validity 10000 -dname "$dname" \
  -storepass:env SAAKSHI_KEYSTORE_PASSWORD >/dev/null
chmod 600 "$store"

sha=$(keytool -list -v -keystore "$store" -alias "$alias" -storepass:env SAAKSHI_KEYSTORE_PASSWORD \
  | sed -n 's/^[[:space:]]*SHA256: //p' | tr -d ':' | tr 'A-F' 'a-f')
[[ ${#sha} == 64 ]] || { echo "Could not read the certificate SHA-256" >&2; exit 1; }

cat <<EOF
Created $store
Certificate SHA-256: $sha

Add these lines to ~/.gradle/gradle.properties (both passwords are the one you just entered):
SAAKSHI_KEYSTORE=$store
SAAKSHI_KEYSTORE_PASSWORD=<your password>
SAAKSHI_KEY_ALIAS=$alias
SAAKSHI_KEY_PASSWORD=<your password>
SAAKSHI_RIDER_CERT_SHA256=$sha

Back up $store and its password somewhere private. Losing it means the verifier can no longer trust new rider builds.
EOF
