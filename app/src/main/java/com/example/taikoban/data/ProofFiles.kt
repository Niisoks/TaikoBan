package com.example.taikoban.data

import android.content.Context
import java.io.File

/**
 * The proof photos on this device, one file per score, until they've been sent (then they're deleted).
 * App-private storage, so no other app can read them.
 */
class ProofFiles(private val dir: File) {

    constructor(context: Context) : this(File(context.applicationContext.filesDir, "proofs${DataSpace.suffix}"))

    /** Writes [bytes] for [scoreId] and returns where. */
    fun save(scoreId: String, bytes: ByteArray): String {
        dir.mkdirs()
        val file = File(dir, "$scoreId.webp")
        file.writeBytes(bytes)
        return file.absolutePath
    }

    /** Null if the file is gone (or isn't one of ours). */
    fun read(path: String): ByteArray? = owned(path)?.takeIf { it.isFile }?.readBytes()

    fun delete(path: String) {
        owned(path)?.delete()
    }

    private fun owned(path: String): File? {
        val file = File(path).canonicalFile
        return file.takeIf { it.parentFile == dir.canonicalFile }
    }
}

/** Takes a pending photo back. */
fun interface ProofWithdrawer {
    /** True once the photo is gone and the score is unverified. False if it couldn't be done (offline, say): try again. */
    suspend fun withdraw(score: SavedScore): Boolean
}

/** Withdraws pending photos: from the server if it has the score, and from this device. */
class ProofRepository(
    private val dao: ScoreDao,
    private val files: ProofFiles,
    private val sync: SyncRepository,
    /** Called after a photo was taken back, so the server and this device settle with a sync. */
    private val onChanged: () -> Unit = {},
) : ProofWithdrawer {
    override suspend fun withdraw(score: SavedScore): Boolean {
        if (score.synced && !sync.withdrawRemote(score.id)) return false
        dao.withdrawProof(score.id)
        score.proofPath?.let(files::delete)
        onChanged()
        return true
    }
}
