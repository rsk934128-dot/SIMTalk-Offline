package com.example.sim

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telephony.CellIdentityGsm
import android.telephony.CellIdentityLte
import android.telephony.CellIdentityNr
import android.telephony.CellIdentityWcdma
import android.telephony.CellInfo
import android.telephony.CellInfoGsm
import android.telephony.CellInfoLte
import android.telephony.CellInfoNr
import android.telephony.CellInfoWcdma
import android.telephony.CellSignalStrengthLte
import android.telephony.CellSignalStrengthNr
import android.telephony.PhoneStateListener
import android.telephony.ServiceState
import android.telephony.SignalStrength
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import com.example.data.PhoneNumberNormalizer
import com.example.data.SimTalkRepository
import com.example.data.local.CallDirection
import com.example.data.local.DeliveryStatus
import com.example.data.local.PacketType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class SimTelephonyEngine(
    private val context: Context,
    private val repository: SimTalkRepository
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val telephonyManager =
        appContext.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
    private val subscriptionManager =
        appContext.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
    private val telecomManager =
        appContext.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager

    private val _permissions = MutableStateFlow(readPermissions())
    val permissions: StateFlow<PermissionSnapshot> = _permissions.asStateFlow()

    private val _simSlots = MutableStateFlow<List<SimSlotInfo>>(emptyList())
    val simSlots: StateFlow<List<SimSlotInfo>> = _simSlots.asStateFlow()

    private val _hasTelephonyHardware = MutableStateFlow(
        appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)
    )
    val hasTelephonyHardware: StateFlow<Boolean> = _hasTelephonyHardware.asStateFlow()

    private val _callState = MutableStateFlow(CallRadioState())
    val callState: StateFlow<CallRadioState> = _callState.asStateFlow()

    private val _lastSignalDbm = MutableStateFlow<Int?>(null)
    private val _lastSignalLevel = MutableStateFlow(0)

    private var telephonyCallback: Any? = null
    @Suppress("DEPRECATION")
    private var legacyListener: PhoneStateListener? = null
    private var statusReceiversRegistered = false

    private val smsStatusReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            val messageId = intent?.getLongExtra(EXTRA_MESSAGE_ID, -1L) ?: -1L
            if (messageId <= 0L) return
            when (intent?.action) {
                ACTION_SMS_SENT -> {
                    val newStatus = if (resultCode == Activity.RESULT_OK) {
                        DeliveryStatus.SENT
                    } else {
                        DeliveryStatus.FAILED
                    }
                    scope.launch { repository.updateMessageStatus(messageId, newStatus) }
                }
                ACTION_SMS_DELIVERED -> {
                    if (resultCode == Activity.RESULT_OK) {
                        scope.launch {
                            repository.updateMessageStatus(messageId, DeliveryStatus.DELIVERED)
                        }
                    }
                }
            }
        }
    }

    fun startMonitoring() {
        refreshPermissionsAndSims()
        registerSmsStatusReceivers()
        registerTelephonyListeners()
    }

    fun stopMonitoring() {
        unregisterTelephonyListeners()
        if (statusReceiversRegistered) {
            runCatching { appContext.unregisterReceiver(smsStatusReceiver) }
            statusReceiversRegistered = false
        }
    }

    fun refreshPermissionsAndSims() {
        val perms = readPermissions()
        _permissions.value = perms
        _hasTelephonyHardware.value =
            appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)
        _simSlots.value = readActiveSimSlots(perms)
        if (perms.hasPhoneState && telephonyCallback == null && legacyListener == null) {
            registerTelephonyListeners()
        }
    }

    private fun readPermissions(): PermissionSnapshot {
        val notifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            hasPermission(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            true
        }
        val nearbyWifiGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            hasPermission(Manifest.permission.NEARBY_WIFI_DEVICES)
        } else {
            hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        return PermissionSnapshot(
            hasPhoneState = hasPermission(Manifest.permission.READ_PHONE_STATE),
            hasCallPhone = hasPermission(Manifest.permission.CALL_PHONE),
            hasSendSms = hasPermission(Manifest.permission.SEND_SMS),
            hasReceiveSms = hasPermission(Manifest.permission.RECEIVE_SMS),
            hasRecordAudio = hasPermission(Manifest.permission.RECORD_AUDIO),
            hasNotifications = notifGranted,
            hasNearbyWifi = nearbyWifiGranted
        )
    }

    private fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(appContext, permission) ==
            PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    private fun readActiveSimSlots(perms: PermissionSnapshot): List<SimSlotInfo> {
        if (!perms.hasPhoneState || subscriptionManager == null) {
            return emptyList()
        }
        val activeList: List<SubscriptionInfo> = try {
            subscriptionManager.activeSubscriptionInfoList.orEmpty()
        } catch (_: SecurityException) {
            emptyList()
        }
        return activeList.sortedBy { it.simSlotIndex }.map { info ->
            val subTm = telephonyManager?.createForSubscriptionId(info.subscriptionId)
            val signal = subTm?.signalStrength
            val level = signal?.level ?: _lastSignalLevel.value
            val dbm = signal?.cellSignalStrengths?.firstOrNull()?.dbm?.takeIf { it != Int.MAX_VALUE }
                ?: _lastSignalDbm.value
            val networkLabel = resolveNetworkTypeLabel(subTm)
            val number = readPhoneNumberCompat(info)
            val isEmbedded = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.isEmbedded
            } else {
                false
            }
            val rfMetrics = readRfChannelMetrics(subTm, networkLabel, signal, info)
            SimSlotInfo(
                subscriptionId = info.subscriptionId,
                slotIndex = info.simSlotIndex,
                displayName = info.displayName?.toString()?.takeIf { it.isNotBlank() }
                    ?: "SIM ${info.simSlotIndex + 1}",
                carrierName = info.carrierName?.toString()?.takeIf { it.isNotBlank() }
                    ?: "Cellular Network",
                phoneNumber = number,
                countryIso = info.countryIso?.uppercase().orEmpty(),
                networkTypeLabel = networkLabel,
                signalLevel = level.coerceIn(0, 4),
                dbm = dbm,
                isRoaming = subTm?.isNetworkRoaming ?: false,
                isEmbedded = isEmbedded,
                rfMetrics = rfMetrics
            )
        }
    }

    @SuppressLint("MissingPermission")
    private fun readRfChannelMetrics(
        tm: TelephonyManager?,
        networkLabel: String,
        signal: SignalStrength?,
        subInfo: SubscriptionInfo
    ): RfChannelMetrics {
        if (tm == null) return RfChannelMetrics()

        val mccMnc = runCatching {
            val op = tm.networkOperator
            if (!op.isNullOrBlank()) op else "${subInfo.mccString ?: ""}${subInfo.mncString ?: ""}"
        }.getOrDefault("")

        var rsrp: Int? = null
        var rsrq: Int? = null
        var sinr: Int? = null

        if (signal != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            signal.cellSignalStrengths.forEach { css ->
                when (css) {
                    is CellSignalStrengthNr -> {
                        if (css.ssRsrp != CellInfo.UNAVAILABLE) rsrp = css.ssRsrp
                        if (css.ssRsrq != CellInfo.UNAVAILABLE) rsrq = css.ssRsrq
                        if (css.ssSinr != CellInfo.UNAVAILABLE) sinr = css.ssSinr
                    }
                    is CellSignalStrengthLte -> {
                        if (rsrp == null && css.rsrp != CellInfo.UNAVAILABLE) rsrp = css.rsrp
                        if (rsrq == null && css.rsrq != CellInfo.UNAVAILABLE) rsrq = css.rsrq
                        if (sinr == null && css.rssnr != CellInfo.UNAVAILABLE) sinr = css.rssnr
                    }
                }
            }
        } else if (signal != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            signal.getCellSignalStrengths(CellSignalStrengthLte::class.java).firstOrNull()?.let { lte ->
                if (lte.rsrp != CellInfo.UNAVAILABLE) rsrp = lte.rsrp
                if (lte.rsrq != CellInfo.UNAVAILABLE) rsrq = lte.rsrq
                if (lte.rssnr != CellInfo.UNAVAILABLE) sinr = lte.rssnr
            }
        }

        var channelNumber: Int? = null
        var bandwidthsKhz: IntArray? = null
        var duplexMode = ""
        var explicitBand: String? = null

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val ss: ServiceState? = runCatching { tm.serviceState }.getOrNull()
            if (ss != null) {
                val ch = ss.channelNumber
                if (ch > 0 && ch != CellInfo.UNAVAILABLE) {
                    channelNumber = ch
                }
                val bws = ss.cellBandwidths
                if (bws.isNotEmpty()) {
                    bandwidthsKhz = bws
                }
                duplexMode = when (ss.duplexMode) {
                    ServiceState.DUPLEX_MODE_FDD -> "FDD"
                    ServiceState.DUPLEX_MODE_TDD -> "TDD"
                    else -> ""
                }
            }
        }

        // Fallback/enrich from registered CellInfo if accessible on the device
        val cellInfos = runCatching { tm.allCellInfo }.getOrNull().orEmpty()
        val registered = cellInfos.firstOrNull { it.isRegistered } ?: cellInfos.firstOrNull()
        if (registered != null) {
            when (registered) {
                is CellInfoLte -> {
                    val id: CellIdentityLte = registered.cellIdentity
                    if (channelNumber == null && id.earfcn != CellInfo.UNAVAILABLE && id.earfcn > 0) {
                        channelNumber = id.earfcn
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && id.bands.isNotEmpty()) {
                        explicitBand = id.bands.joinToString(", ") { "B$it" }
                    }
                    if (bandwidthsKhz == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && id.bandwidth != CellInfo.UNAVAILABLE && id.bandwidth > 0) {
                        bandwidthsKhz = intArrayOf(id.bandwidth)
                    }
                }
                is CellInfoWcdma -> {
                    val id: CellIdentityWcdma = registered.cellIdentity
                    if (channelNumber == null && id.uarfcn != CellInfo.UNAVAILABLE && id.uarfcn > 0) {
                        channelNumber = id.uarfcn
                    }
                }
                is CellInfoGsm -> {
                    val id: CellIdentityGsm = registered.cellIdentity
                    if (channelNumber == null && id.arfcn != CellInfo.UNAVAILABLE && id.arfcn > 0) {
                        channelNumber = id.arfcn
                    }
                }
                else -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && registered is CellInfoNr) {
                        val id = registered.cellIdentity as? CellIdentityNr
                        if (id != null) {
                            if (channelNumber == null && id.nrarfcn != CellInfo.UNAVAILABLE && id.nrarfcn > 0) {
                                channelNumber = id.nrarfcn
                            }
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && id.bands.isNotEmpty()) {
                                explicitBand = id.bands.joinToString(", ") { "n$it" }
                            }
                        }
                    }
                }
            }
        }

        return CellularBandCalculator.decodeChannel(
            networkTypeLabel = networkLabel,
            channelNumber = channelNumber,
            explicitBand = explicitBand,
            duplexOverride = duplexMode,
            bandwidthsKhz = bandwidthsKhz,
            mccMnc = mccMnc,
            rsrpDbm = rsrp,
            rsrqDb = rsrq,
            sinrDb = sinr
        )
    }

    @SuppressLint("MissingPermission")
    private fun readPhoneNumberCompat(info: SubscriptionInfo): String {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                if (hasPermission(Manifest.permission.READ_PHONE_NUMBERS) ||
                    hasPermission(Manifest.permission.READ_PHONE_STATE)
                ) {
                    subscriptionManager?.getPhoneNumber(info.subscriptionId).orEmpty()
                } else {
                    ""
                }
            } else {
                @Suppress("DEPRECATION")
                info.number.orEmpty()
            }
        } catch (_: SecurityException) {
            ""
        }
    }

    @SuppressLint("MissingPermission")
    private fun resolveNetworkTypeLabel(tm: TelephonyManager?): String {
        if (tm == null) return "Unknown"
        return try {
            val type = tm.dataNetworkType
            when (type) {
                TelephonyManager.NETWORK_TYPE_NR -> "5G NR"
                TelephonyManager.NETWORK_TYPE_LTE -> "4G LTE"
                TelephonyManager.NETWORK_TYPE_HSPAP,
                TelephonyManager.NETWORK_TYPE_HSPA,
                TelephonyManager.NETWORK_TYPE_HSDPA,
                TelephonyManager.NETWORK_TYPE_HSUPA,
                TelephonyManager.NETWORK_TYPE_UMTS -> "3G UMTS"
                TelephonyManager.NETWORK_TYPE_EDGE,
                TelephonyManager.NETWORK_TYPE_GPRS,
                TelephonyManager.NETWORK_TYPE_GSM -> "2G GSM"
                TelephonyManager.NETWORK_TYPE_UNKNOWN -> {
                    val operator = tm.networkOperatorName
                    if (operator.isNullOrBlank()) "No Service" else "Cellular"
                }
                else -> "Cellular"
            }
        } catch (_: SecurityException) {
            "Cellular"
        }
    }

    private fun registerSmsStatusReceivers() {
        if (statusReceiversRegistered) return
        val filter = IntentFilter().apply {
            addAction(ACTION_SMS_SENT)
            addAction(ACTION_SMS_DELIVERED)
        }
        ContextCompat.registerReceiver(
            appContext,
            smsStatusReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        statusReceiversRegistered = true
    }

    @SuppressLint("MissingPermission")
    private fun registerTelephonyListeners() {
        val tm = telephonyManager ?: return
        if (!hasPermission(Manifest.permission.READ_PHONE_STATE)) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (telephonyCallback != null) return
            val callback = object : TelephonyCallback(),
                TelephonyCallback.CallStateListener,
                TelephonyCallback.SignalStrengthsListener,
                TelephonyCallback.ServiceStateListener {
                override fun onCallStateChanged(state: Int) {
                    handleCallStateChanged(state)
                }

                override fun onSignalStrengthsChanged(signalStrength: SignalStrength) {
                    _lastSignalLevel.value = signalStrength.level
                    _lastSignalDbm.value = signalStrength.cellSignalStrengths
                        .firstOrNull()?.dbm?.takeIf { it != Int.MAX_VALUE }
                    _simSlots.value = readActiveSimSlots(_permissions.value)
                }

                override fun onServiceStateChanged(serviceState: ServiceState) {
                    _simSlots.value = readActiveSimSlots(_permissions.value)
                }
            }
            runCatching {
                tm.registerTelephonyCallback(appContext.mainExecutor, callback)
                telephonyCallback = callback
            }
        } else {
            if (legacyListener != null) return
            @Suppress("DEPRECATION")
            val listener = object : PhoneStateListener() {
                @Deprecated("Deprecated in Java")
                override fun onCallStateChanged(state: Int, phoneNumber: String?) {
                    handleCallStateChanged(state)
                }

                @Deprecated("Deprecated in Java")
                override fun onSignalStrengthsChanged(signalStrength: SignalStrength?) {
                    if (signalStrength != null) {
                        _lastSignalLevel.value = signalStrength.level
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            _lastSignalDbm.value = signalStrength.cellSignalStrengths
                                .firstOrNull()?.dbm?.takeIf { it != Int.MAX_VALUE }
                        }
                        _simSlots.value = readActiveSimSlots(_permissions.value)
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onServiceStateChanged(serviceState: ServiceState?) {
                    _simSlots.value = readActiveSimSlots(_permissions.value)
                }
            }
            @Suppress("DEPRECATION")
            runCatching {
                tm.listen(
                    listener,
                    PhoneStateListener.LISTEN_CALL_STATE or
                        PhoneStateListener.LISTEN_SIGNAL_STRENGTHS or
                        PhoneStateListener.LISTEN_SERVICE_STATE
                )
                legacyListener = listener
            }
        }
    }

    private fun unregisterTelephonyListeners() {
        val tm = telephonyManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (telephonyCallback as? TelephonyCallback)?.let {
                runCatching { tm.unregisterTelephonyCallback(it) }
            }
            telephonyCallback = null
        } else {
            @Suppress("DEPRECATION")
            legacyListener?.let {
                runCatching { tm.listen(it, PhoneStateListener.LISTEN_NONE) }
            }
            legacyListener = null
        }
    }

    private fun handleCallStateChanged(state: Int) {
        val current = _callState.value
        when (state) {
            TelephonyManager.CALL_STATE_RINGING -> {
                _callState.value = current.copy(phase = CallPhase.RINGING)
            }
            TelephonyManager.CALL_STATE_OFFHOOK -> {
                val startMs = current.callStartTimeMs ?: System.currentTimeMillis()
                _callState.value = current.copy(
                    phase = CallPhase.OFFHOOK,
                    callStartTimeMs = startMs
                )
            }
            TelephonyManager.CALL_STATE_IDLE -> {
                val logId = current.activeLogId
                val startMs = current.callStartTimeMs
                if (logId != null && startMs != null) {
                    val durationSec = ((System.currentTimeMillis() - startMs) / 1000L).coerceAtLeast(0L)
                    scope.launch { repository.updateCallDuration(logId, durationSec) }
                }
                _callState.value = CallRadioState(phase = CallPhase.IDLE)
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun placeSimVoiceCall(
        rawNumber: String,
        preferredSlotIndex: Int
    ): Result<Boolean> {
        val cleaned = PhoneNumberNormalizer.clean(rawNumber)
        if (cleaned.isEmpty()) {
            return Result.failure(IllegalArgumentException("Enter a valid phone number"))
        }
        val uri = Uri.fromParts("tel", cleaned, null)
        val slotList = _simSlots.value
        val targetSlot = slotList.firstOrNull { it.slotIndex == preferredSlotIndex } ?: slotList.firstOrNull()
        val chosenSlotIdx = targetSlot?.slotIndex ?: preferredSlotIndex.coerceAtLeast(0)

        scope.launch {
            val logId = repository.recordCall(
                peerNumber = cleaned,
                simSlot = chosenSlotIdx,
                direction = CallDirection.OUTGOING
            )
            _callState.value = _callState.value.copy(
                activeNumber = cleaned,
                activeLogId = logId
            )
        }

        return runCatching {
            if (hasPermission(Manifest.permission.CALL_PHONE) && telecomManager != null) {
                val extras = Bundle()
                val handle = findPhoneAccountForSlot(chosenSlotIdx, targetSlot?.subscriptionId)
                if (handle != null) {
                    extras.putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, handle)
                }
                telecomManager.placeCall(uri, extras)
                true
            } else if (hasPermission(Manifest.permission.CALL_PHONE)) {
                val callIntent = Intent(Intent.ACTION_CALL, uri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                appContext.startActivity(callIntent)
                true
            } else {
                val dialIntent = Intent(Intent.ACTION_DIAL, uri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                appContext.startActivity(dialIntent)
                false
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun findPhoneAccountForSlot(slotIndex: Int, subId: Int?): PhoneAccountHandle? {
        val tm = telecomManager ?: return null
        if (!hasPermission(Manifest.permission.READ_PHONE_STATE)) return null
        val accounts = runCatching { tm.callCapablePhoneAccounts }.getOrNull().orEmpty()
        if (accounts.isEmpty()) return null
        if (subId != null) {
            accounts.firstOrNull { it.id.contains(subId.toString()) }?.let { return it }
        }
        return accounts.getOrNull(slotIndex) ?: accounts.firstOrNull()
    }

    fun sendSimPacket(
        rawDestination: String,
        body: String,
        packetType: PacketType,
        preferredSlotIndex: Int
    ): Result<Unit> {
        val cleaned = PhoneNumberNormalizer.clean(rawDestination)
        if (cleaned.isEmpty()) {
            return Result.failure(IllegalArgumentException("Enter a valid phone number"))
        }
        if (!hasPermission(Manifest.permission.SEND_SMS)) {
            return Result.failure(SecurityException("SEND_SMS permission is required"))
        }
        val slotList = _simSlots.value
        val targetSlot = slotList.firstOrNull { it.slotIndex == preferredSlotIndex } ?: slotList.firstOrNull()
        val subId = targetSlot?.subscriptionId ?: SubscriptionManager.getDefaultSmsSubscriptionId()
        val chosenSlotIdx = targetSlot?.slotIndex ?: preferredSlotIndex.coerceAtLeast(0)

        val displayBody = if (packetType == PacketType.RING) "Ring Alert Ping" else body.trim()

        scope.launch {
            val peer = repository.getPeer(cleaned)
            val encryptedWire = if (
                peer != null &&
                peer.isE2eeEnabled &&
                peer.sharedSecretBase64.isNotBlank() &&
                packetType != PacketType.RING
            ) {
                SimCryptoEngine.encryptText(displayBody, peer.sharedSecretBase64)
            } else {
                null
            }

            val wireString = if (encryptedWire != null) {
                SimPacketProtocol.encodeEncrypted(packetType, encryptedWire.cipherBase64)
            } else {
                SimPacketProtocol.encode(packetType, body)
            }

            val msgId = repository.recordMessage(
                peerNumber = cleaned,
                body = displayBody,
                packetType = packetType,
                isIncoming = false,
                status = DeliveryStatus.SENDING,
                simSlot = chosenSlotIdx,
                isEncrypted = encryptedWire != null,
                wireCiphertext = if (encryptedWire != null) wireString else "",
                autoCreateContact = true
            )

            dispatchSmsPayload(
                destination = cleaned,
                payload = wireString,
                subId = subId,
                msgId = msgId
            )
        }
        return Result.success(Unit)
    }

    fun sendKeyExchangePacket(
        rawDestination: String,
        publicKeyBase64: String,
        preferredSlotIndex: Int
    ): Result<Unit> {
        val cleaned = PhoneNumberNormalizer.clean(rawDestination)
        if (cleaned.isEmpty()) {
            return Result.failure(IllegalArgumentException("Enter a valid phone number"))
        }
        if (!hasPermission(Manifest.permission.SEND_SMS)) {
            return Result.failure(SecurityException("SEND_SMS permission is required"))
        }
        val slotList = _simSlots.value
        val targetSlot = slotList.firstOrNull { it.slotIndex == preferredSlotIndex } ?: slotList.firstOrNull()
        val subId = targetSlot?.subscriptionId ?: SubscriptionManager.getDefaultSmsSubscriptionId()
        val wireKey = SimPacketProtocol.encodeKeyExchange(publicKeyBase64)

        scope.launch {
            dispatchSmsPayload(
                destination = cleaned,
                payload = wireKey,
                subId = subId,
                msgId = null
            )
        }
        return Result.success(Unit)
    }

    private suspend fun dispatchSmsPayload(
        destination: String,
        payload: String,
        subId: Int,
        msgId: Long?
    ) {
        runCatching {
            val smsManager = resolveSmsManager(subId)
            val sentIntent = if (msgId != null) {
                PendingIntent.getBroadcast(
                    appContext,
                    (msgId and 0x7FFFFFFF).toInt(),
                    Intent(ACTION_SMS_SENT).apply {
                        setPackage(appContext.packageName)
                        putExtra(EXTRA_MESSAGE_ID, msgId)
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            } else {
                null
            }
            val deliveredIntent = if (msgId != null) {
                PendingIntent.getBroadcast(
                    appContext,
                    ((msgId + 100_000L) and 0x7FFFFFFF).toInt(),
                    Intent(ACTION_SMS_DELIVERED).apply {
                        setPackage(appContext.packageName)
                        putExtra(EXTRA_MESSAGE_ID, msgId)
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            } else {
                null
            }

            val parts = smsManager.divideMessage(payload)
            if (parts.size > 1) {
                val sentList = sentIntent?.let { pi ->
                    ArrayList<PendingIntent>(parts.size).apply { repeat(parts.size) { add(pi) } }
                }
                val deliveredList = deliveredIntent?.let { pi ->
                    ArrayList<PendingIntent>(parts.size).apply { repeat(parts.size) { add(pi) } }
                }
                smsManager.sendMultipartTextMessage(
                    destination,
                    null,
                    parts,
                    sentList,
                    deliveredList
                )
            } else {
                smsManager.sendTextMessage(
                    destination,
                    null,
                    payload,
                    sentIntent,
                    deliveredIntent
                )
            }
        }.onFailure {
            if (msgId != null) {
                repository.updateMessageStatus(msgId, DeliveryStatus.FAILED)
            }
        }
    }

    private fun resolveSmsManager(subId: Int): SmsManager {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val base = appContext.getSystemService(SmsManager::class.java)
            if (subId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
                base?.createForSubscriptionId(subId) ?: base
            } else {
                base
            } ?: @Suppress("DEPRECATION") SmsManager.getDefault()
        } else {
            @Suppress("DEPRECATION")
            if (subId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
                SmsManager.getSmsManagerForSubscriptionId(subId)
            } else {
                SmsManager.getDefault()
            }
        }
    }

    companion object {
        private const val ACTION_SMS_SENT = "com.example.sim.ACTION_SMS_SENT"
        private const val ACTION_SMS_DELIVERED = "com.example.sim.ACTION_SMS_DELIVERED"
        private const val EXTRA_MESSAGE_ID = "extra_message_id"
    }
}
