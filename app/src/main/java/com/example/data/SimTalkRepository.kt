package com.example.data

import com.example.data.local.CallDirection
import com.example.data.local.DeliveryStatus
import com.example.data.local.PacketType
import com.example.data.local.PeerContactEntity
import com.example.data.local.SimCallLogEntity
import com.example.data.local.SimMessageEntity
import com.example.data.local.SimTalkDao
import com.example.sim.BackupExportSummary
import com.example.sim.BackupRestoreSummary
import com.example.sim.SimBackupManager
import com.example.sim.SimBackupManager.toEntity
import kotlinx.coroutines.flow.Flow

object PhoneNumberNormalizer {
    fun clean(raw: String): String {
        val trimmed = raw.trim()
        val hasPlus = trimmed.startsWith("+")
        val digits = trimmed.filter { it.isDigit() }
        return if (hasPlus && digits.isNotEmpty()) "+$digits" else digits
    }

    fun matchKey(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        return if (digits.length > 10) digits.takeLast(10) else digits
    }

    fun areEquivalent(a: String, b: String): Boolean {
        val keyA = matchKey(a)
        val keyB = matchKey(b)
        return keyA.isNotEmpty() && keyA == keyB
    }
}

class SimTalkRepository(private val dao: SimTalkDao) {

    val contacts: Flow<List<PeerContactEntity>> = dao.observeContacts()
    val callLogs: Flow<List<SimCallLogEntity>> = dao.observeCallLogs()
    val recentPttMessages: Flow<List<SimMessageEntity>> = dao.observeRecentPttMessages()

    fun observeMessages(peerNumber: String): Flow<List<SimMessageEntity>> =
        dao.observeMessagesForPeer(peerNumber)

    suspend fun resolveCanonicalPeerNumber(incomingNumber: String): String {
        val cleaned = PhoneNumberNormalizer.clean(incomingNumber)
        val contacts = dao.getAllContactsOnce()
        val matched = contacts.firstOrNull { PhoneNumberNormalizer.areEquivalent(it.phoneNumber, cleaned) }
        return matched?.phoneNumber ?: cleaned
    }

    suspend fun upsertContact(
        phoneNumber: String,
        displayName: String,
        deviceAlias: String = "",
        groupTag: String = "Nearby Peer",
        preferredSimSlot: Int = -1,
        originalPhoneNumber: String? = null
    ): PeerContactEntity {
        val cleaned = PhoneNumberNormalizer.clean(phoneNumber)
        val trimmedName = displayName.trim()
        val trimmedAlias = deviceAlias.trim()
        val resolvedGroup = groupTag.ifBlank { "Nearby Peer" }

        if (!originalPhoneNumber.isNullOrBlank() && originalPhoneNumber != cleaned) {
            val oldEntity = dao.getContact(originalPhoneNumber)
            val finalName = trimmedName.ifBlank { oldEntity?.displayName ?: cleaned }
            val migrated = (oldEntity ?: PeerContactEntity(
                phoneNumber = cleaned,
                displayName = finalName
            )).copy(
                phoneNumber = cleaned,
                displayName = finalName,
                deviceAlias = trimmedAlias,
                groupTag = resolvedGroup,
                preferredSimSlot = preferredSimSlot
            )
            dao.upsertContact(migrated)
            dao.reassignMessagesPeer(originalPhoneNumber, cleaned)
            dao.reassignCallLogsPeer(originalPhoneNumber, cleaned, finalName)
            dao.deleteContact(originalPhoneNumber)
            return migrated
        }

        val canonical = resolveCanonicalPeerNumber(cleaned)
        val existing = dao.getContact(canonical)
        val entity = existing?.copy(
            displayName = trimmedName.ifBlank { existing.displayName },
            deviceAlias = trimmedAlias,
            groupTag = resolvedGroup,
            preferredSimSlot = preferredSimSlot
        ) ?: PeerContactEntity(
            phoneNumber = canonical,
            displayName = trimmedName.ifBlank { canonical },
            deviceAlias = trimmedAlias,
            groupTag = resolvedGroup,
            preferredSimSlot = preferredSimSlot
        )
        dao.upsertContact(entity)
        return entity
    }

    suspend fun togglePinContact(phoneNumber: String, pinned: Boolean) {
        dao.setPinned(phoneNumber, pinned)
    }

    suspend fun getPeer(phoneNumber: String): PeerContactEntity? {
        val canonical = resolveCanonicalPeerNumber(phoneNumber)
        return dao.getContact(canonical)
    }

    suspend fun updatePeerSecurity(
        phoneNumber: String,
        enabled: Boolean,
        secretBase64: String,
        fingerprint: String
    ) {
        val canonical = resolveCanonicalPeerNumber(phoneNumber)
        if (dao.getContact(canonical) == null) {
            dao.upsertContact(
                PeerContactEntity(
                    phoneNumber = canonical,
                    displayName = canonical,
                    isE2eeEnabled = enabled,
                    sharedSecretBase64 = secretBase64,
                    keyFingerprint = fingerprint
                )
            )
        } else {
            dao.updatePeerSecurity(canonical, enabled, secretBase64, fingerprint)
        }
    }

    suspend fun deleteContact(phoneNumber: String) {
        dao.deleteMessagesForPeer(phoneNumber)
        dao.deleteContact(phoneNumber)
    }

