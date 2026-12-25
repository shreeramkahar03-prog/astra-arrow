#!/usr/bin/env bash
set -euo pipefail

SDK="/opt/android-sdk"
BT="$SDK/build-tools/35.0.0"
PLATFORM="$SDK/platforms/android-35/android.jar"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
AND="$ROOT/android"
BUILD="$AND/build"
OUT_APK="$ROOT/AstraArrow-v2.1.apk"

rm -rf "$BUILD"
mkdir -p "$BUILD/res" "$BUILD/assets/www" "$BUILD/obj" "$BUILD/dex" "$BUILD/gen"

# 1. Copy latest game web assets (100% offline bundle)
cp "$ROOT/index.html" "$ROOT/manifest.json" "$ROOT/icon.svg" "$BUILD/assets/www/"

# 2. Generate crisp anti-aliased Android launcher PNG icons via Pillow
python3 - "$BUILD/res" <<'PY'
import os, sys, math
from PIL import Image, ImageDraw, ImageFilter

out_dir = sys.argv[1]
S = 512
img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
draw = ImageDraw.Draw(img)

# Rounded dark midnight background with radial glow
bg = Image.new("RGBA", (S, S), (2, 6, 23, 255))
bgd = ImageDraw.Draw(bg)
for r in range(280, 0, -4):
    t = 1 - r / 280.0
    col = (int(2 + 12 * t), int(12 + 48 * t), int(35 + 78 * t), 255)
    bgd.ellipse((S//2 - r, S//2 - r, S//2 + r, S//2 + r), fill=col)

mask = Image.new("L", (S, S), 0)
ImageDraw.Draw(mask).rounded_rectangle((0, 0, S-1, S-1), radius=108, fill=255)
img.paste(bg, (0, 0), mask)

# Outer cyan ring
draw = ImageDraw.Draw(img)
draw.ellipse((80, 80, S-80, S-80), outline=(34, 211, 238, 70), width=5)

# Glow layer for bow & arrow tip
glow = Image.new("RGBA", (S, S), (0, 0, 0, 0))
gd = ImageDraw.Draw(glow)

# Bow arc points (quadratic Bezier from (210,96) ctrl (340,256) to (210,416))
pts = []
for i in range(41):
    t = i / 40.0
    x = (1-t)**2 * 210 + 2*(1-t)*t * 344 + t**2 * 210
    y = (1-t)**2 * 96  + 2*(1-t)*t * 256 + t**2 * 416
    pts.append((x, y))

gd.line(pts, fill=(6, 182, 212, 230), width=34, joint="curve")
gd.polygon([(428, 256), (344, 210), (364, 256), (344, 302)], fill=(251, 146, 60, 235))
glow = glow.filter(ImageFilter.GaussianBlur(12))
img = Image.alpha_composite(img, glow)

draw = ImageDraw.Draw(img)
# Bowstring
draw.line([(210, 98), (128, 256), (210, 414)], fill=(224, 242, 254, 225), width=8)
# Bow curve
draw.line(pts, fill=(56, 189, 248, 255), width=24, joint="curve")
# Highlight core on bow
draw.line(pts, fill=(186, 230, 253, 210), width=8, joint="curve")
# Fletching
draw.polygon([(102, 256), (146, 224), (166, 224), (128, 256), (166, 288), (146, 288)], fill=(34, 211, 238, 255))
# Arrow shaft
draw.line([(114, 256), (382, 256)], fill=(248, 250, 252, 255), width=14)
# Glowing Arrowhead
draw.polygon([(428, 256), (344, 210), (364, 256), (344, 302)], fill=(251, 191, 36, 255))
draw.polygon([(412, 256), (356, 228), (370, 256), (356, 284)], fill=(254, 249, 195, 255))

densities = {
    "mipmap-mdpi": 48,
    "mipmap-hdpi": 72,
    "mipmap-xhdpi": 96,
    "mipmap-xxhdpi": 144,
    "mipmap-xxxhdpi": 192,
}
for folder, size in densities.items():
    p = os.path.join(out_dir, folder)
    os.makedirs(p, exist_ok=True)
    img.resize((size, size), Image.LANCZOS).save(os.path.join(p, "ic_launcher.png"), "PNG")
print("Generated launcher icons:", list(densities.keys()))
PY

# 3. Compile resources with aapt2
"$BT/aapt2" compile --dir "$BUILD/res" -o "$BUILD/res.zip"
"$BT/aapt2" link -o "$BUILD/unsigned.apk" \
  -I "$PLATFORM" \
  --manifest "$AND/AndroidManifest.xml" \
  -A "$BUILD/assets" \
  --java "$BUILD/gen" \
  "$BUILD/res.zip" \
  --auto-add-overlay

# 4. Compile Java sources
javac --release 11 -cp "$PLATFORM" -d "$BUILD/obj" \
  "$AND/src/com/astraarrow/vortex/MainActivity.java" \
  "$BUILD/gen/com/astraarrow/vortex/R.java"

# 5. Convert bytecode to DEX
"$BT/d8" --lib "$PLATFORM" --min-api 24 --output "$BUILD/dex" $(find "$BUILD/obj" -name '*.class')

# 6. Pack classes.dex into APK
(cd "$BUILD/dex" && zip -u "$BUILD/unsigned.apk" classes.dex)

# 7. Align APK
"$BT/zipalign" -f -p 4 "$BUILD/unsigned.apk" "$BUILD/aligned.apk"

# 8. Create persistent debug keystore (not committed to git) if missing and sign
KS="$HOME/.astra_debug.keystore"
if [ ! -f "$KS" ]; then
  keytool -genkeypair -v -keystore "$KS" -storepass android -alias astra \
    -keypass android -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Astra Arrow,OU=Game,O=Astra,L=India,S=IN,C=IN" >/dev/null 2>&1
fi

"$BT/apksigner" sign --ks "$KS" --ks-pass pass:android --key-pass pass:android \
  --ks-key-alias astra --out "$OUT_APK" "$BUILD/aligned.apk"

"$BT/apksigner" verify --verbose "$OUT_APK" | head -n 8
ls -lh "$OUT_APK"
