package com.example.taikoban.data

import android.content.Context
import android.util.Base64
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import java.security.MessageDigest
import java.security.SecureRandom

/** A Google ID token and the raw nonce it was issued for (Supabase checks one against the other). */
class GoogleIdToken(val idToken: String, val nonce: String)

/** Thrown when the player closed Google's account picker; not an error worth showing. */
class SignInCancelledException : Exception("Sign-in cancelled")

/**
 * Thrown when Google offered no account to pick. Usually there's no Google account on the phone, but
 * Play services also says this when the app's OAuth setup doesn't match or it doesn't understand the request.
 */
class NoGoogleAccountException : Exception("Google offered no account")

/** Google's account picker through Credential Manager. [webClientId] is the Web OAuth client's id. */
class GoogleSignIn(private val webClientId: String) {

    /** Shows the picker. [context] must be an Activity. */
    suspend fun pick(context: Context): GoogleIdToken {
        require(webClientId.endsWith(".apps.googleusercontent.com")) { "Google sign-in isn't set up in this build" }
        val nonce = newNonce()
        // GetGoogleIdOption rather than GetSignInWithGoogleOption: older Play services (e.g. 23.18 on the
        // emulator) can't parse the newer option and answer "no credentials" even with an account.
        val option = GetGoogleIdOption.Builder()
            .setServerClientId(webClientId)
            .setFilterByAuthorizedAccounts(false) // every account on the phone, not only ones used here before
            .setAutoSelectEnabled(false) // always let the player choose
            .setNonce(sha256Hex(nonce)) // Google signs the hash into the token; Supabase gets the raw value
            .build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        val credential = try {
            CredentialManager.create(context).getCredential(context, request).credential
        } catch (e: GetCredentialCancellationException) {
            throw SignInCancelledException()
        } catch (e: NoCredentialException) {
            throw NoGoogleAccountException()
        }
        if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            return GoogleIdToken(GoogleIdTokenCredential.createFrom(credential.data).idToken, nonce)
        }
        throw BackendException("Google didn't return an ID token")
    }
}

/** A fresh random nonce: 32 bytes from a secure random source, base64url without padding. */
internal fun newNonce(): String {
    val bytes = ByteArray(32).also(SecureRandom()::nextBytes)
    return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
}

/** Lowercase hex SHA-256, the form Google and Supabase compare nonces in. */
internal fun sha256Hex(text: String): String =
    MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
