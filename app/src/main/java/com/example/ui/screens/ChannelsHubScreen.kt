package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.PeerContactEntity
import com.example.sim.DiscoveredP2pPeer
import com.example.ui.AppCopy
import com.example.ui.SimTalkUiState
import com.example.ui.components.AddPeerDialog
import com.example.ui.components.PermissionBannerCard
import com.example.ui.components.SimSlotSelectorStrip
import com.example.ui.components.ZeroCostP2pCard
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ChannelsHubScreen(
    uiState: SimTalkUiState,
    copy: AppCopy,
    onSelectSimSlot: (Int) -> Unit,
    onRequestPermissions: () -> Unit,
    onOpenPeer: (String) -> Unit,
    onCallPeer: (String, Int?) -> Unit,
    onRingPeer: (String, Int?) -> Unit,
    onAddPeer: (name: String, number: String, deviceAlias: String, groupTag: String, slot: Int) -> Unit,
    onDeletePeer: (String) -> Unit,
    onOpenDialer: () -> Unit,
    onDiscoverFreePeers: () -> Unit,
    onHostFreeGroup: () -> Unit,
    onConnectFreePeer: (DiscoveredP2pPeer) -> Unit,
    onConnectFreeByIp: (String) -> Unit,
    onDisconnectFreeP2p: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showAddDialog by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                HeroSimNetworkCard(copy = copy)
            }

            item {
                PermissionBannerCard(
                    permissions = uiState.permissions,
                    copy = copy,
                    onRequestPermissions = onRequestPermissions
                )
            }

            item {
                ZeroCostP2pCard(
                    p2pState = uiState.p2pState,
                    hasNearbyWifiPermission = uiState.permissions.hasNearbyWifi,
                    copy = copy,
                    onRequestPermissions = onRequestPermissions,
                    onDiscoverPeers = onDiscoverFreePeers,
                    onHostGroup = onHostFreeGroup,
                    onConnectPeer = onConnectFreePeer,
                    onConnectByIp = onConnectFreeByIp,
                    onDisconnectAll = onDisconnectFreeP2p,
                    onOpenPeer = onOpenPeer,
                    onCallPeer = { number -> onCallPeer(number, null) }
                )
            }

            item {
                SimSlotSelectorStrip(
                    simSlots = uiState.simSlots,
                    selectedSlotIndex = uiState.settings.preferredSimSlot,
                    hasTelephonyHardware = uiState.hasTelephonyHardware,
                    hasPhonePermission = uiState.permissions.hasPhoneState,
                    copy = copy,
                    onSelectSlot = onSelectSimSlot,
                    onRequestPermissions = onRequestPermissions
                )
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = copy.peersSectionTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "${uiState.contacts.size}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }

            if (uiState.contacts.isEmpty()) {
                item {
                    EmptyPeersCard(
                        copy = copy,
                        onAddPeer = { showAddDialog = true },
                        onOpenDialer = onOpenDialer
                    )
                }
            } else {
                items(
                    items = uiState.contacts,
                    key = { it.phoneNumber }
                ) { peer ->
                    PeerChannelCard(
                        peer = peer,
                        onClick = { onOpenPeer(peer.phoneNumber) },
                        onCall = {
                            onCallPeer(
                                peer.phoneNumber,
                                peer.preferredSimSlot.takeIf { it >= 0 }
                            )
                        },
                        onRing = {
                            onRingPeer(
                                peer.phoneNumber,
                                peer.preferredSimSlot.takeIf { it >= 0 }
                            )
                        },
                        onDelete = { onDeletePeer(peer.phoneNumber) }
                    )
                }
            }
        }

        FloatingActionButton(
            onClick = { showAddDialog = true },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("add_peer_fab")
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = copy.addPeer
            )
        }
    }

    if (showAddDialog) {
        AddPeerDialog(
            copy = copy,
            onDismiss = { showAddDialog = false },
            onSave = { name, number, alias, tag, slot ->
                onAddPeer(name, number, alias, tag, slot)
            }
        )
    }
}

@Composable
private fun HeroSimNetworkCard(copy: AppCopy) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(168.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_sim_network_hero),
                contentDescription = stringResource(R.string.cd_sim_signal_hero),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xCC071318),
                                Color(0x99071318),
                                Color(0xEB071318)
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    shape = MaterialTheme.shapes.extraSmall,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.CellTower,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = copy.offlineBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Column {
                    Text(
                        text = copy.heroHeadline,
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color(0xFFE9F4F7),
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = copy.heroSubhead,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFBBD0D8),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyPeersCard(
    copy: AppCopy,
    onAddPeer: () -> Unit,
    onOpenDialer: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Chat,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = copy.emptyPeersTitle,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = copy.emptyPeersBody,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onAddPeer,
                    modifier = Modifier.testTag("empty_add_peer_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(copy.addPeer)
                }
                OutlinedButton(
                    onClick = onOpenDialer,
                    modifier = Modifier.testTag("empty_quick_call_button")
                ) {
                    Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(copy.quickCall)
                }
            }
        }
    }
}

@Composable
private fun PeerChannelCard(
    peer: PeerContactEntity,
    onClick: () -> Unit,
    onCall: () -> Unit,
    onRing: () -> Unit,
    onDelete: () -> Unit
) {
    val initials = remember(peer.displayName) {
        peer.displayName
            .split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercaseChar().toString() }
            .ifBlank { "#" }
    }
    val timeLabel = remember(peer.lastActiveAt) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(peer.lastActiveAt))
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag("peer_card_${peer.phoneNumber}"),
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
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = initials,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = peer.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (peer.isE2eeEnabled) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "E2EE armed",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    if (peer.unreadCount > 0) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Badge(containerColor = MaterialTheme.colorScheme.primary) {
                            Text(peer.unreadCount.toString())
                        }
                    }
                }
                val aliasPart = if (peer.deviceAlias.isNotBlank()) "@${peer.deviceAlias} • " else ""
                Text(
                    text = "$aliasPart${peer.phoneNumber}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (peer.lastMessagePreview.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${peer.lastMessagePreview} • $timeLabel",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            IconButton(
                onClick = onRing,
                modifier = Modifier.testTag("ring_peer_${peer.phoneNumber}")
            ) {
                Icon(
                    imageVector = Icons.Default.NotificationsActive,
                    contentDescription = stringResource(R.string.action_ring_peer),
                    tint = MaterialTheme.colorScheme.tertiary
                )
            }

            FilledIconButton(
                onClick = onCall,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier.testTag("call_peer_${peer.phoneNumber}")
            ) {
                Icon(
                    imageVector = Icons.Default.Call,
                    contentDescription = stringResource(R.string.cd_call_peer)
                )
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("delete_peer_${peer.phoneNumber}")
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = stringResource(R.string.cd_delete_item),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
