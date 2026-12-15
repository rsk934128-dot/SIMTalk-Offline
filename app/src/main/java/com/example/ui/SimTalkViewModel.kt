package com.example.ui

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.PhoneNumberNormalizer
import com.example.data.SimTalkRepository
import com.example.data.local.DeliveryStatus
import com.example.data.local.PacketType
import com.example.data.local.PeerContactEntity
import com.example.data.local.SimCallLogEntity
import com.example.data.local.SimMessageEntity
import com.example.data.local.SimTalkDatabase
import com.example.data.preferences.AppSettings
import com.example.data.preferences.UserPreferencesRepository
import com.example.sim.BackupExportSummary
import com.example.sim.BackupRestoreSummary
import com.example.sim.CallRadioState
import com.example.sim.CellularAudioCodec
import com.example.sim.CellularCodecProfile
import com.example.sim.DiscoveredP2pPeer
import com.example.sim.EncryptedBackupEnvelope
import com.example.sim.OfflineVoiceEngine
import com.example.sim.P2pCallPhase
import com.example.sim.P2pIncomingEvent
import com.example.sim.P2pVoiceCallEngine
import com.example.sim.P2pVoiceCallState
import com.example.sim.PermissionSnapshot
import com.example.sim.SimBackupManager
import com.example.sim.SimCryptoEngine
import com.example.sim.SimPacketBus
import com.example.sim.SimPacketProtocol
import com.example.sim.SimSlotInfo
import com.example.sim.SimTelephonyEngine
import com.example.sim.WalkieAudioEngine
import com.example.sim.WalkieBroadcastLogItem
import com.example.sim.WalkieChannelPreset
import com.example.sim.WalkieSimulatorState
import com.example.sim.ZeroCostP2pEngine
import com.example.sim.ZeroCostP2pState
import com.example.sim.IncomingSimPacketEvent
import java.util.UUID
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class E2eeSimulationResult(
    val plaintext: String,
    val wirePayload: String,
    val ivHex: String,
    val decryptedText: String,
    val fingerprint: String,
    val verified: Boolean
)

data class BackupUiState(
    val isBusy: Boolean = false,
    val lastExportSummary: BackupExportSummary? = null,
    val lastRestoreSummary: BackupRestoreSummary? = null,
    val inspectedUri: Uri? = null,
    val inspectedFileName: String = "",
    val inspectedEnvelope: EncryptedBackupEnvelope? = null,
    val errorMessage: String? = null
)

data class SimTalkUiState(
    val settings: AppSettings = AppSettings(),
    val permissions: PermissionSnapshot = PermissionSnapshot(),
    val hasTelephonyHardware: Boolean = true,
    val simSlots: List<SimSlotInfo> = emptyList(),
    val callState: CallRadioState = CallRadioState(),
    val contacts: List<PeerContactEntity> = emptyList(),
    val callLogs: List<SimCallLogEntity> = emptyList(),
    val recentPttMessages: List<SimMessageEntity> = emptyList(),
    val isListeningPtt: Boolean = false,
    val pttPartialText: String = "",
    val pttRmsLevel: Float = 0f,
    val isSpeakerOn: Boolean = false,
    val statusBanner: String? = null,
    val lastE2eeSimulation: E2eeSimulationResult? = null,
    val backupState: BackupUiState = BackupUiState(),
    val walkieState: WalkieSimulatorState = WalkieSimulatorState(),
    val p2pState: ZeroCostP2pState = ZeroCostP2pState(),
    val p2pCallState: P2pVoiceCallState = P2pVoiceCallState()
)

class SimTalkViewModel(application: Application) : AndroidViewModel(application) {

    private val database = SimTalkDatabase.getInstance(application)
    private val repository = SimTalkRepository(database.simTalkDao())
    private val prefs = UserPreferencesRepository(application)
    val telephonyEngine = SimTelephonyEngine(application, repository)
    val voiceEngine = OfflineVoiceEngine(application)
    private val walkieEngine = WalkieAudioEngine(application)
    private val p2pEngine = ZeroCostP2pEngine(application)
    private val p2pVoiceCallEngine = P2pVoiceCallEngine(application)

    private val _selectedPeerNumber = MutableStateFlow<String?>(null)
    private val _statusBanner = MutableStateFlow<String?>(null)
    private val _lastE2eeSimulation = MutableStateFlow<E2eeSimulationResult?>(null)
    private val _backupState = MutableStateFlow(BackupUiState())
    private val _walkieConfig = MutableStateFlow(WalkieSimulatorState())
    private val _localP2pNumber = MutableStateFlow("")

