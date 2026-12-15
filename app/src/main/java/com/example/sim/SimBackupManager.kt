package com.example.sim

import com.example.data.local.DeliveryStatus
import com.example.data.local.PacketType
import com.example.data.local.PeerContactEntity
import com.example.data.local.SimMessageEntity
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class BackupPeerRecord(
    val phoneNumber: String,
    val displayName: String,
    val deviceAlias: String = "",
    val groupTag: String = "Nearby Peer",
    val preferredSimSlot: Int = -1,
    val isPinned: Boolean = false,
    val isE2eeEnabled: Boolean = false,
    val sharedSecretBase64: String = "",
    val keyFingerprint: String = "",
    val lastMessagePreview: String = "",
    val lastActiveAt: Long = 0L
)

data class BackupMessageRecord(
    val peerNumber: String,
    val body: String,
    val packetType: String,
    val isIncoming: Boolean,
    val deliveryStatus: String,
    val simSlot: Int,
    val isEncrypted: Boolean = false,
    val wireCiphertext: String = "",
    val timestamp: Long
)

data class BackupPayload(
    val schemaVersion: Int = 1,
    val exportedAt: Long,
    val scopeLabel: String,
    val messageCount: Int,
    val peerCount: Int,
    val contacts: List<BackupPeerRecord>,
    val messages: List<BackupMessageRecord>
)

data class EncryptedBackupEnvelope(
    val format: String = FORMAT_ID,
    val version: Int = 1,
    val cipher: String = "AES-256-GCM",
    val kdf: String = "PBKDF2-HMAC-SHA256",
    val iterations: Int = DEFAULT_ITERATIONS,
    val saltBase64: String,
    val ivBase64: String,
    val createdAt: Long,
    val recordHintCount: Int,
    val ciphertextBase64: String
) {
    companion object {
        const val FORMAT_ID = "SIMTALK_E2EE_BACKUP"
        const val DEFAULT_ITERATIONS = 100_000
    }
}

data class BackupExportSummary(
    val fileName: String,
    val messageCount: Int,
    val peerCount: Int,
    val byteSize: Int,
    val fingerprint: String
)

data class BackupRestoreSummary(
    val restoredMessages: Int,
    val restoredPeers: Int,
    val exportedAt: Long,
    val scopeLabel: String
)

object SimBackupManager {
    private const val AES_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val AAD_TAG = "SIMTALK-BACKUP-V1"

    private val secureRandom = SecureRandom()

    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private val payloadAdapter by lazy { moshi.adapter(BackupPayload::class.java) }
    private val envelopeAdapter by lazy { moshi.adapter(EncryptedBackupEnvelope::class.java) }

