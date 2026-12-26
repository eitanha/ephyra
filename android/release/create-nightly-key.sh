#!/bin/bash
# Creates the key that signs the nightly, once, and gives it to CI. Its password is random, never shown, and kept
# in the macOS Keychain. Back up both: with another key, the nightly has to be uninstalled before an update.
# When the key is there already, it only goes to CI again.
set -euo pipefail
cd "$(dirname "$0")"
key="$HOME/ephyra-nightly.jks"
item="Ephyra nightly key"

fail() { echo "$1" >&2; exit 1; }
saved_password() { security find-generic-password -a ephyra -s "$item" -w 2>/dev/null || true; }

secrets=$(gh secret list)
if [ ! -e "$key" ] && grep -q '^NIGHTLY_KEYSTORE' <<< "$secrets"; then
  fail "CI has a nightly key already, but $key is missing. Restore it from your backup."
fi

if [ -z "$(saved_password)" ]; then
  [ ! -e "$key" ] || fail "$key is there, but its password is not in the Keychain. Restore it from your backup."
  # Through stdin, so that the password is not in the list of processes
  printf 'add-generic-password -a ephyra -s "%s" -w %s\n' "$item" "$(openssl rand -hex 24)" | security -i
fi
KEY_PASSWORD=$(saved_password)
[ -n "$KEY_PASSWORD" ] || fail "The Keychain did not save the password. No key was created."
export KEY_PASSWORD

if [ ! -e "$key" ]; then
  keytool -genkeypair -keystore "$key" -alias ephyra -keyalg RSA -keysize 4096 -validity 10000 \
    -dname "CN=Ephyra Nightly" -storepass:env KEY_PASSWORD
  chmod 600 "$key"
fi
keytool -list -keystore "$key" -alias ephyra -storepass:env KEY_PASSWORD

base64 -i "$key" | gh secret set NIGHTLY_KEYSTORE
printf %s "$KEY_PASSWORD" | gh secret set NIGHTLY_KEYSTORE_PASSWORD
echo "Done. Back up $key, with the password in the Keychain item \"$item\"."
