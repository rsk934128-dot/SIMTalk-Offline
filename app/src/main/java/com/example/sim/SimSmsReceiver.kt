package com.example.sim

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Telephony
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.PhoneNumberNormalizer
import com.example.data.SimTalkRepository
import com.example.data.local.DeliveryStatus
import com.example.data.local.PacketType
import com.example.data.local.SimTalkDatabase
import com.example.data.preferences.UserPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class SimSmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isNullOrEmpty()) return

        val subSlot = intent.getIntExtra("slot", intent.getIntExtra("android.telephony.extra.SLOT_INDEX", 0))
        val groupedBySender = linkedMapOf<String, StringBuilder>()
        for (sms in messages) {
            val sender = sms.originatingAddress ?: continue
            val body = sms.messageBody ?: continue
            groupedBySender.getOrPut(sender) { StringBuilder() }.append(body)
        }
        if (groupedBySender.isEmpty()) return

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        val repository = SimTalkRepository(SimTalkDatabase.getInstance(appContext).simTalkDao())
        val prefs = UserPreferencesRepository(appContext)

        CoroutineScope(Dispatchers.IO).launch {
            try {
                for ((rawSender, bodyBuilder) in groupedBySender) {
                    val rawBody = bodyBuilder.toString()
                    val decoded = SimPacketProtocol.decodeDetailed(rawBody)
                    val canonicalSender = repository.resolveCanonicalPeerNumber(rawSender)
                    val existingPeer = SimTalkDatabase.getInstance(appContext)
                        .simTalkDao()
                        .getContact(canonicalSender)

                    when (decoded) {
                        is SimPacketProtocol.DecodedPacket.KeyExchange -> {
                            val keyPair = prefs.getOrCreateDeviceEcKeyPair()
                            val sharedSecret = SimCryptoEngine.deriveEcdhSharedSecretBase64(
                                keyPair.private,
                                decoded.publicKeyBase64
                            )
                            if (!sharedSecret.isNullOrBlank()) {
                                val fp = SimCryptoEngine.computeFingerprint(sharedSecret)
                                repository.updatePeerSecurity(
                                    phoneNumber = canonicalSender,
                                    enabled = true,
                                    secretBase64 = sharedSecret,
                                    fingerprint = fp
                                )
                                repository.recordMessage(
                                    peerNumber = canonicalSender,
                                    body = "ECDH Key Paired ($fp)",
                                    packetType = PacketType.MSG,
                                    isIncoming = true,
                                    status = DeliveryStatus.RECEIVED,
                                    simSlot = subSlot,
                                    isEncrypted = true,
                                    wireCiphertext = rawBody.trim(),
                                    autoCreateContact = true
                                )
                            }
                        }

                        is SimPacketProtocol.DecodedPacket.Encrypted -> {
                            val secret = existingPeer?.sharedSecretBase64.orEmpty()
                            val decrypted = if (secret.isNotBlank()) {
                                SimCryptoEngine.decryptText(decoded.cipherBase64, secret)
                            } else {
                                null
                            }
                            val displayPayload = decrypted
                                ?: "[Encrypted SIM Payload — Pair Key to Decrypt]"
                            val now = System.currentTimeMillis()
                            repository.recordMessage(
                                peerNumber = canonicalSender,
                                body = displayPayload,
                                packetType = decoded.type,
                                isIncoming = true,
                                status = DeliveryStatus.RECEIVED,
                                simSlot = subSlot,
                                isEncrypted = true,
                                wireCiphertext = rawBody.trim(),
                                autoCreateContact = true
                            )
                            if (decrypted != null) {
                                SimPacketBus.emit(
                                    IncomingSimPacketEvent(
                                        peerNumber = PhoneNumberNormalizer.clean(canonicalSender),
                                        body = decrypted,
                                        packetType = decoded.type,
                                        simSlot = subSlot,
                                        timestamp = now
                                    )
                                )
                            }
                            postIncomingNotification(
                                context = appContext,
                                title = existingPeer?.displayName ?: canonicalSender,
                                body = displayPayload,
                                packetType = decoded.type
                            )
                        }

                        is SimPacketProtocol.DecodedPacket.Plain -> {
                            val now = System.currentTimeMillis()
                            repository.recordMessage(
                                peerNumber = canonicalSender,
                                body = decoded.payload,
                                packetType = decoded.type,
                                isIncoming = true,
                                status = DeliveryStatus.RECEIVED,
                                simSlot = subSlot,
                                autoCreateContact = true
                            )
                            SimPacketBus.emit(
                                IncomingSimPacketEvent(
                                    peerNumber = PhoneNumberNormalizer.clean(canonicalSender),
                                    body = decoded.payload,
                                    packetType = decoded.type,
                                    simSlot = subSlot,
                                    timestamp = now
                                )
                            )
                            postIncomingNotification(
                                context = appContext,
                                title = existingPeer?.displayName ?: canonicalSender,
                                body = decoded.payload,
                                packetType = decoded.type
                            )
                        }

                        null -> {
                            if (existingPeer != null) {
                                val payload = rawBody.trim()
                                val now = System.currentTimeMillis()
                                repository.recordMessage(
                                    peerNumber = canonicalSender,
                                    body = payload,
                                    packetType = PacketType.MSG,
                                    isIncoming = true,
                                    status = DeliveryStatus.RECEIVED,
                                    simSlot = subSlot,
                                    autoCreateContact = true
                                )
                                SimPacketBus.emit(
                                    IncomingSimPacketEvent(
                                        peerNumber = PhoneNumberNormalizer.clean(canonicalSender),
                                        body = payload,
                                        packetType = PacketType.MSG,
                                        simSlot = subSlot,
                                        timestamp = now
                                    )
                                )
                                postIncomingNotification(
                                    context = appContext,
                                    title = existingPeer.displayName,
                                    body = payload,
                                    packetType = PacketType.MSG
                                )
                            }
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun postIncomingNotification(
        context: Context,
        title: String,
        body: String,
        packetType: PacketType
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "SimTalk Offline Packets",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Real-time incoming SIM voice alerts and offline messages"
            }
            manager.createNotificationChannel(channel)
        }

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            title.hashCode(),
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val prefix = when (packetType) {
            PacketType.PTT -> "PTT Voice: "
            PacketType.RING -> "Ring Alert: "
            PacketType.MSG -> ""
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText("$prefix$body")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        manager.notify((System.currentTimeMillis() and 0x7FFFFFFF).toInt(), notification)
    }

    companion object {
        private const val CHANNEL_ID = "simtalk_offline_channel"
    }
}
