"""Writes the text of the Madinah mushaf's pages, app/src/main/assets/quran/madinah-1405.txt.

Usage: python3 -I tools/page_text.py CORPUS LINES TANZIL QURAN_COM [--check]

  CORPUS     apps/site-angular/src/app/services/oldmadina/corpus.json in github.com/DigitalKhatt/digitalkhatt-js
  LINES      v1.json beside it: which words are on each line of the 1405H print (KFGQPC V1)
  TANZIL     Tanzil's Uthmani text 1.1 as "surah|ayah|text" (tanzil.net, or text/quran-uthmani.txt in
             github.com/TarteelAI/quran-assets)
  QURAN_COM  the folder mushaf/QPC1 in github.com/zonetecde/mushaf-layout: the same print's lines from Quran.com

Nothing is written unless every ayah has the same letters and marks as Tanzil's, and every line of every page
has the same text as Quran.com's, tanween shapes included. --check compares with the file in the repository instead of
writing it.

The file has one row per printed line, in the app's own pages (PageLayouts.madinah in core-domain), where the
smaller part of a surah that shares a page joins the surah's neighbouring page. PageTextTest compares them with the
app's page map. Rows start with:

  =  a page of the app       -  the next printed page, within a page of the app
  ^  a surah's title         ~  a line the print centers: the basmala, pages 1 and 2, some short endings

Any other row is a line that fills the width.
"""
import json
import re
import sys
import unicodedata
from collections import Counter
from pathlib import Path

OUT = Path(__file__).resolve().parent.parent / "app/src/main/assets/quran/madinah-1405.txt"
AYAHS, PAGES = 6236, 604
AYAH_END = "\u06dd"
IGNORED = " \u200f\u034f\u0640" + AYAH_END  # spaces, direction marks, joiners and tatweel
HEADER = """\
# The pages of the 15-line Madinah mushaf (1405H print), line by line. Written by tools/page_text.py; don't edit by hand.
# Text and line breaks: DigitalKhatt, https://github.com/DigitalKhatt/digitalkhatt-js (MIT License).
# The line breaks are those of the "KFGQPC V1 layout (1405H print)", Quranic Universal Library (QUL), https://qul.tarteel.ai
# Checked against the Tanzil Quran Text (Uthmani, Version 1.1), https://tanzil.net
"""


# (surah, ayah, word in the ayah): a pause mark that the corpus leaves out. The print and Tanzil both have it.
MISSING_MARKS = {(19, 38, 5): "\u06d6"}


# (page, line of text) where Quran.com ends the line one word, or one sajdah mark, away from the print. In KFGQPC's own
# fonts for these pages the lines are only equally wide with the words where they are here, as QUL's layout has them.
QURAN_COM_LINES = {(177, 9), (177, 10), (443, 12), (443, 13), (454, 11), (454, 12)}


def expect(condition, message):
    if not condition:
        sys.exit(f"Stopped: {message}")


def read_corpus(path):
    """The words, with the (surah, ayah) each is in; and the title and basmala of each surah."""
    corpus = json.loads(Path(path).read_text("utf-8"))
    words, places, surah, ayah, position = corpus["words"], [], 1, 1, 0
    for index, word in enumerate(words):
        places.append((surah, ayah))
        position += 1
        words[index] += MISSING_MARKS.get((surah, ayah, position), "")
        if AYAH_END in word:
            number = "".join(str(unicodedata.digit(c)) for c in word if c.isdigit())
            expect(int(number) == ayah, f"{surah}:{ayah} ends with the number {number}")
            surah, ayah = (surah + 1, 1) if ayah == AYAH_COUNTS[surah] else (surah, ayah + 1)
            position = 0
    expect(len(corpus["titles"]) == len(corpus["basmalas"]) == 114, "surah titles or basmalas are missing")
    return words, places, corpus["titles"], corpus["basmalas"]


