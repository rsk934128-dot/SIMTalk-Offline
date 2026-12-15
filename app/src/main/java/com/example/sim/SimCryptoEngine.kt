package com.example.sim

import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class E2eeWireResult(
    val wirePayload: String,
    val ivHex: String,
    val cipherBase64: String,
    val fingerprint: String
)

object SimCryptoEngine {
    private const val AES_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val IV_LENGTH_BYTES = 12
    private const val GCM_TAG_BITS = 128
    private val secureRandom = SecureRandom()

    private const val BASE64_ALPHABET =
        "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

    fun encodeBase64(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        val out = StringBuilder(((bytes.size + 2) / 3) * 4)
        var i = 0
        while (i < bytes.size) {
            val b0 = bytes[i].toInt() and 0xFF
            val hasB1 = i + 1 < bytes.size
            val hasB2 = i + 2 < bytes.size
            val b1 = if (hasB1) bytes[i + 1].toInt() and 0xFF else 0
            val b2 = if (hasB2) bytes[i + 2].toInt() and 0xFF else 0

            val triple = (b0 shl 16) or (b1 shl 8) or b2
            out.append(BASE64_ALPHABET[(triple ushr 18) and 0x3F])
            out.append(BASE64_ALPHABET[(triple ushr 12) and 0x3F])
            if (hasB1) out.append(BASE64_ALPHABET[(triple ushr 6) and 0x3F])
            if (hasB2) out.append(BASE64_ALPHABET[triple and 0x3F])
            i += 3
        }
        return out.toString()
    }

    fun decodeBase64(encoded: String): ByteArray {
        val clean = encoded.filter { !it.isWhitespace() && it != '=' }
        if (clean.isEmpty()) return ByteArray(0)
        val out = ArrayList<Byte>((clean.length * 3) / 4)
        var buffer = 0
        var bitsCollected = 0
        for (ch in clean) {
            val val6 = when (ch) {
                in 'A'..'Z' -> ch - 'A'
                in 'a'..'z' -> ch - 'a' + 26
                in '0'..'9' -> ch - '0' + 52
                '+', '-' -> 62
                '/', '_' -> 63
                else -> throw IllegalArgumentException("Invalid Base64 character")
            }
            buffer = (buffer shl 6) or val6
            bitsCollected += 6
            if (bitsCollected >= 8) {
                bitsCollected -= 8
                out.add(((buffer ushr bitsCollected) and 0xFF).toByte())
            }
        }
        return out.toByteArray()
    }

    fun generateEcKeyPair(): KeyPair {
        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(ECGenParameterSpec("secp256r1"), secureRandom)
        return kpg.generateKeyPair()
    }

    fun encodePublicKeyBase64(keyPair: KeyPair): String =
        encodeBase64(keyPair.public.encoded)

    fun deriveEcdhSharedSecretBase64(localPrivateKey: PrivateKey, peerPublicBase64: String): String? {
        return runCatching {
            val peerBytes = decodeBase64(peerPublicBase64.trim())
            val keyFactory = KeyFactory.getInstance("EC")
            val peerPublic = keyFactory.generatePublic(X509EncodedKeySpec(peerBytes))
            val agreement = KeyAgreement.getInstance("ECDH")
            agreement.init(localPrivateKey)
            agreement.doPhase(peerPublic, true)
            val rawSecret = agreement.generateSecret()
            val digest = MessageDigest.getInstance("SHA-256").digest(rawSecret)
            encodeBase64(digest)
        }.getOrNull()
    }

    fun generateRandomSessionKeyBase64(): String {
        val bytes = ByteArray(32)
        secureRandom.nextBytes(bytes)
        return encodeBase64(bytes)
    }

    fun deriveKeyFromPassphraseBase64(passphrase: String, peerSalt: String = "simtalk-v1"): String {
        val input = "${passphrase.trim()}::$peerSalt".toByteArray(Charsets.UTF_8)
        val hash = MessageDigest.getInstance("SHA-256").digest(input)
        return encodeBase64(hash)
    }

    fun computeFingerprint(secretBase64: String): String {
        if (secretBase64.isBlank()) return "UNPAIRED"
        val hash = MessageDigest.getInstance("SHA-256")
            .digest(secretBase64.toByteArray(Charsets.UTF_8))
        return hash.take(4).joinToString("") { "%02X".format(it) }
            .chunked(4)
            .joinToString("-")
    }

    fun encryptText(plaintext: String, secretBase64: String): E2eeWireResult? {
        if (secretBase64.isBlank() || plaintext.isBlank()) return null
        return runCatching {
            val key = decodeAesKey(secretBase64)
            val iv = ByteArray(IV_LENGTH_BYTES).also { secureRandom.nextBytes(it) }
            val cipher = Cipher.getInstance(AES_TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            val cipherBytes = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))

            val combined = ByteArray(iv.size + cipherBytes.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(cipherBytes, 0, combined, iv.size, cipherBytes.size)

            val encoded = encodeBase64(combined)
            val ivHex = iv.joinToString("") { "%02x".format(it) }
            E2eeWireResult(
                wirePayload = encoded,
                ivHex = ivHex,
                cipherBase64 = encoded,
                fingerprint = computeFingerprint(secretBase64)
            )
        }.getOrNull()
    }

    fun decryptText(cipherBase64: String, secretBase64: String): String? {
        if (secretBase64.isBlank() || cipherBase64.isBlank()) return null
        return runCatching {
            val combined = decodeBase64(cipherBase64.trim())
            if (combined.size <= IV_LENGTH_BYTES) return null
            val iv = combined.copyOfRange(0, IV_LENGTH_BYTES)
            val cipherBytes = combined.copyOfRange(IV_LENGTH_BYTES, combined.size)

            val key = decodeAesKey(secretBase64)
            val cipher = Cipher.getInstance(AES_TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            val plainBytes = cipher.doFinal(cipherBytes)
            String(plainBytes, Charsets.UTF_8)
        }.getOrNull()
    }

    private fun decodeAesKey(secretBase64: String): SecretKey {
        val raw = decodeBase64(secretBase64.trim())
        val keyBytes = if (raw.size == 32) {
            raw
        } else {
            MessageDigest.getInstance("SHA-256").digest(raw)
        }
        return SecretKeySpec(keyBytes, "AES")
    }
}
