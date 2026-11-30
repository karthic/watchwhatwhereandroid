#!/usr/bin/env bash
# Checks how the build outputs are really signed, so CI never labels them wrong.
#  - Release AAB: when the upload key secrets were given, the AAB must be signed: jarsigner
#    prints "jar verified." (anything else, such as "no manifest." or "jar is unsigned." for an
#    unsigned bundle, counts as unsigned). Writes signed=true|false to $GITHUB_OUTPUT; the
#    workflow publishes the AAB only when it is true.
#  - Debug APK: prints its certificate fingerprints (Google sign-in in the debug build needs the
#    SHA-1 registered for com.watchwhatwhere.app.debug) and, when the private CI debug key was
#    given, fails if the APK is still signed with the public app/debug.keystore.
# Prints no secret: only certificate fingerprints, which are public.
# Usage: check-signing.sh <aab> <release key given: true|false> <debug apk> <debug key given: true|false>
set -euo pipefail

aab="$1"
release_key="$2"
apk="$3"
debug_key="$4"
output="${GITHUB_OUTPUT:-/dev/null}"
jdk_bin="${JAVA_HOME:+$JAVA_HOME/bin/}"
repo="$(cd "$(dirname "$0")/../.." && pwd)"
fail=0

tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT

# ── Release AAB ──────────────────────────────────────────────────────────────
if [[ "$release_key" == "true" ]]; then
  signed=false
  if [[ ! -f "$aab" ]]; then
    echo "::error::The release signing secrets are set, but $aab was not built"
  else
    "${jdk_bin}jarsigner" -verify "$aab" > "$tmp/jarsigner.txt" 2>&1 || true
    head -20 "$tmp/jarsigner.txt"
    if grep -q '^jar verified\.' "$tmp/jarsigner.txt"; then
      signed=true
      echo "Release AAB: signed with the upload key."
    else
      echo "::error::The release signing secrets are set, but the release AAB is not signed (see the jarsigner output above). Check ANDROID_KEY_ALIAS and the passwords."
    fi
  fi
  echo "signed=$signed" >> "$output"
  [[ "$signed" == "true" ]] || fail=1
else
  verdict="not built"
  if [[ -f "$aab" ]]; then
    verdict=$("${jdk_bin}jarsigner" -verify "$aab" 2>&1 | grep -m 1 -v '^[[:space:]]*$' || true)
  fi
  echo "Release AAB: no release signing secrets, so it is not published (jarsigner: $verdict)."
  echo "signed=false" >> "$output"
fi

# ── Debug APK ────────────────────────────────────────────────────────────────
# Problems reading the certificate only fail the job when the private key was given: then this
# check is what shows that the key was really used.
problem() {
  if [[ "$debug_key" == "true" ]]; then echo "::error::$1"; fail=1; else echo "::warning::$1"; fi
}

public_sha256=""
if "${jdk_bin}keytool" -exportcert -keystore "$repo/app/debug.keystore" -storepass android \
     -alias androiddebugkey -file "$tmp/public.der" > /dev/null 2>&1; then
  public_sha256=$(sha256sum "$tmp/public.der" | cut -d' ' -f1)
fi

bt=$(ls -d "${ANDROID_HOME:-}"/build-tools/*/ 2>/dev/null | sort -V | tail -1 || true)
if [[ ! -f "$apk" ]]; then
  problem "Debug APK not found: $apk"
elif [[ -z "$bt" ]] || ! "$bt/apksigner" verify --print-certs "$apk" > "$tmp/apksigner.txt" 2>&1; then
  if [[ -f "$tmp/apksigner.txt" ]]; then head -20 "$tmp/apksigner.txt"; fi
  problem "apksigner could not verify the debug APK"
else
  # First signer's digest. apksigner prints "V2 Signer: certificate SHA-256 digest: <hex>" (or,
  # in other versions, "Signer #1 certificate ..."); source stamp lines are not the signer.
  digest() {
    local d
    d=$(sed -nE -e '/[Ss]ource [Ss]tamp/d' \
      -e "s/^.*Signer[^:]*:? *certificate $1 digest: *([0-9A-Fa-f:]+).*/\\1/p" "$tmp/apksigner.txt")
    d="${d%%$'\n'*}"
    d="${d//:/}"
    printf '%s' "${d,,}"
  }
  sha256=$(digest SHA-256)
  sha1=$(digest SHA-1)
  if [[ -z "$sha256" ]]; then
    head -20 "$tmp/apksigner.txt"
    problem "Could not read the debug APK's signing certificate from the apksigner output above"
  elif [[ "$debug_key" != "true" ]]; then
    if [[ "$sha256" == "$public_sha256" ]]; then
      echo "Debug APK: signed with the public key in this repository (app/debug.keystore)."
    else
      echo "::warning::The debug APK's certificate does not match app/debug.keystore (or the keystore could not be read)"
    fi
  elif [[ -z "$public_sha256" ]]; then
    problem "Could not read app/debug.keystore to check that the debug APK is not signed with it"
  elif [[ "$sha256" == "$public_sha256" ]]; then
    problem "The private debug key secrets are set, but the debug APK is signed with the public app/debug.keystore"
  else
    echo "Debug APK: signed with the private CI debug key."
  fi
  if [[ -n "$sha256" ]]; then
    echo "  certificate SHA-256: $sha256"
    echo "  certificate SHA-1:   $sha1"
  fi
fi

exit "$fail"
