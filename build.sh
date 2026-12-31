#!/bin/sh
# Ubuntu 24.04: apt install openjdk-21-jdk aapt apksigner zipalign dalvik-exchange libandroid-23-java android-framework-res
set -e
cd "$(dirname "$0")"
J=/usr/share/java/com.android.android-23.jar
R=/usr/share/android-framework-res/framework-res.apk
S=lib/jsch.jar
rm -rf out; mkdir -p out/gen out/cls out/stubs
aapt package -f -m -J out/gen -M AndroidManifest.xml -S res -A assets -I $R -F out/a.apk
javac -nowarn -Xlint:-options -source 8 -target 8 -bootclasspath $J -d out/stubs $(find stubs -name '*.java')
javac -nowarn -Xlint:-options -encoding UTF-8 -source 8 -target 8 -bootclasspath $J -cp $S:out/stubs -d out/cls out/gen/ru/polka/nas/R.java src/ru/polka/nas/*.java
# calls that this phone does not have must stop the build, not the app
mkdir -p out/refs; javac -nowarn -d out/refs test/tools/Refs.java; java -cp out/refs Refs $J $S out/cls out/stubs | grep -E "LambdaMetafactory|StringConcatFactory|java/util/stream" && { echo "Android cannot run this"; exit 1; }
dalvik-exchange --dex --min-sdk-version=26 --output=out/classes.dex out/cls $S
(cd out && aapt add a.apk classes.dex >/dev/null)
# the mark of this build, seen in "Polka" and in the report: the commit and its day, + when something was changed after it
mkdir -p out/x/assets; { git log -1 --format='%h%%s %cs' 2>/dev/null || echo '%s'; } | sed "s/%s/$(git diff --quiet HEAD 2>/dev/null || echo +)/" > out/x/assets/build.txt; [ -z "$POLKA_BUILD" ] || echo "$POLKA_BUILD" > out/x/assets/build.txt; (cd out/x && aapt add ../a.apk assets/build.txt >/dev/null)
zipalign -f 4 out/a.apk out/b.apk
# Signing: POLKA_KEY (a PKCS12 file) and POLKA_KEY_PASS. Without them a throwaway key is made in ~/.polka: such a build does not install over the official one.
K="${POLKA_KEY:-$HOME/.polka/debug.p12}"; export POLKA_KEY_PASS="${POLKA_KEY_PASS:-android}"
[ -f "$K" ] || { mkdir -p "$(dirname "$K")"; keytool -genkeypair -keystore "$K" -storetype PKCS12 -storepass:env POLKA_KEY_PASS -alias polka -keyalg RSA -keysize 3072 -validity 10950 -dname CN=Polka; }
apksigner sign --ks "$K" --ks-pass env:POLKA_KEY_PASS --min-sdk-version 29 --out out/Polka-8.38.10.apk out/b.apk
apksigner verify --min-sdk-version 29 -v out/Polka-8.38.10.apk | head -4
ls -l out/Polka-8.38.10.apk
