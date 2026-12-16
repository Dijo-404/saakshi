#!/usr/bin/env bash
# Asserts the offline rule on merged manifests: rider demo/prod and check have no network permissions, rider dev has INTERNET.
set -euo pipefail
cd "$(dirname "$0")/.."

internet='android:name="android\.permission\.INTERNET"'
network='android:name="android\.permission\.(INTERNET|ACCESS_NETWORK_STATE)"'
fail=0
declare -A seen=([dev]=0 [demo]=0 [prod]=0 [check]=0)

for m in {rider,check}/build/intermediates/merged_manifests/*/*/AndroidManifest.xml; do
  [[ -f $m ]] || continue
  module=${m%%/*}
  variant=$(basename "$(dirname "$(dirname "$m")")")
  kind=check
  [[ $module == rider ]] && kind=${variant%%[A-Z]*}
  [[ -v seen[$kind] ]] || continue
  seen[$kind]=1
  if [[ $kind == dev ]]; then
    if ! grep -qE "$internet" "$m"; then
      echo "FAIL rider $variant: the dev flavour must declare android.permission.INTERNET ($m)"
      fail=1
      continue
    fi
  elif hits=$(grep -nE "$network" "$m"); then
    echo "FAIL $module $variant: network permission in an offline build ($m)"
    echo "$hits"
    fail=1
    continue
  fi
  echo "ok   $module $variant"
done

for kind in dev demo prod check; do
  if [[ ${seen[$kind]} == 0 ]]; then
    echo "FAIL no merged manifest for $kind. Run: ./gradlew :rider:processDevDebugManifest :rider:processDemoDebugManifest :rider:processProdDebugManifest :check:processDebugManifest"
    fail=1
  fi
done

exit $fail