def read_tanzil(path):
    """The ayahs, and the basmala of each surah that has one, as (surah, 0): it is written differently in 95 and 97."""
    ayahs = {}
    for row in Path(path).read_text("utf-8-sig").splitlines():
        if match := re.fullmatch(r"(\d+)\|(\d+)\|(.+)", row):
            surah, ayah, text = int(match[1]), int(match[2]), match[3]
            if ayah == 1 and surah not in (1, 9):  # Tanzil puts the basmala in the first ayah
                *basmala, text = text.split(" ", 4)
                ayahs[surah, 0] = " ".join(basmala)
            ayahs[surah, ayah] = text
    expect(len(ayahs) == AYAHS + 112, f"Tanzil's file has {len(ayahs)} ayahs and basmalas")
    return ayahs


# DigitalKhatt has a character for each shape of tanween in print. Tanzil 1.1 has one character for each tanween, and
# Quran.com adds a small meem for the staggered shape. Both write the print's vowel and meem as a tanween and a meem.
STAGGERED = {"\u08f0": "\u064b\u06ed", "\u08f1": "\u064c\u06ed", "\u08f2": "\u064d\u06e2"}
VOWEL_AND_MEEM = {("\u064e", "\u06e2"): "\u064b", ("\u064f", "\u06e2"): "\u064c", ("\u0650", "\u06ed"): "\u064d"}
# Characters with the same meaning: the small waw above a letter (17:7), and the dots for imalah (11:41) and tashil (41:44).
SAME = {"\u08f3": "\u06e5", "\u065c": "\u06ea", "\u06ec": "\u06eb"}


def letters(text):
    """Each letter with its marks in one order, without spaces, joiners and ayah numbers."""
    clusters = []
    for char in unicodedata.normalize("NFD", text):
        if char in IGNORED or char.isdigit():
            continue
        char = "\u064a" if char == "\u0649" else char  # a final yeh, which the print leaves without dots
        char = SAME.get(char, char)
        if unicodedata.combining(char) and clusters:
            clusters[-1].append(char)
        else:
            clusters.append([char])
    return ["".join([cluster[0], *sorted(cluster[1:])]) for cluster in clusters]


def as_others_write(text, shapes):
    """The letters of DigitalKhatt's [text] as Quran.com writes them, or as Tanzil does, without tanween [shapes]."""
    clusters = []
    for cluster in letters(text):
        for (vowel, meem), tanween in VOWEL_AND_MEEM.items():
            if vowel in cluster and meem in cluster:
                cluster = cluster.replace(vowel, tanween)
        for tanween, theirs in STAGGERED.items():
            cluster = cluster.replace(tanween, theirs if shapes else theirs[0])
        clusters.append(cluster[0] + "".join(sorted(cluster[1:])))
    return clusters


def check_text(words, places, basmalas, tanzil):
    ours = {}
    for surah in range(1, 115):
        if (surah, 0) in tanzil:
            ours[surah, 0] = [basmalas[surah - 1]]
    for word, place in zip(words, places):
        ours.setdefault(place, []).append(word)
    expect(ours.keys() == tanzil.keys(), "the ayahs differ from Tanzil's")
    wrong = [place for place in ours if as_others_write("".join(ours[place]), shapes=False) != letters(tanzil[place])]
    expect(not wrong, f"these differ from Tanzil's text: {wrong}")


def read_lines(path, count):
    """For each printed page, its rows: ("title", surah), ("basmala", surah) or ("text", first, last word)."""
    layout = json.loads(Path(path).read_text("utf-8"))
    pages, following = [], 1
    for page in layout["pages"]:
        rows = []
        for row in page:
            if isinstance(row[0], str):
                rows.append(({"surah_name": "title", "basmallah": "basmala"}[row[0]], row[1]))
            else:
                expect(row[0] == following and row[1] >= row[0], f"the words skip from {following} to {row[0]}")
                rows.append(("text", row[0], row[1]))
                following = row[1] + 1
        pages.append(rows)
    expect(following == count + 1 and len(pages) == PAGES, "the pages don't hold every word")
    return pages, {tuple(line) for line in layout["centeredAyahLines"]}


