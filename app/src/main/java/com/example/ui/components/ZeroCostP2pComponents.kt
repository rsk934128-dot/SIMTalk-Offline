package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PhonelinkSetup
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.sim.DiscoveredP2pPeer
import com.example.sim.P2pCallPhase
import com.example.sim.P2pVoiceCallState
import com.example.sim.ZeroCostP2pState
import com.example.ui.AppCopy
import kotlinx.coroutines.delay

@Composable
fun ZeroCostP2pCard(
    p2pState: ZeroCostP2pState,
    hasNearbyWifiPermission: Boolean,
    copy: AppCopy,
    onRequestPermissions: () -> Unit,
    onDiscoverPeers: () -> Unit,
    onHostGroup: () -> Unit,
    onConnectPeer: (DiscoveredP2pPeer) -> Unit,
    onConnectByIp: (String) -> Unit,
    onDisconnectAll: () -> Unit,
    onOpenPeer: (String) -> Unit,
    onCallPeer: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showIpConnect by rememberSaveable { mutableStateOf(false) }
    var manualIp by rememberSaveable { mutableStateOf("192.168.43.1") }

    val isConnected = p2pState.connectedPeers.isNotEmpty()
    val accent = if (isConnected) {
        MaterialTheme.colorScheme.secondary
    } else {
        MaterialTheme.colorScheme.primary
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (isConnected) 1.5.dp else 1.dp,
            color = accent.copy(alpha = if (isConnected) 0.75f else 0.45f)
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = accent.copy(alpha = 0.16f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.WifiTethering,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier
                                .padding(8.dp)
                                .size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = copy.p2pCardTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = copy.p2pCardSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = accent.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = if (isConnected) "${p2pState.connectedPeers.size} LIVE" else copy.p2pZeroCostTag,
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "${copy.p2pMyIdLabel}: ${p2pState.localPeerNumber.ifBlank { "..." }} (${p2pState.localDeviceName})" +
                            if (p2pState.localIpAddress.isNotBlank()) " • ${p2pState.localIpAddress}" else "",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = p2pState.statusText,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isConnected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (!hasNearbyWifiPermission) {
                OutlinedButton(
                    onClick = onRequestPermissions,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("p2p_grant_wifi_permission_button")
                ) {
                    Icon(Icons.Default.PhonelinkSetup, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(copy.p2pGrantWifiPermButton)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onDiscoverPeers,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("p2p_scan_peers_button")
                ) {
                    Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(copy.p2pScanButton, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                FilledTonalButton(
                    onClick = onHostGroup,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("p2p_host_group_button")
                ) {
                    Icon(Icons.Default.Hub, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(copy.p2pHostButton, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = { showIpConnect = !showIpConnect },
                    modifier = Modifier.testTag("p2p_toggle_ip_button")
                ) {
                    Text(if (showIpConnect) copy.cancelLabel else copy.p2pManualIpToggle)
                }
                if (isConnected) {
                    TextButton(
                        onClick = onDisconnectAll,
                        modifier = Modifier.testTag("p2p_disconnect_button")
                    ) {
                        Icon(
                            Icons.Default.LinkOff,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.error
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(copy.p2pDisconnectLabel, color = MaterialTheme.colorScheme.error)
                    }
                }
            }

            AnimatedVisibility(visible = showIpConnect) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = manualIp,
                        onValueChange = { manualIp = it },
                        label = { Text(copy.p2pIpHint) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("p2p_manual_ip_input")
                    )
                    Button(
                        onClick = {
                            if (manualIp.isNotBlank()) {
                                onConnectByIp(manualIp)
                            }
                        },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("p2p_manual_ip_connect_button")
                    ) {
                        Text(copy.p2pConnectLabel)
                    }
                }
            }

            if (p2pState.connectedPeers.isNotEmpty()) {
                Text(
                    text = copy.p2pConnectedPhonesTitle,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.secondary,
                    fontWeight = FontWeight.Bold
                )
                p2pState.connectedPeers.forEach { peer ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = peer.deviceName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${peer.peerNumber} • ${peer.transportLabel}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            FilledIconButton(
                                onClick = { onCallPeer(peer.peerNumber) },
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.secondary,
                                    contentColor = MaterialTheme.colorScheme.onSecondary
                                ),
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("p2p_call_peer_${peer.peerNumber}")
                            ) {
                                Icon(
                                    Icons.Default.Call,
                                    contentDescription = if (copy.isBangla) "ফ্রি অ্যাপ কল" else "Free App Call"
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Button(
                                onClick = { onOpenPeer(peer.peerNumber) },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("p2p_chat_peer_${peer.peerNumber}")
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.Chat,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(copy.p2pChatFreeLabel)
                            }
                        }
                    }
                }
            }

            val unconnectedDiscovered = p2pState.discoveredPeers.filter { disc ->
                p2pState.connectedPeers.none { it.ipAddress == disc.ipAddress && !disc.ipAddress.isNullOrBlank() } &&
                    !disc.isConnected
            }
            if (unconnectedDiscovered.isNotEmpty()) {
                Text(
                    text = copy.p2pNearbyPhonesTitle,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                unconnectedDiscovered.forEach { peer ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = peer.deviceName,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = peer.statusLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            AssistChip(
                                onClick = { onConnectPeer(peer) },
                                label = { Text(copy.p2pConnectLabel) },
                                modifier = Modifier.testTag("p2p_connect_discovered_${peer.id}")
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ZeroCostP2pBannerStrip(
    p2pState: ZeroCostP2pState,
    copy: AppCopy,
    onQuickScan: () -> Unit,
    modifier: Modifier = Modifier
) {
    val connectedCount = p2pState.connectedPeers.size
    val accent = if (connectedCount > 0) {
        MaterialTheme.colorScheme.secondary
    } else {
        MaterialTheme.colorScheme.primary
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = accent.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Default.WifiTethering,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (connectedCount > 0) {
                        copy.p2pWalkieLiveReady(connectedCount)
                    } else {
                        copy.p2pWalkieOfflineReady
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (connectedCount == 0) {
                Spacer(modifier = Modifier.width(8.dp))
                TextButton(onClick = onQuickScan) {
                    Text(copy.p2pScanButton)
                }
            }
        }
    }
}

@Composable
fun FreeP2pCallBanner(
    callState: P2pVoiceCallState,
    isBangla: Boolean,
    onAccept: () -> Unit,
    onDeclineOrEnd: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (callState.phase == P2pCallPhase.IDLE) return

    var elapsedSeconds by rememberSaveable(callState.callId, callState.phase) { mutableLongStateOf(0L) }
    LaunchedEffect(callState.phase, callState.connectedAtMs) {
        if (callState.phase == P2pCallPhase.ACTIVE) {
            val base = callState.connectedAtMs ?: System.currentTimeMillis()
            while (true) {
                elapsedSeconds = ((System.currentTimeMillis() - base) / 1000L).coerceAtLeast(0L)
                delay(500L)
            }
        } else {
            elapsedSeconds = 0L
        }
    }

    val mins = elapsedSeconds / 60L
    val secs = elapsedSeconds % 60L
    val timerText = remember(elapsedSeconds) {
        "%02d:%02d".format(mins, secs)
    }

    val containerColor = when (callState.phase) {
        P2pCallPhase.INCOMING_RINGING -> MaterialTheme.colorScheme.primaryContainer
        P2pCallPhase.OUTGOING_RINGING -> MaterialTheme.colorScheme.tertiaryContainer
        P2pCallPhase.ACTIVE -> MaterialTheme.colorScheme.secondaryContainer
        P2pCallPhase.IDLE -> MaterialTheme.colorScheme.surface
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .testTag("free_p2p_call_banner"),
        shape = MaterialTheme.shapes.large,
        color = containerColor,
        tonalElevation = 6.dp,
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = callState.peerName.ifBlank { callState.peerNumber },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subtitle = when (callState.phase) {
                        P2pCallPhase.INCOMING_RINGING ->
                            if (isBangla) "অ্যাপ-টু-অ্যাপ ফ্রি কল আসছে (৳০)..." else "Incoming Free App Call (৳0)..."
                        P2pCallPhase.OUTGOING_RINGING ->
                            if (isBangla) "অ্যাপে রিং হচ্ছে (৳০)..." else "Ringing inside App (৳0)..."
                        P2pCallPhase.ACTIVE ->
                            if (isBangla) "ফ্রি ভয়েস কল চালু • $timerText (৳০)" else "Free App Voice Call • $timerText (৳0)"
                        P2pCallPhase.IDLE -> ""
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (callState.phase == P2pCallPhase.INCOMING_RINGING) {
                    Button(
                        onClick = onAccept,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("free_call_accept_button")
                    ) {
                        Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isBangla) "ধরুন" else "Accept")
                    }
                } else if (callState.phase == P2pCallPhase.ACTIVE) {
                    FilledIconButton(
                        onClick = onToggleMute,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = if (callState.isMuted) {
                                MaterialTheme.colorScheme.errorContainer
                            } else {
                                MaterialTheme.colorScheme.surface
                            }
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("free_call_mute_button")
                    ) {
                        Icon(
                            imageVector = if (callState.isMuted) Icons.Default.MicOff else Icons.Default.Mic,
                            contentDescription = if (isBangla) "মিউট" else "Mute"
                        )
                    }
                    FilledIconButton(
                        onClick = onToggleSpeaker,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = if (callState.isSpeakerOn) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                            contentColor = if (callState.isSpeakerOn) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("free_call_speaker_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = if (isBangla) "স্পিকার" else "Speaker"
                        )
                    }
                }

                Button(
                    onClick = onDeclineOrEnd,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("free_call_end_button")
                ) {
                    Icon(Icons.Default.CallEnd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        if (callState.phase == P2pCallPhase.INCOMING_RINGING) {
                            if (isBangla) "কাটুন" else "Decline"
                        } else {
                            if (isBangla) "কল শেষ" else "End Call"
                        }
                    )
                }
            }
        }
    }
}
