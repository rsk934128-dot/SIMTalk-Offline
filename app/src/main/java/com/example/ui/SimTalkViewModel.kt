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
import com.example.sim.EncryptedBackupEnvelope
import com.example.sim.OfflineVoiceEngine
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
    val walkieState: WalkieSimulatorState = WalkieSimulatorState()
)

class SimTalkViewModel(application: Application) : AndroidViewModel(application) {

    private val database = SimTalkDatabase.getInstance(application)
    private val repository = SimTalkRepository(database.simTalkDao())
    private val prefs = UserPreferencesRepository(application)
    val telephonyEngine = SimTelephonyEngine(application, repository)
    val voiceEngine = OfflineVoiceEngine(application)
    private val walkieEngine = WalkieAudioEngine(application)

    private val _selectedPeerNumber = MutableStateFlow<String?>(null)
    private val _statusBanner = MutableStateFlow<String?>(null)
    private val _lastE2eeSimulation = MutableStateFlow<E2eeSimulationResult?>(null)
    private val _backupState = MutableStateFlow(BackupUiState())
    private val _walkieConfig = MutableStateFlow(WalkieSimulatorState())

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
        combine(_statusBanner, _lastE2eeSimulation, _backupState, walkieLiveStateFlow) { banner, simResult, backup, walkie ->
            ExtraSnapshot(banner, simResult, backup, walkie)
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
            walkieState = extras.walkieState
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
            walkieState = audio.walkieState
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SimTalkUiState()
    )

    init {
        telephonyEngine.startMonitoring()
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

    fun sendTextPacket(rawDestination: String, text: String, slotOverride: Int? = null) {
        if (text.isBlank()) return
        val chosenSlot = slotOverride ?: uiState.value.settings.preferredSimSlot
        val result = telephonyEngine.sendSimPacket(
            rawDestination = rawDestination,
            body = text.trim(),
            packetType = PacketType.MSG,
            preferredSlotIndex = chosenSlot
        )
        result.onFailure { err ->
            _statusBanner.value = err.message ?: "Failed to send SIM packet"
        }
    }

    fun sendPttPacket(rawDestination: String, spokenText: String, slotOverride: Int? = null) {
        if (spokenText.isBlank()) return
        val chosenSlot = slotOverride ?: uiState.value.settings.preferredSimSlot
        voiceEngine.playPttChirp()
        val result = telephonyEngine.sendSimPacket(
            rawDestination = rawDestination,
            body = spokenText.trim(),
            packetType = PacketType.PTT,
            preferredSlotIndex = chosenSlot
        )
        result.onFailure { err ->
            _statusBanner.value = err.message ?: "Failed to transmit PTT packet"
        }
    }

    fun sendRingBeacon(rawDestination: String, slotOverride: Int? = null) {
        val chosenSlot = slotOverride ?: uiState.value.settings.preferredSimSlot
        voiceEngine.playRingBeacon()
        val result = telephonyEngine.sendSimPacket(
            rawDestination = rawDestination,
            body = "Ring Alert",
            packetType = PacketType.RING,
            preferredSlotIndex = chosenSlot
        )
        result.onSuccess {
            _statusBanner.value = if (uiState.value.settings.isBangla) {
                "অফলাইন রিং এলার্ট পাঠানো হয়েছে"
            } else {
                "Offline Ring Alert sent via SIM"
            }
        }.onFailure { err ->
            _statusBanner.value = err.message ?: "Failed to send Ring Alert"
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

    override fun onCleared() {
        super.onCleared()
        telephonyEngine.stopMonitoring()
        voiceEngine.release()
        walkieEngine.release()
    }

    private data class ExtraSnapshot(
        val statusBanner: String?,
        val lastE2eeSimulation: E2eeSimulationResult?,
        val backupState: BackupUiState,
        val walkieState: WalkieSimulatorState
    )

    private data class AudioSnapshot(
        val isListeningPtt: Boolean,
        val pttPartialText: String,
        val pttRmsLevel: Float,
        val isSpeakerOn: Boolean,
        val statusBanner: String?,
        val lastE2eeSimulation: E2eeSimulationResult?,
        val backupState: BackupUiState,
        val walkieState: WalkieSimulatorState
    )
}
