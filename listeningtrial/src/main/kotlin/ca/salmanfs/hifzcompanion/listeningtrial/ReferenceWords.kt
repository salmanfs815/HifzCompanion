package ca.salmanfs.hifzcompanion.listeningtrial

import java.io.File
import org.json.JSONObject

/**
 * The words of the Quran exactly as Tilawa's own downloaded reference file has them (the Tanzil Uthmani text), so the
 * screen can show which word a mark is about. Nothing here writes, joins or changes the text.
 */
class ReferenceWords private constructor(private val words: List<String>, private val ayahs: Map<Pair<Int, Int>, IntArray>) {
    fun word(place: Place): String? = ayahs[place.surah to place.ayah]?.getOrNull(place.word - 1)?.let(words::getOrNull)

    companion object {
        /** Null when the file isn't there or has another shape. The trial then shows the word's number alone. */
        fun load(tilawaFiles: File): ReferenceWords? = runCatching {
            val file = tilawaFiles.walkTopDown().first { it.isFile && it.name.startsWith("ref-") && it.extension == "json" }
            val json = JSONObject(file.readText())
            val dict = json.getJSONArray("dict")
            val packed = json.getJSONArray("packedAyahs")
            ReferenceWords(
                List(dict.length()) { dict.getJSONArray(it).getString(0) },
                (0 until packed.length()).associate { i ->
                    val ayah = packed.getJSONArray(i)
                    val indices = ayah.getJSONArray(2)
                    (ayah.getInt(0) to ayah.getInt(1)) to IntArray(indices.length(), indices::getInt)
                },
            )
        }.getOrNull()
    }
}