    suspend fun clearUnread(phoneNumber: String) {
        dao.clearUnread(phoneNumber)
    }

    suspend fun recordMessage(
        peerNumber: String,
        body: String,
        packetType: PacketType,
        isIncoming: Boolean,
        status: DeliveryStatus,
        simSlot: Int,
        isEncrypted: Boolean = false,
        wireCiphertext: String = "",
        autoCreateContact: Boolean = true
    ): Long {
        val canonical = resolveCanonicalPeerNumber(peerNumber)
        val now = System.currentTimeMillis()
        val id = dao.insertMessage(
            SimMessageEntity(
                peerNumber = canonical,
                body = body,
                packetType = packetType,
                isIncoming = isIncoming,
                deliveryStatus = status,
                simSlot = simSlot,
                isEncrypted = isEncrypted,
                wireCiphertext = wireCiphertext,
                timestamp = now
            )
        )
        val existing = dao.getContact(canonical)
        if (existing != null || autoCreateContact) {
            val lockPrefix = if (isEncrypted) "[E2EE] " else ""
            val preview = when (packetType) {
                PacketType.RING -> "Ring Alert"
                PacketType.PTT -> "${lockPrefix}PTT: $body"
                PacketType.MSG -> "$lockPrefix$body"
            }
            val updated = (existing ?: PeerContactEntity(
                phoneNumber = canonical,
                displayName = canonical
            )).copy(
                lastMessagePreview = preview,
                lastActiveAt = now,
                unreadCount = if (isIncoming) (existing?.unreadCount ?: 0) + 1 else 0
            )
            dao.upsertContact(updated)
        }
        return id
    }

    suspend fun updateMessageStatus(id: Long, status: DeliveryStatus) {
        dao.updateMessageStatus(id, status)
    }

    suspend fun recordCall(
        peerNumber: String,
        simSlot: Int,
        direction: CallDirection
    ): Long {
        val canonical = resolveCanonicalPeerNumber(peerNumber)
        val contact = dao.getContact(canonical)
        return dao.insertCallLog(
            SimCallLogEntity(
                peerNumber = canonical,
                peerName = contact?.displayName ?: canonical,
                simSlot = simSlot,
                direction = direction
            )
        )
    }

    suspend fun updateCallDuration(callId: Long, durationSeconds: Long) {
        dao.updateCallDuration(callId, durationSeconds)
    }

    suspend fun deleteCallLog(id: Long) {
        dao.deleteCallLog(id)
    }

    suspend fun clearCallLogs() {
        dao.clearCallLogs()
    }

    suspend fun buildEncryptedBackup(
        password: String,
        peerNumberFilter: String? = null
    ): Result<Pair<String, BackupExportSummary>> {
        val (contacts, messages, scope) = if (!peerNumberFilter.isNullOrBlank()) {
            val canonical = resolveCanonicalPeerNumber(peerNumberFilter)
            val contact = dao.getContact(canonical)
            val msgs = dao.getMessagesForPeerOnce(canonical)
            Triple(listOfNotNull(contact), msgs, canonical)
        } else {
            Triple(dao.getAllContactsOnce(), dao.getAllMessagesOnce(), "ALL")
        }
        return SimBackupManager.createEncryptedBackupJson(
            contacts = contacts,
            messages = messages,
            password = password,
            scopeLabel = scope
        )
    }

    suspend fun restoreEncryptedBackup(
        envelopeJson: String,
        password: String
    ): Result<BackupRestoreSummary> {
        val payloadResult = SimBackupManager.decryptBackupJson(envelopeJson, password)
        return payloadResult.map { payload ->
            var restoredPeers = 0
            payload.contacts.forEach { record ->
                val canonical = resolveCanonicalPeerNumber(record.phoneNumber)
                val existing = dao.getContact(canonical)
                val incoming = record.toEntity().copy(phoneNumber = canonical)
                if (existing == null) {
                    dao.upsertContact(incoming)
                    restoredPeers++
                } else {
                    val merged = existing.copy(
                        displayName = existing.displayName.ifBlank { incoming.displayName },
                        deviceAlias = existing.deviceAlias.ifBlank { incoming.deviceAlias },
                        isE2eeEnabled = existing.isE2eeEnabled || incoming.isE2eeEnabled,
                        sharedSecretBase64 = existing.sharedSecretBase64.ifBlank { incoming.sharedSecretBase64 },
                        keyFingerprint = existing.keyFingerprint.ifBlank { incoming.keyFingerprint }
                    )
                    dao.upsertContact(merged)
                }
            }

            val existingKeys = dao.getAllMessagesOnce()
                .mapTo(HashSet()) { Triple(it.peerNumber, it.timestamp, it.body) }
            val toInsert = payload.messages
                .map { msg ->
                    val canonical = resolveCanonicalPeerNumber(msg.peerNumber)
                    msg.toEntity().copy(peerNumber = canonical)
                }
                .filter { msg ->
                    existingKeys.add(Triple(msg.peerNumber, msg.timestamp, msg.body))
                }

            if (toInsert.isNotEmpty()) {
                dao.insertMessages(toInsert)
            }

            BackupRestoreSummary(
                restoredMessages = toInsert.size,
                restoredPeers = restoredPeers,
                exportedAt = payload.exportedAt,
                scopeLabel = payload.scopeLabel
            )
        }
    }
}
