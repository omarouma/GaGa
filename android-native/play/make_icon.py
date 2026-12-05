#!/usr/bin/env python3
"""Render the official GaGa Android VectorDrawable as the Google Play 512px icon."""
from pathlib import Path
import re
import xml.etree.ElementTree as ET
from PIL import Image, ImageDraw
HERE = Path(__file__).resolve().parent
VECTOR = HERE.parent / "core" / "ui" / "src" / "main" / "res" / "drawable" / "ic_gaga_logo.xml"
OUT = HERE / "icon-512.png"
SIZE = 512
SCALE = 4

def parse_points(path_data: str):
    tokens = re.findall(r"[MLZ]|-?\\d+(?:\\.\\d+)?", path_data)
    points, i = [], 0
    while i < len(tokens):
        token = tokens[i]
        if token in ("M", "L"):
            points.append((round(float(tokens[i + 1]) * SCALE), round(float(tokens[i + 2]) * SCALE)))
            i += 3
        elif token == "Z":
            i += 1
        else:
            raise ValueError(f"Unsupported vector token: {token}")
    return points

def main():
    root = ET.parse(VECTOR).getroot()
    canvas = Image.new("RGB", (SIZE * SCALE, SIZE * SCALE), "#00C300")
    draw = ImageDraw.Draw(canvas)
    ns = "{http://schemas.android.com/apk/res/android}"
    for path in root.findall(ns + "path"):
        points = parse_points(path.attrib.get(ns + "pathData", ""))
        color = path.attrib.get(ns + "fillColor", "#00C300")
        if len(points) >= 3 and color.lower() != "#00000000":
            draw.polygon(points, fill=color)
    canvas.resize((SIZE, SIZE), Image.Resampling.LANCZOS).save(OUT, "PNG", optimize=True)
    print(f"Generated {OUT} from {VECTOR}")

if __name__ == "__main__":
    main()
