package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.AppCopy
import com.example.ui.SimTalkUiState
import com.example.ui.components.AddPeerDialog
import com.example.ui.components.SimSlotSelectorStrip

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SimDialerScreen(
    uiState: SimTalkUiState,
    copy: AppCopy,
    onSelectSimSlot: (Int) -> Unit,
    onRequestPermissions: () -> Unit,
    onDigitPress: (Char) -> Unit,
    onPlaceCall: (String) -> Unit,
    onSendRingAlert: (String) -> Unit,
    onOpenTalkieChat: (String) -> Unit,
    onSavePeerToDirectory: (name: String, number: String, deviceAlias: String, groupTag: String, slot: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var dialedNumber by rememberSaveable { mutableStateOf("") }
    var showSaveDialog by remember { mutableStateOf(false) }

    val rows = listOf(
        listOf('1' to "", '2' to "ABC", '3' to "DEF"),
        listOf('4' to "GHI", '5' to "JKL", '6' to "MNO"),
        listOf('7' to "PQRS", '8' to "TUV", '9' to "WXYZ"),
        listOf('*' to "", '0' to "+", '#' to "")
    )

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            SimSlotSelectorStrip(
                simSlots = uiState.simSlots,
                selectedSlotIndex = uiState.settings.preferredSimSlot,
                hasTelephonyHardware = uiState.hasTelephonyHardware,
                hasPhonePermission = uiState.permissions.hasPhoneState,
                copy = copy,
                onSelectSlot = onSelectSimSlot,
                onRequestPermissions = onRequestPermissions
            )

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = dialedNumber.ifBlank { copy.dialerHint },
                        style = MaterialTheme.typography.headlineMedium,
                        color = if (dialedNumber.isBlank()) {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dialer_number_display")
                    )
                    if (dialedNumber.any { it.isDigit() }) {
                        IconButton(
                            onClick = { showSaveDialog = true },
                            modifier = Modifier.testTag("dialer_save_peer_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.PersonAdd,
                                contentDescription = copy.saveToDirectoryLabel,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    if (dialedNumber.isNotEmpty()) {
                        IconButton(
                            onClick = { dialedNumber = dialedNumber.dropLast(1) },
                            modifier = Modifier.testTag("dialer_backspace_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Backspace,
                                contentDescription = "Backspace",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                rows.forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)
                    ) {
                        row.forEach { (digit, subLabel) ->
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(66.dp)
                                    .clip(MaterialTheme.shapes.medium)
                                    .combinedClickable(
                                        onClick = {
                                            onDigitPress(digit)
                                            dialedNumber += digit
                                        },
                                        onLongClick = {
                                            if (digit == '0') {
                                                onDigitPress('0')
                                                dialedNumber += '+'
                                            }
                                        }
                                    )
                                    .testTag("dial_key_$digit"),
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = digit.toString(),
                                        style = MaterialTheme.typography.headlineSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (subLabel.isNotEmpty()) {
                                        Text(
                                            text = subLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Button(
                onClick = { if (dialedNumber.isNotBlank()) onPlaceCall(dialedNumber) },
                enabled = dialedNumber.any { it.isDigit() },
                shape = CircleShape,
                contentPadding = PaddingValues(vertical = 16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dialer_sim_call_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Call,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "${copy.quickCall} (SIM ${uiState.settings.preferredSimSlot + 1})",
                    style = MaterialTheme.typography.titleMedium
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { if (dialedNumber.isNotBlank()) onSendRingAlert(dialedNumber) },
                    enabled = dialedNumber.any { it.isDigit() },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("dialer_ring_alert_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.NotificationsActive,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(copy.sendRingAlert)
                }

                OutlinedButton(
                    onClick = { if (dialedNumber.isNotBlank()) onOpenTalkieChat(dialedNumber) },
                    enabled = dialedNumber.any { it.isDigit() },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("dialer_open_talkie_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Chat,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(copy.openChannel)
                }
            }
        }
    }

    if (showSaveDialog) {
        AddPeerDialog(
            copy = copy,
            initialNumber = dialedNumber,
            onDismiss = { showSaveDialog = false },
            onSave = onSavePeerToDirectory
        )
    }
}
