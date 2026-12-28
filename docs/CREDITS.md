# Credits

## Page layouts

The app holds no Qur'an text. For the IndoPak layouts it holds which words start each page, how many words each ayah has, and where each juz starts. They come from the sources below.

| Used for | Source | Licence |
|---|---|---|
| IndoPak, 15 lines: the pages | [Indopak 15 lines layout (Qudratullah)](https://qul.tarteel.ai/resources/mushaf-layout/indopak-15-lines-layout-qudratullah), Quranic Universal Library (QUL) by Tarteel | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) |
| IndoPak, 13 lines: the pages | [Indopak 13 lines layout (Taj company)](https://qul.tarteel.ai/resources/mushaf-layout/indopak-13-lines-layout-taj-company), Quranic Universal Library (QUL) by Tarteel | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) |
| Both: how many words each ayah has | [Indopak Nastaleeq script, word by word](https://qul.tarteel.ai/resources/quran-script/indopak-nastaleeq-script-word-by-word), Quranic Universal Library (QUL) by Tarteel. Only the word counts, none of the text | Listed there as Sadaqa-e-Jaria |
| Both: where each juz starts | [Open 13-line Mushaf](https://github.com/owaismai/open-13-line-mushaf) by Mikroserv | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) |

**Changes:** the line-by-line layouts were reduced to the first word of each page, and a surah's start or end that shares a page with other surahs is shown with its own surah's next or previous page. The generated files are `IndoPakPages.kt` and `AyahWords.kt` in `core-domain`, made by [`tools/page_layouts.py`](../tools/page_layouts.py).

The app shows this credit in **Settings → Mushaf**.

QUL's downloads need an account, so the data was read from public projects that republish them. [overnight-decisions.md](overnight-decisions.md#where-the-page-data-comes-from) lists those projects and how the data was checked.

The Madinah page data was already in the app before the other layouts and is unchanged.
