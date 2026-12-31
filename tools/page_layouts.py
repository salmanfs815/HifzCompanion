"""Writes the IndoPak page data in core-domain from the QUL downloads (https://qul.tarteel.ai).

Usage: python3 -I tools/page_layouts.py WORDS LAYOUT_15 LAYOUT_13 [--check]

  WORDS       "Indopak Nastaleeq script - Word by Word", SQLite
  LAYOUT_15   "Indopak 15 lines layout(Qudratullah)", SQLite
  LAYOUT_13   "Indopak 13 lines layout(Taj company)", SQLite

Only which ayah and word each page starts with, the lines surahs take on shared pages, and the
number of words in each ayah are written; none of the Qur'an text is. --check compares with the
files in the repository instead of writing them. The script stops if a page is missing, or if the
pages don't hold every word of the Qur'an once and in order.
"""
import sqlite3
import sys
from collections import Counter, defaultdict
from pathlib import Path

QURAN = Path(__file__).resolve().parent.parent / "core-domain/src/main/kotlin/com/hifzcompanion/core/domain/quran"
SURAHS, AYAHS = 114, 6236

# Pages of the 13-line print that start at another word than in QUL's layout, by a word or two on most and by some ayahs
# on 820 and 821. Read from the print by Open 13-line Mushaf (github.com/owaismai/open-13-line-mushaf, Mikroserv,
# CC BY 4.0), whose lines Hold to peek shows (tools/indopak_text.py), so that a page holds the same words in both.
PRINT_13_STARTS = {
    38: "2:187.39", 51: "2:235.2", 113: "4:25.46", 123: "4:75.6", 132: "4:107.8", 153: "5:21.10", 156: "5:36.2",
    195: "6:104.5", 211: "7:23.7", 253: "8:44.4", 292: "10:22.11", 298: "10:55.16", 343: "12:96.20", 380: "16:61.20",
    474: "22:70.8", 550: "28:83.10", 565: "30:26.4", 589: "33:48.2", 607: "35:29.2", 608: "35:35.12", 648: "40:13.2",
    665: "41:41.2", 675: "42:45.6", 683: "43:60.7", 700: "46:20.22", 707: "47:25.2", 820: "79:1", 821: "79:26.3",
}
PRINT_13_NOT_SHARED = (819,)  # An-Nazi'at starts on 820


def rows(path, query):
    with sqlite3.connect(f"file:{path}?mode=ro", uri=True) as db:
        return db.execute(query).fetchall()


def expect(condition, message):
    if not condition:
        sys.exit(f"Stopped: {message}")


def read_words(path):
    """(surah, ayah, word) in order, and the ids of the ayah-end marks, which are words in the script."""
    words = rows(path, "select id, surah, ayah, word from words order by id")
    expect([w[0] for w in words] == list(range(1, len(words) + 1)), "word ids have gaps")
    places = [tuple(map(int, w[1:])) for w in words]
    expect(places == sorted(places), "the words are out of order")
    expect(len({p[:2] for p in places}) == AYAHS, "ayahs are missing")
    expect(len({p[0] for p in places}) == SURAHS, "surahs are missing")
    marks = {i for i, place in enumerate(places, 1) if i == len(places) or places[i][:2] != place[:2]}
    return places, marks


def read_layout(path, places, marks):
    """The first word of each page, as "surah:ayah" or "surah:ayah.word", and the lines on shared pages."""
    lines = rows(path, "select page_number, line_number, line_type, first_word_id, last_word_id, surah_number "
                       "from pages order by page_number, line_number")
    pages = defaultdict(list)
    for page, _, kind, first, last, surah in lines:
        pages[page].append((kind, int(first or 0), int(last or 0), int(surah or 0)))
    expect(sorted(pages) == list(range(1, len(pages) + 1)), "pages are missing")
    expected, starts, shared = 1, [], []
    for page in range(1, len(pages) + 1):
        # A surah's title and basmala count for the surah they open.
        owned, heading, began = Counter(), 0, False
        for kind, first, last, surah in pages[page]:
            if kind != "ayah":
                heading += 1
                continue
            expect(first == expected and last >= first, f"page {page} starts a line at word {first}, not {expected}")
            expected = last + 1
            if not began:
                began = True
                expect(first not in marks, f"page {page} starts with the end of an ayah")
                surah, ayah, word = places[first - 1]
                starts.append(f"{surah}:{ayah}" + (f".{word}" if word > 1 else ""))
            owners = {places[i - 1][0] for i in range(first, last + 1)}
            expect(len(owners) == 1, f"a line on page {page} holds two surahs")
            owned[owners.pop()] += 1 + heading
            heading = 0
        expect(began, f"page {page} is empty")
        if len(owned) > 1:
            shared.append(f"{page}:" + ",".join(f"{surah}={count}" for surah, count in owned.items()))
    expect(expected == len(places) + 1, "the pages don't reach the end")
    return starts, shared


