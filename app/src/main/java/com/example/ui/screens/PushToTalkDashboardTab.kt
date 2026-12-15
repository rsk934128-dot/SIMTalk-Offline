package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.SimMessageEntity
import com.example.sim.CellularCodecProfile
import com.example.sim.WalkieBroadcastLogItem
import com.example.ui.AppCopy
import com.example.ui.SimTalkUiState
import com.example.ui.components.WalkieBroadcastConsoleCard
import com.example.ui.components.WalkieBroadcastLogCard
import com.example.ui.components.WalkieFeedHeaderRow
import com.example.ui.components.ZeroCostP2pBannerStrip
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PushToTalkDashboardTab(
    uiState: SimTalkUiState,
    copy: AppCopy,
    onRequestPermissions: () -> Unit,
    onTogglePtt: (targetNumber: String) -> Unit,
    onSendPttText: (targetNumber: String, text: String) -> Unit,
    onPlaceCall: (targetNumber: String) -> Unit,
    onSendRingAlert: (targetNumber: String) -> Unit,
    onSpeakAloud: (String) -> Unit,
    onToggleAutoSpeak: (Boolean) -> Unit,
    onSelectWalkieChannel: (Int) -> Unit,
    onSelectWalkieCodec: (CellularCodecProfile) -> Unit,
    onToggleWalkieRecipient: (String) -> Unit,
    onSelectAllWalkieRecipients: (Boolean) -> Unit,
    onToggleDispatchSim: (Boolean) -> Unit,
    onToggleAutoPlayBroadcast: (Boolean) -> Unit,
    onToggleWalkieTx: () -> Unit,
    onSimulateWalkieRx: () -> Unit,
    onPlayWalkieItem: (WalkieBroadcastLogItem) -> Unit,
    onClearWalkieFeed: () -> Unit,
    onDiscoverFreePeers: () -> Unit,
    modifier: Modifier = Modifier
) {
    var targetNumber by rememberSaveable { mutableStateOf("") }
    var pttTextDraft by rememberSaveable { mutableStateOf("") }
    var simulatorMode by rememberSaveable { mutableStateOf(true) }

    LaunchedEffect(uiState.contacts) {
        if (targetNumber.isBlank() && uiState.contacts.isNotEmpty()) {
            targetNumber = uiState.contacts.first().phoneNumber
        }
    }

    val hasValidTarget = targetNumber.any { it.isDigit() }
    val activeSim = uiState.simSlots.firstOrNull {
        it.slotIndex == uiState.settings.preferredSimSlot
    } ?: uiState.simSlots.firstOrNull()

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = simulatorMode,
                        onClick = { simulatorMode = true },
                        label = { Text(copy.walkieModeSimulator, maxLines = 1) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ptt_mode_simulator_chip")
                    )
                    FilterChip(
                        selected = !simulatorMode,
                        onClick = { simulatorMode = false },
                        label = { Text(copy.walkieModeDirectPtt, maxLines = 1) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ptt_mode_direct_chip")
                    )
                }
            }

            if (simulatorMode) {
                item {
                    ZeroCostP2pBannerStrip(
                        p2pState = uiState.p2pState,
                        copy = copy,
                        onQuickScan = onDiscoverFreePeers
                    )
                }

                item {
                    WalkieBroadcastConsoleCard(
                        walkieState = uiState.walkieState,
                        activeSim = activeSim,
                        contacts = uiState.contacts,
                        hasRecordAudio = uiState.permissions.hasRecordAudio,
                        copy = copy,
                        onRequestPermissions = onRequestPermissions,
                        onSelectChannel = onSelectWalkieChannel,
                        onSelectCodec = onSelectWalkieCodec,
                        onToggleRecipient = onToggleWalkieRecipient,
                        onSelectAllRecipients = onSelectAllWalkieRecipients,
                        onToggleDispatchSim = onToggleDispatchSim,
                        onToggleAutoPlay = onToggleAutoPlayBroadcast,
                        onToggleTx = onToggleWalkieTx,
                        onSimulateRx = onSimulateWalkieRx
                    )
                }

                item {
                    WalkieFeedHeaderRow(
                        count = uiState.walkieState.channelFeed.size,
                        onClearFeed = onClearWalkieFeed
                    )
                }

                if (uiState.walkieState.channelFeed.isEmpty()) {
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Row(
                                modifier = Modifier.padding(18.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.GraphicEq,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = copy.walkieEmptyFeed,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(items = uiState.walkieState.channelFeed, key = { it.id }) { item ->
                        WalkieBroadcastLogCard(
                            item = item,
                            isPlaying = uiState.walkieState.playingItemId == item.id,
                            onPlayToggle = { onPlayWalkieItem(item) }
                        )
                    }
                }
            } else {
                item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = copy.pttChannelTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = copy.pttChannelSubtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            FilterChip(
                                selected = uiState.settings.autoSpeakPtt,
                                onClick = { onToggleAutoSpeak(!uiState.settings.autoSpeakPtt) },
                                label = { Text("Auto-TTS") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                modifier = Modifier.testTag("ptt_tab_auto_tts_chip")
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        if (uiState.contacts.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                uiState.contacts.forEach { peer ->
                                    FilterChip(
                                        selected = targetNumber == peer.phoneNumber,
                                        onClick = { targetNumber = peer.phoneNumber },
                                        label = {
                                            Text(
                                                text = peer.displayName,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        modifier = Modifier.testTag("ptt_peer_chip_${peer.phoneNumber}")
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                        }

                        OutlinedTextField(
                            value = targetNumber,
                            onValueChange = { targetNumber = it },
                            label = { Text(copy.pttTargetLabel) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ptt_target_number_input")
                        )

                        Spacer(modifier = Modifier.height(20.dp))

                        PttConsoleOrbButton(
                            isListening = uiState.isListeningPtt,
                            rmsLevel = uiState.pttRmsLevel,
                            enabled = hasValidTarget,
                            onClick = { onTogglePtt(targetNumber) }
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = if (uiState.isListeningPtt) copy.pttListeningLabel else copy.pttHoldLabel,
                            style = MaterialTheme.typography.titleSmall,
                            color = if (uiState.isListeningPtt) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.secondary
                            },
                            fontWeight = FontWeight.SemiBold
                        )

                        AnimatedVisibility(visible = uiState.pttPartialText.isNotBlank()) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 10.dp),
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            ) {
                                Text(
                                    text = uiState.pttPartialText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = pttTextDraft,
                                onValueChange = { pttTextDraft = it },
                                placeholder = { Text("Type PTT voice packet...") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("ptt_text_draft_input")
                            )
                            FilledIconButton(
                                onClick = {
                                    if (hasValidTarget && pttTextDraft.isNotBlank()) {
                                        onSendPttText(targetNumber, pttTextDraft)
                                        pttTextDraft = ""
                                    }
                                },
                                enabled = hasValidTarget && pttTextDraft.isNotBlank(),
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.secondary,
                                    contentColor = MaterialTheme.colorScheme.onSecondary
                                ),
                                modifier = Modifier
                                    .size(50.dp)
                                    .testTag("ptt_send_text_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                    contentDescription = stringResource(R.string.action_send)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { onPlaceCall(targetNumber) },
                                enabled = hasValidTarget,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("ptt_sim_call_button")
                            ) {
                                Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(copy.quickCall)
                            }
                            OutlinedButton(
                                onClick = { onSendRingAlert(targetNumber) },
                                enabled = hasValidTarget,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("ptt_ring_alert_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.NotificationsActive,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(copy.sendRingAlert)
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = copy.pttRecentLogTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            if (uiState.recentPttMessages.isEmpty()) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Row(
                            modifier = Modifier.padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.GraphicEq,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = copy.pttEmptyLog,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                    items(items = uiState.recentPttMessages, key = { it.id }) { msg ->
                        PttFeedCard(
                            message = msg,
                            onSpeakAloud = { onSpeakAloud(msg.body) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PttConsoleOrbButton(
    isListening: Boolean,
    rmsLevel: Float,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val animatedRms by animateFloatAsState(
        targetValue = if (isListening) rmsLevel.coerceIn(0.15f, 1f) else 0f,
        animationSpec = tween(120),
        label = "ptt_orb_rms"
    )
    val ringColor = if (isListening) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.secondary
    }

    Box(
        modifier = Modifier.size(144.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val outerRadius = size.minDimension * (0.38f + animatedRms * 0.12f)
            val midRadius = size.minDimension * (0.33f + animatedRms * 0.06f)
            drawCircle(
                color = ringColor.copy(alpha = if (isListening) 0.25f else 0.14f),
                radius = outerRadius
            )
            drawCircle(
                color = ringColor.copy(alpha = if (isListening) 0.45f else 0.26f),
                radius = midRadius,
                style = Stroke(width = 3.dp.toPx())
            )
        }

        FilledIconButton(
            onClick = onClick,
            enabled = enabled,
            shape = CircleShape,
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = if (isListening) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.secondary
                },
                contentColor = if (isListening) {
                    MaterialTheme.colorScheme.onError
                } else {
                    MaterialTheme.colorScheme.onSecondary
                }
            ),
            modifier = Modifier
                .size(88.dp)
                .testTag("dashboard_ptt_orb_button")
        ) {
            Icon(
                imageVector = if (isListening) Icons.Default.Stop else Icons.Default.Mic,
                contentDescription = stringResource(R.string.cd_ptt_mic),
                modifier = Modifier.size(38.dp)
            )
        }
    }
}

@Composable
private fun PttFeedCard(
    message: SimMessageEntity,
    onSpeakAloud: () -> Unit
) {
    val timeText = remember(message.timestamp) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(message.timestamp))
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(
                        if (message.isIncoming) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.GraphicEq,
                    contentDescription = null,
                    tint = if (message.isIncoming) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    }
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${if (message.isIncoming) "RX" else "TX"} • ${message.peerNumber} • SIM ${message.simSlot + 1}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
                Text(
                    text = message.body,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "$timeText • ${message.deliveryStatus.name}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = onSpeakAloud,
                modifier = Modifier.testTag("ptt_feed_speak_${message.id}")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = stringResource(R.string.cd_speak_aloud),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
