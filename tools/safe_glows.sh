#!/bin/bash
# Point every radial gradient at SafeBrush (see ui/SafeBrush.kt) so a zero-size glow never crashes Android.
# Usage: tools/safe_glows.sh [project root]   (idempotent)
root="${1:-$(cd "$(dirname "$0")/.." && pwd)}"
src="$root/composeApp/src/commonMain/kotlin"
grep -rlE "Brush\.radialGradient\(" "$src" | grep -v "/ui/SafeBrush.kt$" | while read -r f; do
  perl -pi -e 's/\bandroidx\.compose\.ui\.graphics\.Brush\.radialGradient\(/com.topgames.ui.SafeBrush.radialGradient(/g; s/(?<![\w.])Brush\.radialGradient\(/com.topgames.ui.SafeBrush.radialGradient(/g' "$f"
done
echo "left: $(grep -rnE "(^|[^e])Brush\.radialGradient\(" "$src" | grep -v "/ui/SafeBrush.kt:" | wc -l | tr -d " ")"
