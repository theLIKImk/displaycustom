"""Build the Display Custom 1.1 RGB pack with only the legacy keys and one dynamic model."""
import argparse
import json
import struct
import zlib
from pathlib import Path
from zipfile import ZIP_DEFLATED, ZipFile, ZipInfo

VERSION = "1.1"
PALETTE = "assets/display_custom/"
CUBE = "display_custom:colors/unit_cube"
ALIASES = {
    "white": "ffffff", "black": "000000", "light_gray": "aaaaaa", "gray": "555555",
    "brown": "885533", "lime": "55ff00", "magenta": "ff00ff", "light_blue": "55bbff",
    "red": "ff0000", "orange": "ff8800", "yellow": "ffff00", "green": "00aa00",
    "cyan": "00aaaa", "blue": "0055ff", "purple": "aa00ff", "pink": "ff88bb",
}


def png_chunk(kind, data):
    return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data))


def white_texture():
    header = struct.pack(">IIBBBBB", 16, 16, 8, 6, 0, 0, 0)
    pixels = (b"\x00" + b"\xff" * 64) * 16
    return b"\x89PNG\r\n\x1a\n" + png_chunk(b"IHDR", header) + png_chunk(b"IDAT", zlib.compress(pixels)) + png_chunk(b"IEND", b"")


def build(path):
    path.parent.mkdir(parents=True, exist_ok=True)
    with ZipFile(path, "w", compression=ZIP_DEFLATED, compresslevel=6) as bundle:
        def write(name, value):
            info = ZipInfo(name)
            info.compress_type = ZIP_DEFLATED
            if not isinstance(value, bytes):
                value = (json.dumps(value, ensure_ascii=False, separators=(",", ":")) + "\n").encode("utf-8")
            bundle.writestr(info, value)

        def item(name, tint):
            write(f"{PALETTE}items/colors/{name}.json", {"model": {
                "type": "minecraft:model", "model": CUBE, "tints": [tint],
            }})

        write("pack.mcmeta", {"pack": {
            "description": f"Display Custom · Colors {VERSION} · 16,777,216 RGB · Java 26.3",
            "min_format": [97, 1], "max_format": [97, 1],
        }})
        texture = "display_custom:item/colors/white"
        faces = {side: {"uv": [0, 0, 16, 16], "texture": "#all", "tintindex": 0}
                 for side in ("north", "south", "east", "west", "up", "down")}
        write(f"{PALETTE}models/colors/unit_cube.json", {
            "textures": {"all": texture, "particle": texture},
            "elements": [{"from": [0, 0, 0], "to": [16, 16, 16], "faces": faces}],
            "display": {"gui": {"rotation": [30, 225, 0], "scale": [.65, .65, .65]}},
        })
        write(f"{PALETTE}textures/item/colors/white.png", white_texture())
        item("rgb", {"type": "minecraft:custom_model_data", "index": 0, "default": 0xFFFFFF})
        for red in range(0, 256, 17):
            for green in range(0, 256, 17):
                for blue in range(0, 256, 17):
                    rgb = (red << 16) | (green << 8) | blue
                    item(f"{rgb:06x}", {"type": "minecraft:constant", "value": rgb})
        for name, code in ALIASES.items():
            item(name, {"type": "minecraft:constant", "value": int(code, 16)})


if __name__ == "__main__":
    root = Path(__file__).resolve().parent.parent
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, default=root / "release" / f"display-custom-colors-{VERSION}.zip")
    args = parser.parse_args()
    build(args.output)
    print(args.output)
