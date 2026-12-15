package com.example.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.NetworkCell
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.sim.CellularCodecProfile
import com.example.sim.DiscoveredP2pPeer
import com.example.sim.WalkieBroadcastLogItem
import com.example.ui.AppCopy
import com.example.ui.SimTalkUiState
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun MainDashboardScreen(
    uiState: SimTalkUiState,
    copy: AppCopy,
    onSelectSimSlot: (Int) -> Unit,
    onRefreshSims: () -> Unit,
    onRequestPermissions: () -> Unit,
    onOpenPeer: (String) -> Unit,
    onCallPeer: (String, Int?) -> Unit,
    onRingPeer: (String, Int?) -> Unit,
    onAddPeer: (name: String, number: String, deviceAlias: String, groupTag: String, slot: Int) -> Unit,
    onDeletePeer: (String) -> Unit,
    onOpenDialer: () -> Unit,
    onTogglePtt: (String) -> Unit,
    onSendPttText: (String, String) -> Unit,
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
    onHostFreeGroup: () -> Unit,
    onConnectFreePeer: (DiscoveredP2pPeer) -> Unit,
    onConnectFreeByIp: (String) -> Unit,
    onDisconnectFreeP2p: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 3 })
    val coroutineScope = rememberCoroutineScope()

    val tabItems = listOf(
        Triple(copy.tabMessaging, Icons.AutoMirrored.Filled.Chat, "dashboard_tab_messaging"),
        Triple(copy.tabPushToTalk, Icons.Default.GraphicEq, "dashboard_tab_ptt"),
        Triple(copy.tabSimSignal, Icons.Default.NetworkCell, "dashboard_tab_signal")
    )

    Column(modifier = modifier.fillMaxSize()) {
        PrimaryTabRow(
            selectedTabIndex = pagerState.currentPage,
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.primary,
            modifier = Modifier.fillMaxWidth()
        ) {
            tabItems.forEachIndexed { index, (title, icon, tag) ->
                val selected = pagerState.currentPage == index
                Tab(
                    selected = selected,
                    onClick = {
                        coroutineScope.launch { pagerState.animateScrollToPage(index) }
                    },
                    modifier = Modifier.testTag(tag),
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = title,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                )
            }
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) { page ->
            when (page) {
                0 -> ChannelsHubScreen(
                    uiState = uiState,
                    copy = copy,
                    onSelectSimSlot = onSelectSimSlot,
                    onRequestPermissions = onRequestPermissions,
                    onOpenPeer = onOpenPeer,
                    onCallPeer = onCallPeer,
                    onRingPeer = onRingPeer,
                    onAddPeer = onAddPeer,
                    onDeletePeer = onDeletePeer,
                    onOpenDialer = onOpenDialer,
                    onDiscoverFreePeers = onDiscoverFreePeers,
                    onHostFreeGroup = onHostFreeGroup,
                    onConnectFreePeer = onConnectFreePeer,
                    onConnectFreeByIp = onConnectFreeByIp,
                    onDisconnectFreeP2p = onDisconnectFreeP2p
                )
                1 -> PushToTalkDashboardTab(
                    uiState = uiState,
                    copy = copy,
                    onRequestPermissions = onRequestPermissions,
                    onTogglePtt = onTogglePtt,
                    onSendPttText = onSendPttText,
                    onPlaceCall = { number -> onCallPeer(number, null) },
                    onSendRingAlert = { number -> onRingPeer(number, null) },
                    onSpeakAloud = onSpeakAloud,
                    onToggleAutoSpeak = onToggleAutoSpeak,
                    onSelectWalkieChannel = onSelectWalkieChannel,
                    onSelectWalkieCodec = onSelectWalkieCodec,
                    onToggleWalkieRecipient = onToggleWalkieRecipient,
                    onSelectAllWalkieRecipients = onSelectAllWalkieRecipients,
                    onToggleDispatchSim = onToggleDispatchSim,
                    onToggleAutoPlayBroadcast = onToggleAutoPlayBroadcast,
                    onToggleWalkieTx = onToggleWalkieTx,
                    onSimulateWalkieRx = onSimulateWalkieRx,
                    onPlayWalkieItem = onPlayWalkieItem,
                    onClearWalkieFeed = onClearWalkieFeed,
                    onDiscoverFreePeers = onDiscoverFreePeers
                )
                else -> SimSignalMonitorTab(
                    uiState = uiState,
                    copy = copy,
                    onSelectSimSlot = onSelectSimSlot,
                    onRefreshSims = onRefreshSims,
                    onRequestPermissions = onRequestPermissions
                )
            }
        }
    }
}
