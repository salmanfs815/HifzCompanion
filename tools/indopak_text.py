"""Writes the text of the IndoPak pages, app/src/main/assets/quran/indopak-15.txt and indopak-13.txt.

Usage: python3 -I tools/indopak_text.py CORPUS LINES OPEN13 [--check]

  CORPUS  apps/site-angular/src/app/services/indopak/corpus.json in github.com/DigitalKhatt/digitalkhatt-js
  LINES   original.json beside it: which words are on each line of the 15-line Qudratullah print
  OPEN13  a clone of github.com/owaismai/open-13-line-mushaf: the lines of the 13-line print, and another copy of the text

The files have the same rows as the Madinah one (tools/page_text.py), again in the app's own pages. PageTextTest
compares those with the app's page map. Nothing is written unless every word has the same letters and vowels in both
texts, apart from the places in SPELLING, and every line holds the words that follow the line before it. --check
compares with the files in the repository instead of writing them.
"""
import json
import re
import sys
import unicodedata
from pathlib import Path

ASSETS = Path(__file__).resolve().parent.parent / "app/src/main/assets/quran"
AYAHS, WORDS = 6236, 83668  # words include the 6,236 marks at the ends of ayahs
AYAH_END = "\u06dd"
# Characters newer than Unicode 3.2 that the text uses. All are in Unicode 9, which Android 8 has.
KNOWN_LATER = "\u0614\u0615\u0617\u0656\u0657\u08d5\u08d6\u08d7\u08d9\u08db\u08dd\u08de\u08df\u08e2"
CREDIT = """\
# The pages of the {name}, line by line. Written by tools/indopak_text.py; don't edit by hand.
# Text: DigitalKhatt, https://github.com/DigitalKhatt/digitalkhatt-js (MIT License).
# {lines}
"""
LINES_15 = "Line breaks: DigitalKhatt too. The pages are those of QUL's Qudratullah layout, https://qul.tarteel.ai (CC BY 4.0)."
LINES_13 = ("Line breaks: Open 13-line Mushaf, Mikroserv, https://github.com/owaismai/open-13-line-mushaf (CC BY 4.0), "
            "on QUL's Taj company layout, https://qul.tarteel.ai (CC BY 4.0).")

# Slips in the corpus: (surah, ayah, word) with what is there and what the same word is everywhere else.
CORRECTIONS = {
    (3, 78, 23): ("\u0671\u0644\u0644\u0651\u064e\u0647\u0650\u06da", "\u0627\u0644\u0644\u0651\u0670\u0647\u0650\u06da"),
}
# A character that sets the direction of what follows it, in 1:7, for the small number there. The app adds it itself
# wherever a word has a number (PageText.drawn).
DIRECTION = "\u202e"
# The sign of a long madd: Android 8 to 12 don't know the first character. tools/indopak_font.py gives the font the second.
LONG_MADD = ("\u089c", "\u06e4")
# Android 8 sorts these marks and the vowel after them the other way round, and the font then puts them on top of each
# other. An invisible joiner between them keeps their order, as the corpus has in other places.
SORTED_MARKS, JOINER = re.compile("([\u0654\u0655\u06dc\u06e8])(?=[\u064b-\u0652])"), "\u034f"

# Where the two texts spell a word differently, each of them as some print does: a tashdid for joining a word to the one
# before it, an alif written small or in full, or a hamza's seat. Looked at one by one.
SPELLING = {
    (2, 41, 17), (2, 126, 18), (2, 148, 5), (2, 208, 8), (2, 231, 26), (2, 273, 18), (3, 24, 10), (3, 130, 9), (4, 92, 8),
    (4, 92, 12), (4, 109, 3), (4, 112, 3), (5, 29, 4), (6, 34, 21), (9, 30, 20), (10, 27, 14), (21, 88, 7), (27, 21, 5),
    (28, 48, 22), (30, 15, 5), (33, 44, 5), (38, 44, 11), (52, 21, 16), (59, 13, 1),
}
# Where only one of them has a pause mark, or they have different ones.
PAUSES = {
    (3, 4, 19), (17, 5, 14), (18, 19, 34), (37, 35, 9), (42, 13, 39), (42, 34, 8), (59, 2, 28), (61, 8, 5), (69, 7, 7),
}