def check_lines(pages, words, folder):
    """Compares the text of every line, tanween shapes included, with Quran.com's."""
    wrong = set()
    for page, rows in enumerate(pages, 1):
        theirs = json.loads((Path(folder) / f"page-{page:03}.json").read_text("utf-8"))["lines"]
        theirs = ["".join(word["word"] for word in line["words"]) for line in theirs if line["type"] == "text"]
        ours = ["".join(words[row[1] - 1:row[2]]) for row in rows if row[0] == "text"]
        expect(len(ours) == len(theirs), f"page {page} has {len(ours)} lines, not {len(theirs)}")
        expect(as_others_write("".join(ours), shapes=True) == letters("".join(theirs)), f"page {page} has other text")
        wrong |= {(page, number) for number, (a, b) in enumerate(zip(ours, theirs), 1)
                  if as_others_write(a, shapes=True) != letters(b)}
    expect(wrong == QURAN_COM_LINES, f"these lines differ from Quran.com's: {sorted(wrong ^ QURAN_COM_LINES)}")


def app_pages(pages, places):
    """The rows of each page of the app, as (printed page, row). See PageContent.kt for the rule."""
    rows, heading = [], []  # a surah's title and basmala go with its first line, also when they end a page
    for page, printed in enumerate(pages, 1):
        for row in printed:
            if row[0] != "text":
                heading.append(row)
                continue
            rows += [(places[row[1] - 1][0], page, r) for r in [*heading, row]]
            heading = []
    size = Counter()  # lines of each surah on each page, counting its title and basmala where they are printed
    for page, printed in enumerate(pages, 1):
        surah = None
        for row in printed:
            surah = row[1] if row[0] != "text" else places[row[1] - 1][0]
            size[page, surah] += 1
    held = {(page, surah) for surah, page, _ in rows}
    on = {page: [s for p, s in held if p == page] for page in range(1, PAGES + 1)}
    spans = {surah: [p for p, s in held if s == surah] for surah in range(1, 115)}
    moves = {}
    for page, surahs in on.items():
        largest = max(size[page, s] for s in surahs)
        for s in surahs:
            first, last = min(spans[s]), max(spans[s])
            if len(surahs) > 1 and size[page, s] < largest and first < last:
                if page == last:
                    moves[page, s] = page - 1
                elif page == first:
                    moves[page, s] = page + 1
    for (page, s), target in list(moves.items()):  # when both parts of a surah would move, only the smaller does
        if moves.get((target, s)) == page and size[page, s] >= size[target, s]:
            del moves[page, s]
    result = {page: [] for page in range(1, PAGES + 1)}
    for surah, page, row in rows:
        result[moves.get((page, surah), page)].append((page, row))
    return result


def main(args):
    check = "--check" in args
    paths = [arg for arg in args if arg != "--check"]
    expect(len(paths) == 4, __doc__)
    tanzil = read_tanzil(paths[2])
    global AYAH_COUNTS
    AYAH_COUNTS = Counter(surah for surah, ayah in tanzil if ayah)
    words, places, titles, basmalas = read_corpus(paths[0])
    check_text(words, places, basmalas, tanzil)
    pages, centered = read_lines(paths[1], len(words))
    check_lines(pages, words, paths[3])
    text = [HEADER.rstrip("\n")]
    line_number = {id(row): n for rows in pages for n, row in enumerate(rows, 1)}
    for page, rows in app_pages(pages, places).items():
        text.append(f"={page}")
        previous = rows[0][0]
        for printed, row in rows:
            if printed != previous:
                text.append(f"-{printed}")
                previous = printed
            if row[0] == "title":
                text.append("^" + titles[row[1] - 1])
            elif row[0] == "basmala":
                text.append("~" + basmalas[row[1] - 1])
            else:
                line = " ".join(words[row[1] - 1:row[2]])
                text.append(("~" if (printed, line_number[id(row)]) in centered else "") + line)
    text = "\n".join(text) + "\n"
    if check:
        expect(OUT.read_text("utf-8") == text, f"{OUT.name} differs")
        print(f"{OUT.name} is up to date")
    else:
        OUT.write_text(text, "utf-8")
        print(f"Wrote {OUT.name}")


if __name__ == "__main__":
    main(sys.argv[1:])
