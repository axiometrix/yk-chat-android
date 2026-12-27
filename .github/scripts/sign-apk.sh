#!/bin/bash
# YK Chat: signs an APK with YK Chat's own key: sign-apk.sh <in.apk> <out.apk>
#
# YK_SIGNING_KEY is "<password>.<base64 of the PKCS12 key store>" (GitHub secret, never in the repo).
# The first versions were signed with Telegram's public release.keystore. yk-lineage.bin is the old key's statement that
# the own key takes over, so phones with Android 9 and later update without a reinstall and from then on refuse APKs
# signed with the public key. Android 8 and older know no key change and only look at the old signature.
set -euo pipefail
in=$1 out=$2
cfg="$(cd "$(dirname "$0")/../.." && pwd)/TMessagesProj/config"
props="$cfg/../../gradle.properties"
tools="${ANDROID_HOME:?}/build-tools/36.0.0"
lineage="${YK_LINEAGE:-$cfg/yk-lineage.bin}"

tmp=$(mktemp -d); chmod 700 "$tmp"; trap 'rm -rf "$tmp"' EXIT
key=$(printf %s "${YK_SIGNING_KEY:?}" | tr -d '[:space:]')
[ -z "${GITHUB_ACTIONS:-}" ] || echo "::add-mask::${key%%.*}"
printf %s "${key%%.*}" > "$tmp/pass"
printf %s "${key#*.}" | base64 -d > "$tmp/yk.p12"
sed -n 's/^RELEASE_STORE_PASSWORD=//p' "$props" | tr -d '\r\n' > "$tmp/oldpass"

"$tools/apksigner" sign --in "$in" --out "$out" \
  --lineage "$lineage" --rotation-min-sdk-version 28 --v4-signing-enabled false \
  --ks "$cfg/release.keystore" --ks-pass "file:$tmp/oldpass" \
  --next-signer --ks "$tmp/yk.p12" --ks-pass "file:$tmp/pass"
"$tools/zipalign" -c -P 16 4 "$out"
"$tools/apksigner" verify --min-sdk-version 28 --print-certs "$out" | grep 'certificate \(DN\|SHA-256\)'
