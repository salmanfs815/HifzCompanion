"""Writes app/src/main/res/font/digitalkhatt_indopak.ttf: DigitalKhatt IndoPak with one more way to reach a glyph.

Usage: python3 -I tools/indopak_font.py FONT [--check]

  FONT  DigitalKhattIndoPak.ttf in github.com/DigitalKhatt/digitalkhatt-js

The long madd's sign is U+089C in this font. Android 8 to 12 don't know that character, which is of Unicode 14, and draw
the letters around it in the wrong order. Its glyph gets U+06E4 as well, an older character for the same sign, which
tools/indopak_text.py writes. No glyph or rule of the font changes, only its table of characters (cmap).
"""
import struct
import sys
from pathlib import Path

TARGET = Path(__file__).resolve().parent.parent / "app/src/main/res/font/digitalkhatt_indopak.ttf"
ADDED = {0x06E4: 0x089C}


def read_tables(font):
    count = struct.unpack(">H", font[4:6])[0]
    records = [struct.unpack(">4sIII", font[12 + 16 * i:28 + 16 * i]) for i in range(count)]
    return {tag: font[offset:offset + length] for tag, _, offset, length in records}


def read_cmap(table):
    """The font's characters and their glyphs. All its subtables are of format 4 and must be the same."""
    maps = []
    for i in range(struct.unpack(">H", table[2:4])[0]):
        offset = struct.unpack(">HHI", table[4 + 8 * i:12 + 8 * i])[2]
        sub = table[offset:]
        kind, _, _, double = struct.unpack(">4H", sub[:8])
        assert kind == 4, kind
        count = double // 2
        def column(start, code="H"):
            return struct.unpack(f">{count}{code}", sub[start:start + double])
        ends, starts = column(14), column(16 + double)
        deltas, ranges = column(16 + 2 * double), column(16 + 3 * double)
        glyphs = {}
        for s in range(count):
            for char in range(starts[s], ends[s] + 1):
                glyph = char
                if ranges[s]:
                    at = 16 + 3 * double + 2 * s + ranges[s] + 2 * (char - starts[s])
                    glyph = struct.unpack(">H", sub[at:at + 2])[0]
                    if not glyph:
                        continue
                glyph = (glyph + deltas[s]) & 0xFFFF
                if glyph and char != 0xFFFF:
                    glyphs[char] = glyph
        maps.append(glyphs)
    assert all(m == maps[0] for m in maps)
    return maps[0]


def write_cmap(glyphs):
    segments = []
    for char, glyph in sorted(glyphs.items()):
        if segments and segments[-1][1] == char - 1 and segments[-1][2] == (glyph - char) & 0xFFFF:
            segments[-1][1] = char
        else:
            segments.append([char, char, (glyph - char) & 0xFFFF])
    segments.append([0xFFFF, 0xFFFF, 1])
    count = len(segments)
    power = 1
    while power * 2 <= count:
        power *= 2
    starts, ends, deltas = zip(*segments)
    body = struct.pack(">4H", 2 * count, 2 * power, power.bit_length() - 1, 2 * (count - power))
    body += struct.pack(f">{count}H", *ends) + b"\0\0" + struct.pack(f">{count}H", *starts)
    body += struct.pack(f">{count}H", *deltas) + bytes(2 * count)
    sub = struct.pack(">3H", 4, 6 + len(body), 0) + body
    return struct.pack(">HHHHIHHI", 0, 2, 0, 3, 20, 3, 1, 20) + sub


def checksum(data):
    data += bytes(-len(data) % 4)
    return sum(struct.unpack(f">{len(data) // 4}I", data)) & 0xFFFFFFFF


def write_font(font, tables):
    count = len(tables)
    head = tables[b"head"]
    tables = {**tables, b"head": head[:8] + bytes(4) + head[12:]}
    offset, records, data = 12 + 16 * count, b"", b""
    for tag, table in sorted(tables.items()):
        records += struct.pack(">4sIII", tag, checksum(table), offset + len(data), len(table))
        if tag == b"head":
            adjustment = offset + len(data) + 8
        data += table + bytes(-len(table) % 4)
    result = font[:12] + records + data
    return result[:adjustment] + struct.pack(">I", (0xB1B0AFBA - checksum(result)) & 0xFFFFFFFF) + result[adjustment + 4:]


def main(args):
    font = Path(args[0]).read_bytes()
    tables = read_tables(font)
    glyphs = read_cmap(tables[b"cmap"])
    assert read_cmap(write_cmap(glyphs)) == glyphs
    for char, same in ADDED.items():
        assert char not in glyphs, hex(char)
        glyphs[char] = glyphs[same]
    result = write_font(font, {**tables, b"cmap": write_cmap(glyphs)})
    written = read_tables(result)
    assert read_cmap(written[b"cmap"]) == glyphs
    assert all(written[t] == tables[t] for t in tables if t not in (b"cmap", b"head"))
    if "--check" in args:
        if TARGET.read_bytes() != result:
            sys.exit(f"{TARGET.name} differs")
    else:
        TARGET.write_bytes(result)
    print(TARGET.name, "is up to date" if "--check" in args else "written")


if __name__ == "__main__":
    main(sys.argv[1:])
