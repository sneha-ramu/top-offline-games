#!/usr/bin/env python3
"""
Stage 2: Multimodal Vision AI Quality Grader (Gemini Contact-Sheet Evaluator)
Reads stitched 4x4 1920x1080 gameplay contact sheets from:
  composeApp/build/qa_contact_sheets/contact_sheet_*.png

Grades every visible game tile 1-10 across 4 commercial UX criteria:
  1. Visual Depth (lighting, shadows, material contrast vs flat boxes)
  2. Action Clarity (can a player tell within 1s how to interact?)
  3. Layout & Typography (zero clipped/overlapping/tiny text on 393x852)
  4. Distinctiveness (looks genuinely distinct from neighbors on the sheet)

Auto-flags any game with an average score < 8.0 into:
  composeApp/build/reports/visual_polish_queue.json

Usage:
  GEMINI_API_KEY="your-key" python3 tools/grade_contact_sheets.py
"""

import base64
import glob
import json
import os
import sys
import urllib.request

SHEETS_GLOB = "composeApp/build/qa_contact_sheets/contact_sheet_*.png"
OUTPUT_JSON = "composeApp/build/reports/visual_polish_queue.json"
MODEL = os.environ.get("GEMINI_VISION_MODEL", "gemini-2.5-flash")

RUBRIC_PROMPT = """You are a strict Lead Mobile Game UX Critic reviewing a 4x4 contact sheet of offline mobile games.
For EVERY non-empty tile on this 4x4 grid (reading left-to-right, top-to-bottom), inspect the tile's label (#Number Title) and its rendered mobile screenshot and score it 1-10 on:
1. visual_depth: Real lighting, shadows, gradients, material contrast vs flat boxes
2. action_clarity: Can a human tell within 1 second how to play/interact?
3. layout_typography: Any clipped text, overlapping widgets, or tiny illegible fonts on 393x852?
4. distinctiveness: Does this tile look genuinely distinct from neighboring games?

Return STRICT JSON ONLY (no markdown fences) with this exact schema:
{
  "tiles": [
    {
      "label": "#1 Block Clear 8x8",
      "visual_depth": 9,
      "action_clarity": 9,
      "layout_typography": 9,
      "distinctiveness": 9,
      "average": 9.0,
      "issues": []
    }
  ]
}
"""


def grade_sheet_with_gemini(path: str, api_key: str) -> dict:
    with open(path, "rb") as f:
        img_b64 = base64.b64encode(f.read()).decode("ascii")

    payload = {
        "contents": [
            {
                "parts": [
                    {"text": RUBRIC_PROMPT},
                    {"inline_data": {"mime_type": "image/png", "data": img_b64}},
                ]
            }
        ],
        "generationConfig": {"temperature": 0.1, "responseMimeType": "application/json"},
    }
    url = f"https://generativelanguage.googleapis.com/v1beta/models/{MODEL}:generateContent?key={api_key}"
    req = urllib.request.Request(
        url,
        data=json.dumps(payload).encode("utf-8"),
        headers={"Content-Type": "application/json"},
        method="POST",
    )
    with urllib.request.urlopen(req, timeout=90) as resp:
        data = json.loads(resp.read().decode("utf-8"))
    raw_text = data["candidates"][0]["content"]["parts"][0]["text"]
    return json.loads(raw_text)


def main() -> int:
    sheets = sorted(glob.glob(SHEETS_GLOB))
    if not sheets:
        print(f"No contact sheets found matching {SHEETS_GLOB}. Run `./gradlew :composeApp:desktopTest` first.")
        return 1

    api_key = os.environ.get("GEMINI_API_KEY", "").strip()
    if not api_key:
        print(f"Found {len(sheets)} contact sheets ready for Gemini Vision grading.")
        print("Set GEMINI_API_KEY and re-run to invoke the remote Vision API, or inspect PNGs directly.")
        return 0

    all_tiles = []
    flagged = []
    for sheet in sheets:
        print(f"Grading {sheet} with {MODEL}...")
        res = grade_sheet_with_gemini(sheet, api_key)
        for tile in res.get("tiles", []):
            tile["sheet"] = os.path.basename(sheet)
            avg = (
                tile.get("visual_depth", 0)
                + tile.get("action_clarity", 0)
                + tile.get("layout_typography", 0)
                + tile.get("distinctiveness", 0)
            ) / 4.0
            tile["average"] = round(avg, 2)
            all_tiles.append(tile)
            if avg < 8.0 or tile.get("issues"):
                flagged.append(tile)

    os.makedirs(os.path.dirname(OUTPUT_JSON), exist_ok=True)
    report = {
        "model": MODEL,
        "sheets_graded": len(sheets),
        "total_tiles": len(all_tiles),
        "flagged_count": len(flagged),
        "mean_score": round(sum(t["average"] for t in all_tiles) / max(len(all_tiles), 1), 2),
        "visual_polish_queue": flagged,
        "all_scores": all_tiles,
    }
    with open(OUTPUT_JSON, "w", encoding="utf-8") as f:
        json.dump(report, f, indent=2)

    print(
        f"DONE: Graded {len(all_tiles)} tiles across {len(sheets)} sheets | "
        f"Mean={report['mean_score']}/10 | Flagged(<8.0)={len(flagged)} -> {OUTPUT_JSON}"
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())
