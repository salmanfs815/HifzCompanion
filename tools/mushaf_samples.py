"""Draws the sample pages of the mushaf picker, core-ui/src/main/res/drawable-nodpi/mushaf_sample_*.webp.

Usage: python3 tools/mushaf_samples.py DIGITALKHATT OPEN13
Needs: pip install uharfbuzz fonttools brotli pycairo pillow

  DIGITALKHATT  a clone of github.com/DigitalKhatt/digitalkhatt-js: the text of both scripts, the lines of the
                Madinah (1405H) and 15-line IndoPak prints, and the fonts
  OPEN13        a clone of github.com/owaismai/open-13-line-mushaf: the lines of the 13-line print

Each sample is the page where juz 30 starts, An-Naba, the first one to begin at the top of a page in all three.
They are typeset, not scanned. The lines, the rules between IndoPak lines and juz 30's first line in white on
black follow the prints; the borders and the surah's heading are plain ones.
"""
import json
import sys
import tempfile
from pathlib import Path

import cairo
import uharfbuzz as hb
from fontTools.ttLib import TTFont
from PIL import Image

OUT = Path(__file__).resolve().parent.parent / "core-ui/src/main/res/drawable-nodpi"
SURAH = 78
WIDTH, HEIGHT, MARGIN = 1080, 1640, 56
PAPER, INK = (1, 0.992, 0.965), (0.09, 0.08, 0.07)
NARROWEST_SPACE = 0.13  # ems between words; a line that needs more room is narrowed a little instead
NARROWEST_LINE = 0.9


def expect(condition, message):
    if not condition:
        sys.exit(f"Stopped: {message}")


class Font:
    def __init__(self, path):
        with tempfile.TemporaryDirectory() as folder:
            font = TTFont(path)
            font.flavor = None
            font.save(plain := Path(folder) / "font.ttf")
            self.font = hb.Font(hb.Face(plain.read_bytes()))

    def shape(self, text):
        """The glyphs as (id, x, y, advance), and their width, in thousandths of an em."""
        buffer = hb.Buffer()
        buffer.add_str(text)
        buffer.direction, buffer.script, buffer.language = "rtl", "Arab", "ar"
        hb.shape(self.font, buffer)
        glyphs = [(i.codepoint, p.x_offset, p.y_offset, p.x_advance) for i, p in zip(buffer.glyph_infos, buffer.glyph_positions)]
        expect(all(g[0] for g in glyphs), f"the font lacks a letter or mark of {text}")
        return glyphs, sum(g[3] for g in glyphs)

    def draw(self, context, glyphs, x, y, scale_x, scale_y, color):
        context.set_source_rgb(*color)
        for glyph, dx, dy, advance in glyphs:
            at = lambda px, py: (x + (px + dx) * scale_x, y - (py + dy) * scale_y)

            def quadratic(cx, cy, px, py, _):
                (x0, y0), (x1, y1), (x2, y2) = context.get_current_point(), at(cx, cy), at(px, py)
                context.curve_to(x0 + (x1 - x0) * 2 / 3, y0 + (y1 - y0) * 2 / 3, x2 + (x1 - x2) * 2 / 3, y2 + (y1 - y2) * 2 / 3, x2, y2)

            pen = hb.DrawFuncs()
            pen.set_move_to_func(lambda px, py, _: context.move_to(*at(px, py)))
            pen.set_line_to_func(lambda px, py, _: context.line_to(*at(px, py)))
            pen.set_quadratic_to_func(quadratic)
            pen.set_cubic_to_func(lambda a, b, c, d, px, py, _: context.curve_to(*at(a, b), *at(c, d), *at(px, py)))
            pen.set_close_path_func(lambda _: context.close_path())
            self.font.draw_glyph(glyph, pen)
            context.fill()
            x += advance * scale_x


def heading(corpus):
    # Some corpora end the basmala with an ayah mark, which surahs other than Al-Fatihah don't have.
    return [("title", [corpus["titles"][SURAH - 1]]), ("basmala", [corpus["basmalas"][SURAH - 1].replace("\u06dd", "").strip()])]


def digitalkhatt_page(corpus, layout):
    page = next(p for p in layout["pages"] if ["surah_name", SURAH] in p)
    expect(page[:2] == [["surah_name", SURAH], ["basmallah", SURAH]], "the surah doesn't start its page")
    return heading(corpus) + [("line", corpus["words"][first - 1:last]) for first, last, *_ in page[2:]], page[2][0]


def open13_page(folder, corpus, first):
    """The same words as in the 15-line IndoPak print, [first] being the surah's first one, in the 13-line print's lines."""
    page = json.loads((folder / "data/taj13/818.json").read_text("utf-8"))
    kinds = [line["type"] for line in page["lines"]]
    expect(page["first_loc"] == f"{SURAH}:1:1" and kinds == ["surah_name", "basmallah"] + ["ayah"] * 11, "page 818 isn't the one expected")
    rows, start = heading(corpus), first - 1
    for line in page["lines"][2:]:
        end = start + len(line["words"])
        rows.append(("line", corpus["words"][start:end]))
        # Both sources count the marks at the end of ayahs as words, so they must fall in the same places.
        expect(["\u06dd" in w for w in rows[-1][1]] == [w["kind"] == "end" for w in line["words"]], "the words don't match")
        start = end
    return rows


