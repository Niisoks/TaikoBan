package com.example.taikoban

import android.graphics.BitmapFactory
import android.os.SystemClock
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import com.example.taikoban.ocr.OcrField
import com.example.taikoban.ocr.OcrResult
import com.example.taikoban.ocr.ScoreImageReader
import com.example.taikoban.viewModels.LocalScoreBoardViewModel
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
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        val reader = ScoreImageReader(target)
        // Writing the warped panels is slow, so only on request: -e dumpWarped true
        val dumpWarped = InstrumentationRegistry.getArguments().getString("dumpWarped") == "true"
        val proofSizes = mutableListOf<Int>()
        val proofMissing = mutableListOf<String>()
        val titles = expected.keys().asSequence()
            .mapNotNull { expected.getJSONObject(it).optJSONObject("screen")?.optString("title") }
            .filter { it.isNotEmpty() }
            .plus(LocalScoreBoardViewModel().scoreBoard.value.map { it.song.jpName })
            // -e withCatalogue true: the whole song catalogue as candidate titles, to see what a big list costs (time, blanks).
            .plus(if (InstrumentationRegistry.getArguments().getString("withCatalogue") == "true")
                com.example.taikoban.data.Catalogue.load(target.assets).songs.map { it.jpName }.filter { it.isNotBlank() } else emptyList())
            .toList().distinct()
        Log.i(TAG, "candidate titles: ${titles.size}")
        var screenCorrect = 0
        var screenBlank = 0
        var screenTotal = 0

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
            if (dumpWarped) reader.debugDumpFile = java.io.File(target.cacheDir, "warped_$file.png")
            val started = SystemClock.elapsedRealtime()
            val result = reader.read(bitmap, titles)
            val took = SystemClock.elapsedRealtime() - started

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
                    // The proof picture that would be uploaded: present, small, and a real image.
                    val proof = result.proof
                    if (proof == null) proofMissing += file else {
                        proofSizes += proof.bytes.size
                        if (android.graphics.BitmapFactory.decodeByteArray(proof.bytes, 0, proof.bytes.size) == null) proofMissing += file
                    }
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
                    val s = result.screen
                    val got = mapOf("crown" to s.crown?.name, "difficulty" to s.difficulty?.name, "gauge" to s.gauge,
                        "rank" to s.rank?.name, "bestDelta" to s.bestDelta, "title" to s.title)
                    val screen = exp.optJSONObject("screen") ?: JSONObject()
                    for (key in screen.keys()) {
                        val want = if (screen.isNull(key)) null else screen.get(key)
                        screenTotal++
                        when (val value = got[key]) {
                            want -> screenCorrect++
                            null -> { screenBlank++; line.append("$key=blank  ") }
                            else -> { wrong += "$file $key=$value (want $want)"; line.append("$key=$value WRONG(want $want)  ") }
                        }
                    }
                }
                else -> line.append("correctly not recognised ($result)")
            }
            Log.i(TAG, "$line ${took}ms")
        }
        Log.i(TAG, "proof pictures: ${proofSizes.size}, largest ${proofSizes.maxOrNull()} bytes, average ${proofSizes.average().toInt()}")
        assertTrue("no usable proof picture for: $proofMissing", proofMissing.isEmpty())
        Log.i(TAG, "screen: $screenCorrect correct, $screenBlank blank, of $screenTotal")
        Log.i(TAG, "fields: $correct correct, $blank blank, ${wrong.size} wrong; held-out $heldOutCorrect/$heldOutTotal; " +
            "missed=$missed falsePositives=$falsePositives")

        assertEquals("results screens not recognised", 0, missed)
        assertEquals("non-results images recognised", 0, falsePositives)
        assertTrue("OCR filled wrong values: $wrong", wrong.isEmpty())
        assertTrue("screen accuracy too low: $screenCorrect/$screenTotal", screenCorrect >= 0.85 * screenTotal)
        assertTrue("held-out accuracy too low: $heldOutCorrect/$heldOutTotal", heldOutCorrect >= 0.85 * heldOutTotal)
    }

    companion object {
        private const val TAG = "OcrSamples"
    }
}
