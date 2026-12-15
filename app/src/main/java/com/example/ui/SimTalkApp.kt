package com.example.ui

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.SettingsInputAntenna
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.Dialpad
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.SettingsInputAntenna
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.PhoneNumberNormalizer
import com.example.ui.components.FreeP2pCallBanner
import com.example.ui.components.LiveCallBanner
import com.example.ui.screens.CallLogScreen
import com.example.ui.screens.MainDashboardScreen
import com.example.ui.screens.OfflineDirectoryScreen
import com.example.ui.screens.PeerChannelScreen
import com.example.ui.screens.RadioSettingsScreen
import com.example.ui.screens.SimDialerScreen
import com.example.ui.theme.SimTalkTheme

const val ROUTE_CHANNELS = "channels"
const val ROUTE_DIRECTORY = "directory"
const val ROUTE_DIALER = "dialer"
const val ROUTE_HISTORY = "history"
const val ROUTE_RADIO = "radio"
const val ROUTE_PEER_CHAT = "peer_chat/{peerNumber}"

private data class NavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SimTalkApp(viewModel: SimTalkViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val activeMessages by viewModel.activePeerMessages.collectAsStateWithLifecycle()

    val isDark = uiState.settings.darkThemeOverride ?: isSystemInDarkTheme()
    val copy = remember(uiState.settings.isBangla) { AppCopy(uiState.settings.isBangla) }

    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val permissionsToRequest = remember {
        buildList {
            add(Manifest.permission.READ_PHONE_STATE)
            add(Manifest.permission.CALL_PHONE)
            add(Manifest.permission.SEND_SMS)
            add(Manifest.permission.RECEIVE_SMS)
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                add(Manifest.permission.READ_PHONE_NUMBERS)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
                add(Manifest.permission.NEARBY_WIFI_DEVICES)
            } else {
                add(Manifest.permission.ACCESS_FINE_LOCATION)
            }
        }.toTypedArray()
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshRadioState()
    }

    LaunchedEffect(uiState.statusBanner) {
        val message = uiState.statusBanner
        if (!message.isNullOrBlank()) {
            snackbarHostState.showSnackbar(message)
            viewModel.consumeStatusBanner()
        }
    }

    SimTalkTheme(darkTheme = isDark) {
        val navBackStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = navBackStackEntry?.destination?.route.orEmpty()
        val isDetailRoute = currentRoute.startsWith("peer_chat/")

        val tabs = remember(copy) {
            listOf(
                NavTab(
                    route = ROUTE_CHANNELS,
                    label = copy.navChannels,
                    selectedIcon = Icons.Filled.Forum,
                    unselectedIcon = Icons.Outlined.Forum,
                    tag = "nav_tab_channels"
                ),
                NavTab(
                    route = ROUTE_DIRECTORY,
                    label = copy.navDirectory,
                    selectedIcon = Icons.Filled.Contacts,
                    unselectedIcon = Icons.Outlined.Contacts,
                    tag = "nav_tab_directory"
                ),
                NavTab(
                    route = ROUTE_DIALER,
                    label = copy.navDialer,
                    selectedIcon = Icons.Filled.Dialpad,
                    unselectedIcon = Icons.Outlined.Dialpad,
                    tag = "nav_tab_dialer"
                ),
                NavTab(
                    route = ROUTE_HISTORY,
                    label = copy.navHistory,
                    selectedIcon = Icons.Filled.History,
                    unselectedIcon = Icons.Outlined.History,
                    tag = "nav_tab_history"
                ),
                NavTab(
                    route = ROUTE_RADIO,
                    label = copy.navRadio,
                    selectedIcon = Icons.Filled.SettingsInputAntenna,
                    unselectedIcon = Icons.Outlined.SettingsInputAntenna,
                    tag = "nav_tab_radio"
                )
            )
        }

        val navigateToPeer: (String) -> Unit = { rawNumber ->
            val cleaned = PhoneNumberNormalizer.clean(rawNumber)
            if (cleaned.isNotEmpty()) {
                viewModel.openPeerChannel(cleaned)
                navController.navigate("peer_chat/${Uri.encode(cleaned)}")
            }
        }

        val navigateToTab: (String) -> Unit = { route ->
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavigationRail = maxWidth >= 600.dp

            Scaffold(
                modifier = Modifier.fillMaxSize(),
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                topBar = {
                    if (!isDetailRoute) {
                        TopAppBar(
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.background
                            ),
                            title = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Surface(
                                        shape = MaterialTheme.shapes.small,
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        border = BorderStroke(
                                            1.dp,
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                                        )
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CellTower,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier
                                                .padding(6.dp)
                                                .size(18.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = copy.appTitle,
                                            style = MaterialTheme.typography.titleLarge
                                        )
                                        val activeSim = uiState.simSlots.firstOrNull {
                                            it.slotIndex == uiState.settings.preferredSimSlot
                                        } ?: uiState.simSlots.firstOrNull()
                                        Text(
                                            text = activeSim?.let {
                                                "SIM ${it.slotIndex + 1} • ${it.carrierName}"
                                            } ?: "OFFLINE SIM LINK",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                }
                            },
                            actions = {
                                AssistChip(
                                    onClick = { viewModel.toggleLanguage() },
                                    label = {
                                        Text(
                                            text = if (uiState.settings.isBangla) "বাংলা" else "EN",
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    },
                                    modifier = Modifier
                                        .padding(end = 12.dp)
                                        .testTag("topbar_language_toggle")
                                )
                            }
                        )
                    }
                },
                bottomBar = {
                    if (!isDetailRoute && !useNavigationRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            tabs.forEach { tab ->
                                val selected = currentRoute == tab.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateToTab(tab.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label) },
                                    modifier = Modifier.testTag(tab.tag)
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (!isDetailRoute && useNavigationRail) {
                        NavigationRail(
                            modifier = Modifier.fillMaxHeight(),
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            Spacer(modifier = Modifier.weight(0.2f))
                            tabs.forEach { tab ->
                                val selected = currentRoute == tab.route
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateToTab(tab.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label) },
                                    modifier = Modifier.testTag(tab.tag)
                                )
                            }
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        FreeP2pCallBanner(
                            callState = uiState.p2pCallState,
                            isBangla = uiState.settings.isBangla,
                            onAccept = viewModel::acceptFreeAppCall,
                            onDeclineOrEnd = viewModel::declineOrEndFreeAppCall,
                            onToggleMute = viewModel::toggleFreeCallMute,
                            onToggleSpeaker = viewModel::toggleFreeCallSpeaker
                        )

                        LiveCallBanner(
                            callState = uiState.callState,
                            isSpeakerOn = uiState.isSpeakerOn,
                            onToggleSpeaker = { viewModel.toggleSpeakerphone() }
                        )

                        NavHost(
                            navController = navController,
                            startDestination = ROUTE_CHANNELS,
                            modifier = Modifier.weight(1f)
                        ) {
                            composable(ROUTE_CHANNELS) {
                                MainDashboardScreen(
                                    uiState = uiState,
                                    copy = copy,
                                    onSelectSimSlot = viewModel::selectSimSlot,
                                    onRefreshSims = viewModel::refreshRadioState,
                                    onRequestPermissions = {
                                        permissionLauncher.launch(permissionsToRequest)
                                    },
                                    onOpenPeer = navigateToPeer,
                                    onCallPeer = { number, slot ->
                                        viewModel.placeSimVoiceCall(number, slot)
                                    },
                                    onRingPeer = { number, slot ->
                                        viewModel.sendRingBeacon(number, slot)
                                    },
                                    onAddPeer = { name, number, alias, tag, slot ->
                                        viewModel.addOrUpdatePeer(name, number, alias, tag, slot)
                                    },
                                    onDeletePeer = viewModel::deletePeer,
                                    onOpenDialer = { navigateToTab(ROUTE_DIALER) },
                                    onTogglePtt = { target ->
                                        viewModel.togglePttVoiceCapture(target)
                                    },
                                    onSendPttText = { target, text ->
                                        viewModel.sendPttPacket(target, text)
                                    },
                                    onSpeakAloud = viewModel::speakMessageAloud,
                                    onToggleAutoSpeak = viewModel::setAutoSpeakPtt,
                                    onSelectWalkieChannel = viewModel::selectWalkieChannel,
                                    onSelectWalkieCodec = viewModel::selectWalkieCodec,
                                    onToggleWalkieRecipient = viewModel::toggleWalkieRecipient,
                                    onSelectAllWalkieRecipients = viewModel::selectAllWalkieRecipients,
                                    onToggleDispatchSim = viewModel::setDispatchSimAlerts,
                                    onToggleAutoPlayBroadcast = viewModel::setAutoPlayBroadcast,
                                    onToggleWalkieTx = viewModel::toggleWalkieBroadcastTx,
                                    onSimulateWalkieRx = { viewModel.simulateIncomingChannelBroadcast() },
                                    onPlayWalkieItem = viewModel::playOrStopBroadcastItem,
                                    onClearWalkieFeed = viewModel::clearWalkieBroadcastFeed,
                                    onDiscoverFreePeers = viewModel::discoverFreePeers,
                                    onHostFreeGroup = viewModel::hostFreeP2pGroup,
                                    onConnectFreePeer = viewModel::connectFreePeer,
                                    onConnectFreeByIp = viewModel::connectFreeByIp,
                                    onDisconnectFreeP2p = viewModel::disconnectFreeP2p
                                )
                            }

                            composable(ROUTE_DIRECTORY) {
                                OfflineDirectoryScreen(
                                    uiState = uiState,
                                    copy = copy,
                                    onOpenPeer = navigateToPeer,
                                    onQuickSendMessage = { number, text, slot ->
                                        viewModel.sendTextPacket(number, text, slot)
                                    },
                                    onCallPeer = { number, slot ->
                                        viewModel.placeSimVoiceCall(number, slot)
                                    },
                                    onAddOrUpdatePeer = { name, number, alias, tag, slot, original ->
                                        viewModel.addOrUpdatePeer(name, number, alias, tag, slot, original)
                                    },
                                    onTogglePin = viewModel::togglePeerPin,
                                    onDeletePeer = viewModel::deletePeer
                                )
                            }

                            composable(ROUTE_DIALER) {
                                SimDialerScreen(
                                    uiState = uiState,
                                    copy = copy,
                                    onSelectSimSlot = viewModel::selectSimSlot,
                                    onRequestPermissions = {
                                        permissionLauncher.launch(permissionsToRequest)
                                    },
                                    onDigitPress = viewModel::playDtmf,
                                    onPlaceCall = { number -> viewModel.placeSimVoiceCall(number) },
                                    onSendRingAlert = { number -> viewModel.sendRingBeacon(number) },
                                    onOpenTalkieChat = navigateToPeer,
                                    onSavePeerToDirectory = { name, number, alias, tag, slot ->
                                        viewModel.addOrUpdatePeer(name, number, alias, tag, slot)
                                    }
                                )
                            }

                            composable(ROUTE_HISTORY) {
                                CallLogScreen(
                                    uiState = uiState,
                                    copy = copy,
                                    onCallNumber = { number, slot ->
                                        viewModel.placeSimVoiceCall(number, slot)
                                    },
                                    onOpenTalkie = navigateToPeer,
                                    onDeleteLog = viewModel::deleteCallLog,
                                    onClearAll = viewModel::clearCallLogs
                                )
                            }

                            composable(ROUTE_RADIO) {
                                RadioSettingsScreen(
                                    uiState = uiState,
                                    copy = copy,
                                    onRefreshSims = viewModel::refreshRadioState,
                                    onRequestPermissions = {
                                        permissionLauncher.launch(permissionsToRequest)
                                    },
                                    onToggleAutoSpeak = viewModel::setAutoSpeakPtt,
                                    onToggleRadioChirp = viewModel::setPlayRadioChirp,
                                    onToggleLanguage = viewModel::toggleLanguage,
                                    onSelectThemeMode = viewModel::setThemeMode,
                                    onExportBackupToUri = viewModel::exportEncryptedBackupToUri,
                                    onInspectBackupUri = viewModel::inspectBackupUri,
                                    onRestoreBackupFromUri = viewModel::restoreEncryptedBackupFromUri,
                                    onClearBackupFeedback = viewModel::clearBackupFeedback
                                )
                            }

                            composable(
                                route = ROUTE_PEER_CHAT,
                                arguments = listOf(
                                    navArgument("peerNumber") { type = NavType.StringType }
                                )
                            ) { entry ->
                                val rawArg = entry.arguments?.getString("peerNumber").orEmpty()
                                val decodedPeer = Uri.decode(rawArg)
                                val contact = uiState.contacts.firstOrNull {
                                    PhoneNumberNormalizer.areEquivalent(it.phoneNumber, decodedPeer)
                                }
                                val displayName = contact?.displayName ?: decodedPeer

                                LaunchedEffect(decodedPeer) {
                                    viewModel.openPeerChannel(decodedPeer)
                                }

                                PeerChannelScreen(
                                    peerNumber = decodedPeer,
                                    peerName = displayName,
                                    peerContact = contact,
                                    messages = activeMessages,
                                    uiState = uiState,
                                    copy = copy,
                                    onBack = { navController.popBackStack() },
                                    onPlaceCall = {
                                        viewModel.placeSimVoiceCall(
                                            decodedPeer,
                                            contact?.preferredSimSlot?.takeIf { it >= 0 }
                                        )
                                    },
                                    onSendRingAlert = {
                                        viewModel.sendRingBeacon(
                                            decodedPeer,
                                            contact?.preferredSimSlot?.takeIf { it >= 0 }
                                        )
                                    },
                                    onSendText = { text ->
                                        viewModel.sendTextPacket(
                                            decodedPeer,
                                            text,
                                            contact?.preferredSimSlot?.takeIf { it >= 0 }
                                        )
                                    },
                                    onTogglePtt = {
                                        viewModel.togglePttVoiceCapture(
                                            decodedPeer,
                                            contact?.preferredSimSlot?.takeIf { it >= 0 }
                                        )
                                    },
                                    onSpeakAloud = viewModel::speakMessageAloud,
                                    onSelectSimSlot = viewModel::selectSimSlot,
                                    onToggleE2ee = { enabled ->
                                        viewModel.togglePeerE2ee(decodedPeer, enabled)
                                    },
                                    onPairPassphrase = { pass ->
                                        viewModel.pairPeerWithPassphrase(decodedPeer, pass)
                                    },
                                    onSendKeyExchange = {
                                        viewModel.sendEcdhKeyExchange(
                                            decodedPeer,
                                            contact?.preferredSimSlot?.takeIf { it >= 0 }
                                        )
                                    },
                                    onRunLoopbackSim = { sample, record ->
                                        viewModel.runE2eeLoopbackSimulation(
                                            peerNumber = decodedPeer,
                                            sampleText = sample,
                                            recordInChat = record,
                                            slotOverride = contact?.preferredSimSlot?.takeIf { it >= 0 }
                                        )
                                    },
                                    onClearLoopbackSim = viewModel::clearE2eeSimulation,
                                    onExportBackupToUri = viewModel::exportEncryptedBackupToUri,
                                    onInspectBackupUri = viewModel::inspectBackupUri,
                                    onRestoreBackupFromUri = viewModel::restoreEncryptedBackupFromUri,
                                    onClearBackupFeedback = viewModel::clearBackupFeedback
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
