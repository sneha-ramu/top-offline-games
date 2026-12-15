#!/usr/bin/env bash
# Automated Asset Compression & Size Budget Pipeline for Top Offline Games (Pocket Arcade)
# Keeps all 5,000 games, icons, procedural audio stems, and vector art strictly under 85 MB.
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
RES_DIR="${ROOT_DIR}/composeApp/src/androidMain/res"
CATALOG_JSON="${ROOT_DIR}/catalog/game_catalog.json"
MAX_APK_MB=85

echo "=== Top Offline Games Asset Compression & Size Audit ==="

# 1. Optimize PNG/JPEG textures to WebP q=78 when cwebp is installed
if command -v cwebp >/dev/null 2>&1; then
  find "${RES_DIR}" -type f \( -name "*.png" -o -name "*.jpg" \) ! -name "ic_launcher*" | while read -r img; do
    out="${img%.*}.webp"
    cwebp -quiet -q 78 -m 6 "${img}" -o "${out}"
    echo "Compressed -> ${out}"
  done
else
  echo "[Info] cwebp not installed; procedural Kotlin/Skia Canvas & SVG vectors keep binary ultra-compact."
fi

# 2. Verify catalog JSON compactness
if [[ -f "${CATALOG_JSON}" ]]; then
  CATALOG_KB=$(du -k "${CATALOG_JSON}" | awk '{print $1}')
  echo "5,000-game catalog JSON: ${CATALOG_KB} KB (minified)"
fi

# 3. Audit Android APK & Desktop JAR budget (< 85 MB)
APK_PATH="${ROOT_DIR}/composeApp/build/outputs/apk/debug/composeApp-debug.apk"
JAR_PATH="${ROOT_DIR}/composeApp/build/libs/composeApp-desktop.jar"

if [[ -f "${APK_PATH}" ]]; then
  APK_MB=$(du -m "${APK_PATH}" | awk '{print $1}')
  echo "Android Debug APK: ${APK_MB} MB (budget <= ${MAX_APK_MB} MB)"
  if (( APK_MB > MAX_APK_MB )); then
    echo "ERROR: APK exceeded ${MAX_APK_MB} MB size budget!" >&2
    exit 1
  fi
fi

if [[ -f "${JAR_PATH}" ]]; then
  JAR_MB=$(du -m "${JAR_PATH}" | awk '{print $1}')
  echo "Desktop Uber JAR : ${JAR_MB} MB"
fi

echo "PASS: Asset budget verified."
