package com.example.taikoban

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.Properties

/**
 * Nothing private may reach git or the app. The Supabase secret key bypasses every access rule, so it
 * lives only in local.properties (gitignored) and must never be built in or committed.
 */
class NoSecretsTest {
    // Split so this file doesn't trip its own check.
    private val secretPrefix = "sb_" + "secret_"
    /** A real key: the prefix and a long random part (the prefix alone appears in guards like this one). */
    private val secretKey = Regex(secretPrefix + "[A-Za-z0-9_-]{20,}")
    /** A JWT carrying the old-style service role. */
    private val serviceRoleJwt = Regex("eyJ[A-Za-z0-9_-]{10,}\\.[A-Za-z0-9_-]*c2VydmljZV9yb2xl[A-Za-z0-9_-]*\\.")

    // Unit tests run from the app module.
    private val root = File("..").canonicalFile

    private val secretValue: String? = File(root, "local.properties").takeIf { it.exists() }?.let { file ->
        Properties().apply { file.inputStream().use { load(it) } }.getProperty("SUPABASE_SECRET_KEY")?.trim()
    }?.takeIf { it.isNotEmpty() }

    @Test
    fun theAppOnlyHasThePublishableKey() {
        val built = BuildConfig::class.java.fields.mapNotNull { it.get(null) as? String }
        for (value in built) {
            assertFalse("A secret key is in BuildConfig", value.startsWith(secretPrefix))
            assertFalse("The secret key is in BuildConfig", secretValue != null && value.contains(secretValue))
        }
    }

    @Test
    fun noTrackedFileHoldsASecret() {
        val tracked = try {
            ProcessBuilder("git", "ls-files").directory(root).redirectErrorStream(true).start()
                .inputStream.bufferedReader().readLines()
        } catch (e: Exception) {
            emptyList()
        }
        assumeTrue("git isn't available", tracked.isNotEmpty())

        val leaks = tracked.mapNotNull { path ->
            val file = File(root, path)
            if (!file.isFile || file.length() > 2_000_000) return@mapNotNull null
            val text = file.readBytes().toString(Charsets.ISO_8859_1) // binary-safe, enough for ASCII keys
            when {
                secretKey.containsMatchIn(text) -> "$path: looks like a secret key"
                secretValue != null && text.contains(secretValue) -> "$path: the secret key"
                serviceRoleJwt.containsMatchIn(text) -> "$path: a service role token"
                else -> null
            }
        }
        assertEquals(emptyList<String>(), leaks)
    }
}
