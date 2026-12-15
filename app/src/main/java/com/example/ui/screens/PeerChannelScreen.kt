package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.DeliveryStatus
import com.example.data.local.PacketType
import com.example.data.local.PeerContactEntity
import com.example.data.local.SimMessageEntity
import com.example.ui.AppCopy
import com.example.ui.SimTalkUiState
import com.example.ui.components.E2eeSecurityDialog
import com.example.ui.components.EncryptedBackupDialog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PeerChannelScreen(
    peerNumber: String,
    peerName: String,
    peerContact: PeerContactEntity?,
    messages: List<SimMessageEntity>,
    uiState: SimTalkUiState,
    copy: AppCopy,
    onBack: () -> Unit,
    onPlaceCall: () -> Unit,
    onSendRingAlert: () -> Unit,
    onSendText: (String) -> Unit,
    onTogglePtt: () -> Unit,
    onSpeakAloud: (String) -> Unit,
    onSelectSimSlot: (Int) -> Unit,
    onToggleE2ee: (Boolean) -> Unit,
    onPairPassphrase: (String) -> Unit,
    onSendKeyExchange: () -> Unit,
    onRunLoopbackSim: (sampleText: String, recordInChat: Boolean) -> Unit,
    onClearLoopbackSim: () -> Unit,
    onExportBackupToUri: (Uri, String, String?) -> Unit,
    onInspectBackupUri: (Uri) -> Unit,
    onRestoreBackupFromUri: (Uri, String) -> Unit,
    onClearBackupFeedback: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    var draftText by rememberSaveable { mutableStateOf("") }
    var showSecurityDialog by remember { mutableStateOf(false) }
    var showBackupDialog by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val isE2eeArmed = peerContact?.isE2eeEnabled == true
    val keyFp = peerContact?.keyFingerprint?.takeIf { it.isNotBlank() }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    val quickPhrases = remember(copy.isBangla) {
        if (copy.isBangla) {
            listOf("কল ধরো", "এখন ফ্রি আছি", "কোথায় আছো?", "পৌঁছে গেছি", "কথা শোনা যাচ্ছে?")
        } else {
            listOf("Call me now", "Free to talk", "Where are you?", "Reached safely", "Copy that")
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("peer_channel_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = peerName,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val isP2pActive = uiState.p2pState.connectedPeers.isNotEmpty()
                        Text(
                            text = if (isP2pActive) {
                                "$peerNumber • ${if (copy.isBangla) "ফ্রি Wi-Fi P2P (৳০)" else "Free Wi-Fi P2P (৳0)"}"
                            } else {
                                "$peerNumber • SIM ${uiState.settings.preferredSimSlot + 1}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                },
                actions = {
                    if (uiState.simSlots.size > 1) {
                        val nextSlot = if (uiState.settings.preferredSimSlot == 0) 1 else 0
                        AssistChip(
                            onClick = { onSelectSimSlot(nextSlot) },
                            label = { Text("SIM ${uiState.settings.preferredSimSlot + 1}") },
                            modifier = Modifier.testTag("chat_sim_toggle_chip")
                        )
                    }
                    IconButton(
                        onClick = onSendRingAlert,
                        modifier = Modifier.testTag("chat_ring_alert_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.NotificationsActive,
                            contentDescription = stringResource(R.string.action_ring_peer),
                            tint = MaterialTheme.colorScheme.tertiary
                        )
                    }
                    FilledIconButton(
                        onClick = onPlaceCall,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .testTag("chat_sim_call_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Call,
                            contentDescription = stringResource(R.string.cd_call_peer)
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .imePadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(MaterialTheme.shapes.small)
                            .clickable { showSecurityDialog = true }
                            .testTag("chat_e2ee_shield_chip"),
                        shape = MaterialTheme.shapes.small,
                        color = if (isE2eeArmed) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (isE2eeArmed) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                            } else {
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                            }
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isE2eeArmed) Icons.Default.VerifiedUser else Icons.Default.LockOpen,
                                contentDescription = copy.e2eeTitle,
                                tint = if (isE2eeArmed) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isE2eeArmed) {
                                    "AES-256-GCM ${copy.e2eeArmed} • ${keyFp ?: "PAIRED"}"
                                } else {
                                    "${copy.e2eePlain} SIM • Tap to arm E2EE / Simulate"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "Configure",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            onClearBackupFeedback()
                            showBackupDialog = true
                        },
                        modifier = Modifier.testTag("chat_export_backup_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.SaveAlt,
                            contentDescription = copy.backupExportAction,
                            tint = MaterialTheme.colorScheme.secondary
                        )
                    }
                }

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (messages.isEmpty()) {
                        item {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                Column(
                                    modifier = Modifier.padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.GraphicEq,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(32.dp)
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = copy.emptyChatHint,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        items(items = messages, key = { it.id }) { msg ->
                            SimMessageBubble(
                                message = msg,
                                copy = copy,
                                onSpeakAloud = { onSpeakAloud(msg.body) }
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = uiState.isListeningPtt) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PttPulseOrb(rmsLevel = uiState.pttRmsLevel)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = copy.pttListeningLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    fontWeight = FontWeight.Bold
                                )
                                if (uiState.pttPartialText.isNotBlank()) {
                                    Text(
                                        text = uiState.pttPartialText,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    quickPhrases.forEach { phrase ->
                        AssistChip(
                            onClick = { onSendText(phrase) },
                            label = { Text(phrase) }
                        )
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 4.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledIconButton(
                            onClick = onTogglePtt,
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = if (uiState.isListeningPtt) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.secondary
                                },
                                contentColor = if (uiState.isListeningPtt) {
                                    MaterialTheme.colorScheme.onError
                                } else {
                                    MaterialTheme.colorScheme.onSecondary
                                }
                            ),
                            modifier = Modifier
                                .size(50.dp)
                                .testTag("ptt_mic_button")
                        ) {
                            Icon(
                                imageVector = if (uiState.isListeningPtt) Icons.Default.Stop else Icons.Default.Mic,
                                contentDescription = stringResource(R.string.cd_ptt_mic)
                            )
                        }

                        OutlinedTextField(
                            value = draftText,
                            onValueChange = { draftText = it },
                            placeholder = {
                                Text(
                                    text = if (isE2eeArmed) {
                                        "Encrypted SIM message (AES-GCM)..."
                                    } else {
                                        copy.messageHint
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("chat_message_input")
                        )

                        FilledIconButton(
                            onClick = {
                                val outgoing = draftText.trim()
                                if (outgoing.isNotEmpty()) {
                                    onSendText(outgoing)
                                    draftText = ""
                                }
                            },
                            enabled = draftText.isNotBlank(),
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .size(50.dp)
                                .testTag("chat_send_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = stringResource(R.string.action_send)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSecurityDialog) {
        E2eeSecurityDialog(
            peerName = peerName,
            peerNumber = peerNumber,
            peerContact = peerContact,
            simulationResult = uiState.lastE2eeSimulation,
            copy = copy,
            onDismiss = {
                showSecurityDialog = false
                onClearLoopbackSim()
            },
            onToggleE2ee = onToggleE2ee,
            onPairPassphrase = onPairPassphrase,
            onSendKeyExchange = onSendKeyExchange,
            onRunSimulation = onRunLoopbackSim
        )
    }

    if (showBackupDialog) {
        EncryptedBackupDialog(
            backupState = uiState.backupState,
            copy = copy,
            initialRestoreTab = false,
            peerNumberFilter = peerNumber,
            peerDisplayName = peerName,
            onDismiss = {
                showBackupDialog = false
                onClearBackupFeedback()
            },
            onExportToUri = onExportBackupToUri,
            onInspectBackupUri = onInspectBackupUri,
            onRestoreFromUri = onRestoreBackupFromUri
        )
    }
}

@Composable
private fun PttPulseOrb(rmsLevel: Float) {
    val activeColor = MaterialTheme.colorScheme.primary
    Canvas(modifier = Modifier.size(34.dp)) {
        val baseRadius = size.minDimension * 0.28f
        val dynamicRadius = baseRadius + (size.minDimension * 0.22f * rmsLevel.coerceIn(0f, 1f))
        drawCircle(color = activeColor.copy(alpha = 0.28f), radius = dynamicRadius)
        drawCircle(color = activeColor, radius = baseRadius)
    }
}

@Composable
private fun SimMessageBubble(
    message: SimMessageEntity,
    copy: AppCopy,
    onSpeakAloud: () -> Unit
) {
    val alignment = if (message.isIncoming) Alignment.Start else Alignment.End
    val timeText = remember(message.timestamp) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(message.timestamp))
    }
    var showCipherWire by rememberSaveable(message.id) { mutableStateOf(false) }

    val bubbleColor = when {
        message.packetType == PacketType.RING -> MaterialTheme.colorScheme.tertiaryContainer
        message.isIncoming -> MaterialTheme.colorScheme.surfaceVariant
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    val contentColor = when {
        message.packetType == PacketType.RING -> MaterialTheme.colorScheme.onTertiaryContainer
        message.isIncoming -> MaterialTheme.colorScheme.onSurface
        else -> MaterialTheme.colorScheme.onPrimaryContainer
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = alignment
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 316.dp),
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (message.isIncoming) 4.dp else 18.dp,
                bottomEnd = if (message.isIncoming) 18.dp else 4.dp
            ),
            color = bubbleColor,
            border = BorderStroke(
                1.dp,
                when {
                    message.isEncrypted -> MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                    message.packetType == PacketType.PTT -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.65f)
                    else -> Color.Transparent
                }
            )
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                if (message.packetType != PacketType.MSG || message.isEncrypted) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (message.packetType != PacketType.MSG) {
                            Icon(
                                imageVector = if (message.packetType == PacketType.PTT) {
                                    Icons.Default.GraphicEq
                                } else {
                                    Icons.Default.NotificationsActive
                                },
                                contentDescription = null,
                                tint = contentColor,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (message.packetType == PacketType.PTT) "PTT VOICE" else "RING ALERT",
                                style = MaterialTheme.typography.labelSmall,
                                color = contentColor,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (message.isEncrypted) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = "AES-256-GCM encrypted",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "AES-GCM",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = message.body,
                        style = MaterialTheme.typography.bodyLarge,
                        color = contentColor,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (message.packetType != PacketType.RING) {
                        Spacer(modifier = Modifier.width(6.dp))
                        IconButton(
                            onClick = onSpeakAloud,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("speak_msg_${message.id}")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(contentColor.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = stringResource(R.string.cd_speak_aloud),
                                    tint = contentColor,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = showCipherWire && message.wireCiphertext.isNotBlank()) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        shape = MaterialTheme.shapes.extraSmall,
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
                    ) {
                        Text(
                            text = message.wireCiphertext,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                val statusText = when (message.deliveryStatus) {
                    DeliveryStatus.SENDING -> "Sending via SIM..."
                    DeliveryStatus.SENT -> "Sent • SIM ${message.simSlot + 1}"
                    DeliveryStatus.DELIVERED -> "Delivered • SIM ${message.simSlot + 1}"
                    DeliveryStatus.FAILED -> "Failed (Check SIM/Balance)"
                    DeliveryStatus.RECEIVED -> "Received • SIM ${message.simSlot + 1}"
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "$timeText • $statusText",
                        style = MaterialTheme.typography.labelSmall,
                        color = contentColor.copy(alpha = 0.78f)
                    )
                    if (message.wireCiphertext.isNotBlank()) {
                        Text(
                            text = if (showCipherWire) copy.e2eeHideWire else copy.e2eeInspectWire,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(MaterialTheme.shapes.extraSmall)
                                .clickable { showCipherWire = !showCipherWire }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                                .testTag("inspect_cipher_${message.id}")
                        )
                    }
                }
            }
        }
    }
}
