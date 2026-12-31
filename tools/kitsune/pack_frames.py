#!/usr/bin/env python3
"""Packs the rendered Kitsune PNG frames into one app asset.

Input : build/kitsune/frames/000.png ... (250 x 190, transparent, 20 fps)
Output: app/src/main/assets/kitsune/frames.pack

Format: "KFM1" | uint32 frame count | uint32 byte length per frame | WebP data.
All integers are little-endian. Each frame is a lossy WebP with alpha.

    python3 tools/kitsune/pack_frames.py
"""

import io
import struct
import sys
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
FRAMES = ROOT / "build/kitsune/frames"
OUT = ROOT / "app/src/main/assets/kitsune/frames.pack"
EXPECTED = 104
SIZE = (250, 190)
QUALITY = 88


def main():
    files = sorted(p for p in FRAMES.glob("*.png") if p.stem.isdigit())
    if len(files) != EXPECTED:
        sys.exit(f"expected {EXPECTED} frames in {FRAMES}, found {len(files)}")
    blobs = []
    for path in files:
        image = Image.open(path).convert("RGBA")
        if image.size != SIZE:
            sys.exit(f"{path.name}: expected {SIZE}, got {image.size}")
        buf = io.BytesIO()
        image.save(buf, "WEBP", quality=QUALITY, method=4)
        blobs.append(buf.getvalue())
    out = io.BytesIO()
    out.write(struct.pack("<I", 0x314D464B))  # "KFM1"
    out.write(struct.pack("<I", len(blobs)))
    for blob in blobs:
        out.write(struct.pack("<I", len(blob)))
    for blob in blobs:
        out.write(blob)
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_bytes(out.getvalue())
    print(f"wrote {OUT.relative_to(ROOT)}: {len(blobs)} frames, {OUT.stat().st_size} bytes")


if __name__ == "__main__":
    main()