def expect(condition, message):
    if not condition:
        sys.exit(f"Stopped: {message}")


# Open 13-line Mushaf's text is written for a font that has one character for some groups of letters and marks.
JOINED = {
    "\uf664": "\u0646\u0652\u062b\u0670\u064a", "\uf665": "\u0646\u0652\u062b\u0670\u0653\u064a", "\uf61f": "\u0627",
    "\uf667": "\u0644\u0651\u0670\u0653\u0654\u0650\u064a\u0652", "\uf668": "\u0641\u0651\u0670\u0653\u064a",
    "\uf669": "\u0643\u0651\u0670\u0653\u064a", "\uf666": "\u062b\u064f\u0644\u064f\u062b\u064e\u064a\u0650",
    "\uf658": "\u0648\u064e\u0644\u0652\u064a\u064e\u062a\u064e\u0644\u064e\u0637\u0651\u064e\u0641\u0652",
    "\uf653": "\u064e", "\uf657": "\u064d",
}
# The same letters and marks written with other characters.
SAME = {
    "\u06cc": "\u064a", "\u0649": "\u064a", "\u06d2": "\u064a", "\u06a9": "\u0643", "\u06c1": "\u0647", "\u06be": "\u0647",
    "\u06c3": "\u0629", "\u0671": "\u0627", "\u06e4": "\u0653", "\u089c": "\u0653", "\u06e1": "\u0652",
}
VOWELS = set("\u064b\u064c\u064d\u064e\u064f\u0650\u0651\u0652\u0670\u0656\u0657\u0653\u0654\u0655")
SILENT_ALIF = "\u0627\u06df"  # one text marks an alif that isn't read with a small circle, the other with a sukun
PAUSE_MARKS = set("\u0615\u06da\u06d9\u06d8\u0617\u06d6\u06d7\u06db\u0614\u06dc")


def is_private(char):
    return "\ue000" <= char <= "\uf8ff"


def letters(text):
    """Each letter with its vowels in one order, without pause marks, joiners and direction marks."""
    text = "".join(JOINED.get(c, c) for c in text).replace(SILENT_ALIF, "\u0627\u0652")
    clusters = []
    for char in unicodedata.normalize("NFD", text):
        char = SAME.get(char, char)
        if char in VOWELS and clusters:
            clusters[-1].append(char)
        elif unicodedata.category(char) == "Lo" and not is_private(char):
            clusters.append([char])
    return ["".join([cluster[0], *sorted(cluster[1:])]) for cluster in clusters]


def pauses(text):
    return {"\u06d7" if c == "\u08d7" else c for c in text} & PAUSE_MARKS


def read_corpus(path):
    """The words, with the (surah, ayah, word) each is; and the title and basmala of each surah."""
    corpus = json.loads(Path(path).read_text("utf-8"))
    words = [word.replace(DIRECTION, "") for word in corpus["words"]]
    basmalas = [text.replace(AYAH_END, "").strip() for text in corpus["basmalas"]]
    expect(len(words) == WORDS and len(corpus["titles"]) == len(basmalas) == 114, "words, titles or basmalas are missing")
    return words, corpus["titles"], basmalas


def read_open13(folder):
    """The lines of each page as (kind, surah or tokens, centered), and the "wa"s printed at the end of the line before."""
    pages, carried = [], set()
    for page in range(1, 848):
        data = json.loads((Path(folder) / f"data/taj13/{page:03}.json").read_text("utf-8"))
        lines = []
        for line in data["lines"]:
            if line["type"] != "ayah":
                lines.append(("title" if line["type"] == "surah_name" else "basmala", line["surah"], True))
            elif line["words"]:  # the first two pages and the last have blank lines
                lines.append(("text", line["words"], line["centered"]))
        pages.append(lines)
        carried |= {tuple(map(int, row["loc"].split(":"))) for row in data["waw"]}
    return pages, carried


