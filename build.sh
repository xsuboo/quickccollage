#!/usr/bin/env bash
# Builds XCollage.apk with the Android tools already installed on GitHub's runners.
set -euo pipefail
owner="${GITHUB_REPOSITORY%%/*}"
home="https://${owner,,}.github.io/${GITHUB_REPOSITORY#*/}/"
# GitHub Pages keeps a custom domain in the CNAME file.
if [ -s CNAME ]; then home="https://$(tr -d '[:space:]' < CNAME)/"; fi
tools=$(ls -d "$ANDROID_HOME"/build-tools/* | grep -E '/[0-9.]+$' | sort -V | tail -1)
platform=$(ls -d "$ANDROID_HOME"/platforms/android-* | grep -E 'android-[0-9.]+$' | sort -V | tail -1)
for v in 34 35 36; do [ -f "$ANDROID_HOME/platforms/android-$v/android.jar" ] && platform="$ANDROID_HOME/platforms/android-$v"; done
echo "Page: $home"; echo "Tools: $tools"; echo "Platform: $platform"

rm -rf out && mkdir -p out/res/mipmap-anydpi-v26 out/res/drawable-xxxhdpi out/res/values out/gen out/classes out/dex
cp icon-android.png out/res/drawable-xxxhdpi/icon_front.png
cat > out/res/mipmap-anydpi-v26/icon.xml <<'X'
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@android:color/black" />
    <foreground android:drawable="@drawable/icon_front" />
</adaptive-icon>
X
echo "<resources><string name=\"home\" translatable=\"false\">$home</string></resources>" > out/res/values/strings.xml

"$tools/aapt2" compile --dir out/res -o out/res.zip
"$tools/aapt2" link -o out/raw.apk -I "$platform/android.jar" --manifest AndroidManifest.xml \
  --min-sdk-version 29 --target-sdk-version 34 \
  --version-code "${GITHUB_RUN_NUMBER:-1}" --version-name "1.${GITHUB_RUN_NUMBER:-0}" \
  --java out/gen out/res.zip
javac -encoding UTF-8 -source 8 -target 8 -classpath "$platform/android.jar" -d out/classes \
  MainActivity.java out/gen/com/xsuboo/xcollage/R.java
find out/classes -name '*.class' -print0 | xargs -0 "$tools/d8" --release --min-api 29 --lib "$platform/android.jar" --output out/dex
zip -q -j out/raw.apk out/dex/classes.dex
"$tools/zipalign" -f -p 4 out/raw.apk out/aligned.apk

# The signing key lives in a draft release, which only people who can edit this
# repository can see. Reusing it lets a new APK install over the old one.
if gh release list --limit 100 --json tagName --jq '.[].tagName' | grep -qx signing-key; then
  gh release download signing-key --pattern key.p12 --dir out
else
  keytool -genkeypair -keystore out/key.p12 -storetype PKCS12 -storepass xcollage -alias app \
    -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=XCollage"
  gh release create signing-key out/key.p12 --draft --title "Signing key - do not publish or delete" --notes "Needed for app updates."
fi
"$tools/apksigner" sign --ks out/key.p12 --ks-pass pass:xcollage --out XCollage.apk out/aligned.apk
"$tools/apksigner" verify --verbose XCollage.apk
