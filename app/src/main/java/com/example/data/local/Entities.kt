package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.TypeConverter

enum class PacketType {
    MSG,
    PTT,
    RING
}

enum class DeliveryStatus {
    SENDING,
    SENT,
    DELIVERED,
    FAILED,
    RECEIVED
}

enum class CallDirection {
    OUTGOING,
    INCOMING
}

@Entity(tableName = "peer_contacts")
data class PeerContactEntity(
    @PrimaryKey val phoneNumber: String,
    val displayName: String,
    val deviceAlias: String = "",
    val groupTag: String = "Nearby Peer",
    val preferredSimSlot: Int = -1,
    val isPinned: Boolean = false,
    val isE2eeEnabled: Boolean = false,
    val sharedSecretBase64: String = "",
    val keyFingerprint: String = "",
    val lastMessagePreview: String = "",
    val lastActiveAt: Long = System.currentTimeMillis(),
    val unreadCount: Int = 0
)

@Entity(tableName = "sim_messages")
data class SimMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val peerNumber: String,
    val body: String,
    val packetType: PacketType,
    val isIncoming: Boolean,
    val deliveryStatus: DeliveryStatus,
    val simSlot: Int,
    val isEncrypted: Boolean = false,
    val wireCiphertext: String = "",
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "sim_call_logs")
data class SimCallLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val peerNumber: String,
    val peerName: String,
    val simSlot: Int,
    val direction: CallDirection,
    val durationSeconds: Long = 0L,
    val timestamp: Long = System.currentTimeMillis()
)

class SimTalkConverters {
    @TypeConverter
    fun fromPacketType(value: PacketType): String = value.name

    @TypeConverter
    fun toPacketType(value: String): PacketType =
        runCatching { PacketType.valueOf(value) }.getOrDefault(PacketType.MSG)

    @TypeConverter
    fun fromDeliveryStatus(value: DeliveryStatus): String = value.name

    @TypeConverter
    fun toDeliveryStatus(value: String): DeliveryStatus =
        runCatching { DeliveryStatus.valueOf(value) }.getOrDefault(DeliveryStatus.SENT)

    @TypeConverter
    fun fromCallDirection(value: CallDirection): String = value.name

    @TypeConverter
    fun toCallDirection(value: String): CallDirection =
        runCatching { CallDirection.valueOf(value) }.getOrDefault(CallDirection.OUTGOING)
}