    @OptIn(ExperimentalCoroutinesApi::class)
    val activePeerMessages: StateFlow<List<SimMessageEntity>> = _selectedPeerNumber
        .flatMapLatest { number ->
            if (number.isNullOrBlank()) flowOf(emptyList())
            else repository.observeMessages(number)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val baseStateFlow = combine(
        prefs.settingsFlow,
        telephonyEngine.permissions,
        telephonyEngine.hasTelephonyHardware,
        telephonyEngine.simSlots,
        telephonyEngine.callState
    ) { settings, perms, hasHw, sims, callState ->
        SimTalkUiState(
            settings = settings,
            permissions = perms,
            hasTelephonyHardware = hasHw,
            simSlots = sims,
            callState = callState
        )
    }

    private val walkieLiveStateFlow = combine(
        _walkieConfig,
        walkieEngine.isTransmitting,
        walkieEngine.txElapsedMs,
        walkieEngine.waveformBars,
        walkieEngine.playingItemId
    ) { cfg, tx, elapsed, bars, playingId ->
        cfg.copy(
            isTransmitting = tx,
            txElapsedMs = elapsed,
            waveformBars = bars,
            playingItemId = playingId
        )
    }

    private val audioStateFlow = combine(
        voiceEngine.isListeningPtt,
        voiceEngine.pttPartialText,
        voiceEngine.pttRmsLevel,
        voiceEngine.isSpeakerOn,
        combine(
            _statusBanner,
            _lastE2eeSimulation,
            _backupState,
            walkieLiveStateFlow,
            combine(p2pEngine.state, p2pVoiceCallEngine.state) { p2p, p2pCall -> p2p to p2pCall }
        ) { banner, simResult, backup, walkie, p2pPair ->
            ExtraSnapshot(banner, simResult, backup, walkie, p2pPair.first, p2pPair.second)
        }
    ) { listening, partial, rms, speaker, extras ->
        AudioSnapshot(
            isListeningPtt = listening,
            pttPartialText = partial,
            pttRmsLevel = rms,
            isSpeakerOn = speaker,
            statusBanner = extras.statusBanner,
            lastE2eeSimulation = extras.lastE2eeSimulation,
            backupState = extras.backupState,
            walkieState = extras.walkieState,
            p2pState = extras.p2pState,
            p2pCallState = extras.p2pCallState
        )
    }

    val uiState: StateFlow<SimTalkUiState> = combine(
        baseStateFlow,
        repository.contacts,
        repository.callLogs,
        repository.recentPttMessages,
        audioStateFlow
    ) { base, contacts, callLogs, pttList, audio ->
        base.copy(
            contacts = contacts,
            callLogs = callLogs,
            recentPttMessages = pttList,
            isListeningPtt = audio.isListeningPtt,
            pttPartialText = audio.pttPartialText,
            pttRmsLevel = audio.pttRmsLevel,
            isSpeakerOn = audio.isSpeakerOn,
            statusBanner = audio.statusBanner,
            lastE2eeSimulation = audio.lastE2eeSimulation,
            backupState = audio.backupState,
            walkieState = audio.walkieState,
            p2pState = audio.p2pState,
            p2pCallState = audio.p2pCallState
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SimTalkUiState()
    )

    init {
        telephonyEngine.startMonitoring()
        viewModelScope.launch {
            val fallbackId = prefs.getOrCreateLocalP2pId()
            val simNumber = telephonyEngine.simSlots.value
                .firstOrNull { it.phoneNumber.isNotBlank() }?.phoneNumber
                ?.let { PhoneNumberNormalizer.clean(it) }
                ?.takeIf { it.isNotBlank() }
            val resolvedId = simNumber ?: fallbackId
            _localP2pNumber.value = resolvedId
            p2pEngine.start(resolvedId)
        }
        viewModelScope.launch {
            SimPacketBus.incomingEvents.collect { event ->
                val currentSettings = uiState.value.settings
                if (currentSettings.playRadioChirp) {
                    when (event.packetType) {
                        PacketType.RING -> voiceEngine.playRingBeacon()
                        PacketType.PTT, PacketType.MSG -> voiceEngine.playPttChirp()
                    }
                }
                if (event.packetType == PacketType.PTT && currentSettings.autoSpeakPtt) {
                    voiceEngine.speakAloud(event.body, currentSettings.isBangla)
                }
            }
        }
        viewModelScope.launch {
            p2pEngine.incomingEvents.collect { event ->
                handleIncomingP2pEvent(event)
            }
        }
    }

    private suspend fun handleIncomingP2pEvent(event: P2pIncomingEvent) {
        when (event) {
            is P2pIncomingEvent.PeerConnected -> {
                repository.upsertContact(
                    phoneNumber = event.peer.peerNumber,
                    displayName = event.peer.deviceName,
                    deviceAlias = "Free P2P • ${event.peer.ipAddress}",
                    groupTag = "Free Wi-Fi P2P",
                    preferredSimSlot = -1
                )
            }
            is P2pIncomingEvent.TextMessage -> {
                val decoded = SimPacketProtocol.decodeDetailed(event.body)
                val peerContact = repository.getPeer(event.senderNumber)
                var finalBody = event.body
                var finalType = event.packetType
                var isEnc = false
                var wireCipher = ""

                when (decoded) {
                    is SimPacketProtocol.DecodedPacket.Encrypted -> {
                        finalType = decoded.type
                        wireCipher = event.body
                        val secret = peerContact?.sharedSecretBase64.orEmpty()
                        val plain = if (secret.isNotBlank()) {
                            SimCryptoEngine.decryptText(decoded.cipherBase64, secret)
                        } else null
                        if (plain != null) {
                            finalBody = plain
                            isEnc = true
                        } else {
                            finalBody = "[Encrypted Free P2P Payload — Pair Passphrase to Decrypt]"
                            isEnc = true
                        }
                    }
                    is SimPacketProtocol.DecodedPacket.Plain -> {
                        finalType = decoded.type
                        finalBody = decoded.payload
                    }
                    else -> Unit
                }

                repository.recordMessage(
                    peerNumber = event.senderNumber,
                    body = finalBody,
                    packetType = finalType,
                    isIncoming = true,
                    status = DeliveryStatus.RECEIVED,
                    simSlot = 0,
                    isEncrypted = isEnc,
                    wireCiphertext = wireCipher,
                    autoCreateContact = true
                )
                SimPacketBus.emit(
                    IncomingSimPacketEvent(
                        peerNumber = event.senderNumber,
                        body = finalBody,
                        packetType = finalType,
                        simSlot = 0,
                        timestamp = event.timestamp
                    )
                )
            }
            is P2pIncomingEvent.WalkieAudio -> {
                val cfg = _walkieConfig.value
                val durationMs = ((event.samples.size * 1000.0) / event.sampleRateHz).roundToInt().toLong()
                val frameCount = kotlin.math.ceil(durationMs / 20.0).toInt().coerceAtLeast(1)
                val itemId = event.timestamp
                val item = WalkieBroadcastLogItem(
                    id = itemId,
                    channelNumber = event.channelNumber,
                    channelName = event.channelName,
                    senderLabel = "${event.senderName} • Free P2P RX",
                    isOutgoing = false,
                    codecLabel = event.codecLabel,
                    bandLabel = event.bandLabel,
                    durationMs = durationMs,
                    frameCount = frameCount,
                    encodedBytes = event.samples.size * 2,
                    snrDb = event.snrDb,
                    recipientCount = 1,
                    isEncrypted = event.isEncrypted,
                    caption = "Live Free Wi-Fi P2P Voice (${durationMs}ms)",
                    timestamp = itemId,
                    samples = event.samples,
                    sampleRateHz = event.sampleRateHz
                )
                _walkieConfig.value = cfg.copy(
                    channelFeed = listOf(item) + cfg.channelFeed.take(29)
                )
                if (cfg.autoPlayBroadcast) {
                    walkieEngine.playSamples(itemId, event.samples, event.sampleRateHz)
                }
            }
            is P2pIncomingEvent.CallSignal -> {
                when (event.action) {
                    "CALL_INVITE" -> {
                        p2pVoiceCallEngine.startIncomingRinging(
                            callId = event.callId,
                            peerNumber = event.senderNumber,
                            peerName = event.senderName,
                            peerIp = event.remoteIp
                        )
                    }
                    "CALL_ACCEPT" -> {
                        if (p2pVoiceCallEngine.state.value.phase == P2pCallPhase.OUTGOING_RINGING) {
                            p2pVoiceCallEngine.beginActiveCall(event.remoteIp)
                        }
                    }
                    "CALL_REJECT", "CALL_END" -> {
                        p2pVoiceCallEngine.endCall()
                        _statusBanner.value = if (uiState.value.settings.isBangla) {
                            "ফ্রি অ্যাপ কল শেষ হয়েছে"
                        } else {
                            "Free app call ended"
                        }
                    }
                }
            }
        }
    }

    fun refreshRadioState() {
        telephonyEngine.refreshPermissionsAndSims()
    }

    fun selectSimSlot(slotIndex: Int) {
        viewModelScope.launch {
            prefs.setPreferredSimSlot(slotIndex)
        }
    }

    fun openPeerChannel(phoneNumber: String) {
        val cleaned = PhoneNumberNormalizer.clean(phoneNumber)
        _selectedPeerNumber.value = cleaned
        viewModelScope.launch {
            repository.clearUnread(cleaned)
        }
    }

    fun addOrUpdatePeer(
        name: String,
        phoneNumber: String,
        deviceAlias: String = "",
        groupTag: String = "Nearby Peer",
        preferredSimSlot: Int = -1,
        originalPhoneNumber: String? = null
    ) {
        val cleaned = PhoneNumberNormalizer.clean(phoneNumber)
        if (cleaned.isEmpty()) {
            _statusBanner.value = "Please enter a valid phone number"
            return
        }
        viewModelScope.launch {
            repository.upsertContact(
                phoneNumber = cleaned,
                displayName = name.trim().ifBlank { cleaned },
                deviceAlias = deviceAlias,
                groupTag = groupTag,
                preferredSimSlot = preferredSimSlot,
                originalPhoneNumber = originalPhoneNumber
            )
            _statusBanner.value = if (uiState.value.settings.isBangla) {
                "ডিরেক্টরিতে পেয়ার সংরক্ষিত হয়েছে"
            } else {
                "Saved peer to offline directory"
            }
        }
    }

    fun togglePeerPin(phoneNumber: String, pinned: Boolean) {
        viewModelScope.launch {
            repository.togglePinContact(phoneNumber, pinned)
        }
    }

    fun deletePeer(phoneNumber: String) {
        viewModelScope.launch {
            repository.deleteContact(phoneNumber)
        }
    }

    fun togglePeerE2ee(peerNumber: String, enabled: Boolean) {
        viewModelScope.launch {
            val existing = repository.getPeer(peerNumber)
            val secret = if (enabled) {
                existing?.sharedSecretBase64?.takeIf { it.isNotBlank() }
                    ?: SimCryptoEngine.generateRandomSessionKeyBase64()
            } else {
                existing?.sharedSecretBase64.orEmpty()
            }
            val fp = if (secret.isNotBlank()) SimCryptoEngine.computeFingerprint(secret) else ""
            repository.updatePeerSecurity(
                phoneNumber = peerNumber,
                enabled = enabled,
                secretBase64 = secret,
                fingerprint = fp
            )
            _statusBanner.value = if (enabled) {
                if (uiState.value.settings.isBangla) {
                    "AES-256-GCM এন্ড-টু-এন্ড এনক্রিপশন চালু ($fp)"
                } else {
                    "AES-256-GCM E2EE armed ($fp)"
                }
            } else {
                if (uiState.value.settings.isBangla) {
                    "প্লেইনটেক্সট SIM প্যাকেট মোড চালু"
                } else {
                    "Switched to plain SIM packet mode"
                }
            }
        }
    }

    fun pairPeerWithPassphrase(peerNumber: String, passphrase: String) {
        val trimmed = passphrase.trim()
        if (trimmed.length < 4) {
            _statusBanner.value = if (uiState.value.settings.isBangla) {
                "কমপক্ষে ৪ অক্ষরের অফলাইন পাসফ্রেজ দিন"
            } else {
                "Enter an offline passphrase (4+ chars)"
            }
            return
        }
        viewModelScope.launch {
            val salt = PhoneNumberNormalizer.matchKey(peerNumber).ifBlank { "simtalk-v1" }
            val key = SimCryptoEngine.deriveKeyFromPassphraseBase64(trimmed, salt)
            val fp = SimCryptoEngine.computeFingerprint(key)
            repository.updatePeerSecurity(
                phoneNumber = peerNumber,
                enabled = true,
                secretBase64 = key,
                fingerprint = fp
            )
            _statusBanner.value = if (uiState.value.settings.isBangla) {
                "অফলাইন কী পেয়ার সফল ($fp)"
            } else {
                "Offline passphrase key paired ($fp)"
            }
        }
    }

    fun sendEcdhKeyExchange(peerNumber: String, slotOverride: Int? = null) {
        viewModelScope.launch {
            val kp = prefs.getOrCreateDeviceEcKeyPair()
            val pubKeyB64 = SimCryptoEngine.encodePublicKeyBase64(kp)
            val chosenSlot = slotOverride ?: uiState.value.settings.preferredSimSlot
            val result = telephonyEngine.sendKeyExchangePacket(
                rawDestination = peerNumber,
                publicKeyBase64 = pubKeyB64,
                preferredSlotIndex = chosenSlot
            )
            result.onSuccess {
                _statusBanner.value = if (uiState.value.settings.isBangla) {
                    "ECDH P-256 পাবলিক কী SIM-এ পাঠানো হয়েছে"
                } else {
                    "ECDH P-256 key packet dispatched via SIM"
                }
            }.onFailure { err ->
                _statusBanner.value = err.message ?: "Failed to dispatch ECDH key packet"
            }
        }
    }

    fun runE2eeLoopbackSimulation(
        peerNumber: String,
        sampleText: String,
        recordInChat: Boolean,
        slotOverride: Int? = null
    ) {
        viewModelScope.launch {
            val text = sampleText.trim().ifBlank { "SimTalk AES-256-GCM Offline Test" }
            val existing = repository.getPeer(peerNumber)
            val secret = existing?.sharedSecretBase64?.takeIf { it.isNotBlank() }
                ?: SimCryptoEngine.generateRandomSessionKeyBase64()
            val fp = SimCryptoEngine.computeFingerprint(secret)
            if (existing == null || existing.sharedSecretBase64.isBlank() || !existing.isE2eeEnabled) {
                repository.updatePeerSecurity(
                    phoneNumber = peerNumber,
                    enabled = true,
                    secretBase64 = secret,
                    fingerprint = fp
                )
            }

            val encrypted = SimCryptoEngine.encryptText(text, secret) ?: return@launch
            val wirePacket = SimPacketProtocol.encodeEncrypted(PacketType.MSG, encrypted.cipherBase64)
            val decoded = SimPacketProtocol.decodeDetailed(wirePacket)
            val decrypted = when (decoded) {
                is SimPacketProtocol.DecodedPacket.Encrypted ->
                    SimCryptoEngine.decryptText(decoded.cipherBase64, secret).orEmpty()
                else -> ""
            }

            _lastE2eeSimulation.value = E2eeSimulationResult(
                plaintext = text,
                wirePayload = wirePacket,
                ivHex = encrypted.ivHex,
                decryptedText = decrypted,
                fingerprint = fp,
                verified = decrypted == text
            )

            if (recordInChat && decrypted.isNotEmpty()) {
                val chosenSlot = slotOverride ?: uiState.value.settings.preferredSimSlot
                repository.recordMessage(
                    peerNumber = peerNumber,
                    body = decrypted,
                    packetType = PacketType.MSG,
                    isIncoming = true,
                    status = DeliveryStatus.RECEIVED,
                    simSlot = chosenSlot,
                    isEncrypted = true,
                    wireCiphertext = wirePacket,
                    autoCreateContact = true
                )
                if (uiState.value.settings.playRadioChirp) {
                    voiceEngine.playPttChirp()
                }
            }
        }
    }

    fun clearE2eeSimulation() {
        _lastE2eeSimulation.value = null
    }

    fun placeSimVoiceCall(rawNumber: String, slotOverride: Int? = null) {
        val cleaned = PhoneNumberNormalizer.clean(rawNumber)
        val p2pPeers = p2pEngine.state.value.connectedPeers
        val useFreeAppCall = p2pPeers.isNotEmpty() && (
            p2pEngine.isPeerConnected(cleaned) ||
                cleaned.startsWith("9900") ||
                uiState.value.settings.preferFreeP2p
            )
        if (useFreeAppCall) {
            startFreeAppCall(cleaned)
            return
        }
        if (cleaned.startsWith("9900")) {
            _statusBanner.value = if (uiState.value.settings.isBangla) {
                "টাকা ছাড়া কল করতে আগে Wi-Fi P2P দিয়ে ফোন দুটি যুক্ত করুন"
            } else {
                "Connect both phones via Free Wi-Fi P2P first to call this app peer (৳0)"
            }
            return
        }

        val chosenSlot = slotOverride ?: uiState.value.settings.preferredSimSlot
        val result = telephonyEngine.placeSimVoiceCall(rawNumber, chosenSlot)
        result.onSuccess { directPlaced ->
            if (!directPlaced) {
                _statusBanner.value = if (uiState.value.settings.isBangla) {
                    "ফোন ডায়ালার খোলা হয়েছে — কল বাটনে চাপুন"
                } else {
                    "Opened system dialer (grant CALL_PHONE for instant direct call)"
                }
            }
        }.onFailure { err ->
            _statusBanner.value = err.message ?: "Unable to place SIM call"
        }
    }

    fun startFreeAppCall(rawPeerNumber: String) {
        val cleaned = PhoneNumberNormalizer.clean(rawPeerNumber)
        if (!uiState.value.permissions.hasRecordAudio) {
            _statusBanner.value = if (uiState.value.settings.isBangla) {
                "ফ্রি অ্যাপ কলের জন্য মাইক্রোফোন অনুমতি দিন"
            } else {
                "Grant Microphone permission for Free App Voice Call"
            }
            return
        }
        viewModelScope.launch {
            val callId = UUID.randomUUID().toString().take(8)
            val peer = p2pEngine.sendCallSignal(
                targetPeerNumber = cleaned,
                targetIp = null,
                action = "CALL_INVITE",
                callId = callId,
                senderNumber = _localP2pNumber.value
            )
            if (peer != null) {
                p2pVoiceCallEngine.startOutgoingRinging(
                    callId = callId,
                    peerNumber = peer.peerNumber,
                    peerName = peer.deviceName,
                    peerIp = peer.ipAddress
                )
            } else {
                _statusBanner.value = if (uiState.value.settings.isBangla) {
                    "পেয়ার ফোনটি ফ্রি Wi-Fi P2P-তে পাওয়া যায়নি"
                } else {
                    "Peer phone is not connected on Free Wi-Fi P2P"
                }
            }
        }
    }

    fun acceptFreeAppCall() {
        val callState = p2pVoiceCallEngine.state.value
        if (callState.phase != P2pCallPhase.INCOMING_RINGING) return
        viewModelScope.launch {
            p2pEngine.sendCallSignal(
                targetPeerNumber = callState.peerNumber,
                targetIp = callState.peerIp,
                action = "CALL_ACCEPT",
                callId = callState.callId,
                senderNumber = _localP2pNumber.value
            )
            p2pVoiceCallEngine.beginActiveCall(callState.peerIp)
        }
    }

    fun declineOrEndFreeAppCall() {
        val callState = p2pVoiceCallEngine.state.value
        if (callState.phase == P2pCallPhase.IDLE) return
        val action = if (callState.phase == P2pCallPhase.INCOMING_RINGING) "CALL_REJECT" else "CALL_END"
        viewModelScope.launch {
            p2pEngine.sendCallSignal(
                targetPeerNumber = callState.peerNumber,
                targetIp = callState.peerIp,
                action = action,
                callId = callState.callId,
                senderNumber = _localP2pNumber.value
            )
            p2pVoiceCallEngine.endCall()
        }
    }

    fun toggleFreeCallMute() {
        p2pVoiceCallEngine.toggleMute()
    }

    fun toggleFreeCallSpeaker() {
        p2pVoiceCallEngine.toggleSpeaker()
    }

    fun sendTextPacket(rawDestination: String, text: String, slotOverride: Int? = null) {
        if (text.isBlank()) return
        dispatchPacketWithZeroCostPreferred(
            rawDestination = rawDestination,
            body = text.trim(),
            packetType = PacketType.MSG,
            slotOverride = slotOverride
        )
    }

    fun sendPttPacket(rawDestination: String, spokenText: String, slotOverride: Int? = null) {
        if (spokenText.isBlank()) return
        voiceEngine.playPttChirp()
        dispatchPacketWithZeroCostPreferred(
            rawDestination = rawDestination,
            body = spokenText.trim(),
            packetType = PacketType.PTT,
            slotOverride = slotOverride
        )
    }

    fun sendRingBeacon(rawDestination: String, slotOverride: Int? = null) {
        voiceEngine.playRingBeacon()
        dispatchPacketWithZeroCostPreferred(
            rawDestination = rawDestination,
            body = "Ring Alert",
            packetType = PacketType.RING,
            slotOverride = slotOverride,
            showRingBanner = true
        )
    }

    private fun dispatchPacketWithZeroCostPreferred(
        rawDestination: String,
        body: String,
        packetType: PacketType,
        slotOverride: Int?,
        showRingBanner: Boolean = false
    ) {
        val cleaned = PhoneNumberNormalizer.clean(rawDestination)
        val chosenSlot = slotOverride ?: uiState.value.settings.preferredSimSlot
        val p2pConnected = p2pEngine.state.value.connectedPeers.isNotEmpty()
        val tryFreeP2p = p2pConnected && (
            uiState.value.settings.preferFreeP2p ||
                p2pEngine.isPeerConnected(cleaned) ||
                cleaned.startsWith("9900")
            )

        if (tryFreeP2p) {
            viewModelScope.launch {
                val peerContact = repository.getPeer(cleaned)
                var wirePayload = SimPacketProtocol.encode(packetType, body)
                var isEncrypted = false
                if (packetType != PacketType.RING &&
                    peerContact?.isE2eeEnabled == true &&
                    peerContact.sharedSecretBase64.isNotBlank()
                ) {
                    val enc = SimCryptoEngine.encryptText(body, peerContact.sharedSecretBase64)
                    if (enc != null) {
                        wirePayload = SimPacketProtocol.encodeEncrypted(packetType, enc.cipherBase64)
                        isEncrypted = true
                    }
                }
                val sentFree = p2pEngine.sendFreeMessage(
                    targetPeerNumber = cleaned,
                    senderName = p2pEngine.state.value.localDeviceName,
                    senderNumber = _localP2pNumber.value,
                    packetType = packetType,
                    body = wirePayload
                )
                if (sentFree) {
                    repository.recordMessage(
                        peerNumber = cleaned,
                        body = if (packetType == PacketType.RING) "Ring Alert (Free Wi-Fi P2P)" else body,
                        packetType = packetType,
                        isIncoming = false,
                        status = DeliveryStatus.DELIVERED,
                        simSlot = chosenSlot,
                        isEncrypted = isEncrypted,
                        wireCiphertext = if (isEncrypted) wirePayload else "",
                        autoCreateContact = true
                    )
                    if (showRingBanner) {
                        _statusBanner.value = if (uiState.value.settings.isBangla) {
                            "বিনা খরচে Wi-Fi P2P রিং এলার্ট পাঠানো হয়েছে (৳০)"
                        } else {
                            "Free Wi-Fi P2P Ring Alert sent (৳0)"
                        }
                    }
                } else {
                    val simResult = telephonyEngine.sendSimPacket(
                        rawDestination = rawDestination,
                        body = body,
                        packetType = packetType,
                        preferredSlotIndex = chosenSlot
                    )
                    simResult.onFailure { err ->
                        _statusBanner.value = err.message ?: "Failed to send packet"
                    }
                }
            }
            return
        }

        val result = telephonyEngine.sendSimPacket(
            rawDestination = rawDestination,
            body = body,
            packetType = packetType,
            preferredSlotIndex = chosenSlot
        )
        result.onSuccess {
            if (showRingBanner) {
                _statusBanner.value = if (uiState.value.settings.isBangla) {
                    "অফলাইন রিং এলার্ট পাঠানো হয়েছে"
                } else {
                    "Offline Ring Alert sent via SIM"
                }
            }
        }.onFailure { err ->
            _statusBanner.value = err.message ?: "Failed to send packet"
        }
    }

    fun togglePttVoiceCapture(rawDestination: String, slotOverride: Int? = null) {
        if (uiState.value.isListeningPtt) {
            voiceEngine.stopPttCapture()
            return
        }
        val state = uiState.value
        if (!state.permissions.hasRecordAudio) {
            _statusBanner.value = if (state.settings.isBangla) {
                "ভয়েস PTT এর জন্য মাইক্রোফোন অনুমতি দিন"
            } else {
                "Grant Microphone permission for Push-to-Talk voice"
            }
            return
        }
        voiceEngine.startPttCapture(
            preferBangla = state.settings.isBangla,
            onFinalResult = { recognized ->
                sendPttPacket(rawDestination, recognized, slotOverride)
            },
            onError = { errMsg ->
                _statusBanner.value = errMsg
            }
        )
    }

    fun speakMessageAloud(text: String) {
        voiceEngine.speakAloud(text, uiState.value.settings.isBangla)
    }

    fun toggleSpeakerphone() {
        voiceEngine.toggleSpeakerphone()
    }

    fun playDtmf(digit: Char) {
        voiceEngine.playDtmfDigit(digit)
        voiceEngine.vibratePulse(25L)
    }

    fun deleteCallLog(id: Long) {
        viewModelScope.launch { repository.deleteCallLog(id) }
    }

    fun clearCallLogs() {
        viewModelScope.launch { repository.clearCallLogs() }
    }

    fun toggleLanguage() {
        viewModelScope.launch {
            prefs.setBangla(!uiState.value.settings.isBangla)
        }
    }

    fun setAutoSpeakPtt(enabled: Boolean) {
        viewModelScope.launch { prefs.setAutoSpeakPtt(enabled) }
    }

    fun setPlayRadioChirp(enabled: Boolean) {
        viewModelScope.launch { prefs.setPlayRadioChirp(enabled) }
    }

    fun setThemeMode(mode: Int) {
        viewModelScope.launch { prefs.setThemeMode(mode) }
    }

    fun consumeStatusBanner() {
        _statusBanner.value = null
    }

    fun exportEncryptedBackupToUri(
        uri: Uri,
        password: String,
        peerNumberFilter: String? = null
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            _backupState.value = _backupState.value.copy(
                isBusy = true,
                errorMessage = null,
                lastExportSummary = null
            )
            val result = repository.buildEncryptedBackup(
                password = password,
                peerNumberFilter = peerNumberFilter
            )
            result.onSuccess { (json, summary) ->
                val writeRes = runCatching {
                    val resolver = getApplication<Application>().contentResolver
                    resolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                        out.flush()
                    } ?: error("Unable to open output stream for backup file")
                    resolveDisplayName(uri)
                }
                writeRes.onSuccess { fileName ->
                    val finalSummary = summary.copy(fileName = fileName)
                    _backupState.value = _backupState.value.copy(
                        isBusy = false,
                        lastExportSummary = finalSummary,
                        errorMessage = null
                    )
                    _statusBanner.value = if (uiState.value.settings.isBangla) {
                        "এনক্রিপ্টেড ব্যাকআপ সেভ হয়েছে (${finalSummary.messageCount} মেসেজ)"
                    } else {
                        "Encrypted backup saved (${finalSummary.messageCount} messages)"
                    }
                }.onFailure { err ->
                    _backupState.value = _backupState.value.copy(
                        isBusy = false,
                        errorMessage = err.message ?: "Failed to write backup file"
                    )
                }
            }.onFailure { err ->
                _backupState.value = _backupState.value.copy(
                    isBusy = false,
                    errorMessage = err.message ?: "Failed to encrypt offline logs"
                )
            }
        }
    }

