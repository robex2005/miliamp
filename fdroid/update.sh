#!/usr/bin/env bash
# Adds a signed APK to the F-Droid repository on the gh-pages branch.
# Usage: ./fdroid/update.sh build/MiliAmp-<version>.apk   (then: git -C build/pages push origin gh-pages)
# Needs: pip install fdroidserver segno; apt install aapt apksigner default-jdk
# The index key (fdroid.jks + fdroid.jks.pass) is never published. Without it, clients reject updates.
set -euo pipefail
cd "$(dirname "$0")/.."
ROOT=$PWD; APK=$(realpath "$1"); ID=io.github.robex2005.miliamp; URL=https://robex2005.github.io/miliamp/fdroid/repo
KS=$ROOT/fdroid.jks; PF=$KS.pass; P=$ROOT/build/pages; W=$ROOT/build/fdroid
CERT=27fdb18958c6867a56d4e62305afe0eb3a2ecfbd5b1c931f6db65c868991a110
FPR=5f6a3ce58e58ade86cfe64b79acd483a68356d321434f3fe3f0e2528a4b20238
apksigner verify --print-certs --min-sdk-version 26 "$APK" 2>/dev/null | grep -q "$CERT" || { echo "Refused: $APK is not signed with the official MiliAmp key" >&2; exit 1; }
git fetch -q origin gh-pages:refs/remotes/origin/gh-pages 2>/dev/null || true
[ -f "$KS" ] || { echo "Missing $KS: the published repository needs its original key" >&2; exit 1; }
[ "$(keytool -list -v -keystore "$KS" -storepass "$(cat "$PF")" -alias fdroid 2>/dev/null | sed -n 's/.*SHA256: //p' | tr -d ':\n ' | tr A-F a-f)" = "$FPR" ] || { echo "Refused: $KS is not the key of the published repository" >&2; exit 1; }
git worktree remove --force "$P" 2>/dev/null || true; rm -rf "$P" "$W"; git worktree prune
if git rev-parse -q --verify refs/remotes/origin/gh-pages >/dev/null; then git worktree add -q -B gh-pages "$P" origin/gh-pages
else git branch -qD gh-pages 2>/dev/null || true; git worktree add -q --detach "$P"; git -C "$P" checkout -q --orphan gh-pages; git -C "$P" rm -rfq .; fi
mkdir -p "$W/repo" "$W/metadata/$ID"
cp "$P"/fdroid/repo/*.apk "$W/repo/" 2>/dev/null || true
cp "$P/fdroid/repo/index-v2.json" "$W/repo/" 2>/dev/null || true # keeps the original dates
NEW=$(aapt dump badging "$APK" 2>/dev/null | sed -n "s/^package:.*versionCode='\([0-9]*\)'.*/\1/p")
OLD=$(for a in "$W"/repo/*.apk; do [ "$(basename "$a")" = "$(basename "$APK")" ] || aapt dump badging "$a" 2>/dev/null; done | sed -n "s/^package:.*versionCode='\([0-9]*\)'.*/\1/p" | sort -n | tail -1)
[ "$NEW" -gt "${OLD:-0}" ] || { echo "Refused: versionCode $NEW must be higher than $OLD" >&2; exit 1; }
cp "$APK" "$W/repo/"
cp "fdroid/$ID.yml" "$W/metadata/$ID.yml"
aapt dump badging "$APK" 2>/dev/null | sed -n "s/^package:.*versionCode='\([0-9]*\)' versionName='\([^']*\)'.*/CurrentVersion: '\2'\nCurrentVersionCode: \1/p" >> "$W/metadata/$ID.yml"
cp -r fastlane/metadata/android/* "$W/metadata/$ID/"
cp docs/images/icon.png "$W/icon.png"
(umask 077; cat > "$W/config.yml" <<C
repo_url: $URL
repo_name: MiliAmp
repo_description: Battery current, power and health on Android. Official repository of the MiliAmp app.
repo_icon: icon.png
archive_older: 0
keystore: $KS
repo_keyalias: fdroid
keystorepass: $(cat "$PF")
keypass: $(cat "$PF")
keydname: CN=MiliAmp F-Droid repo
C
)
(cd "$W" && fdroid update --pretty)
rm -rf "$P/fdroid"; mkdir -p "$P/fdroid"; cp -r "$W/repo" "$P/fdroid/repo"; rm -rf "$P/fdroid/repo/status"; touch "$P/.nojekyll"
FP=$(keytool -list -v -keystore "$KS" -storepass "$(cat "$PF")" -alias fdroid 2>/dev/null | sed -n 's/.*SHA256: //p' | tr -d ':\n ')
python3 "$ROOT/fdroid/page.py" "$URL" "$FP" "$P"
cp docs/images/icon.png "$P/icon.png"
git -C "$P" add -A
git -C "$P" commit -qm "F-Droid: $(basename "$APK" .apk)" || echo "Nothing new"
echo "$URL?fingerprint=$FP"
