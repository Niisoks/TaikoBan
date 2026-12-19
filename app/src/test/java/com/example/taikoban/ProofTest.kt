package com.example.taikoban

import com.example.taikoban.data.AuthRepository
import com.example.taikoban.data.AuthSession
import com.example.taikoban.data.OfflineOnly
import com.example.taikoban.data.ProfileSync
import com.example.taikoban.data.ProofFiles
import com.example.taikoban.data.SavedScore
import com.example.taikoban.data.SessionStore
import com.example.taikoban.data.SupabaseApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import com.example.taikoban.objects.DifficultyLevel
import com.example.taikoban.objects.PassStatus
import com.example.taikoban.objects.PeripheralType
import com.example.taikoban.objects.Score
import com.example.taikoban.objects.Verification
import com.example.taikoban.ocr.OcrResult
import com.example.taikoban.ocr.ProofPhoto
import com.example.taikoban.viewModels.LocalScoreBoardViewModel
import com.example.taikoban.viewModels.SubmitScoreViewModel
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ProofTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val score = Score(500, 20, 0, 900000, 500, 3, 1f, PassStatus.FULL_COMBO, DifficultyLevel.EXTREME)

    @Test
    fun aPhotoIsSavedReadAndDeleted() {
        val files = ProofFiles(folder.newFolder("proofs"))
        val path = files.save("s1", byteArrayOf(1, 2, 3))
        assertArrayEquals(byteArrayOf(1, 2, 3), files.read(path))
        files.delete(path)
        assertNull(files.read(path))
    }

    @Test
    fun onlyFilesInItsOwnFolderAreTouched() {
        val files = ProofFiles(folder.newFolder("proofs"))
        val outside = folder.newFile("secret.txt").apply { writeText("x") }
        assertNull(files.read(outside.absolutePath))
        files.delete(outside.absolutePath)
        assertTrue(outside.exists())
        assertNull(files.read(File(folder.root, "proofs/../secret.txt").path))
    }

    @Test
    fun aScoreSignedOutKeepsNoPhoto() {
        // Offline account: the photo can't be sent, so nothing is kept and the score is just unverified.
        val vm = LocalScoreBoardViewModel()
        vm.useProofs(ProofFiles(folder.newFolder("proofs")), { true })
        vm.submitScore("gurenge", score, PeripheralType.DRUM, ProofPhoto(byteArrayOf(1)))
        assertEquals(0, folder.root.resolve("proofs").list()!!.size)
        assertTrue(vm.pendingScores.value.isEmpty())
    }

    @Test
    fun theProofIsSentByDefaultForARecognisedPhotoUnlessTurnedOff() {
        val form = SubmitScoreViewModel()
        val photo = ProofPhoto(byteArrayOf(1, 2))
        form.applyOcr(OcrResult.Recognised("nijiiro", "Nijiiro", 90, emptyMap(), proof = photo))
        assertNotNull(form.proof)
        // On for a new photo, until the player turns it off.
        assertEquals(photo, form.proofToSend)
        form.chooseSendProof(false)
        assertNull(form.proofToSend)
        // A new photo starts the choice again.
        form.applyOcr(OcrResult.Recognised("nijiiro", "Nijiiro", 90, emptyMap(), proof = photo))
        assertEquals(photo, form.proofToSend)
        // A photo with no usable proof, or a different photo that isn't recognised, has nothing to send.
        form.applyOcr(OcrResult.NotRecognised(3))
        assertNull(form.proof)
        assertFalse(form.sendProof)
        assertNull(form.proofToSend)
    }

    private class MemorySession(var session: AuthSession?) : SessionStore {
        override fun load() = session
        override fun save(session: AuthSession) {
            this.session = session
        }
        override fun clear() {
            session = null
        }
    }

    @Test
    fun aSignedInScoreWithAPhotoIsPendingUntilItsPhotoIsTakenBack() {
        OfflineOnly.enabled = false
        try {
            val api = SupabaseApi("https://example.invalid", "sb_publishable_test")
            val auth = AuthRepository(api, MemorySession(AuthSession("me", "access", "refresh", expiresAt = 1_000_000)), now = { 1_000L })
            val scope = CoroutineScope(Dispatchers.Unconfined)
            val vm = LocalScoreBoardViewModel()
            val withdrawn = mutableListOf<String>()
            vm.useProofs(ProofFiles(folder.newFolder("proofs")), { saved -> withdrawn += saved.id; true })
            vm.useAuth(auth, ProfileSync(api, auth), scope)

            vm.submitScore("gurenge", score, PeripheralType.DRUM, ProofPhoto(byteArrayOf(1, 2, 3)))

            val pending = vm.pendingScores.value.single()
            assertEquals(Verification.PENDING, pending.verification)
            assertArrayEquals(byteArrayOf(1, 2, 3), File(pending.proofPath!!).readBytes())
            vm.withdrawProof(pending, scope)
            assertEquals(listOf(pending.id), withdrawn)
            assertFalse(vm.withdrawFailed)

            // Without a photo it's an ordinary unverified score.
            vm.submitScore("gurenge", score, PeripheralType.DRUM)
            assertEquals(1, vm.pendingScores.value.size)
        } finally {
            OfflineOnly.enabled = true
        }
    }

    @Test
    fun aWithdrawThatCantBeDoneSaysSo() {
        val vm = LocalScoreBoardViewModel()
        vm.useProofs(ProofFiles(folder.newFolder("proofs")), { false })
        val saved = SavedScore("s1", "gurenge", score, PeripheralType.DRUM, 1, Verification.PENDING, synced = true)
        vm.withdrawProof(saved, CoroutineScope(Dispatchers.Unconfined))
        assertTrue(vm.withdrawFailed)
    }
}
