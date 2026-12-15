package com.example.ui.components

import android.content.Intent
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.outlined.VolumeOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.PeerContactEntity
import com.example.sim.CallPhase
import com.example.sim.CallRadioState
import com.example.sim.PermissionSnapshot
import com.example.sim.SimSlotInfo
import com.example.ui.AppCopy
import kotlinx.coroutines.delay

@Composable
fun SignalBarsIndicator(
    level: Int,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    inactiveColor: Color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(width = 24.dp, height = 18.dp)) {
        val barCount = 4
        val gap = size.width * 0.12f
        val barWidth = (size.width - gap * (barCount - 1)) / barCount
        for (i in 0 until barCount) {
            val heightFraction = (i + 1) / barCount.toFloat()
            val barHeight = size.height * heightFraction
            val x = i * (barWidth + gap)
            val y = size.height - barHeight
            drawRoundRect(
                color = if (i < level) activeColor else inactiveColor,
                topLeft = Offset(x, y),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(3f, 3f)
            )
        }
    }
}

@Composable
fun SimSlotSelectorStrip(
    simSlots: List<SimSlotInfo>,
    selectedSlotIndex: Int,
    hasTelephonyHardware: Boolean,
    hasPhonePermission: Boolean,
    copy: AppCopy,
    onSelectSlot: (Int) -> Unit,
    onRequestPermissions: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.SimCard,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = copy.offlineBadge,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (simSlots.isNotEmpty()) {
                    val active = simSlots.firstOrNull { it.slotIndex == selectedSlotIndex }
                        ?: simSlots.first()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SignalBarsIndicator(level = active.signalLevel.coerceAtLeast(1))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = active.dbm?.let { "${it} dBm" } ?: active.networkTypeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            when {
                !hasTelephonyHardware -> {
                    Text(
                        text = copy.noTelephonyHardware,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                !hasPhonePermission -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = copy.noSimDetected,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        FilledTonalButton(
                            onClick = onRequestPermissions,
                            modifier = Modifier.testTag("grant_sim_permission_chip")
                        ) {
                            Text(copy.enablePermissions)
                        }
                    }
                }
                simSlots.isEmpty() -> {
                    Text(
                        text = copy.noSimDetected,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
                else -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        simSlots.forEach { slot ->
                            val selected = slot.slotIndex == selectedSlotIndex ||
                                (simSlots.none { it.slotIndex == selectedSlotIndex } && slot == simSlots.first())
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .clip(MaterialTheme.shapes.small)
                                    .clickable { onSelectSlot(slot.slotIndex) }
                                    .testTag("sim_slot_card_${slot.slotIndex}"),
                                shape = MaterialTheme.shapes.small,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                                    }
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "SIM ${slot.slotIndex + 1} • ${slot.networkTypeLabel}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = slot.carrierName,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    SignalBarsIndicator(level = slot.signalLevel)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PermissionBannerCard(
    permissions: PermissionSnapshot,
    copy: AppCopy,
    onRequestPermissions: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(visible = !permissions.coreSimReady || !permissions.hasRecordAudio) {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.6f))
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Security,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = copy.permissionsNotice,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = onRequestPermissions,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.tertiary,
                            contentColor = MaterialTheme.colorScheme.onTertiary
                        ),
                        modifier = Modifier.testTag("enable_permissions_button")
                    ) {
                        Text(copy.enablePermissions)
                    }
                }
            }
        }
    }
}

