#!/usr/bin/env bash
# Ubuntu 24.04: sudo apt install default-jdk aapt apksigner zipalign dalvik-exchange libandroid-23-java android-framework-res
set -euo pipefail
cd "$(dirname "$0")"
J=/usr/lib/android-sdk/platforms/android-23/android.jar
F=/usr/share/android-framework-res/framework-res.apk
rm -rf build; mkdir -p build/gen build/cls
aapt package -f -m -J build/gen -M AndroidManifest.xml -S res -I $F -F build/u.apk -0 arsc
javac -nowarn -source 8 -target 8 -bootclasspath $J -encoding UTF-8 -d build/cls $(find src build/gen -name '*.java') 2>&1 | grep -v 'warning:\|JAVA\|^[0-9]* warning\|^Note' || true
test -f build/cls/io/github/robex2005/miliamp/MainActivity.class
dalvik-exchange --dex --min-sdk-version=26 --output=build/classes.dex build/cls
python3 -I - build/u.apk build/classes.dex build/p.apk <<'P'
import sys, zipfile
src, dex, out = sys.argv[1:]
zi = zipfile.ZipFile(src); zo = zipfile.ZipFile(out, "w")
for i in zi.infolist():
    d = zi.read(i)
    if i.filename == "AndroidManifest.xml":
        old = b"\x08\x00\x00\x11" + (2 | 4 | 8 | 64 | 128).to_bytes(4, "little")
        assert d.count(old) == 1, "foregroundServiceType"
        d = d.replace(old, b"\x08\x00\x00\x11" + (1 << 30).to_bytes(4, "little"))
    zo.writestr(i.filename, d, zipfile.ZIP_STORED if i.filename == "resources.arsc" else zipfile.ZIP_DEFLATED)
zo.writestr("classes.dex", open(dex, "rb").read(), zipfile.ZIP_DEFLATED)
zo.close()
P
VER=$(sed -n 's/.*versionName="\([^"]*\)".*/\1/p' AndroidManifest.xml)
zipalign -f 4 build/p.apk build/MiliAmp-$VER-unsigned.apk
[ "${1:-}" = unsigned ] && exit 0 # for F-Droid, which signs builds itself
KS=${KEYSTORE:-miliamp.jks}; PF="$KS.pass"
# password: from KEYSTORE_PASS or the file next to the key; the first build creates a new one
if [ -n "${KEYSTORE_PASS:-}" ]; then PW=$KEYSTORE_PASS
elif [ -f "$PF" ]; then PW=$(cat "$PF")
elif [ -f "$KS" ]; then echo "Missing password for $KS (KEYSTORE_PASS or $PF)" >&2; exit 1
else PW=$(openssl rand -hex 16); (umask 077; echo "$PW" > "$PF"); fi
[ -f "$KS" ] || keytool -genkeypair -keystore "$KS" -storepass "$PW" -keypass "$PW" -alias miliamp -keyalg RSA -keysize 3072 -validity 10950 -dname CN=MiliAmp
apksigner sign --ks "$KS" --ks-pass "pass:$PW" --min-sdk-version 26 --out build/MiliAmp-$VER.apk build/MiliAmp-$VER-unsigned.apk
apksigner verify --verbose --min-sdk-version 26 build/MiliAmp-$VER.apk
# updates install only over the same key
apksigner verify --print-certs --min-sdk-version 26 build/MiliAmp-$VER.apk 2>/dev/null | grep -q 27fdb18958c6867a56d4e62305afe0eb3a2ecfbd5b1c931f6db65c868991a110 || echo "WARNING: not signed with the official MiliAmp key. This APK will NOT install over the released app." >&2
