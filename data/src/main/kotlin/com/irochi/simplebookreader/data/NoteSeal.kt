package com.irochi.simplebookreader.data

import android.util.Base64
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Makes text unreadable without a book's password and readable again with it. A book that keeps
 * its password has its annotations stored this way, so that they are protected as the book is.
 * The key is worked out from the password the first time it is needed, which takes a moment, so
 * neither [seal] nor [open] is for the main thread.
 */
internal class NoteSeal(private val password: String, private val salt: String, private val rounds: Int = ROUNDS) {
    private val key: SecretKey by lazy {
        val spec = PBEKeySpec(password.toCharArray(), salt.toByteArray(), rounds, KEY_BITS)
        SecretKeySpec(SecretKeyFactory.getInstance(KEY_MAKER).generateSecret(spec).encoded, "AES")
    }

    fun seal(text: String): String {
        val nonce = ByteArray(NONCE_BYTES).also(SecureRandom()::nextBytes)
        val cipher = Cipher.getInstance(CIPHER)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, nonce))
        return MARK + Base64.encodeToString(nonce + cipher.doFinal(text.toByteArray()), Base64.NO_WRAP)
    }

    /** The text that was sealed. Null when it was sealed with another password, or is damaged. */
    fun open(sealed: String): String? = try {
        val bytes = Base64.decode(sealed.removePrefix(MARK), Base64.NO_WRAP)
        val nonce = GCMParameterSpec(TAG_BITS, bytes, 0, NONCE_BYTES)
        val cipher = Cipher.getInstance(CIPHER).apply { init(Cipher.DECRYPT_MODE, key, nonce) }
        String(cipher.doFinal(bytes, NONCE_BYTES, bytes.size - NONCE_BYTES))
    } catch (expectedWithAnotherPassword: GeneralSecurityException) {
        null
    } catch (expectedOfDamagedText: IllegalArgumentException) {
        null
    }

    companion object {
        /** What sealed text begins with. No annotation written openly begins so. */
        private const val MARK = "S|"
        private const val CIPHER = "AES/GCM/NoPadding"
        private const val KEY_MAKER = "PBKDF2WithHmacSHA256"
        private const val KEY_BITS = 256
        private const val TAG_BITS = 128
        private const val NONCE_BYTES = 12

        /** How many times the password is stirred into the key, to make guessing passwords slow. */
        const val ROUNDS = 600_000

        fun isSealed(stored: String): Boolean = stored.startsWith(MARK)
    }
}

/** The seal of each protected book. The one made last is kept, since making one takes a moment. */
internal class NoteSeals(private val rounds: Int = NoteSeal.ROUNDS) {
    private var last: Made? = null

    @Synchronized
    fun of(book: String, password: String): NoteSeal {
        val made = last?.takeIf { it.book == book && it.password == password } ?: Made(book, password, rounds)
        last = made
        return made.seal
    }

    private class Made(val book: String, val password: String, rounds: Int) {
        val seal = NoteSeal(password, SALT + book, rounds)
    }

    private companion object {
        const val SALT = "notes:"
    }
}