def draw(rows, font, indopak, ems):
    surface = cairo.ImageSurface(cairo.FORMAT_RGB24, WIDTH, HEIGHT)
    context = cairo.Context(surface)
    context.set_source_rgb(*PAPER)
    context.paint()
    left, top, width, height = MARGIN, MARGIN, WIDTH - 2 * MARGIN, HEIGHT - 2 * MARGIN
    padding = 26 if indopak else 22
    line_width, row_height = width - 2 * padding, height / len(rows)
    em = line_width / ems
    scale = em / 1000

    def frame(outside, thickness):
        context.set_source_rgb(*INK)
        context.set_line_width(thickness)
        context.rectangle(left - outside, top - outside, width + 2 * outside, height + 2 * outside)
        context.stroke()

    for outside, thickness in ((13, 6), (3, 2.5)) if indopak else ((13, 2.5), (5, 1.5)):
        frame(outside, thickness)
    for index, (kind, words) in enumerate(rows):
        y = top + index * row_height
        baseline = y + row_height * (0.655 if indopak else 0.66)
        color = INK
        if indopak and kind == "line":
            context.set_source_rgb(*INK)
            context.set_line_width(2.2)
            context.move_to(left - 3, y)
            context.line_to(left + width + 3, y)
            context.stroke()
            if index == 2:
                context.rectangle(left + 8, y + 8, width - 16, row_height - 16)
                context.fill()
                color = PAPER
        if kind == "title":
            inset = row_height * 0.1
            context.set_line_width(2.5)
            context.set_source_rgb(*INK)
            context.rectangle(left + 8, y + inset, width - 16, row_height - 2 * inset)
            context.stroke()
            radius = row_height / 2 - inset - 7
            context.new_path()
            context.arc(left + width * 0.73 - radius, y + row_height / 2, radius, -1.5708, 1.5708)
            context.arc(left + width * 0.27 + radius, y + row_height / 2, radius, 1.5708, 4.7124)
            context.close_path()
            context.set_line_width(2)
            context.stroke()
        if kind != "line":
            glyphs, advance = font.shape(words[0])
            size = scale * (0.86 if kind == "title" else 1)
            font.draw(context, glyphs, WIDTH / 2 - advance * size / 2, baseline - (row_height * 0.02 if kind == "title" else 0), size, size, INK)
            continue
        shaped = [font.shape(word) for word in words]
        words_width, spaces = sum(w for _, w in shaped) * scale, len(words) - 1
        narrowed = min(1, (line_width - NARROWEST_SPACE * em * spaces) / words_width)
        expect(narrowed >= NARROWEST_LINE, f"line {index + 1} is too long")
        space = (line_width - words_width * narrowed) / spaces
        x = left + width - padding
        for glyphs, advance in shaped:
            x -= advance * scale * narrowed
            font.draw(context, glyphs, x, baseline, scale * narrowed, scale, color)
            x -= space
    surface.flush()
    return Image.frombuffer("RGB", (WIDTH, HEIGHT), surface.get_data(), "raw", "BGRX", surface.get_stride())


def main():
    expect(len(sys.argv) == 3, __doc__)
    digitalkhatt, open13 = Path(sys.argv[1]) / "apps/site-angular/src", Path(sys.argv[2])
    read = lambda name: json.loads((digitalkhatt / "app/services" / name).read_text("utf-8"))
    font = lambda name: Font(digitalkhatt / "assets/fonts/opentype" / name)
    old_madina, indopak = font("DigitalKhattOldMadina-VF.woff2"), font("DigitalKhattIndoPak-VF.woff2")
    madinah_rows, _ = digitalkhatt_page(read("oldmadina/corpus.json"), read("oldmadina/v1.json"))
    corpus = read("indopak/corpus.json")
    indopak_rows, first = digitalkhatt_page(corpus, read("indopak/original.json"))
    for name, rows, page_font, ems in (
        ("madinah", madinah_rows, old_madina, 17.9),
        ("indopak_15", indopak_rows, indopak, 17.7),
        ("indopak_13", open13_page(open13, corpus, first), indopak, 17.5),
    ):
        expect(len(rows) == (13 if name == "indopak_13" else 15), f"{name} has {len(rows)} lines")
        # 16 shades are enough for ink on paper, and halve the file.
        image = draw(rows, page_font, name != "madinah", ems).quantize(16, dither=Image.Dither.NONE).convert("RGB")
        file = OUT / f"mushaf_sample_{name}.webp"
        image.save(file, lossless=True, quality=100, method=6)
        print(f"{file.name}: {file.stat().st_size // 1024} KB")


main()
