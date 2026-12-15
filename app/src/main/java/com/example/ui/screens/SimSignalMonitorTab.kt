package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.sim.CallPhase
import com.example.sim.RfChannelMetrics
import com.example.sim.SimSlotInfo
import com.example.ui.AppCopy
import com.example.ui.SimTalkUiState
import com.example.ui.components.SignalBarsIndicator

@Composable
fun SimSignalMonitorTab(
    uiState: SimTalkUiState,
    copy: AppCopy,
    onSelectSimSlot: (Int) -> Unit,
    onRefreshSims: () -> Unit,
    onRequestPermissions: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeSlot = uiState.simSlots.firstOrNull {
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
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = copy.signalMonitorTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    IconButton(
                        onClick = onRefreshSims,
                        modifier = Modifier.testTag("signal_tab_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh SIM Signal",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            item {
                SignalGaugeCard(
                    activeSlot = activeSlot,
                    hasHardware = uiState.hasTelephonyHardware,
                    hasPermission = uiState.permissions.hasPhoneState,
                    copy = copy,
                    onRequestPermissions = onRequestPermissions
                )
            }

            if (activeSlot != null) {
                item {
                    CarrierFrequencyBandCard(
                        slot = activeSlot,
                        isBangla = copy.isBangla
                    )
                }
            }

            if (uiState.simSlots.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        uiState.simSlots.forEach { slot ->
                            val isSelected = slot.slotIndex == (activeSlot?.slotIndex ?: 0)
                            SimSlotTelemetryCard(
                                slot = slot,
                                isSelected = isSelected,
                                onSelect = { onSelectSimSlot(slot.slotIndex) }
                            )
                        }
                    }
                }
            }

            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Radio & Hardware Diagnostics",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        DiagnosticRow(
                            label = copy.hardwareReadyLabel,
                            value = if (uiState.hasTelephonyHardware) "Available" else "Unavailable",
                            isPositive = uiState.hasTelephonyHardware
                        )
                        DiagnosticRow(
                            label = copy.radioStatusLabel,
                            value = when (uiState.callState.phase) {
                                CallPhase.IDLE -> "IDLE (Ready)"
                                CallPhase.RINGING -> "RINGING"
                                CallPhase.OFFHOOK -> "VOICE ACTIVE"
                            },
                            isPositive = true
                        )
                        DiagnosticRow(
                            label = "SIM State & Signal Permission",
                            value = if (uiState.permissions.hasPhoneState) "Granted" else "Needed",
                            isPositive = uiState.permissions.hasPhoneState
                        )
                        DiagnosticRow(
                            label = "Direct Voice Call (CALL_PHONE)",
                            value = if (uiState.permissions.hasCallPhone) "Granted" else "Dialer Fallback",
                            isPositive = uiState.permissions.hasCallPhone
                        )
                        DiagnosticRow(
                            label = "SIM Packet Channel (SMS)",
                            value = if (uiState.permissions.hasSendSms && uiState.permissions.hasReceiveSms) {
                                "TX + RX Ready"
                            } else {
                                "Needed"
                            },
                            isPositive = uiState.permissions.hasSendSms && uiState.permissions.hasReceiveSms
                        )
                        if (!uiState.permissions.coreSimReady) {
                            Button(
                                onClick = onRequestPermissions,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("signal_tab_grant_button")
                            ) {
                                Text(copy.enablePermissions)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SignalGaugeCard(
    activeSlot: SimSlotInfo?,
    hasHardware: Boolean,
    hasPermission: Boolean,
    copy: AppCopy,
    onRequestPermissions: () -> Unit
) {
    val level = activeSlot?.signalLevel ?: 0
    val qualityLabel = when {
        !hasHardware -> "No Telephony Hardware"
        !hasPermission -> "Permission Needed"
        activeSlot == null -> "No SIM Active"
        level >= 4 -> "Excellent Signal"
        level == 3 -> "Good Signal"
        level == 2 -> "Moderate Signal"
        level == 1 -> "Weak Signal"
        else -> "Searching / No Service"
    }

    val arcProgress = (level / 4f).coerceIn(0.05f, 1f)
    val gaugeColor = when {
        activeSlot == null -> MaterialTheme.colorScheme.outline
        level >= 3 -> MaterialTheme.colorScheme.primary
        level == 2 -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.tertiary
    }
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier.size(width = 210.dp, height = 128.dp),
                contentAlignment = Alignment.BottomCenter
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokePx = 14.dp.toPx()
                    val diameter = size.width - strokePx
                    val topLeft = Offset(strokePx / 2f, strokePx / 2f)
                    val arcSize = Size(diameter, diameter)

                    drawArc(
                        color = trackColor,
                        startAngle = 180f,
                        sweepAngle = 180f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                    if (activeSlot != null) {
                        drawArc(
                            color = gaugeColor,
                            startAngle = 180f,
                            sweepAngle = 180f * arcProgress,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round)
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.CellTower,
                        contentDescription = null,
                        tint = gaugeColor,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = activeSlot?.dbm?.let { "$it dBm" }
                            ?: activeSlot?.networkTypeLabel
                            ?: "-- dBm",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = qualityLabel,
                style = MaterialTheme.typography.titleMedium,
                color = gaugeColor
            )
            if (activeSlot != null) {
                Text(
                    text = "SIM ${activeSlot.slotIndex + 1} • ${activeSlot.carrierName} • ${activeSlot.networkTypeLabel}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val rf = activeSlot.rfMetrics
                if (rf.bandLabel.isNotBlank() && rf.bandLabel != "--") {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = MaterialTheme.shapes.extraSmall,
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f))
                    ) {
                        val freqPart = if (rf.frequencyMhz != null) " • ${rf.formattedFrequency}" else ""
                        val duplexPart = if (rf.duplexMode.isNotBlank()) " • ${rf.duplexMode}" else ""
                        Text(
                            text = "${rf.bandLabel}$freqPart$duplexPart",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            } else if (!hasPermission && hasHardware) {
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = onRequestPermissions,
                    modifier = Modifier.testTag("signal_gauge_grant_button")
                ) {
                    Text(copy.enablePermissions)
                }
            }
        }
    }
}

@Composable
private fun CarrierFrequencyBandCard(
    slot: SimSlotInfo,
    isBangla: Boolean
) {
    val rf: RfChannelMetrics = slot.rfMetrics
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("carrier_frequency_band_card"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.GraphicEq,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isBangla) "ক্যারিয়ার ফ্রিকোয়েন্সি ও ব্যান্ড" else "Carrier Frequency & Band",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (rf.mccMnc.isNotBlank()) {
                        Surface(
                            shape = MaterialTheme.shapes.extraSmall,
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = "PLMN ${rf.mccMnc}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    if (rf.duplexMode.isNotBlank()) {
                        Surface(
                            shape = MaterialTheme.shapes.extraSmall,
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = rf.duplexMode,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                RfMetricTile(
                    label = if (isBangla) "ব্যান্ড" else "Active Band",
                    value = rf.bandLabel.ifBlank { "--" },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("rf_band_tile")
                )
                RfMetricTile(
                    label = if (isBangla) "ফ্রিকোয়েন্সি" else "Carrier Freq",
                    value = rf.formattedFrequency,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("rf_frequency_tile")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                RfMetricTile(
                    label = rf.channelLabel,
                    value = rf.channelNumber?.toString() ?: "--",
                    modifier = Modifier
                        .weight(1f)
                        .testTag("rf_channel_tile")
                )
                RfMetricTile(
                    label = if (isBangla) "ব্যান্ডউইথ" else "Bandwidth",
                    value = rf.formattedBandwidth,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("rf_bandwidth_tile")
                )
            }

            if (rf.rsrpDbm != null || rf.rsrqDb != null || rf.sinrDb != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    RfQualityMiniStat(
                        label = "RSRP",
                        value = rf.rsrpDbm?.let { "$it dBm" } ?: "--"
                    )
                    RfQualityMiniStat(
                        label = "RSRQ",
                        value = rf.rsrqDb?.let { "$it dB" } ?: "--"
                    )
                    RfQualityMiniStat(
                        label = "SINR",
                        value = rf.sinrDb?.let { "$it dB" } ?: "--"
                    )
                }
            }
        }
    }
}

@Composable
private fun RfMetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.secondary,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun RfQualityMiniStat(
    label: String,
    value: String
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun SimSlotTelemetryCard(
    slot: SimSlotInfo,
    isSelected: Boolean,
    onSelect: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onSelect)
            .testTag("signal_slot_card_${slot.slotIndex}"),
        shape = MaterialTheme.shapes.medium,
        color = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        )
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.SimCard,
                contentDescription = null,
                tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "SIM ${slot.slotIndex + 1} • ${slot.carrierName}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                val typeText = if (slot.isEmbedded) "eSIM" else "Physical SIM"
                val roamText = if (slot.isRoaming) " • Roaming" else ""
                val numText = if (slot.phoneNumber.isNotBlank()) " • ${slot.phoneNumber}" else ""
                Text(
                    text = "$typeText • ${slot.networkTypeLabel} (${slot.countryIso})$roamText$numText",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val rf = slot.rfMetrics
                if (rf.bandLabel.isNotBlank() && rf.bandLabel != "--") {
                    val freqPart = if (rf.frequencyMhz != null) " • ${rf.formattedFrequency}" else ""
                    val bwPart = if (rf.bandwidthMhz.isNotEmpty()) " • ${rf.formattedBandwidth}" else ""
                    Text(
                        text = "${rf.bandLabel}$freqPart$bwPart",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                SignalBarsIndicator(level = slot.signalLevel)
                Text(
                    text = if (isSelected) "ACTIVE" else "TAP TO USE",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun DiagnosticRow(
    label: String,
    value: String,
    isPositive: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                color = if (isPositive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary
            )
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                imageVector = if (isPositive) Icons.Default.CheckCircle else Icons.Default.WarningAmber,
                contentDescription = null,
                tint = if (isPositive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}
