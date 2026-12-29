#!/usr/bin/env python3
"""Checks that every 64-bit native library in an APK works with 16 KB memory pages: its LOAD segments
are aligned to 16 KB, and it is stored uncompressed at a 16 KB offset."""
import struct
import sys
import zipfile

PAGE = 16384
bad = []
lines = []
with zipfile.ZipFile(sys.argv[1]) as apk, open(sys.argv[1], "rb") as raw:
    for info in apk.infolist():
        if not info.filename.endswith(".so"):
            continue
        elf = apk.read(info)
        assert elf[:5] == b"\x7fELF\x02", info.filename
        phoff, = struct.unpack_from("<Q", elf, 32)
        size, count = struct.unpack_from("<HH", elf, 54)
        aligns = [struct.unpack_from("<Q", elf, phoff + i * size + 48)[0] for i in range(count) if struct.unpack_from("<I", elf, phoff + i * size)[0] == 1]
        raw.seek(info.header_offset + 26)
        name, extra = struct.unpack("<HH", raw.read(4))
        offset = info.header_offset + 30 + name + extra
        ok = min(aligns) >= PAGE and info.compress_type == 0 and offset % PAGE == 0
        lines.append(f"{info.filename} {len(elf) / 1e6:.1f} MB, segments {min(aligns)}, stored {'at a 16 KB offset' if offset % PAGE == 0 else 'unaligned'}{'' if info.compress_type == 0 else ', compressed'}: {'ok' if ok else 'NOT OK'}")
        if not ok:
            bad.append(info.filename)
print("::notice title=16 KB pages::" + "%0A".join(lines))
sys.exit(1 if bad or not lines else 0)
