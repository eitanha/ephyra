#!/bin/bash
# Creates the key that release.sh signs the nightly with, once. Its password is random, never shown, and kept
# in the macOS Keychain. Back up both: with another key, the nightly has to be uninstalled before an update.
set -euo pipefail
key="$HOME/ephyra-nightly.jks"
item="Ephyra nightly key"

[ ! -e "$key" ] || { echo "$key exists already. Nothing was changed."; exit; }

saved_password() { security find-generic-password -a ephyra -s "$item" -w 2>/dev/null || true; }

if [ -z "$(saved_password)" ]; then
  # Through stdin, so that the password is not in the list of processes
  printf 'add-generic-password -a ephyra -s "%s" -w %s\n' "$item" "$(openssl rand -hex 24)" | security -i
fi
KEY_PASSWORD=$(saved_password)
[ -n "$KEY_PASSWORD" ] || { echo "The Keychain did not save the password. No key was created." >&2; exit 1; }
export KEY_PASSWORD

keytool -genkeypair -keystore "$key" -alias ephyra -keyalg RSA -keysize 4096 -validity 10000 \
  -dname "CN=Ephyra Nightly" -storepass:env KEY_PASSWORD
chmod 600 "$key"
echo "Created $key. Back it up, with the password in the Keychain item \"$item\"."
