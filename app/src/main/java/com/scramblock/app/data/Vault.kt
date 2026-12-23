package com.scramblock.app.data

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec

/**
 * Keeps the lock password.
 * - A salted PBKDF2 hash checks typed passwords.
 * - A copy encrypted with a key that never leaves the Android Keystore lets the unlock
 *   puzzle scramble the real characters.
 */
object Vault {
    private const val PREFS = "vault"
    private const val ALIAS = "scramblock_password_key"
    private const val ITERATIONS = 60_000
    private lateinit var prefs: SharedPreferences

    const val MIN_LENGTH = 3
    const val MAX_LENGTH = 14

    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    }

    val isSet: Boolean get() = prefs.contains("hash")

    /** Returns null if the password is acceptable, or a reason it is not. */
    fun validate(p: String): String? = when {
        p.length < MIN_LENGTH -> "Use at least $MIN_LENGTH characters."
        p.length > MAX_LENGTH -> "Use at most $MAX_LENGTH characters."
        !p.all { it.isLetterOrDigit() && it.code < 128 } -> "Use only letters A to Z and digits 0 to 9."
        !p.any { it.isLetter() } || !p.any { it.isDigit() } -> "Mix letters and digits."
        else -> null
    }

    fun setPassword(p: String) {
        require(validate(p) == null)
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = pbkdf2(p, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val enc = cipher.doFinal(p.toByteArray(Charsets.UTF_8))
        prefs.edit()
            .putString("salt", b64(salt)).putString("hash", b64(hash))
            .putString("enc", b64(enc)).putString("iv", b64(cipher.iv))
            .commit()
    }

    fun verify(p: String): Boolean {
        val salt = prefs.getString("salt", null)?.let(::unb64) ?: return false
        val hash = prefs.getString("hash", null)?.let(::unb64) ?: return false
        return MessageDigest.isEqual(hash, pbkdf2(p, salt))
    }

    /** The real password, only for building the scramble puzzle. Never shown or stored elsewhere. */
    fun reveal(): String? = try {
        val enc = unb64(prefs.getString("enc", null) ?: return null)
        val iv = unb64(prefs.getString("iv", null) ?: return null)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
        String(cipher.doFinal(enc), Charsets.UTF_8)
    } catch (_: Exception) { null }

    private fun pbkdf2(p: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(p.toCharArray(), salt, ITERATIONS, 256)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    }

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    private fun b64(b: ByteArray) = Base64.encodeToString(b, Base64.NO_WRAP)
    private fun unb64(s: String) = Base64.decode(s, Base64.NO_WRAP)
}
