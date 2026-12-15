package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.unit.dp
import com.example.data.local.PeerContactEntity
import com.example.ui.AppCopy
import com.example.ui.SimTalkUiState
import com.example.ui.components.AddPeerDialog
import com.example.ui.components.DeletePeerConfirmDialog
import com.example.ui.components.DirectoryPeerCard
import com.example.ui.components.QuickSendSimMessageDialog

@Composable
fun OfflineDirectoryScreen(
    uiState: SimTalkUiState,
    copy: AppCopy,
    onOpenPeer: (String) -> Unit,
    onQuickSendMessage: (number: String, text: String, slot: Int?) -> Unit,
    onCallPeer: (String, Int?) -> Unit,
    onAddOrUpdatePeer: (
        name: String,
        number: String,
        deviceAlias: String,
        groupTag: String,
        slot: Int,
        originalNumber: String?
    ) -> Unit,
    onTogglePin: (String, Boolean) -> Unit,
    onDeletePeer: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedFilter by rememberSaveable { mutableStateOf("All") }
    var showAddDialog by remember { mutableStateOf(false) }
    var editingPeer by remember { mutableStateOf<PeerContactEntity?>(null) }
    var quickMsgPeer by remember { mutableStateOf<PeerContactEntity?>(null) }
    var deletingPeer by remember { mutableStateOf<PeerContactEntity?>(null) }

    val filters = listOf("All", "Pinned", "Nearby Peer", "Team", "Family", "Emergency")

    val filteredPeers = remember(uiState.contacts, searchQuery, selectedFilter) {
        uiState.contacts.filter { peer ->
            val matchesFilter = when (selectedFilter) {
                "All" -> true
                "Pinned" -> peer.isPinned
                else -> peer.groupTag.equals(selectedFilter, ignoreCase = true)
            }
            val q = searchQuery.trim()
            val matchesSearch = q.isEmpty() ||
                peer.displayName.contains(q, ignoreCase = true) ||
                peer.deviceAlias.contains(q, ignoreCase = true) ||
                peer.phoneNumber.contains(q, ignoreCase = true) ||
                peer.groupTag.contains(q, ignoreCase = true)
            matchesFilter && matchesSearch
        }
    }

    val pinnedCount = remember(uiState.contacts) { uiState.contacts.count { it.isPinned } }
    val e2eeCount = remember(uiState.contacts) { uiState.contacts.count { it.isE2eeEnabled } }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = copy.directoryTitle,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = copy.directorySubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (uiState.contacts.isNotEmpty()) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                        ) {
                            Text(
                                text = "${uiState.contacts.size} peers • $pinnedCount★ • $e2eeCount E2EE",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(copy.directorySearchHint) },
                    leadingIcon = {
                        Icon(imageVector = Icons.Default.Search, contentDescription = null)
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(imageVector = Icons.Default.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("directory_search_input")
                )
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    filters.forEach { filter ->
                        FilterChip(
                            selected = selectedFilter == filter,
                            onClick = { selectedFilter = filter },
                            label = { Text(filter) },
                            modifier = Modifier.testTag("directory_filter_$filter")
                        )
                    }
                }
            }

            if (filteredPeers.isEmpty()) {
                item {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp),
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
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.secondaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Contacts,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = copy.emptyPeersTitle,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = copy.directorySubtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Button(
                                onClick = { showAddDialog = true },
                                modifier = Modifier.testTag("directory_empty_add_button")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(copy.addPeer)
                            }
                        }
                    }
                }
            } else {
                items(
                    items = filteredPeers,
                    key = { it.phoneNumber }
                ) { peer ->
                    DirectoryPeerCard(
                        peer = peer,
                        copy = copy,
                        onOpenChannel = { onOpenPeer(peer.phoneNumber) },
                        onQuickMessage = { quickMsgPeer = peer },
                        onCall = {
                            onCallPeer(peer.phoneNumber, peer.preferredSimSlot.takeIf { it >= 0 })
                        },
                        onEdit = { editingPeer = peer },
                        onTogglePin = { onTogglePin(peer.phoneNumber, !peer.isPinned) },
                        onRequestDelete = { deletingPeer = peer }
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
                .testTag("directory_add_peer_fab")
        ) {
            Icon(imageVector = Icons.Default.Add, contentDescription = copy.addPeer)
        }
    }

    if (showAddDialog) {
        AddPeerDialog(
            copy = copy,
            onDismiss = { showAddDialog = false },
            onSave = { name, number, alias, tag, slot ->
                onAddOrUpdatePeer(name, number, alias, tag, slot, null)
            }
        )
    }

    editingPeer?.let { target ->
        AddPeerDialog(
            copy = copy,
            editingPeer = target,
            onDismiss = { editingPeer = null },
            onSave = { name, number, alias, tag, slot ->
                onAddOrUpdatePeer(name, number, alias, tag, slot, target.phoneNumber)
            }
        )
    }

    quickMsgPeer?.let { target ->
        QuickSendSimMessageDialog(
            peer = target,
            copy = copy,
            onDismiss = { quickMsgPeer = null },
            onSend = { text ->
                onQuickSendMessage(
                    target.phoneNumber,
                    text,
                    target.preferredSimSlot.takeIf { it >= 0 }
                )
                quickMsgPeer = null
            },
            onOpenFullChannel = {
                quickMsgPeer = null
                onOpenPeer(target.phoneNumber)
            }
        )
    }

    deletingPeer?.let { target ->
        DeletePeerConfirmDialog(
            peer = target,
            copy = copy,
            onDismiss = { deletingPeer = null },
            onConfirmDelete = {
                onDeletePeer(target.phoneNumber)
                deletingPeer = null
            }
        )
    }
}