    fun inspectBackupUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val readRes = runCatching {
                val resolver = getApplication<Application>().contentResolver
                val text = resolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("Unable to read selected backup file")
                val env = SimBackupManager.inspectBackupHeader(text)
                    ?: error("Not a valid SimTalk encrypted backup (.stbak.json)")
                resolveDisplayName(uri) to env
            }
            readRes.onSuccess { (name, env) ->
                _backupState.value = _backupState.value.copy(
                    inspectedUri = uri,
                    inspectedFileName = name,
                    inspectedEnvelope = env,
                    errorMessage = null,
                    lastRestoreSummary = null
                )
            }.onFailure { err ->
                _backupState.value = _backupState.value.copy(
                    inspectedUri = null,
                    inspectedFileName = "",
                    inspectedEnvelope = null,
                    errorMessage = err.message ?: "Invalid backup file"
                )
            }
        }
    }

    fun restoreEncryptedBackupFromUri(uri: Uri, password: String) {
        viewModelScope.launch(Dispatchers.IO) {
            _backupState.value = _backupState.value.copy(
                isBusy = true,
                errorMessage = null,
                lastRestoreSummary = null
            )
            val result = runCatching {
                val resolver = getApplication<Application>().contentResolver
                val text = resolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("Unable to read backup file")
                repository.restoreEncryptedBackup(text, password).getOrThrow()
            }
            result.onSuccess { summary ->
                _backupState.value = _backupState.value.copy(
                    isBusy = false,
                    lastRestoreSummary = summary,
                    errorMessage = null
                )
                _statusBanner.value = if (uiState.value.settings.isBangla) {
                    "ব্যাকআপ থেকে ${summary.restoredMessages}টি মেসেজ পুনরুদ্ধার হয়েছে"
                } else {
                    "Restored ${summary.restoredMessages} messages & ${summary.restoredPeers} peers"
                }
            }.onFailure { err ->
                _backupState.value = _backupState.value.copy(
                    isBusy = false,
                    errorMessage = err.message ?: "Decryption failed"
                )
            }
        }
    }

    fun clearBackupFeedback() {
        _backupState.value = BackupUiState()
    }

    private fun resolveDisplayName(uri: Uri): String {
        val resolver = getApplication<Application>().contentResolver
        runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = cursor.getString(idx)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "simtalk-backup.stbak.json"
    }

    fun selectWalkieChannel(channelNumber: Int) {
        val preset = WalkieChannelPreset.PRESETS.firstOrNull { it.channelNumber == channelNumber } ?: return
        _walkieConfig.value = _walkieConfig.value.copy(selectedChannel = preset)
        if (uiState.value.settings.playRadioChirp) {
            walkieEngine.playRogerBeep(opening = true)
        }
    }

    fun selectWalkieCodec(profile: CellularCodecProfile) {
        _walkieConfig.value = _walkieConfig.value.copy(selectedCodec = profile)
    }

    fun toggleWalkieRecipient(phoneNumber: String) {
        val current = _walkieConfig.value.selectedRecipients
        val updated = if (phoneNumber in current) current - phoneNumber else current + phoneNumber
        _walkieConfig.value = _walkieConfig.value.copy(selectedRecipients = updated)
    }

    fun selectAllWalkieRecipients(selectAll: Boolean) {
        val all = if (selectAll) uiState.value.contacts.map { it.phoneNumber }.toSet() else emptySet()
        _walkieConfig.value = _walkieConfig.value.copy(selectedRecipients = all)
    }

    fun setDispatchSimAlerts(enabled: Boolean) {
        _walkieConfig.value = _walkieConfig.value.copy(dispatchSimAlerts = enabled)
    }

    fun setAutoPlayBroadcast(enabled: Boolean) {
        _walkieConfig.value = _walkieConfig.value.copy(autoPlayBroadcast = enabled)
    }

    fun toggleWalkieBroadcastTx() {
        if (walkieEngine.isTransmitting.value) {
            stopWalkieBroadcastTx()
        } else {
            startWalkieBroadcastTx()
        }
    }

    fun startWalkieBroadcastTx() {
        walkieEngine.startTransmit { errMsg ->
            _statusBanner.value = errMsg
        }
    }

    fun stopWalkieBroadcastTx() {
        if (!walkieEngine.isTransmitting.value) return
        val cfg = _walkieConfig.value
        val activeSim = uiState.value.simSlots.firstOrNull {
            it.slotIndex == uiState.value.settings.preferredSimSlot
        } ?: uiState.value.simSlots.firstOrNull()
        val processed = walkieEngine.stopTransmitAndEncode(
            profile = cfg.selectedCodec,
            signalDbm = activeSim?.dbm
        )
        val bandStr = activeSim?.rfMetrics?.bandLabel?.takeIf { it != "Pending" && it != "Unknown" }
            ?: cfg.selectedChannel.bandHint
        val recipients = cfg.selectedRecipients.toList()
        val itemId = System.currentTimeMillis()
        val caption = "CH${cfg.selectedChannel.channelNumber} Voice Broadcast (${processed.durationMs}ms, ${processed.frameCount} frames)"
        val item = WalkieBroadcastLogItem(
            id = itemId,
            channelNumber = cfg.selectedChannel.channelNumber,
            channelName = cfg.selectedChannel.name,
            senderLabel = "Local TX • SIM ${(activeSim?.slotIndex ?: uiState.value.settings.preferredSimSlot) + 1}",
            isOutgoing = true,
            codecLabel = cfg.selectedCodec.shortLabel,
            bandLabel = bandStr,
            durationMs = processed.durationMs,
            frameCount = processed.frameCount,
            encodedBytes = processed.encodedBytes,
            snrDb = processed.estimatedSnrDb,
            recipientCount = recipients.size,
            isEncrypted = cfg.selectedChannel.isEncryptedDefault,
            caption = caption,
            timestamp = itemId,
            samples = processed.samples,
            sampleRateHz = processed.sampleRateHz
        )
        _walkieConfig.value = _walkieConfig.value.copy(
            channelFeed = listOf(item) + _walkieConfig.value.channelFeed.take(29)
        )
        if (cfg.autoPlayBroadcast && processed.samples.isNotEmpty()) {
            walkieEngine.playSamples(itemId, processed.samples, processed.sampleRateHz)
        }
        if (p2pEngine.state.value.connectedPeers.isNotEmpty() && processed.samples.isNotEmpty()) {
            viewModelScope.launch {
                val sentPeers = p2pEngine.sendFreeWalkieAudio(
                    targetPeerNumbers = recipients,
                    senderName = p2pEngine.state.value.localDeviceName,
                    senderNumber = _localP2pNumber.value,
                    channelNumber = cfg.selectedChannel.channelNumber,
                    channelName = cfg.selectedChannel.name,
                    codecLabel = cfg.selectedCodec.shortLabel,
                    bandLabel = "Wi-Fi P2P Free",
                    snrDb = processed.estimatedSnrDb,
                    isEncrypted = cfg.selectedChannel.isEncryptedDefault,
                    samples = processed.samples,
                    sampleRateHz = processed.sampleRateHz
                )
                if (sentPeers > 0) {
                    _statusBanner.value = if (uiState.value.settings.isBangla) {
                        "বিনা খরচে ${sentPeers}টি ফোনে ওয়াকি ভয়েস পাঠানো হয়েছে (৳০)"
                    } else {
                        "Walkie voice transmitted free to $sentPeers phone(s) (৳0)"
                    }
                }
            }
        }
        if (cfg.dispatchSimAlerts && recipients.isNotEmpty()) {
            val slot = uiState.value.settings.preferredSimSlot
            recipients.forEach { dest ->
                telephonyEngine.sendSimPacket(
                    rawDestination = dest,
                    body = "[CH${cfg.selectedChannel.channelNumber} ${cfg.selectedChannel.name}] $caption",
                    packetType = PacketType.PTT,
                    preferredSlotIndex = slot
                )
            }
        }
    }

    fun simulateIncomingChannelBroadcast(customPhrase: String = "") {
        val cfg = _walkieConfig.value
        val activeSim = uiState.value.simSlots.firstOrNull {
            it.slotIndex == uiState.value.settings.preferredSimSlot
        } ?: uiState.value.simSlots.firstOrNull()
        val processed = CellularAudioCodec.synthesizePeerBroadcastBurst(
            profile = cfg.selectedCodec,
            signalDbm = activeSim?.dbm
        )
        val peerName = uiState.value.contacts.firstOrNull {
            it.phoneNumber in cfg.selectedRecipients
        }?.displayName ?: uiState.value.contacts.firstOrNull()?.displayName ?: "Peer Unit-${cfg.selectedChannel.channelNumber}01"
        val bandStr = activeSim?.rfMetrics?.bandLabel?.takeIf { it != "Pending" && it != "Unknown" }
            ?: cfg.selectedChannel.bandHint
        val itemId = System.currentTimeMillis()
        val phrase = customPhrase.trim().ifBlank {
            if (uiState.value.settings.isBangla) {
                "চ্যানেল ${cfg.selectedChannel.channelNumber} ক্লিয়ার আছে, কপি ওভার।"
            } else {
                "Channel ${cfg.selectedChannel.channelNumber} clear, copy you loud on ${cfg.selectedCodec.shortLabel}, over."
            }
        }
        val item = WalkieBroadcastLogItem(
            id = itemId,
            channelNumber = cfg.selectedChannel.channelNumber,
            channelName = cfg.selectedChannel.name,
            senderLabel = "$peerName • RX",
            isOutgoing = false,
            codecLabel = cfg.selectedCodec.shortLabel,
            bandLabel = bandStr,
            durationMs = processed.durationMs,
            frameCount = processed.frameCount,
            encodedBytes = processed.encodedBytes,
            snrDb = processed.estimatedSnrDb,
            recipientCount = cfg.selectedRecipients.size.coerceAtLeast(1),
            isEncrypted = cfg.selectedChannel.isEncryptedDefault,
            caption = phrase,
            timestamp = itemId,
            samples = processed.samples,
            sampleRateHz = processed.sampleRateHz
        )
        _walkieConfig.value = _walkieConfig.value.copy(
            channelFeed = listOf(item) + _walkieConfig.value.channelFeed.take(29)
        )
        if (cfg.autoPlayBroadcast) {
            walkieEngine.playSamples(itemId, processed.samples, processed.sampleRateHz)
            if (uiState.value.settings.autoSpeakPtt) {
                voiceEngine.speakAloud(phrase, uiState.value.settings.isBangla)
            }
        }
    }

    fun playOrStopBroadcastItem(item: WalkieBroadcastLogItem) {
        if (walkieEngine.playingItemId.value == item.id) {
            walkieEngine.stopPlayback()
        } else {
            walkieEngine.playSamples(item.id, item.samples, item.sampleRateHz)
        }
    }

    fun clearWalkieBroadcastFeed() {
        walkieEngine.stopPlayback()
        _walkieConfig.value = _walkieConfig.value.copy(channelFeed = emptyList())
    }

    fun discoverFreePeers() {
        p2pEngine.discoverPeers()
    }

    fun hostFreeP2pGroup() {
        p2pEngine.createHostGroup()
    }

    fun connectFreePeer(peer: DiscoveredP2pPeer) {
        p2pEngine.connectToPeer(peer)
    }

    fun connectFreeByIp(ip: String) {
        p2pEngine.connectByIpAddress(ip)
    }

    fun disconnectFreeP2p() {
        p2pEngine.disconnectAll()
    }

    fun setPreferFreeP2p(enabled: Boolean) {
        viewModelScope.launch { prefs.setPreferFreeP2p(enabled) }
    }

    override fun onCleared() {
        super.onCleared()
        telephonyEngine.stopMonitoring()
        voiceEngine.release()
        walkieEngine.release()
        p2pVoiceCallEngine.release()
        p2pEngine.stop()
    }

    private data class ExtraSnapshot(
        val statusBanner: String?,
        val lastE2eeSimulation: E2eeSimulationResult?,
        val backupState: BackupUiState,
        val walkieState: WalkieSimulatorState,
        val p2pState: ZeroCostP2pState,
        val p2pCallState: P2pVoiceCallState
    )

    private data class AudioSnapshot(
        val isListeningPtt: Boolean,
        val pttPartialText: String,
        val pttRmsLevel: Float,
        val isSpeakerOn: Boolean,
        val statusBanner: String?,
        val lastE2eeSimulation: E2eeSimulationResult?,
        val backupState: BackupUiState,
        val walkieState: WalkieSimulatorState,
        val p2pState: ZeroCostP2pState,
        val p2pCallState: P2pVoiceCallState
    )
}
