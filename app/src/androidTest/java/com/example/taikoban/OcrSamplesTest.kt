package com.example.taikoban

import android.graphics.BitmapFactory
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import com.example.taikoban.ocr.OcrField
import com.example.taikoban.ocr.OcrResult
import com.example.taikoban.ocr.ScoreImageReader
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Runs the real OCR pipeline on every photo in androidTest/assets/ocr-samples (gitignored; see
 * tools/ocr_profile.py) and checks it against expected.json. Prints a per-sample table to logcat
 * under the tag "OcrSamples". Skipped when the samples folder isn't present.
 */
class OcrSamplesTest {

    @Test
    fun samplesMatchExpected() {
        val testAssets = InstrumentationRegistry.getInstrumentation().context.assets
        val names = testAssets.list("ocr-samples").orEmpty()
        assumeTrue("no OCR samples installed", "expected.json" in names)
        val expected = JSONObject(testAssets.open("ocr-samples/expected.json").bufferedReader().use { it.readText() })
        val reader = ScoreImageReader(InstrumentationRegistry.getInstrumentation().targetContext)

        var missed = 0
        var falsePositives = 0
        var correct = 0
        var blank = 0
        val wrong = mutableListOf<String>()
        var heldOutCorrect = 0
        var heldOutTotal = 0

        for (file in expected.keys().asSequence().sorted()) {
            val exp = expected.getJSONObject(file)
            val wantGame = if (exp.isNull("game")) null else exp.getString("game")
            val bitmap = testAssets.open("ocr-samples/$file").use { BitmapFactory.decodeStream(it) }
            reader.debugDumpFile = java.io.File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "warped_$file.png")
            val result = reader.read(bitmap)

            val line = StringBuilder(file.padEnd(34))
            when {
                result is OcrResult.Recognised && wantGame == null -> {
                    falsePositives++; line.append("FALSE POSITIVE (${result.gameId}, inliers=${result.inliers})")
                }
                result !is OcrResult.Recognised && wantGame != null -> {
                    missed++; line.append("MISSED ($result)")
                }
                result is OcrResult.Recognised -> {
                    assertEquals(wantGame, result.gameId)
                    line.append("inliers=${result.inliers}  ")
                    val fields = exp.getJSONObject("fields")
                    val heldOut = !exp.getBoolean("train")
                    for (key in fields.keys()) {
                        val field = OcrField.fromKey(key)!!
                        val want = fields.getInt(key)
                        val r = result.readings.getValue(field)
                        when {
                            !r.confident -> { blank++; line.append("$key=blank  ") }
                            r.value == want -> {
                                correct++; if (heldOut) heldOutCorrect++; line.append("$key=${r.value}  ")
                            }
                            else -> { wrong += "$file $key=${r.value} (want $want)"; line.append("$key=${r.value} WRONG(want $want)  ") }
                        }
                        if (heldOut) heldOutTotal++
                    }
                }
                else -> line.append("correctly not recognised ($result)")
            }
            Log.i(TAG, line.toString())
        }
        Log.i(TAG, "fields: $correct correct, $blank blank, ${wrong.size} wrong; held-out $heldOutCorrect/$heldOutTotal; " +
            "missed=$missed falsePositives=$falsePositives")

        assertEquals("results screens not recognised", 0, missed)
        assertEquals("non-results images recognised", 0, falsePositives)
        assertTrue("OCR filled wrong numbers: $wrong", wrong.isEmpty())
        assertTrue("held-out accuracy too low: $heldOutCorrect/$heldOutTotal", heldOutCorrect >= 0.85 * heldOutTotal)
    }

    companion object {
        private const val TAG = "OcrSamples"
    }
}