def as_printed(layout):
    starts, shared = layout
    starts = [PRINT_13_STARTS.get(page, start) for page, start in enumerate(starts, 1)]
    return starts, [entry for entry in shared if int(entry.split(":")[0]) not in PRINT_13_NOT_SHARED]


def wrapped(items, separator, indent="        ", width=110):
    """Kotlin string literals joined with +, broken between items."""
    out, line = [], ""
    for i, item in enumerate(items):
        piece = item + (separator if i < len(items) - 1 else "")
        if line and len(line) + len(piece) > width:
            out.append(line)
            line = ""
        line += piece
    out.append(line)
    return (" +\n").join(f'{indent}"{text}"' for text in out)


HEADER = "package com.hifzcompanion.core.domain.quran\n\n// Written by tools/page_layouts.py. Don't edit by hand.\n\n"


def words_file(places):
    counts = Counter(place[:2] for place in places)
    surahs = [" ".join(str(counts[key] - 1) for key in sorted(counts) if key[0] == surah) for surah in range(1, SURAHS + 1)]
    body = wrapped(" | ".join(surahs).split(" "), " ")
    return HEADER + (
        "/**\n * Words in each ayah, to weigh how much of a page two layouts share. From \"Indopak Nastaleeq script -\n"
        " * Word by Word\", Quranic Universal Library (QUL) by Tarteel. Surahs are separated by |.\n */\n"
        f"internal object AyahWords {{\n    const val ENCODED =\n{body}\n}}\n"
    )


def pages_file(layouts):
    text = HEADER + (
        "/**\n * Where each page of the IndoPak layouts starts (surah:ayah, or surah:ayah.word when the page starts\n"
        " * partway through an ayah), and the lines each surah takes on pages it shares (page:surah=lines).\n"
        " * Page layouts by the Quranic Universal Library (QUL) by Tarteel, https://qul.tarteel.ai, CC BY 4.0,\n"
        " * with the 13-line starts as corrected from the print by Open 13-line Mushaf by Mikroserv, CC BY 4.0.\n */\n"
        "internal object IndoPakPages {\n"
    )
    blocks = []
    for name, title, (starts, shared) in layouts:
        blocks.append(
            f"    /** \"{title}\", {len(starts)} pages. */\n"
            f"    const val {name}_STARTS =\n{wrapped(starts, '|')}\n\n"
            f"    const val {name}_SHARED_LINES =\n{wrapped(shared, '|')}\n"
        )
    return text + "\n".join(blocks) + "}\n"


def main():
    paths = [a for a in sys.argv[1:] if a != "--check"]
    expect(len(paths) == 3, __doc__)
    places, marks = read_words(paths[0])
    files = {
        "AyahWords.kt": words_file(places),
        "IndoPakPages.kt": pages_file([
            ("FIFTEEN_LINES", "Indopak 15 lines layout(Qudratullah)", read_layout(paths[1], places, marks)),
            ("THIRTEEN_LINES", "Indopak 13 lines layout(Taj company)", as_printed(read_layout(paths[2], places, marks))),
        ]),
    }
    for name, text in files.items():
        path = QURAN / name
        if "--check" in sys.argv:
            expect(path.read_text(encoding="utf-8") == text, f"{name} differs from the downloads")
        else:
            path.write_text(text, encoding="utf-8", newline="\n")
        print(name, "matches" if "--check" in sys.argv else "written")


if __name__ == "__main__":
    main()