    fun createEncryptedBackupJson(
        contacts: List<PeerContactEntity>,
        messages: List<SimMessageEntity>,
        password: String,
        scopeLabel: String = "ALL",
        iterations: Int = EncryptedBackupEnvelope.DEFAULT_ITERATIONS
    ): Result<Pair<String, BackupExportSummary>> = runCatching {
        val cleanPassword = password.trim()
        require(cleanPassword.length >= 6) { "Backup password must be at least 6 characters" }
        require(messages.isNotEmpty() || contacts.isNotEmpty()) {
            "No offline message logs or peers available to export"
        }

        val now = System.currentTimeMillis()
        val payload = BackupPayload(
            exportedAt = now,
            scopeLabel = scopeLabel,
            messageCount = messages.size,
            peerCount = contacts.size,
            contacts = contacts.map { c ->
                BackupPeerRecord(
                    phoneNumber = c.phoneNumber,
                    displayName = c.displayName,
                    deviceAlias = c.deviceAlias,
                    groupTag = c.groupTag,
                    preferredSimSlot = c.preferredSimSlot,
                    isPinned = c.isPinned,
                    isE2eeEnabled = c.isE2eeEnabled,
                    sharedSecretBase64 = c.sharedSecretBase64,
                    keyFingerprint = c.keyFingerprint,
                    lastMessagePreview = c.lastMessagePreview,
                    lastActiveAt = c.lastActiveAt
                )
            },
            messages = messages.map { m ->
                BackupMessageRecord(
                    peerNumber = m.peerNumber,
                    body = m.body,
                    packetType = m.packetType.name,
                    isIncoming = m.isIncoming,
                    deliveryStatus = m.deliveryStatus.name,
                    simSlot = m.simSlot,
                    isEncrypted = m.isEncrypted,
                    wireCiphertext = m.wireCiphertext,
                    timestamp = m.timestamp
                )
            }
        )

        val plainJson = payloadAdapter.toJson(payload)
        val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { secureRandom.nextBytes(it) }
        val derivedKey = pbkdf2HmacSha256(cleanPassword.toCharArray(), salt, iterations, 32)

        val cipher = Cipher.getInstance(AES_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(derivedKey, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD(AAD_TAG.toByteArray(Charsets.UTF_8))
        val cipherBytes = cipher.doFinal(plainJson.toByteArray(Charsets.UTF_8))

        val envelope = EncryptedBackupEnvelope(
            iterations = iterations,
            saltBase64 = SimCryptoEngine.encodeBase64(salt),
            ivBase64 = SimCryptoEngine.encodeBase64(iv),
            createdAt = now,
            recordHintCount = messages.size,
            ciphertextBase64 = SimCryptoEngine.encodeBase64(cipherBytes)
        )

        val envelopeJson = envelopeAdapter.indent("  ").toJson(envelope)
        val fp = SimCryptoEngine.computeFingerprint(SimCryptoEngine.encodeBase64(derivedKey))
        val summary = BackupExportSummary(
            fileName = "",
            messageCount = messages.size,
            peerCount = contacts.size,
            byteSize = envelopeJson.toByteArray(Charsets.UTF_8).size,
            fingerprint = fp
        )
        envelopeJson to summary
    }

    fun decryptBackupJson(
        envelopeJson: String,
        password: String
    ): Result<BackupPayload> = runCatching {
        val cleanPassword = password.trim()
        require(cleanPassword.isNotEmpty()) { "Enter the backup decryption password" }

        val envelope = envelopeAdapter.fromJson(envelopeJson)
            ?: throw IllegalArgumentException("Invalid backup file structure")
        require(envelope.format == EncryptedBackupEnvelope.FORMAT_ID) {
            "Unrecognized SimTalk backup format"
        }
        require(envelope.iterations in 1_000..1_000_000) {
            "Unsupported backup KDF iteration count"
        }

        val salt = SimCryptoEngine.decodeBase64(envelope.saltBase64)
        val iv = SimCryptoEngine.decodeBase64(envelope.ivBase64)
        val cipherBytes = SimCryptoEngine.decodeBase64(envelope.ciphertextBase64)
        require(salt.size >= 8 && iv.size == IV_BYTES && cipherBytes.isNotEmpty()) {
            "Corrupted backup cryptographic header"
        }

        val derivedKey = pbkdf2HmacSha256(
            password = cleanPassword.toCharArray(),
            salt = salt,
            iterations = envelope.iterations,
            keyBytes = 32
        )

        val cipher = Cipher.getInstance(AES_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(derivedKey, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD(AAD_TAG.toByteArray(Charsets.UTF_8))

        val plainBytes = try {
            cipher.doFinal(cipherBytes)
        } catch (e: Exception) {
            throw SecurityException("Incorrect backup password or tampered backup file", e)
        }

        payloadAdapter.fromJson(String(plainBytes, Charsets.UTF_8))
            ?: throw IllegalArgumentException("Corrupted decrypted backup payload")
    }

    fun inspectBackupHeader(envelopeJson: String): EncryptedBackupEnvelope? =
        runCatching {
            val env = envelopeAdapter.fromJson(envelopeJson)
            if (env != null && env.format == EncryptedBackupEnvelope.FORMAT_ID) env else null
        }.getOrNull()

    fun BackupPeerRecord.toEntity(): PeerContactEntity = PeerContactEntity(
        phoneNumber = phoneNumber,
        displayName = displayName,
        deviceAlias = deviceAlias,
        groupTag = groupTag,
        preferredSimSlot = preferredSimSlot,
        isPinned = isPinned,
        isE2eeEnabled = isE2eeEnabled,
        sharedSecretBase64 = sharedSecretBase64,
        keyFingerprint = keyFingerprint,
        lastMessagePreview = lastMessagePreview,
        lastActiveAt = lastActiveAt,
        unreadCount = 0
    )

    fun BackupMessageRecord.toEntity(): SimMessageEntity = SimMessageEntity(
        id = 0L,
        peerNumber = peerNumber,
        body = body,
        packetType = runCatching { PacketType.valueOf(packetType) }.getOrDefault(PacketType.MSG),
        isIncoming = isIncoming,
        deliveryStatus = runCatching { DeliveryStatus.valueOf(deliveryStatus) }.getOrDefault(DeliveryStatus.RECEIVED),
        simSlot = simSlot,
        isEncrypted = isEncrypted,
        wireCiphertext = wireCiphertext,
        timestamp = timestamp
    )

    /**
     * Pure RFC 2898 PBKDF2-HMAC-SHA256 implementation using HmacSHA256 (API 1+)
     * so 256-bit key derivation works identically on API 24-36 and JVM unit tests.
     */
    internal fun pbkdf2HmacSha256(
        password: CharArray,
        salt: ByteArray,
        iterations: Int,
        keyBytes: Int
    ): ByteArray {
        val passBytes = String(password).toByteArray(Charsets.UTF_8)
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(passBytes, "HmacSHA256"))
        val hLen = mac.macLength
        val blocks = (keyBytes + hLen - 1) / hLen
        val output = ByteArray(blocks * hLen)

        for (blockIndex in 1..blocks) {
            val blockInput = ByteArray(salt.size + 4)
            System.arraycopy(salt, 0, blockInput, 0, salt.size)
            ByteBuffer.wrap(blockInput, salt.size, 4).putInt(blockIndex)

            var u = mac.doFinal(blockInput)
            val t = u.copyOf()
            for (iter in 2..iterations) {
                u = mac.doFinal(u)
                for (j in t.indices) {
                    t[j] = (t[j].toInt() xor u[j].toInt()).toByte()
                }
            }
            System.arraycopy(t, 0, output, (blockIndex - 1) * hLen, hLen)
        }
        return output.copyOf(keyBytes)
    }
}
