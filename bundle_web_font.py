#!/usr/bin/env python3
"""Build the subset Material Symbols font the web app loads.

The bundled font is the full variable typeface (about 11 MB): every icon at
every weight, fill and optical size. The web app only renders ligatures, at the
default axes, so instancing and subsetting to the icon names cuts it to under a
megabyte and makes Skia's typeface parse cheap enough not to stall the UI.

The icon names come from the generated ``MaterialSymbolNames.kt``, which is the
font's full ligature set, so every name the app can render keeps its ligature.

Run it after updating the bundled font, and commit the result:

    python3 bundle_web_font.py
"""

import re
from pathlib import Path

from fontTools.subset import Options
from fontTools.subset import Subsetter
from fontTools.ttLib import TTFont
from fontTools.varLib.instancer import instantiateVariableFont

REPO_ROOT = Path(__file__).resolve().parent
ASSETS_DIR = REPO_ROOT / "app" / "src" / "main" / "assets"
NAMES_FILE = (
    REPO_ROOT
    / "ui"
    / "src"
    / "commonMain"
    / "kotlin"
    / "org"
    / "btcmap"
    / "ui"
    / "MaterialSymbolNames.kt"
)
OUTPUT_FILE = REPO_ROOT / "webApp" / "src" / "wasmJsMain" / "resources" / "material-symbols.ttf"

# The axes the app draws with: Material Symbols Outlined at its defaults.
AXES = {"FILL": 0, "GRAD": 0, "opsz": 24, "wght": 400}


def newest_font() -> Path:
    fonts = sorted(ASSETS_DIR.glob("material-symbols-*.ttf"))
    if not fonts:
        raise SystemExit(f"no Material Symbols font found in {ASSETS_DIR}")
    return fonts[-1]


def icon_names() -> list[str]:
    names = re.findall(r'"([a-z0-9_]+)"', NAMES_FILE.read_text())
    if not names:
        raise SystemExit(f"no icon names found in {NAMES_FILE}")
    return sorted(set(names))


def main() -> None:
    font = TTFont(newest_font())
    instantiateVariableFont(font, AXES, inplace=True)

    options = Options()
    # The ligature is the glyph; keep every substitution table intact.
    options.layout_features = ["*"]
    subsetter = Subsetter(options=options)
    subsetter.populate(text="\n".join(icon_names()))
    subsetter.subset(font)

    OUTPUT_FILE.parent.mkdir(parents=True, exist_ok=True)
    font.save(OUTPUT_FILE)
    print(
        f"Wrote {OUTPUT_FILE.relative_to(REPO_ROOT)} "
        f"({OUTPUT_FILE.stat().st_size / 1024:.0f} KB, "
        f"{len(font.getGlyphOrder())} glyphs)"
    )


if __name__ == "__main__":
    main()
