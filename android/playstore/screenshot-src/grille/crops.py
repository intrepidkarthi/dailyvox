#!/usr/bin/env python3
"""Cut the callouts from the real captures. Each callout is a piece of a real
screen, enlarged, never redrawn. Boxes are in capture pixels (1280x2856)."""
import os
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
CROPS = {
    "seal": ("dark-07-seal-sheet", (30, 2204, 1250, 2744)),
    "entry": ("light-04-journal-sealed", (59, 1440, 1221, 1738)),
    "answer": ("light-08-ask", (36, 430, 1244, 1070)),
    "chips": ("light-08-ask", (59, 1850, 800, 2300)),
    "year": ("dark-11-your-year", (30, 1880, 1250, 2250)),
    "nonet": ("dark-12-privacy-check", (59, 1700, 1221, 2120)),
}

if __name__ == "__main__":
    os.makedirs(os.path.join(HERE, "crops"), exist_ok=True)
    for name, (src, box) in CROPS.items():
        p = os.path.join(HERE, "captures", src + ".png")
        Image.open(p).crop(box).save(os.path.join(HERE, "crops", name + ".png"))
        print(name, box)
