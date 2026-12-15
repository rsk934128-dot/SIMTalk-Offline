package com.example.sim

import com.example.data.local.PacketType
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

data class SimSlotInfo(
    val subscriptionId: Int,
    val slotIndex: Int,
    val displayName: String,
    val carrierName: String,
    val phoneNumber: String,
    val countryIso: String,
    val networkTypeLabel: String,
    val signalLevel: Int,
    val dbm: Int?,
    val isRoaming: Boolean,
    val isEmbedded: Boolean,
    val rfMetrics: RfChannelMetrics = RfChannelMetrics()
)

enum class CallPhase {
    IDLE,
    RINGING,
    OFFHOOK
}

data class CallRadioState(
    val phase: CallPhase = CallPhase.IDLE,
    val activeNumber: String? = null,
    val callStartTimeMs: Long? = null,
    val activeLogId: Long? = null
)

data class PermissionSnapshot(
    val hasPhoneState: Boolean = false,
    val hasCallPhone: Boolean = false,
    val hasSendSms: Boolean = false,
    val hasReceiveSms: Boolean = false,
    val hasRecordAudio: Boolean = false,
    val hasNotifications: Boolean = true,
    val hasNearbyWifi: Boolean = false
) {
    val coreSimReady: Boolean
        get() = hasPhoneState && hasCallPhone && hasSendSms && hasReceiveSms
}

data class IncomingSimPacketEvent(
    val peerNumber: String,
    val body: String,
    val packetType: PacketType,
    val simSlot: Int,
    val timestamp: Long
)

object SimPacketBus {
    private val _incomingEvents = MutableSharedFlow<IncomingSimPacketEvent>(extraBufferCapacity = 32)
    val incomingEvents: SharedFlow<IncomingSimPacketEvent> = _incomingEvents.asSharedFlow()

    fun emit(event: IncomingSimPacketEvent) {
        _incomingEvents.tryEmit(event)
    }
}

object SimPacketProtocol {
    private const val PREFIX_MSG = "[ST:MSG]"
    private const val PREFIX_PTT = "[ST:PTT]"
    private const val PREFIX_RING = "[ST:RING]"
    private const val PREFIX_E2E_MSG = "[ST:E2E:MSG]"
    private const val PREFIX_E2E_PTT = "[ST:E2E:PTT]"
    private const val PREFIX_KEY = "[ST:KEY]"

    sealed interface DecodedPacket {
        data class Plain(val type: PacketType, val payload: String) : DecodedPacket
        data class Encrypted(val type: PacketType, val cipherBase64: String) : DecodedPacket
        data class KeyExchange(val publicKeyBase64: String) : DecodedPacket
    }

    fun encode(type: PacketType, body: String): String {
        val cleanBody = body.trim()
        return when (type) {
            PacketType.MSG -> "$PREFIX_MSG $cleanBody"
            PacketType.PTT -> "$PREFIX_PTT $cleanBody"
            PacketType.RING -> PREFIX_RING
        }
    }

    fun encodeEncrypted(type: PacketType, cipherBase64: String): String {
        val cleanCipher = cipherBase64.trim()
        return when (type) {
            PacketType.PTT -> "$PREFIX_E2E_PTT $cleanCipher"
            PacketType.MSG -> "$PREFIX_E2E_MSG $cleanCipher"
            PacketType.RING -> PREFIX_RING
        }
    }

    fun encodeKeyExchange(publicKeyBase64: String): String =
        "$PREFIX_KEY ${publicKeyBase64.trim()}"

    fun decode(rawMessage: String): Pair<PacketType, String>? {
        return when (val packet = decodeDetailed(rawMessage)) {
            is DecodedPacket.Plain -> packet.type to packet.payload
            else -> null
        }
    }

    fun decodeDetailed(rawMessage: String): DecodedPacket? {
        val trimmed = rawMessage.trim()
        return when {
            trimmed.startsWith(PREFIX_RING) ->
                DecodedPacket.Plain(PacketType.RING, "Incoming SimTalk Ring Alert")
            trimmed.startsWith(PREFIX_KEY) -> {
                val payload = trimmed.removePrefix(PREFIX_KEY).trim()
                if (payload.isNotEmpty()) DecodedPacket.KeyExchange(payload) else null
            }
            trimmed.startsWith(PREFIX_E2E_PTT) -> {
                val payload = trimmed.removePrefix(PREFIX_E2E_PTT).trim()
                if (payload.isNotEmpty()) DecodedPacket.Encrypted(PacketType.PTT, payload) else null
            }
            trimmed.startsWith(PREFIX_E2E_MSG) -> {
                val payload = trimmed.removePrefix(PREFIX_E2E_MSG).trim()
                if (payload.isNotEmpty()) DecodedPacket.Encrypted(PacketType.MSG, payload) else null
            }
            trimmed.startsWith(PREFIX_PTT) -> {
                val payload = trimmed.removePrefix(PREFIX_PTT).trim()
                if (payload.isNotEmpty()) DecodedPacket.Plain(PacketType.PTT, payload) else null
            }
            trimmed.startsWith(PREFIX_MSG) -> {
                val payload = trimmed.removePrefix(PREFIX_MSG).trim()
                if (payload.isNotEmpty()) DecodedPacket.Plain(PacketType.MSG, payload) else null
            }
            else -> null
        }
    }
}