@Composable
fun LiveCallBanner(
    callState: CallRadioState,
    isSpeakerOn: Boolean,
    onToggleSpeaker: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(visible = callState.phase != CallPhase.IDLE) {
        var elapsedSec by remember(callState.callStartTimeMs) { mutableLongStateOf(0L) }
        LaunchedEffect(callState.phase, callState.callStartTimeMs) {
            while (callState.phase == CallPhase.OFFHOOK && callState.callStartTimeMs != null) {
                elapsedSec = ((System.currentTimeMillis() - callState.callStartTimeMs) / 1000L)
                    .coerceAtLeast(0L)
                delay(1000L)
            }
        }

        val infinite = rememberInfiniteTransition(label = "call_pulse")
        val pulseAlpha by infinite.animateFloat(
            initialValue = 0.4f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(700),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pulse_alpha"
        )

        Surface(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.primaryContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = pulseAlpha))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = pulseAlpha))
                )
                Spacer(modifier = Modifier.width(10.dp))
                Icon(
                    imageVector = Icons.Default.Call,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (callState.phase == CallPhase.RINGING) {
                            "SIM CALL RINGING"
                        } else {
                            val mins = elapsedSec / 60
                            val secs = elapsedSec % 60
                            "SIM VOICE ACTIVE • %02d:%02d".format(mins, secs)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontWeight = FontWeight.Bold
                    )
                    callState.activeNumber?.let { num ->
                        Text(
                            text = num,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
                IconButton(
                    onClick = onToggleSpeaker,
                    modifier = Modifier.testTag("live_call_speaker_button")
                ) {
                    Icon(
                        imageVector = if (isSpeakerOn) {
                            Icons.AutoMirrored.Filled.VolumeUp
                        } else {
                            Icons.AutoMirrored.Outlined.VolumeOff
                        },
                        contentDescription = stringResource(R.string.cd_speaker_toggle),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }
    }
}

@Composable
fun AddPeerDialog(
    copy: AppCopy,
    initialNumber: String = "",
    editingPeer: PeerContactEntity? = null,
    onDismiss: () -> Unit,
    onSave: (name: String, number: String, deviceAlias: String, groupTag: String, preferredSlot: Int) -> Unit
) {
    val context = LocalContext.current
    var name by remember(editingPeer) { mutableStateOf(editingPeer?.displayName.orEmpty()) }
    var deviceAlias by remember(editingPeer) { mutableStateOf(editingPeer?.deviceAlias.orEmpty()) }
    var phone by remember(editingPeer, initialNumber) {
        mutableStateOf(editingPeer?.phoneNumber ?: initialNumber)
    }
    var groupTag by remember(editingPeer) {
        mutableStateOf(editingPeer?.groupTag?.ifBlank { "Nearby Peer" } ?: "Nearby Peer")
    }
    var preferredSlot by remember(editingPeer) {
        mutableIntStateOf(editingPeer?.preferredSimSlot ?: -1)
    }

    val contactPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val uri = result.data?.data ?: return@rememberLauncherForActivityResult
        runCatching {
            val projection = arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            )
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val pickedName = cursor.getString(0).orEmpty()
                    val pickedNum = cursor.getString(1).orEmpty()
                    if (pickedName.isNotBlank()) name = pickedName
                    if (pickedNum.isNotBlank()) phone = pickedNum
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (editingPeer != null) copy.editPeerLabel else copy.addPeer,
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (editingPeer == null) {
                    OutlinedButton(
                        onClick = {
                            val intent = Intent(
                                Intent.ACTION_PICK,
                                ContactsContract.CommonDataKinds.Phone.CONTENT_URI
                            )
                            runCatching { contactPicker.launch(intent) }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pick_contact_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Contacts,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(copy.pickFromContacts)
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(copy.nameLabel) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("peer_name_input")
                )

                OutlinedTextField(
                    value = deviceAlias,
                    onValueChange = { deviceAlias = it },
                    label = { Text(copy.deviceAliasLabel) },
                    placeholder = { Text("e.g. Radio-Alpha, Base-01") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("peer_alias_input")
                )

                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text(copy.phoneLabel) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("peer_phone_input")
                )

                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("Nearby Peer", "Team", "Family", "Emergency").forEach { tag ->
                        FilterChip(
                            selected = groupTag == tag,
                            onClick = { groupTag = tag },
                            label = { Text(tag) }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(-1 to "Auto", 0 to "SIM 1", 1 to "SIM 2").forEach { (slot, label) ->
                        FilterChip(
                            selected = preferredSlot == slot,
                            onClick = { preferredSlot = slot },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer
                            )
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (phone.isNotBlank()) {
                        onSave(name, phone, deviceAlias, groupTag, preferredSlot)
                        onDismiss()
                    }
                },
                enabled = phone.any { it.isDigit() },
                modifier = Modifier.testTag("save_peer_button")
            ) {
                Text(copy.saveLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(copy.cancelLabel)
            }
        }
    )
}
