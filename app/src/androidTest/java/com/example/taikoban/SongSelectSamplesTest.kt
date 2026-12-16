package com.example.taikoban

import android.graphics.BitmapFactory
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import com.example.taikoban.ocr.SelectTextReader
import com.example.taikoban.ocr.SongSelectReader
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.text.Normalizer

/**
 * Song select reading on the labelled samples in androidTest/assets/song-select-samples (gitignored;
 * see tools/select_check.py). Logs a table under "SongSelect" and totals per field. Report only:
 * everything read is a suggestion the player checks. Skipped without the samples.
 */
class SongSelectSamplesTest {

    @Test
    fun samples(): Unit = runBlocking {
        val assets = InstrumentationRegistry.getInstrumentation().context.assets
        assumeTrue("no song select samples", "expected.json" in assets.list("song-select-samples").orEmpty())
        val expected = JSONObject(assets.open("song-select-samples/expected.json").bufferedReader().use { it.readText() })
        val reader = SongSelectReader(InstrumentationRegistry.getInstrumentation().targetContext)
        val text = SelectTextReader()
        val right = mutableMapOf<String, Int>()
        val of = mutableMapOf<String, Int>()
        fun count(field: String, ok: Boolean) {
            right[field] = (right[field] ?: 0) + if (ok) 1 else 0
            of[field] = (of[field] ?: 0) + 1
        }

        for (name in expected.keys().asSequence().sorted()) {
            val exp = expected.getJSONObject(name)
            val bitmap = assets.open("song-select-samples/$name").use { BitmapFactory.decodeStream(it) }
            val screen = reader.read(bitmap)
            if (screen == null) {
                Log.i(TAG, "${name.padEnd(40)} not found")
                count("found", false)
                continue
            }
            count("found", true)
            val got = text.read(screen)
            val wantTitle = exp.getString("title")
            val wantJp = exp.getString("jpTitle")
            // Japanese cabinets show only the Japanese title, which then counts as the title.
            val gotTitle = got.enName ?: got.jpName
            count("title", same(gotTitle, wantTitle))
            if (wantJp.isNotEmpty()) count("jpTitle", same(got.jpName, wantJp))
            val wantSub = exp.getString("subtitle")
            if (wantSub.isNotEmpty()) count("subtitle", same(got.artist ?: got.series, wantSub) || wantSub.contains(got.series ?: "\u0000"))
            val wantStars = exp.getJSONObject("stars")
            val starLine = wantStars.keys().asSequence().joinToString(" ") { level ->
                val want = wantStars.getInt(level)
                val have = got.stars[enumValueOf(level)]
                count("stars", have == want)
                "${level.first()}$have${if (have == want) "" else "≠$want"}"
            }
            if (!exp.isNull("genre")) count("genre", got.genre?.name == exp.getString("genre"))
            Log.i(TAG, "${name.padEnd(40)} ${screen.profileId.padEnd(14)} $starLine | ${got.genre} | en=${got.enName} jp=${got.jpName} artist=${got.artist} series=${got.series}")
        }
        Log.i(TAG, of.keys.joinToString(", ") { "$it ${right[it]}/${of[it]}" })
    }

    /** Same title, ignoring width, case, spacing and quote styles. */
    private fun same(a: String?, b: String): Boolean {
        fun key(s: String) = Normalizer.normalize(s, Normalizer.Form.NFKC).lowercase()
            .filter { it.isLetterOrDigit() }
        return a != null && key(a) == key(b)
    }

    private companion object {
        const val TAG = "SongSelect"
    }
}
