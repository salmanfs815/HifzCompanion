# Credits

## Page text

**Hold to peek** in a review session shows the pages of the user's mushaf, line by line.

### Madinah

The 15-line Madinah mushaf in its older print (1405H), which the app's page numbers follow.

| Used for | Source | Licence |
|---|---|---|
| The Qur'an text, and which words are on each line | [digitalkhatt-js](https://github.com/DigitalKhatt/digitalkhatt-js) by DigitalKhatt | [MIT](../app/src/main/assets/licenses/digitalkhatt-js-MIT.txt) |
| The same line breaks | [KFGQPC V1 layout (1405H print)](https://qul.tarteel.ai/resources/mushaf-layout/kfgqpc-v1-layout-1405h-print), Quranic Universal Library (QUL) by Tarteel | QUL's page has the terms |
| The font, DigitalKhatt Old Madina, unchanged | [digitalkhatt-js](https://github.com/DigitalKhatt/digitalkhatt-js) by DigitalKhatt | [SIL OFL 1.1](../app/src/main/assets/licenses/digitalkhatt-old-madina-font-OFL.txt) |

**Changes:** the text was split into one row per printed line and into the app's own pages, where a surah's start or end that shares a page with other surahs is shown with its own surah's next or previous page. One pause mark that DigitalKhatt's text leaves out, in Maryam 38, was added; the print has it.

**Checked against, but not in the app:** the Uthmani text 1.1 of the [Tanzil Project](https://tanzil.net), the text and lines of the same print from [Quran.com](https://quran.com), and the King Fahd Complex's own fonts for the print's pages. [`tools/page_text.py`](../tools/page_text.py) writes the file and makes the first two checks, and [overnight-decisions.md](overnight-decisions.md#hold-to-peek-2026-12-28) describes them all.

### IndoPak

| Used for | Source | Licence |
|---|---|---|
| The Qur'an text of both layouts, and which words are on each line of the 15-line pages (Qudratullah) | [digitalkhatt-js](https://github.com/DigitalKhatt/digitalkhatt-js) by DigitalKhatt | [MIT](../app/src/main/assets/licenses/digitalkhatt-js-MIT.txt) |
| Which words are on each line of the 13-line pages (Taj Company) | [Open 13-line Mushaf](https://github.com/owaismai/open-13-line-mushaf) by Mikroserv, on [QUL's Taj layout](https://qul.tarteel.ai/resources/mushaf-layout/indopak-13-lines-layout-taj-company) | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) |
| The font, DigitalKhatt IndoPak, with one code point added | [digitalkhatt-js](https://github.com/DigitalKhatt/digitalkhatt-js) by DigitalKhatt | [SIL OFL 1.1](../app/src/main/assets/licenses/digitalkhatt-indopak-font-OFL.txt) |

**Changes:** split into rows and pages as above. A slip in one word of Ali 'Imran 78 was corrected. For Android 8 to 12, the sign of a long madd is written with an older character, U+06E4, which the font got a code point for ([`tools/indopak_font.py`](../tools/indopak_font.py)), and an invisible joiner keeps some marks in order. In the 13-line pages, a "wa" that the print has at the end of the line before its word is there too.

**Checked against, but not in the app:** Open 13-line Mushaf's own copy of the text, which is QUL's. [`tools/indopak_text.py`](../tools/indopak_text.py) writes the files and makes the check, and [overnight-decisions.md](overnight-decisions.md#with-the-indopak-layouts) describes it.

The app shows these credits at the end of **Settings**, under **Credits**, and carries the MIT and OFL licences in its files.

## Reciting

Not in releases yet, and downloaded only by people who turn it on.

| Used for | Source | Licence |
|---|---|---|
| Following a recitation, and the models it listens with | [Tilawa](https://github.com/yazinsai/tilawa) by yazinsai, unchanged | [MIT](../reciteengine/src/main/assets/licenses/tilawa-MIT.txt) |
| The Qur'an text it compares with, in Tilawa's files | [Tanzil Project](https://tanzil.net) | [CC BY 3.0](https://creativecommons.org/licenses/by/3.0/) |
| Running the models, in Tilawa's kit | [ONNX Runtime](https://github.com/microsoft/onnxruntime) by Microsoft | [MIT](../reciteengine/src/main/assets/licenses/onnxruntime-MIT.txt) |
| Running Tilawa's code on Android, in its kit | [QuickJS](https://bellard.org/quickjs/) by Fabrice Bellard and Charlie Gordon | [MIT](../reciteengine/src/main/assets/licenses/quickjs-MIT.txt) |

Tilawa's [notices](https://github.com/yazinsai/tilawa/blob/main/NOTICE.md) list the recordings its models learned from.

## Sample pages

The mushaf picker shows the page where juz 30 starts in each layout. The three pictures were typeset by [`tools/mushaf_samples.py`](../tools/mushaf_samples.py), not scanned, and hold no publisher's artwork.

| Used for | Source | Licence |
|---|---|---|
| The Qur'an text in both scripts, and the lines of the Madinah and 15-line IndoPak pages | [digitalkhatt-js](https://github.com/DigitalKhatt/digitalkhatt-js) by DigitalKhatt | [MIT](../app/src/main/assets/licenses/digitalkhatt-js-MIT.txt) |
| The fonts, DigitalKhatt Old Madina and DigitalKhatt IndoPak. | [digitalkhatt-js](https://github.com/DigitalKhatt/digitalkhatt-js) by DigitalKhatt | SIL OFL 1.1 |
| The lines of the 13-line page | [Open 13-line Mushaf](https://github.com/owaismai/open-13-line-mushaf) by Mikroserv, on QUL's Taj layout below | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) |

## Page layouts

Which words start each page of the IndoPak layouts, how many words each ayah has, and where each juz starts come from the sources below.

| Used for | Source | Licence |
|---|---|---|
| IndoPak, 15 lines: the pages | [Indopak 15 lines layout (Qudratullah)](https://qul.tarteel.ai/resources/mushaf-layout/indopak-15-lines-layout-qudratullah), Quranic Universal Library (QUL) by Tarteel | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) |
| IndoPak, 13 lines: the pages | [Indopak 13 lines layout (Taj company)](https://qul.tarteel.ai/resources/mushaf-layout/indopak-13-lines-layout-taj-company), Quranic Universal Library (QUL) by Tarteel | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) |
| Both: how many words each ayah has | [Indopak Nastaleeq script, word by word](https://qul.tarteel.ai/resources/quran-script/indopak-nastaleeq-script-word-by-word), Quranic Universal Library (QUL) by Tarteel. Only the word counts, none of the text | Listed there as Sadaqa-e-Jaria |
| Both: where each juz starts. IndoPak, 13 lines: 28 page starts that differ from QUL's | [Open 13-line Mushaf](https://github.com/owaismai/open-13-line-mushaf) by Mikroserv | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) |

**Changes:** the line-by-line layouts were reduced to the first word of each page, and a surah's start or end that shares a page with other surahs is shown with its own surah's next or previous page. The generated files are `IndoPakPages.kt` and `AyahWords.kt` in `core-domain`, made by [`tools/page_layouts.py`](../tools/page_layouts.py).

The app shows this credit at the end of **Settings**, under **Credits**.

QUL's downloads need an account, so the data was read from public projects that republish them. [overnight-decisions.md](overnight-decisions.md#where-the-page-data-comes-from) lists those projects and how the data was checked.

The Madinah page data was already in the app before the other layouts and is unchanged.