def match_words(words, pages):
    """Gives each word of the corpus its place, after comparing it with Open 13-line Mushaf's. Returns the places."""
    tokens = [token for page in pages for kind, line, _ in page if kind == "text" for token in line]
    # 31:34 is the one place where the print breaks a line within a word of the corpus: "ma" and "dha".
    split = next(i for i, t in enumerate(tokens) if t["loc"] == "31:34:15")
    expect(tokens[split + 1]["loc"] == "31:34:15" and words[split].endswith("\u0630\u064e\u0627"), "31:34 isn't as expected")
    words[split:split + 1] = [words[split][:-3], words[split][-3:]]
    expect(len(words) == len(tokens), f"there are {len(words)} words and {len(tokens)}")
    places = [tuple(map(int, token["loc"].split(":"))) for token in tokens]
    other_spelling, other_pauses = set(), set()
    for index, (place, token) in enumerate(zip(places, tokens)):
        if place in CORRECTIONS:
            wrong, right = CORRECTIONS[place]
            expect(words[index] == wrong, f"{place} isn't {wrong}")
            words[index] = right
        expect((token["kind"] == "end") == (AYAH_END in words[index]), f"the ayah ends elsewhere at {place}")
        if token["kind"] != "end" and letters(words[index]) != letters(token["text"]):
            other_spelling.add(place)
        # Some of its pause marks are part of a sign of their own, which can't be told apart here.
        signs = [c for c in token["text"] if is_private(c) and not "\uf500" <= c <= "\uf61e" and c not in JOINED]
        if not signs and pauses(words[index]) != pauses(token["text"]):
            other_pauses.add(place)
    expect(other_spelling == SPELLING, f"other words differ: {sorted(other_spelling ^ SPELLING)}")
    expect(other_pauses == PAUSES, f"other pause marks differ: {sorted(other_pauses ^ PAUSES)}")
    expect(len({place[:2] for place in places}) == AYAHS, "ayahs are missing")
    return places


def fifteen_lines(path, words, places):
    """The printed pages: for each its rows, as (kind, surah, words, centered)."""
    layout = json.loads(Path(path).read_text("utf-8"))
    centered = {tuple(line) for line in layout["centeredAyahLines"]}
    split = next(i for i, place in enumerate(places) if place == (31, 34, 15)) + 1  # the number of "ma" from 1
    pages, following = [], 1
    for number, page in enumerate(layout["pages"], 1):
        rows = []
        for index, row in enumerate(page, 1):
            if isinstance(row[0], str):
                rows.append(({"surah_name": "title", "basmallah": "basmala"}[row[0]], row[1], [], True))
                continue
            expect(row[0] == following and row[1] >= row[0], f"the words skip from {following} to {row[0]}")
            following = row[1] + 1
            # Here the word in two parts is one again.
            first, last = (n + (n > split) for n in (row[0], row[1]))
            line = words[first - 1:last]
            if first <= split <= last:
                at = split - first
                line = words[first - 1:last + 1] if last == split else line
                line[at:at + 2] = [line[at] + line[at + 1]]
            rows.append(("text", places[first - 1][0], line, (number, index) in centered))
        pages.append(rows)
    expect(following == WORDS + 1 and len(pages) == 610, "the pages don't hold every word")
    return pages


def thirteen_lines(lines, carried, words, places):
    pages, position, previous, surah = [], 0, None, 0
    for page in lines:
        rows = []
        for kind, content, centered in page:
            if kind != "text":
                surah += kind == "title"
                expect(kind == "basmala" or content == surah, f"surah {content} comes after {surah - 1}")
                rows.append((kind, surah, [], True))
                continue
            row = words[position:position + len(content)]
            place = places[position]
            if place in carried:
                # The print has this word's "wa" at the end of the line before, by itself.
                carried.discard(place)
                end = 1
                while unicodedata.combining(row[0][end]):
                    end += 1
                expect(row[0][0] == "\u0648" and end < len(row[0]), f"{place} doesn't start with wa")
                previous.append(row[0][:end])
                row[0] = row[0][end:]
            rows.append(("text", place[0], row, centered))
            position += len(content)
            previous = row
        pages.append(rows)
    expect(position == len(words) and not carried, "the pages don't hold every word")
    return pages


