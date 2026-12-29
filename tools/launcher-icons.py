#!/usr/bin/env python3
"""Writes the launcher icons in the app's other colours from the one in the default colour.

    python3 tools/launcher-icons.py

The label of the record is the only thing that changes; the colours are those of
`Wear` in ui/Theme.kt. Each icon belongs to an <activity-alias> in the manifest.
"""
import pathlib

RES = pathlib.Path(__file__).resolve().parent.parent / "app/src/main/res"
LABEL = "#FF5A3C"
COLOURS = {"mint": "#2AD4A4", "violet": "#A06BFF", "ocean": "#3F9DFF", "gold": "#F0B429", "rose": "#FF5D8F"}

record = (RES / "drawable/ic_launcher_foreground.xml").read_text()
icon = (RES / "mipmap-anydpi-v26/ic_launcher.xml").read_text()
assert record.count(LABEL) == 1
for name, colour in COLOURS.items():
    (RES / f"drawable/ic_launcher_foreground_{name}.xml").write_text(record.replace(LABEL, colour))
    (RES / f"mipmap-anydpi-v26/ic_launcher_{name}.xml").write_text(icon.replace("ic_launcher_foreground", f"ic_launcher_foreground_{name}"))
