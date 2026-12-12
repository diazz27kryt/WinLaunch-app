#!/usr/bin/env python3
"""Build small, deterministic WinVisuals block-texture resource packs."""

from pathlib import Path
import hashlib
import json
import random
import struct
import sys
import zlib

TEXTURES = (
    "grass_block_top", "grass_block_side", "dirt", "stone", "cobblestone",
    "oak_planks", "oak_log", "oak_log_top", "oak_leaves", "sand", "gravel",
    "deepslate", "coal_ore", "iron_ore", "gold_ore", "diamond_ore",
    "lapis_ore", "redstone_ore", "netherrack", "obsidian", "glass"
)
PALETTES = {
    "grass": ("5E9D3A", "4F8A31", "77B64A", "3F742B", "8FC65B"),
    "dirt": ("79502F", "885B36", "674329", "9B7048", "583923"),
    "stone": ("92969A", "7B8085", "A6AAAD", "686E73", "858A8F"),
    "wood": ("A97843", "966638", "C08D52", "80552F", "D0A16A"),
    "leaf": ("347C32", "286B2B", "438F38", "1D5A27", "5CA345"),
    "sand": ("D7C384", "CDB77A", "E6D39A", "BCA66D", "F0DFAE"),
    "gravel": ("96918A", "827D78", "AAA39A", "6F6C68", "B7AA98"),
    "deep": ("555B61", "444A50", "646B71", "353B42", "73797D"),
    "netherrack": ("873F3F", "743232", "A84A43", "5E292D", "B85B4F"),
    "obsidian": ("302B4C", "25223D", "484066", "1D1B31", "5B527B"),
    "gold": ("E5B735", "C99620", "F4D45C", "9D6C18", "FFE88A"),
    "iron": ("D0A17A", "B98666", "E4BE9A", "976B55", "F0D3AE"),
    "diamond": ("55D5C9", "2DAEA8", "87EEE0", "207D85", "B1FFF1"),
    "lapis": ("426ED0", "3055AE", "688FE8", "223D85", "90B1F7"),
    "redstone": ("D2473E", "AA302F", "EF6852", "7E2227", "FF9270"),
    "coal": ("42484B", "313639", "5B6264", "252A2D", "747B7D"),
}
STONE = tuple(tuple(bytes.fromhex(c)) + (255,) for c in PALETTES["stone"])

def rgba(hex_color):
    return tuple(bytes.fromhex(hex_color)) + (255,)

def png_chunk(kind, data):
    return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data) & 0xFFFFFFFF)

def write_png(path, width, height, pixels):
    rows = bytearray()
    for row in pixels:
        rows.append(0)
        for pixel in row:
            rows.extend(pixel)
    payload = b"\x89PNG\r\n\x1a\n"
    payload += png_chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0))
    payload += png_chunk(b"IDAT", zlib.compress(bytes(rows), 9))
    payload += png_chunk(b"IEND", b"")
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(payload)

def palette_for(name):
    return {
        "grass_block_top": "grass", "grass_block_side": "dirt", "dirt": "dirt",
        "stone": "stone", "cobblestone": "stone", "oak_planks": "wood",
        "oak_log": "wood", "oak_log_top": "wood", "oak_leaves": "leaf",
        "sand": "sand", "gravel": "gravel", "deepslate": "deep",
        "coal_ore": "coal", "iron_ore": "iron", "gold_ore": "gold",
        "diamond_ore": "diamond", "lapis_ore": "lapis", "redstone_ore": "redstone",
        "netherrack": "netherrack", "obsidian": "obsidian", "glass": "diamond"
    }[name]

