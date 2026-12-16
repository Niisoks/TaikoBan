package com.example.taikoban

import android.graphics.BitmapFactory
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import com.example.taikoban.ocr.NewSongPhoto
import com.example.taikoban.ocr.ScoreImageReader
import com.example.taikoban.ocr.TitleTextReader
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.text.Normalizer

/**
 * How well titles are read as free text for adding a song: runs [ScoreImageReader.readForNewSong] and
 * [TitleTextReader] on every sample with a known title (androidTest/assets/ocr-samples, gitignored)
 * and logs a table under "NewSongOcr". It only reports: the title is filled as a suggestion the
 * player checks. Skipped when the samples folder isn't present.
 */
class NewSongOcrSamplesTest {

    @Test
    fun titlesFromSamples(): Unit = runBlocking {
        val testAssets = InstrumentationRegistry.getInstrumentation().context.assets
        assumeTrue("no OCR samples installed", "expected.json" in testAssets.list("ocr-samples").orEmpty())
        val expected = JSONObject(testAssets.open("ocr-samples/expected.json").bufferedReader().use { it.readText() })
        val reader = ScoreImageReader(InstrumentationRegistry.getInstrumentation().targetContext)
        val titles = TitleTextReader()

        var exact = 0
        var close = 0
        var wrong = 0
        var blank = 0
        for (file in expected.keys().asSequence().sorted()) {
            val want = expected.getJSONObject(file).optJSONObject("screen")?.optString("title").orEmpty()
            if (want.isEmpty()) continue
            val bitmap = testAssets.open("ocr-samples/$file").use { BitmapFactory.decodeStream(it) }
            val photo = reader.readForNewSong(bitmap)
            val got = (photo as? NewSongPhoto.Recognised)?.title?.let { titles.read(it) }
            val distance = got?.let { editDistance(key(it), key(want)) }
            val verdict = when {
                got == null -> "blank".also { blank++ }
                distance == 0 -> "exact".also { exact++ }
                distance!! <= 2 -> "close".also { close++ }
                else -> "wrong".also { wrong++ }
            }
            Log.i(TAG, "${file.padEnd(34)} $verdict  want=$want  got=$got")
        }
        Log.i(TAG, "exact $exact, within 2 characters $close, wrong $wrong, blank $blank")
    }

    /** Compares like a player would: full/half width and spacing don't count. */
    private fun key(s: String) = Normalizer.normalize(s, Normalizer.Form.NFKC).filterNot { it.isWhitespace() }

    private fun editDistance(a: String, b: String): Int {
        var row = IntArray(b.length + 1) { it }
        for (i in a.indices) {
            val next = IntArray(b.length + 1)
            next[0] = i + 1
            for (j in b.indices) {
                next[j + 1] = minOf(row[j + 1] + 1, next[j] + 1, row[j] + if (a[i] == b[j]) 0 else 1)
            }
            row = next
        }
        return row[b.length]
    }

    private companion object {
        const val TAG = "NewSongOcr"
    }
}
