package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SimTalkDao {

    @Query("SELECT * FROM peer_contacts ORDER BY isPinned DESC, lastActiveAt DESC")
    fun observeContacts(): Flow<List<PeerContactEntity>>

    @Query("SELECT * FROM peer_contacts WHERE phoneNumber = :phoneNumber LIMIT 1")
    suspend fun getContact(phoneNumber: String): PeerContactEntity?

    @Query("SELECT * FROM peer_contacts")
    suspend fun getAllContactsOnce(): List<PeerContactEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertContact(contact: PeerContactEntity)

    @Query("DELETE FROM peer_contacts WHERE phoneNumber = :phoneNumber")
    suspend fun deleteContact(phoneNumber: String)

    @Query("UPDATE peer_contacts SET unreadCount = 0 WHERE phoneNumber = :phoneNumber")
    suspend fun clearUnread(phoneNumber: String)

    @Query("UPDATE peer_contacts SET isPinned = :pinned WHERE phoneNumber = :phoneNumber")
    suspend fun setPinned(phoneNumber: String, pinned: Boolean)

    @Query(
        "UPDATE peer_contacts SET isE2eeEnabled = :enabled, sharedSecretBase64 = :secretBase64, keyFingerprint = :fingerprint WHERE phoneNumber = :phoneNumber"
    )
    suspend fun updatePeerSecurity(
        phoneNumber: String,
        enabled: Boolean,
        secretBase64: String,
        fingerprint: String
    )

    @Query("SELECT * FROM sim_messages WHERE peerNumber = :peerNumber ORDER BY timestamp ASC")
    fun observeMessagesForPeer(peerNumber: String): Flow<List<SimMessageEntity>>

    @Query("SELECT * FROM sim_messages ORDER BY timestamp ASC")
    suspend fun getAllMessagesOnce(): List<SimMessageEntity>

    @Query("SELECT * FROM sim_messages WHERE peerNumber = :peerNumber ORDER BY timestamp ASC")
    suspend fun getMessagesForPeerOnce(peerNumber: String): List<SimMessageEntity>

    @Query("SELECT * FROM sim_messages WHERE packetType = 'PTT' ORDER BY timestamp DESC LIMIT 25")
    fun observeRecentPttMessages(): Flow<List<SimMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: SimMessageEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessages(messages: List<SimMessageEntity>)

    @Query("UPDATE sim_messages SET deliveryStatus = :status WHERE id = :id")
    suspend fun updateMessageStatus(id: Long, status: DeliveryStatus)

    @Query("UPDATE sim_messages SET peerNumber = :newNumber WHERE peerNumber = :oldNumber")
    suspend fun reassignMessagesPeer(oldNumber: String, newNumber: String)

    @Query("DELETE FROM sim_messages WHERE peerNumber = :peerNumber")
    suspend fun deleteMessagesForPeer(peerNumber: String)

    @Query("SELECT * FROM sim_call_logs ORDER BY timestamp DESC LIMIT 100")
    fun observeCallLogs(): Flow<List<SimCallLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCallLog(log: SimCallLogEntity): Long

    @Query("UPDATE sim_call_logs SET durationSeconds = :durationSeconds WHERE id = :id")
    suspend fun updateCallDuration(id: Long, durationSeconds: Long)

    @Query("UPDATE sim_call_logs SET peerNumber = :newNumber, peerName = :newName WHERE peerNumber = :oldNumber")
    suspend fun reassignCallLogsPeer(oldNumber: String, newNumber: String, newName: String)

    @Query("DELETE FROM sim_call_logs WHERE id = :id")
    suspend fun deleteCallLog(id: Long)

    @Query("DELETE FROM sim_call_logs")
    suspend fun clearCallLogs()
}
