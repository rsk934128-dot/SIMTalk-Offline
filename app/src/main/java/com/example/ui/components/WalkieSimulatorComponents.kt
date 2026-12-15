package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.PeerContactEntity
import com.example.sim.CellularCodecProfile
import com.example.sim.SimSlotInfo
import com.example.sim.WalkieBroadcastLogItem
import com.example.sim.WalkieChannelPreset
import com.example.sim.WalkieSimulatorState
import com.example.ui.AppCopy
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun WalkieBroadcastConsoleCard(
    walkieState: WalkieSimulatorState,
    activeSim: SimSlotInfo?,
    contacts: List<PeerContactEntity>,
    hasRecordAudio: Boolean,
    copy: AppCopy,
    onRequestPermissions: () -> Unit,
    onSelectChannel: (Int) -> Unit,
    onSelectCodec: (CellularCodecProfile) -> Unit,
    onToggleRecipient: (String) -> Unit,
    onSelectAllRecipients: (Boolean) -> Unit,
    onToggleDispatchSim: (Boolean) -> Unit,
    onToggleAutoPlay: (Boolean) -> Unit,
    onToggleTx: () -> Unit,
    onSimulateRx: () -> Unit
) {
    val activeChannel = walkieState.selectedChannel
    val radioGlow by animateColorAsState(
        targetValue = if (walkieState.isTransmitting) {
            MaterialTheme.colorScheme.error
        } else {
            MaterialTheme.colorScheme.primary
        },
        label = "tx_glow"
    )

    val rfBandText = activeSim?.rfMetrics?.let { rf ->
        if (rf.bandLabel != "Pending" && rf.bandLabel != "Unknown") {
            "${activeSim.networkTypeLabel} • ${rf.bandLabel} (${rf.formattedFrequency})"
        } else {
            "${activeSim.networkTypeLabel} • ${activeChannel.bandHint}"
        }
    } ?: "Offline RF Channel • ${activeChannel.bandHint}"

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.5.dp, radioGlow.copy(alpha = if (walkieState.isTransmitting) 0.85f else 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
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
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Icon(
                            imageVector = Icons.Default.Radio,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .padding(8.dp)
                                .size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = copy.walkieChannelHeader,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "CH 0${activeChannel.channelNumber} • ${activeChannel.name} (${activeChannel.subChannelCode})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                if (activeChannel.isEncryptedDefault) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = "Encrypted channel",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Default.CellTower,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = rfBandText,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    activeSim?.dbm?.let { dbm ->
                        Text(
                            text = "$dbm dBm",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                WalkieChannelPreset.PRESETS.forEach { preset ->
                    FilterChip(
                        selected = preset.channelNumber == activeChannel.channelNumber,
                        onClick = { onSelectChannel(preset.channelNumber) },
                        label = { Text("CH 0${preset.channelNumber}") },
                        modifier = Modifier.testTag("walkie_channel_chip_${preset.channelNumber}")
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CellularCodecProfile.entries.forEach { codec ->
                    FilterChip(
                        selected = codec == walkieState.selectedCodec,
                        onClick = { onSelectCodec(codec) },
                        label = { Text(codec.shortLabel) },
                        modifier = Modifier.testTag("walkie_codec_${codec.name}")
                    )
                }
            }

            if (contacts.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Channel Audience (${walkieState.selectedRecipients.size}/${contacts.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(
                            onClick = {
                                val selectAll = walkieState.selectedRecipients.size < contacts.size
                                onSelectAllRecipients(selectAll)
                            }
                        ) {
                            Text(
                                if (walkieState.selectedRecipients.size < contacts.size) "Select All" else "Loopback Only"
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        contacts.forEach { peer ->
                            val selected = peer.phoneNumber in walkieState.selectedRecipients
                            FilterChip(
                                selected = selected,
                                onClick = { onToggleRecipient(peer.phoneNumber) },
                                label = { Text(peer.displayName, maxLines = 1) },
                                modifier = Modifier.testTag("walkie_recipient_${peer.phoneNumber}")
                            )
                        }
                    }
                }
            }

            WalkieWaveformMeter(
                bars = walkieState.waveformBars,
                isTransmitting = walkieState.isTransmitting,
                elapsedMs = walkieState.txElapsedMs
            )

            if (!hasRecordAudio) {
                OutlinedButton(
                    onClick = onRequestPermissions,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("walkie_grant_mic_button")
                ) {
                    Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(copy.enablePermissions)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onToggleTx,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (walkieState.isTransmitting) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        }
                    ),
                    modifier = Modifier
                        .weight(1.2f)
                        .heightIn(min = 54.dp)
                        .testTag("walkie_broadcast_tx_button")
                ) {
                    Icon(
                        imageVector = if (walkieState.isTransmitting) Icons.Default.Stop else Icons.Default.Mic,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (walkieState.isTransmitting) "Stop TX" else "TX Broadcast",
                        maxLines = 1,
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedButton(
                    onClick = onSimulateRx,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 54.dp)
                        .testTag("walkie_simulate_rx_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.GraphicEq,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(copy.walkieSimulateRx, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            Text(
                text = if (walkieState.isTransmitting) copy.walkieTxLiveHint else copy.walkieTxIdleHint,
                style = MaterialTheme.typography.labelSmall,
                color = if (walkieState.isTransmitting) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = copy.walkieAutoPlayLabel,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = walkieState.autoPlayBroadcast,
                    onCheckedChange = onToggleAutoPlay,
                    modifier = Modifier.testTag("walkie_autoplay_switch")
                )
            }

            if (contacts.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = copy.walkieDispatchSimLabel,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = walkieState.dispatchSimAlerts,
                        onCheckedChange = onToggleDispatchSim,
                        modifier = Modifier.testTag("walkie_dispatch_sim_switch")
                    )
                }
            }
        }
    }
}

@Composable
private fun WalkieWaveformMeter(
    bars: List<Float>,
    isTransmitting: Boolean,
    elapsedMs: Long
) {
    val barColor = if (isTransmitting) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.secondary
    }
    val secs = elapsedMs / 1000.0

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
            ) {
                val count = bars.size.coerceAtLeast(1)
                val slotWidth = size.width / count
                val barW = (slotWidth * 0.58f).coerceAtLeast(3.dp.toPx())
                bars.forEachIndexed { idx, amp ->
                    val h = (size.height * amp.coerceIn(0.08f, 1f))
                    val x = idx * slotWidth + (slotWidth - barW) / 2f
                    val y = (size.height - h) / 2f
                    drawRoundRect(
                        color = barColor.copy(alpha = if (isTransmitting) 0.95f else 0.45f),
                        topLeft = Offset(x, y),
                        size = Size(barW, h),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = if (isTransmitting) String.format(Locale.US, "TX %04.1fs", secs) else "IDLE",
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                color = if (isTransmitting) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun WalkieBroadcastLogCard(
    item: WalkieBroadcastLogItem,
    isPlaying: Boolean,
    onPlayToggle: () -> Unit
) {
    val timeText = remember(item.timestamp) {
        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(item.timestamp))
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (isPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
        )
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilledIconButton(
                onClick = onPlayToggle,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = if (isPlaying) {
                        MaterialTheme.colorScheme.error
                    } else if (item.isOutgoing) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    }
                ),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("walkie_play_${item.id}")
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                    contentDescription = if (isPlaying) "Stop playback" else "Play audio transmission"
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "CH 0${item.channelNumber} • ${item.senderLabel}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (item.isEncrypted) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "AES-256",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
                Text(
                    text = item.caption,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "$timeText • ${item.codecLabel} • ${item.bandLabel} • ${item.frameCount}f (${item.encodedBytes}B) • SNR ${item.snrDb}dB",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun WalkieFeedHeaderRow(
    count: Int,
    onClearFeed: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Channel Broadcast Log ($count)",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        if (count > 0) {
            IconButton(
                onClick = onClearFeed,
                modifier = Modifier.testTag("walkie_clear_feed_button")
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteSweep,
                    contentDescription = "Clear broadcast feed",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