def make_texture(name, size, style):
    seed = int.from_bytes(hashlib.sha256(f"{name}:{size}:{style}".encode()).digest()[:8], "big")
    rng = random.Random(seed)
    palette_name = palette_for(name)
    colors = [rgba(c) for c in PALETTES[palette_name]]
    pixels = [[colors[0] for _ in range(size)] for _ in range(size)]
    detailed = style == "beauty"
    cell = 4 if detailed else 2

    for y in range(size):
        for x in range(size):
            base = colors[rng.randrange(0, 5 if detailed else 4)]
            if name == "grass_block_top":
                if (x + y * 2) % (7 if detailed else 4) == 0:
                    base = colors[2]
                elif (x * 3 + y) % 9 == 0:
                    base = colors[3]
            elif name == "grass_block_side":
                top = max(1, size // 6)
                if y < top:
                    base = rgba("68A944" if detailed else "5A9638")
                elif y == top and x % 4 == 0:
                    base = rgba("4A8132")
            elif name == "cobblestone":
                if x % cell == 0 or y % cell == 0:
                    base = colors[1 if detailed else 3]
                elif (x // cell + y // cell) % 2 == 0:
                    base = colors[0 if detailed else 2]
            elif name == "oak_planks":
                if y % (5 if detailed else 3) == 0:
                    base = colors[3]
                elif (x + y) % (11 if detailed else 6) == 0:
                    base = colors[4]
            elif name == "oak_log":
                if x % (5 if detailed else 3) == 0:
                    base = colors[3]
                elif x % (5 if detailed else 3) == 1:
                    base = colors[1]
            elif name == "oak_log_top":
                radius = int(max(abs(x - (size - 1) / 2), abs(y - (size - 1) / 2)))
                ring = radius % (3 if detailed else 2)
                base = colors[3 if ring == 0 else (1 if ring == 1 else 0)]
            elif name == "oak_leaves":
                if rng.random() < (0.06 if detailed else 0.1):
                    base = (0, 0, 0, 0)
                elif (x + y * 2) % 5 == 0:
                    base = colors[2]
            elif name.endswith("_ore"):
                base = STONE[rng.randrange(0, len(STONE))]
                ore_colors = [rgba(c) for c in PALETTES[palette_name]]
                if (x * 7 + y * 3 + rng.randrange(3)) % (5 if detailed else 4) == 0:
                    base = ore_colors[rng.randrange(0, len(ore_colors))]
            elif name == "obsidian" and (x + y) % (6 if detailed else 4) == 0:
                base = colors[4]
            elif name == "netherrack" and (x * 3 + y * 2) % (7 if detailed else 4) == 0:
                base = colors[2]
            elif name == "glass":
                if x in (0, size - 1) or y in (0, size - 1):
                    base = (165, 225, 238, 95)
                elif (x + y) % (7 if detailed else 4) == 0:
                    base = (180, 236, 245, 50)
                else:
                    base = (150, 210, 230, 22)
            pixels[y][x] = base
    return pixels

def pack_icon(style):
    size = 64
    pixels = [[(12, 15, 23, 255) for _ in range(size)] for _ in range(size)]
    focus = style == "focus"
    for y in range(10, 54):
        for x in range(10, 54):
            if x in (10, 53) or y in (10, 53):
                pixels[y][x] = (220, 226, 238, 255)
            elif focus:
                pixels[y][x] = (78, 139, 54, 255) if (x + y) % 5 else (57, 108, 42, 255)
            else:
                pixels[y][x] = (176, 119, 62, 255) if (x + y) % 4 else (215, 164, 96, 255)
    return pixels

def build_pack(root, style, size):
    name = "player_focus" if style == "focus" else "player_beauty"
    pack_dir = root / "resourcepacks" / name
    texture_dir = pack_dir / "assets" / "minecraft" / "textures" / "block"
    title = ("Player Focus 8×8 · WinVisuals · low-noise PvP textures" if style == "focus"
             else "Player Beauty · WinVisuals · detailed vanilla-inspired textures")
    metadata = {"pack": {"description": title, "min_format": [75, 0], "max_format": [75, 0]}}
    pack_dir.mkdir(parents=True, exist_ok=True)
    (pack_dir / "pack.mcmeta").write_text(json.dumps(metadata, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    write_png(pack_dir / "pack.png", 64, 64, pack_icon(style))
    for texture in TEXTURES:
        write_png(texture_dir / f"{texture}.png", size, size, make_texture(texture, size, style))

def main():
    if len(sys.argv) != 2:
        raise SystemExit("usage: generate_render_packs.py <output-resource-root>")
    output = Path(sys.argv[1])
    build_pack(output, "focus", 8)
    build_pack(output, "beauty", 16)

if __name__ == "__main__":
    main()
