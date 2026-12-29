# Credits

## Page text

**Hold to peek** in a review session shows the pages of the 15-line Madinah mushaf in its older print (1405H), which the app's page numbers follow.

| Used for | Source | Licence |
|---|---|---|
| The Qur'an text, and which words are on each line | [digitalkhatt-js](https://github.com/DigitalKhatt/digitalkhatt-js) by DigitalKhatt | [MIT](../app/src/main/assets/licenses/digitalkhatt-js-MIT.txt) |
| The same line breaks | [KFGQPC V1 layout (1405H print)](https://qul.tarteel.ai/resources/mushaf-layout/kfgqpc-v1-layout-1405h-print), Quranic Universal Library (QUL) by Tarteel | QUL's page has the terms |
| The font, DigitalKhatt Old Madina, unchanged | [digitalkhatt-js](https://github.com/DigitalKhatt/digitalkhatt-js) by DigitalKhatt | [SIL OFL 1.1](../app/src/main/assets/licenses/digitalkhatt-old-madina-font-OFL.txt) |

**Changes:** the text was split into one row per printed line and into the app's own pages, where a surah's start or end that shares a page with other surahs is shown with its own surah's next or previous page. One pause mark that DigitalKhatt's text leaves out, in Maryam 38, was added; the print has it.

**Checked against, but not in the app:** the Uthmani text 1.1 of the [Tanzil Project](https://tanzil.net), the text and lines of the same print from [Quran.com](https://quran.com), and the King Fahd Complex's own fonts for the print's pages. [`tools/page_text.py`](../tools/page_text.py) writes the file and makes the first two checks, and [overnight-decisions.md](overnight-decisions.md#hold-to-peek-2026-12-28) describes them all.

The app shows this credit at the end of **Settings**, and carries both licences in its files.
