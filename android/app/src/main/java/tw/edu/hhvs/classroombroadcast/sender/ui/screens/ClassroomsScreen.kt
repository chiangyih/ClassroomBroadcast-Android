package tw.edu.hhvs.classroombroadcast.sender.ui.screens

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import tw.edu.hhvs.classroombroadcast.sender.model.ClassroomTarget
import tw.edu.hhvs.classroombroadcast.sender.model.TargetRuntimeState
import tw.edu.hhvs.classroombroadcast.sender.ui.SenderUiState
import tw.edu.hhvs.classroombroadcast.sender.ui.theme.BroadcastColors
import tw.edu.hhvs.classroombroadcast.sender.ui.theme.ClassroomBroadcastTheme

@Composable
fun ClassroomsScreen(
    uiState: SenderUiState,
    onLaunchImportPicker: () -> Unit,
    onUpdateNameDraft: (roomId: String, name: String) -> Unit,
    onResetNameDrafts: () -> Unit,
    onSaveNameDrafts: () -> Unit,
    onAddClassroom: (
        roomId: String,
        roomName: String,
        ipText: String,
        portText: String,
        defaultSelected: Boolean,
    ) -> String?,
    onDeleteClassroom: (roomId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var showAddDialog by rememberSaveable { mutableStateOf(false) }
    var showUnsavedImportWarning by rememberSaveable { mutableStateOf(false) }
    var deleteCandidate by remember { mutableStateOf<ClassroomTarget?>(null) }

    val filteredRooms = remember(uiState.rooms, uiState.nameDrafts, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) uiState.rooms
        else uiState.rooms.filter { item ->
            val draftName = uiState.nameDrafts[item.target.roomId] ?: item.target.roomName
            item.target.roomId.contains(q, ignoreCase = true) ||
                item.target.roomName.contains(q, ignoreCase = true) ||
                draftName.contains(q, ignoreCase = true)
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWideTablet = maxWidth >= 760.dp

        Column(modifier = Modifier.fillMaxSize()) {
            // Action header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "可匯入 Excel（.xlsx）或 Windows 版 classrooms.json，也可直接編輯名稱或新增／刪除教室。清單畫面隱藏 IP 位址。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                val launchImport = {
                    if (uiState.hasUnsavedNameChanges) {
                        showUnsavedImportWarning = true
                    } else {
                        onLaunchImportPicker()
                    }
                }

                if (isWideTablet) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FilledTonalButton(
                            onClick = launchImport,
                            enabled = !uiState.isSending,
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Icon(Icons.Default.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("匯入 .xlsx / JSON", maxLines = 1)
                        }

                        Button(
                            onClick = { showAddDialog = true },
                            enabled = !uiState.isSending,
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("新增教室", maxLines = 1)
                        }

                        if (uiState.rooms.isNotEmpty()) {
                            ClassroomSearchField(
                                query = searchQuery,
                                onQueryChange = { searchQuery = it },
                                roomCount = uiState.rooms.size,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        FilledTonalButton(
                            onClick = launchImport,
                            enabled = !uiState.isSending,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                        ) {
                            Icon(Icons.Default.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("匯入 .xlsx / JSON", maxLines = 1)
                        }

                        Button(
                            onClick = { showAddDialog = true },
                            enabled = !uiState.isSending,
                            modifier = Modifier
                                .weight(0.85f)
                                .heightIn(min = 48.dp),
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("新增教室", maxLines = 1)
                        }
                    }

                    if (uiState.rooms.isNotEmpty()) {
                        ClassroomSearchField(
                            query = searchQuery,
                            onQueryChange = { searchQuery = it },
                            roomCount = uiState.rooms.size,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            HorizontalDivider()

            // Editable list / adaptive grid
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 360.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (filteredRooms.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(12.dp),
                            tonalElevation = 1.dp,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = if (uiState.rooms.isEmpty()) {
                                    "目前尚無教室資料。請點選上方「匯入 .xlsx / JSON」或「新增教室」。"
                                } else {
                                    "找不到符合搜尋條件的教室。"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(20.dp),
                            )
                        }
                    }
                } else {
                    items(filteredRooms, key = { it.target.roomId }) { item ->
                        val room = item.target
                        val draftName = uiState.nameDrafts[room.roomId] ?: room.roomName
                        val isDirty = draftName != room.roomName
                        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "ID：${room.roomId}" + if (isDirty) "（已修改）" else "",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (isDirty) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    IconButton(
                                        onClick = { deleteCandidate = room },
                                        enabled = !uiState.isSending,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DeleteOutline,
                                            contentDescription = "刪除 ${room.roomName}（${room.roomId}）",
                                            tint = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                }
                                OutlinedTextField(
                                    value = draftName,
                                    onValueChange = { onUpdateNameDraft(room.roomId, it) },
                                    enabled = !uiState.isSending,
                                    singleLine = true,
                                    label = { Text("教室名稱（可編輯）") },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }

            // Bottom save bar
            if (uiState.rooms.isNotEmpty()) {
                HorizontalDivider()
                Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = uiState.namesStatusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (uiState.hasUnsavedNameChanges) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            fontWeight = if (uiState.hasUnsavedNameChanges) FontWeight.SemiBold else FontWeight.Normal,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedButton(
                                onClick = onResetNameDrafts,
                                enabled = !uiState.isSending && uiState.hasUnsavedNameChanges,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp),
                            ) {
                                Text("還原變更")
                            }
                            Button(
                                onClick = onSaveNameDrafts,
                                enabled = !uiState.isSending && uiState.hasUnsavedNameChanges,
                                colors = BroadcastColors.saveButtonColors(),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp),
                            ) {
                                Text("儲存名稱", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showUnsavedImportWarning) {
        AlertDialog(
            onDismissRequest = { showUnsavedImportWarning = false },
            title = { Text("未儲存的變更") },
            text = { Text("教室名稱有未儲存的變更。匯入後將放棄草稿，確定繼續嗎？") },
            confirmButton = {
                Button(
                    onClick = {
                        showUnsavedImportWarning = false
                        onLaunchImportPicker()
                    },
                ) { Text("繼續匯入") }
            },
            dismissButton = {
                TextButton(onClick = { showUnsavedImportWarning = false }) { Text("取消") }
            },
        )
    }

    if (showAddDialog) {
        AddClassroomDialog(
            onAdd = onAddClassroom,
            onDismiss = { showAddDialog = false },
        )
    }

    deleteCandidate?.let { room ->
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            title = { Text("刪除教室") },
            text = { Text("確定要從清單移除「${room.roomName}」（${room.roomId}）嗎？") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteClassroom(room.roomId)
                        deleteCandidate = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) { Text("刪除") }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidate = null }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun ClassroomSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    roomCount: Int,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        singleLine = true,
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Default.Close, contentDescription = "清除搜尋")
                }
            }
        },
        placeholder = {
            Text(
                text = "搜尋教室名稱或 ID（共 $roomCount 間）",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        modifier = modifier,
    )
}

@Composable
private fun AddClassroomDialog(
    onAdd: (
        roomId: String,
        roomName: String,
        ipText: String,
        portText: String,
        defaultSelected: Boolean,
    ) -> String?,
    onDismiss: () -> Unit,
) {
    var roomId by rememberSaveable { mutableStateOf("") }
    var roomName by rememberSaveable { mutableStateOf("") }
    var ipText by rememberSaveable { mutableStateOf("") }
    var portText by rememberSaveable { mutableStateOf(ClassroomTarget.DEFAULT_PORT.toString()) }
    var defaultSelected by rememberSaveable { mutableStateOf(true) }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("新增教室") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = roomId,
                    onValueChange = { roomId = it; errorText = null },
                    singleLine = true,
                    label = { Text("教室 ID（RoomId）") },
                    placeholder = { Text("例如 R01") },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = roomName,
                    onValueChange = { roomName = it; errorText = null },
                    singleLine = true,
                    label = { Text("教室名稱（RoomName）") },
                    placeholder = { Text("例如 資訊一甲") },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = ipText,
                    onValueChange = { ipText = it; errorText = null },
                    singleLine = true,
                    label = { Text("IPv4 位址") },
                    placeholder = { Text("例如 192.168.1.211") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = portText,
                    onValueChange = { portText = it; errorText = null },
                    singleLine = true,
                    label = { Text("連接埠（預設 55000）") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .toggleable(
                            value = defaultSelected,
                            role = Role.Switch,
                            onValueChange = { defaultSelected = it },
                        )
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("預設勾選", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = defaultSelected,
                        onCheckedChange = null,
                    )
                }
                if (errorText != null) {
                    Text(
                        text = errorText!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val err = onAdd(roomId, roomName, ipText, portText, defaultSelected)
                    if (err == null) onDismiss() else errorText = err
                },
            ) { Text("新增") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

private fun previewClassroomsUiState(withUnsavedDraft: Boolean): SenderUiState {
    val rooms = listOf(
        TargetRuntimeState(target = ClassroomTarget(roomId = "R101", roomName = "資訊一甲", ipAddress = "192.0.2.10")),
        TargetRuntimeState(target = ClassroomTarget(roomId = "R102", roomName = "電子一甲", ipAddress = "192.0.2.11")),
        TargetRuntimeState(target = ClassroomTarget(roomId = "R103", roomName = "電機一甲", ipAddress = "192.0.2.12")),
        TargetRuntimeState(target = ClassroomTarget(roomId = "R104", roomName = "機械一甲", ipAddress = "192.0.2.13")),
    )
    val drafts = rooms.associate { it.target.roomId to it.target.roomName }.toMutableMap()
    if (withUnsavedDraft) {
        drafts["R102"] = "電子一甲（實習大樓 2F）"
    }
    return SenderUiState(
        rooms = rooms,
        nameDrafts = drafts,
        namesStatusMessage = if (withUnsavedDraft) "有 1 筆未儲存的教室名稱變更" else "沒有未儲存的變更",
    )
}

@Preview(name = "手機直向 - 淺色（有未儲存變更）", showBackground = true, widthDp = 412, heightDp = 880)
@Composable
private fun ClassroomsScreenPhoneLightPreview() {
    ClassroomBroadcastTheme(darkTheme = false) {
        Surface(color = MaterialTheme.colorScheme.background) {
            ClassroomsScreen(
                uiState = previewClassroomsUiState(withUnsavedDraft = true),
                onLaunchImportPicker = {},
                onUpdateNameDraft = { _, _ -> },
                onResetNameDrafts = {},
                onSaveNameDrafts = {},
                onAddClassroom = { _, _, _, _, _ -> null },
                onDeleteClassroom = {},
            )
        }
    }
}

@Preview(
    name = "手機直向 - 深色（有未儲存變更）",
    showBackground = true,
    widthDp = 412,
    heightDp = 880,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun ClassroomsScreenPhoneDarkPreview() {
    ClassroomBroadcastTheme(darkTheme = true) {
        Surface(color = MaterialTheme.colorScheme.background) {
            ClassroomsScreen(
                uiState = previewClassroomsUiState(withUnsavedDraft = true),
                onLaunchImportPicker = {},
                onUpdateNameDraft = { _, _ -> },
                onResetNameDrafts = {},
                onSaveNameDrafts = {},
                onAddClassroom = { _, _, _, _, _ -> null },
                onDeleteClassroom = {},
            )
        }
    }
}

@Preview(name = "平板寬螢幕 - 淺色（雙欄網格）", showBackground = true, widthDp = 900, heightDp = 640)
@Composable
private fun ClassroomsScreenTabletPreview() {
    ClassroomBroadcastTheme(darkTheme = false) {
        Surface(color = MaterialTheme.colorScheme.background) {
            ClassroomsScreen(
                uiState = previewClassroomsUiState(withUnsavedDraft = false),
                onLaunchImportPicker = {},
                onUpdateNameDraft = { _, _ -> },
                onResetNameDrafts = {},
                onSaveNameDrafts = {},
                onAddClassroom = { _, _, _, _, _ -> null },
                onDeleteClassroom = {},
            )
        }
    }
}

@Preview(
    name = "平板寬螢幕 - 深色（雙欄網格與停用按鈕）",
    showBackground = true,
    widthDp = 900,
    heightDp = 640,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun ClassroomsScreenTabletDarkPreview() {
    ClassroomBroadcastTheme(darkTheme = true) {
        Surface(color = MaterialTheme.colorScheme.background) {
            ClassroomsScreen(
                uiState = previewClassroomsUiState(withUnsavedDraft = false),
                onLaunchImportPicker = {},
                onUpdateNameDraft = { _, _ -> },
                onResetNameDrafts = {},
                onSaveNameDrafts = {},
                onAddClassroom = { _, _, _, _, _ -> null },
                onDeleteClassroom = {},
            )
        }
    }
}
