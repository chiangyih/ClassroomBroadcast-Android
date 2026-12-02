package tw.edu.hhvs.classroombroadcast.sender.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import tw.edu.hhvs.classroombroadcast.sender.ui.screens.AboutScreen
import tw.edu.hhvs.classroombroadcast.sender.ui.screens.BroadcastScreen
import tw.edu.hhvs.classroombroadcast.sender.ui.screens.ClassroomsScreen

enum class SenderTab(val label: String, val icon: ImageVector) {
    Broadcast("廣播發送", Icons.Default.Campaign),
    Classrooms("教室管理", Icons.Default.MeetingRoom),
    About("說明與版本", Icons.Default.Info),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SenderApp(
    viewModel: SenderViewModel,
    onPickImage: () -> Unit,
    onTakePhoto: () -> Unit,
    onPickImportFile: () -> Unit,
    initialTabOverride: SenderTab? = null,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var currentTab by rememberSaveable { mutableStateOf(SenderTab.Broadcast) }
    var handledShareNavTick by rememberSaveable { mutableIntStateOf(0) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(initialTabOverride) {
        if (initialTabOverride != null) currentTab = initialTabOverride
    }

    LaunchedEffect(uiState.navigateToBroadcastTick) {
        if (uiState.navigateToBroadcastTick > handledShareNavTick) {
            handledShareNavTick = uiState.navigateToBroadcastTick
            currentTab = SenderTab.Broadcast
        }
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = "教室即時廣播發送端",
                            fontWeight = FontWeight.Bold,
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                )
            },
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar {
                        SenderTab.entries.forEach { tab ->
                            val enabled = !(uiState.isSending && tab == SenderTab.Classrooms)
                            NavigationBarItem(
                                selected = currentTab == tab,
                                onClick = { if (enabled) currentTab = tab },
                                enabled = enabled,
                                icon = { Icon(tab.icon, contentDescription = null) },
                                label = { Text(tab.label) },
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useNavRail) {
                    NavigationRail {
                        SenderTab.entries.forEach { tab ->
                            val enabled = !(uiState.isSending && tab == SenderTab.Classrooms)
                            NavigationRailItem(
                                selected = currentTab == tab,
                                onClick = { if (enabled) currentTab = tab },
                                enabled = enabled,
                                icon = { Icon(tab.icon, contentDescription = null) },
                                label = { Text(tab.label) },
                            )
                        }
                    }
                }

                when (currentTab) {
                    SenderTab.Broadcast -> BroadcastScreen(
                        uiState = uiState,
                        onToggleRoom = viewModel::toggleRoomSelection,
                        onSelectAll = viewModel::selectAllRooms,
                        onSelectNone = viewModel::selectNoRooms,
                        onInvertSelection = viewModel::invertRoomSelection,
                        onSetTemporaryEnabled = viewModel::setTemporaryEnabled,
                        onSetTemporaryIp = viewModel::setTemporaryIp,
                        onSetMessageContent = viewModel::setMessageContent,
                        onPickImage = onPickImage,
                        onTakePhoto = onTakePhoto,
                        onRemoveAttachment = viewModel::removeAttachment,
                        onSendBroadcast = viewModel::sendBroadcast,
                        onCancelBroadcast = viewModel::cancelBroadcast,
                        onSetResultScope = viewModel::setResultScope,
                        onSaveSettings = viewModel::saveSettings,
                        onRefreshNetwork = viewModel::refreshNetworkStatus,
                        modifier = Modifier.weight(1f),
                    )

                    SenderTab.Classrooms -> ClassroomsScreen(
                        uiState = uiState,
                        onLaunchImportPicker = onPickImportFile,
                        onUpdateNameDraft = viewModel::updateNameDraft,
                        onResetNameDrafts = viewModel::resetNameDrafts,
                        onSaveNameDrafts = viewModel::saveNameDrafts,
                        onAddClassroom = viewModel::addClassroom,
                        onDeleteClassroom = viewModel::deleteClassroom,
                        modifier = Modifier.weight(1f),
                    )

                    SenderTab.About -> AboutScreen(modifier = Modifier.weight(1f))
                }
            }
        }
    }

    // Import confirmation dialog
    uiState.pendingImport?.let { pending ->
        AlertDialog(
            onDismissRequest = viewModel::dismissImport,
            title = { Text("確認匯入教室清單") },
            text = {
                Text(
                    "已從 ${pending.fileName}（${pending.formatLabel}）驗證 ${pending.rooms.size} 筆教室資料。" +
                        "匯入後會取代目前清單，並自動備份原有設定檔（.bak）；確定匯入嗎？",
                )
            },
            confirmButton = {
                Button(onClick = viewModel::confirmImport) {
                    Text("確認匯入")
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissImport) {
                    Text("取消")
                }
            },
        )
    }

    // General alert dialog
    uiState.alertDialog?.let { alert ->
        AlertDialog(
            onDismissRequest = viewModel::dismissAlert,
            title = { Text(alert.title) },
            text = { Text(alert.message) },
            confirmButton = {
                Button(onClick = viewModel::dismissAlert) {
                    Text("確定")
                }
            },
        )
    }
}
