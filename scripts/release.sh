#!/usr/bin/env bash
# Builds the signed Round 2 APKs, checks signatures and the verifier pin, and collects everything in dist/.
set -euo pipefail
cd "$(dirname "$0")/.."

sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$(sed -n 's/^sdk\.dir=//p' local.properties 2>/dev/null || true)}}
apksigner=$sdk/build-tools/37.0.0/apksigner
[[ -x $apksigner ]] || { echo "apksigner not found at $apksigner: set ANDROID_HOME and install build-tools;37.0.0" >&2; exit 1; }

./gradlew --console=plain :rider:assembleDemoRelease :check:assembleRelease :sim:assembleRelease \
  :rider:processDevReleaseManifest :rider:processProdReleaseManifest
scripts/manifest.sh

apk() {
  local found=("$1"/*.apk)
  [[ -f ${found[0]} && ${#found[@]} == 1 ]] || { echo "Expected one APK in $1" >&2; exit 1; }
  [[ ${found[0]} != *unsigned* ]] || { echo "Unsigned APK ${found[0]}: set SAAKSHI_KEYSTORE etc. in ~/.gradle/gradle.properties (scripts/keystore.sh)" >&2; exit 1; }
  echo "${found[0]}"
}

digest() {
  local out sha
  out=$("$apksigner" verify --print-certs "$1") || { echo "Signature check failed: $1" >&2; exit 1; }
  sha=$(sed -n 's/.*certificate SHA-256 digest: //p' <<<"$out" | sort -u)
  [[ $sha =~ ^[0-9a-f]{64}$ ]] || { echo "Expected one signing certificate in $1, got: $sha" >&2; exit 1; }
  echo "$sha"
}

rider=$(apk rider/build/outputs/apk/demo/release)
check=$(apk check/build/outputs/apk/release)
sim=$(apk sim/build/outputs/apk/release)
for f in "$rider" "$check" "$sim"; do
  sha=$(digest "$f")
  echo "signed $sha  $f"
done

config=$(find check/build/generated -path '*release*' -name BuildConfig.java | head -n1)
[[ -n $config ]] || { echo "Verifier BuildConfig.java not found" >&2; exit 1; }
pins=$(sed -n 's/.*RIDER_CERT_SHA256 = "\(.*\)";/\1/p' "$config" | tr 'A-F' 'a-f' | tr -cd '0-9a-f,')
want=$(digest "$rider")
if [[ ",$pins," != *",$want,"* ]]; then
  echo "Verifier pin ($pins) does not include the rider signing cert ($want). Fix SAAKSHI_RIDER_CERT_SHA256." >&2
  exit 1
fi
echo "verifier pins rider cert $want"

rm -rf dist && mkdir dist
cp "$rider" dist/saakshi-rider-round2.apk
cp "$check" dist/saakshi-check-round2.apk
cp "$sim" dist/payout-sim-round2.apk
cp ml/data/sample/demo-ride.csv dist/
cp docs/models.txt dist/models-README.txt
ls -l dist