def app_pages(pages):
    """The rows of each page of the app, as (printed page, row), joined as in PageContent.kt."""
    parts = []  # for each page, what it has of each surah: [lines, rows]
    for number, printed in enumerate(pages, 1):
        page = {}
        for row in printed:
            part = page.setdefault(row[1], [0, []])
            part[0] += 1
            part[1].append((number, row))
        parts.append(page)
    expect(all(any(row[0] == "text" for _, row in p[1]) for page in parts for p in page.values()), "a title ends a page")
    while True:
        spans = {s: [i for i, page in enumerate(parts) if s in page] for s in range(1, 115)}
        moves = {}
        for index, page in enumerate(parts):
            largest = max(lines for lines, _ in page.values())
            for surah, (lines, _) in page.items():
                first, last = spans[surah][0], spans[surah][-1]
                if lines < largest and first < last and index in (first, last):
                    moves[index, surah] = index - 1 if index == last else index + 1
        # When both parts of a surah would move, only the smaller does; of two equal ones, the first.
        both = [key for key, target in moves.items() if moves.get((target, key[1])) == key[0]]
        rank = lambda index, surah: (parts[index][surah][0], index)
        for key in [key for key in both if rank(*key) > rank(moves[key], key[1])]:
            del moves[key]
        if not moves:
            return [[row for _, rows in page.values() for row in rows] for page in parts]
        for (index, surah), target in moves.items():
            lines, rows = parts[index].pop(surah)
            other = parts[target][surah]
            parts[target][surah] = [lines + other[0], sorted(rows + other[1], key=lambda row: row[0])]


def write(name, header, pages, titles, basmalas, check):
    text = [header.rstrip("\n")]
    for number, rows in enumerate(app_pages(pages), 1):
        text.append(f"={number}")
        previous = rows[0][0]
        for printed, (kind, surah, words, centered) in rows:
            if printed != previous:
                text.append(f"-{printed}")
                previous = printed
            if kind == "title":
                text.append("^" + titles[surah - 1])
            elif kind == "basmala":
                text.append("~" + basmalas[surah - 1])
            else:
                text.append(("~" if centered else "") + " ".join(words))
    text, path = "\n".join(text) + "\n", ASSETS / name
    expect(LONG_MADD[1] not in text, "the corpus uses the other madd sign itself")
    text = SORTED_MARKS.sub("\\1" + JOINER, text.replace(*LONG_MADD))
    unknown = {c for c in text if unicodedata.ucd_3_2_0.category(c) == "Cn" and c not in KNOWN_LATER}
    expect(not unknown, f"Android 8 may not know {sorted(map(hex, map(ord, unknown)))}")
    if check:
        expect(path.read_text("utf-8") == text, f"{name} differs")
    else:
        path.write_text(text, "utf-8", newline="\n")
    print(name, "is up to date" if check else "written")


def main(args):
    paths = [arg for arg in args if arg != "--check"]
    expect(len(paths) == 3, __doc__)
    words, titles, basmalas = read_corpus(paths[0])
    lines_13, carried = read_open13(paths[2])
    places = match_words(words, lines_13)
    pages_15 = fifteen_lines(paths[1], words, places)
    pages_13 = thirteen_lines(lines_13, carried, words, places)
    for name, print_name, lines, pages in (
        ("indopak-15.txt", "15-line IndoPak mushaf (Qudratullah)", LINES_15, pages_15),
        ("indopak-13.txt", "13-line IndoPak mushaf (Taj Company layout)", LINES_13, pages_13),
    ):
        write(name, CREDIT.format(name=print_name, lines=lines), pages, titles, basmalas, "--check" in args)


if __name__ == "__main__":
    main(sys.argv[1:])
