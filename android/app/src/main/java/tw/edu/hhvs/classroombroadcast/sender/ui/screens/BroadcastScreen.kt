package tw.edu.hhvs.classroombroadcast.sender.ui.screens

import android.content.res.Configuration
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import tw.edu.hhvs.classroombroadcast.sender.data.PreparedImage
import tw.edu.hhvs.classroombroadcast.sender.model.BroadcastSettings
import tw.edu.hhvs.classroombroadcast.sender.model.ClassroomTarget
import tw.edu.hhvs.classroombroadcast.sender.model.DeliveryStatus
import tw.edu.hhvs.classroombroadcast.sender.model.ResultScope
import tw.edu.hhvs.classroombroadcast.sender.model.TargetRuntimeState
import tw.edu.hhvs.classroombroadcast.sender.protocol.PacketCodec
import tw.edu.hhvs.classroombroadcast.sender.ui.SenderUiState
import tw.edu.hhvs.classroombroadcast.sender.ui.theme.BroadcastColors
import tw.edu.hhvs.classroombroadcast.sender.ui.theme.ClassroomBroadcastTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BroadcastScreen(
    uiState: SenderUiState,
    onToggleRoom: (String) -> Unit,
    onSelectAll: () -> Unit,
    onSelectNone: () -> Unit,
    onInvertSelection: () -> Unit,
    onSetTemporaryEnabled: (Boolean) -> Unit,
    onSetTemporaryIp: (String) -> Unit,
    onSetMessageContent: (String) -> Unit,
    onPickImage: () -> Unit,
    onTakePhoto: () -> Unit,
    onRemoveAttachment: () -> Unit,
    onSendBroadcast: () -> Unit,
    onCancelBroadcast: () -> Unit,
    onSetResultScope: (ResultScope) -> Unit,
    onSaveSettings: (retries: String, timeout: String, duration: String) -> String?,
    onRefreshNetwork: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showRoomSheet by rememberSaveable { mutableStateOf(false) }
    var showSettingsDialog by rememberSaveable { mutableStateOf(false) }
    var showImagePreview by remember { mutableStateOf(false) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWideTablet = maxWidth >= 840.dp
        if (isWideTablet) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (!uiState.isLanConnected) {
                        NetworkWarningBanner(onRefresh = onRefreshNetwork)
                    }
                    TargetSectionCard(
                        uiState = uiState,
                        onOpenRoomPicker = { showRoomSheet = true },
                        onOpenSettings = { showSettingsDialog = true },
                        onSetTemporaryEnabled = onSetTemporaryEnabled,
                        onSetTemporaryIp = onSetTemporaryIp,
                    )
                    MessageSectionCard(
                        uiState = uiState,
                        onSetMessageContent = onSetMessageContent,
                        onPickImage = onPickImage,
                        onTakePhoto = onTakePhoto,
                        onRemoveAttachment = onRemoveAttachment,
                        onPreviewAttachment = { showImagePreview = true },
                        onSendBroadcast = onSendBroadcast,
                        onCancelBroadcast = onCancelBroadcast,
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1.1f)
                        .fillMaxHeight(),
                ) {
                    ResultsHeaderSection(
                        uiState = uiState,
                        onSetResultScope = onSetResultScope,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (uiState.filteredTargets.isEmpty()) {
                            item { EmptyResultsCard(uiState) }
                        } else {
                            items(
                                items = uiState.filteredTargets,
                                key = { it.target.key },
                            ) { item ->
                                TargetResultRow(
                                    state = item,
                                    enabled = !uiState.isSending,
                                    onToggle = { onToggleRoom(item.target.roomId) },
                                )
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (!uiState.isLanConnected) {
                    item(key = "net_warn") {
                        NetworkWarningBanner(onRefresh = onRefreshNetwork)
                    }
                }
                item(key = "target_card") {
                    TargetSectionCard(
                        uiState = uiState,
                        onOpenRoomPicker = { showRoomSheet = true },
                        onOpenSettings = { showSettingsDialog = true },
                        onSetTemporaryEnabled = onSetTemporaryEnabled,
                        onSetTemporaryIp = onSetTemporaryIp,
                    )
                }
                item(key = "message_card") {
                    MessageSectionCard(
                        uiState = uiState,
                        onSetMessageContent = onSetMessageContent,
                        onPickImage = onPickImage,
                        onTakePhoto = onTakePhoto,
                        onRemoveAttachment = onRemoveAttachment,
                        onPreviewAttachment = { showImagePreview = true },
                        onSendBroadcast = onSendBroadcast,
                        onCancelBroadcast = onCancelBroadcast,
                    )
                }
                item(key = "results_header") {
                    ResultsHeaderSection(
                        uiState = uiState,
                        onSetResultScope = onSetResultScope,
                    )
                }
                if (uiState.filteredTargets.isEmpty()) {
                    item(key = "results_empty") {
                        EmptyResultsCard(uiState)
                    }
                } else {
                    items(
                        items = uiState.filteredTargets,
                        key = { "row_${it.target.key}" },
                    ) { item ->
                        TargetResultRow(
                            state = item,
                            enabled = !uiState.isSending,
                            onToggle = { onToggleRoom(item.target.roomId) },
                        )
                    }
                }
            }
        }
    }

    if (showRoomSheet) {
        RoomPickerBottomSheet(
            rooms = uiState.rooms,
            enabled = !uiState.isSending,
            onToggleRoom = onToggleRoom,
            onSelectAll = onSelectAll,
            onSelectNone = onSelectNone,
            onInvertSelection = onInvertSelection,
            onDismiss = { showRoomSheet = false },
        )
    }

    if (showSettingsDialog) {
        AdvancedSettingsDialog(
            settings = uiState.settings,
            onSave = onSaveSettings,
            onDismiss = { showSettingsDialog = false },
        )
    }

    val previewImage = uiState.attachment
    if (showImagePreview && previewImage != null) {
        ImagePreviewDialog(
            image = previewImage,
            onDismiss = { showImagePreview = false },
        )
    }
}

@Composable
private fun NetworkWarningBanner(onRefresh: () -> Unit) {
    val (warningBg, warningFg) = BroadcastColors.warningBannerColors()
    Surface(
        color = warningBg,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Default.WifiOff,
                contentDescription = null,
                tint = warningFg,
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = "目前未偵測到 Wi-Fi 或區網連線，可能無法傳送至教室電腦。",
                style = MaterialTheme.typography.bodySmall,
                color = warningFg,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onRefresh) {
                Text("重試", color = warningFg, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun TargetSectionCard(
    uiState: SenderUiState,
    onOpenRoomPicker: () -> Unit,
    onOpenSettings: () -> Unit,
    onSetTemporaryEnabled: (Boolean) -> Unit,
    onSetTemporaryIp: (String) -> Unit,
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "發送對象",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { heading() },
                    )
                    val tempSuffix = if (uiState.temporaryEnabled) "（含臨時 1）" else ""
                    Text(
                        text = "目前目標：${uiState.totalTargetCount}$tempSuffix",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                IconButton(
                    onClick = onOpenSettings,
                    enabled = !uiState.isSending,
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "進階設定",
                    )
                }
            }

            FilledTonalButton(
                onClick = onOpenRoomPicker,
                enabled = !uiState.isSending,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                val label = if (uiState.rooms.isEmpty()) {
                    "選擇教室（尚無清單）"
                } else {
                    "選擇教室（已勾選 ${uiState.selectedRoomCount} / ${uiState.rooms.size}）"
                }
                Text(label)
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .toggleable(
                        value = uiState.temporaryEnabled,
                        enabled = !uiState.isSending,
                        role = Role.Checkbox,
                        onValueChange = onSetTemporaryEnabled,
                    )
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = uiState.temporaryEnabled,
                    onCheckedChange = null,
                    enabled = !uiState.isSending,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "臨時指定電腦",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            if (uiState.temporaryEnabled) {
                OutlinedTextField(
                    value = uiState.temporaryIp,
                    onValueChange = onSetTemporaryIp,
                    enabled = !uiState.isSending,
                    singleLine = true,
                    label = { Text("臨時目標 IPv4（連接埠 55000）") },
                    placeholder = { Text("例如 192.168.1.100") },
                    supportingText = { Text("僅供本輪發送使用，開始發送後會自動清除並取消勾選。") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MessageSectionCard(
    uiState: SenderUiState,
    onSetMessageContent: (String) -> Unit,
    onPickImage: () -> Unit,
    onTakePhoto: () -> Unit,
    onRemoveAttachment: () -> Unit,
    onPreviewAttachment: () -> Unit,
    onSendBroadcast: () -> Unit,
    onCancelBroadcast: () -> Unit,
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "廣播訊息",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() },
            )

            val overUdpBytes = uiState.attachment == null && uiState.estimatedUdpPacketBytes > PacketCodec.MAX_BYTES
            OutlinedTextField(
                value = uiState.messageContent,
                onValueChange = onSetMessageContent,
                enabled = !uiState.isSending,
                minLines = 3,
                maxLines = 6,
                isError = overUdpBytes,
                placeholder = { Text("請輸入要顯示在教室畫面的通知內容…") },
                supportingText = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        val byteHint = if (uiState.attachment == null && uiState.estimatedUdpPacketBytes > 0) {
                            "UDP 約 ${uiState.estimatedUdpPacketBytes} / ${PacketCodec.MAX_BYTES} bytes"
                        } else if (uiState.attachment != null) {
                            "附圖模式（TCP 55000）"
                        } else {
                            ""
                        }
                        Text(
                            text = byteHint,
                            color = if (overUdpBytes) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("${uiState.messageContent.length} / ${PacketCodec.MAX_CONTENT_LENGTH}")
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )

            // Attachment actions
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onPickImage,
                    enabled = !uiState.isSending && !uiState.attachmentBusy,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("選擇附圖")
                }

                OutlinedButton(
                    onClick = onTakePhoto,
                    enabled = !uiState.isSending && !uiState.attachmentBusy,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("拍照")
                }

                if (uiState.attachment != null) {
                    OutlinedButton(
                        onClick = onRemoveAttachment,
                        enabled = !uiState.isSending && !uiState.attachmentBusy,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("移除")
                    }
                }
            }

            if (uiState.attachmentBusy) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text("處理圖片中…", style = MaterialTheme.typography.bodySmall)
                }
            } else if (uiState.attachment != null) {
                val img = uiState.attachment
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(
                            role = Role.Button,
                            onClickLabel = "放大預覽附圖",
                            onClick = onPreviewAttachment,
                        ),
                ) {
                    Row(
                        modifier = Modifier.padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Image(
                            bitmap = img.preview.asImageBitmap(),
                            contentDescription = "附圖縮圖：${img.name}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(8.dp)),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = img.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${img.width}×${img.height} · ${"%.1f".format(img.bytes.size / 1024.0)} KiB" +
                                    if (img.wasCompressed) "（已自動壓縮）" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            imageVector = Icons.Default.ZoomIn,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            } else {
                Text(
                    text = "可選擇或拍攝一張圖片（自動調整至 JPEG/PNG ≤ 512 KiB、≤ 1600 px）。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (uiState.attachmentError != null) {
                Text(
                    text = uiState.attachmentError,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            // Primary Send & Cancel buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onSendBroadcast,
                    enabled = !uiState.isSending && !uiState.attachmentBusy,
                    colors = BroadcastColors.sendButtonColors(),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                ) {
                    if (uiState.isSending) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("發送中…", fontWeight = FontWeight.Bold)
                    } else {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (uiState.attachment == null) "立即發送廣播" else "發送附圖廣播",
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }

                if (uiState.isSending) {
                    OutlinedButton(
                        onClick = onCancelBroadcast,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("停止等待")
                    }
                }
            }
        }
    }
}

@Composable
private fun ResultsHeaderSection(
    uiState: SenderUiState,
    onSetResultScope: (ResultScope) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "回覆結果",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.semantics { heading() },
        )
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                Text(
                    text = uiState.summaryText,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "「已顯示」僅確認畫面出現，未確認已讀。「已排隊」是當時的回覆，後續不會更新。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ResultScope.entries.forEach { scope ->
                val enabled = when (scope) {
                    ResultScope.LastRound, ResultScope.Issues -> uiState.lastRoundKeys.isNotEmpty()
                    else -> true
                }
                FilterChip(
                    selected = uiState.resultScope == scope,
                    onClick = { onSetResultScope(scope) },
                    enabled = enabled,
                    label = { Text(scope.label) },
                )
            }
        }
    }
}

@Composable
private fun EmptyResultsCard(uiState: SenderUiState) {
    val text = when (uiState.resultScope) {
        ResultScope.Selected -> if (uiState.temporaryEnabled) "臨時目標會在發送後列出。" else "目前尚未勾選教室。"
        ResultScope.Issues -> "目前沒有未確認或失敗的回覆。"
        ResultScope.LastRound -> "尚未發送。"
        ResultScope.All -> "請至「教室管理」匯入清單或新增教室，或開啟臨時指定電腦。"
    }
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(20.dp),
        )
    }
}

@Composable
private fun TargetResultRow(
    state: TargetRuntimeState,
    enabled: Boolean,
    onToggle: () -> Unit,
) {
    val (pillBg, pillFg) = BroadcastColors.statusColors(state.status)
    val rowModifier = if (state.target.isTemporary) {
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = 10.dp, vertical = 10.dp)
    } else {
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(12.dp))
            .toggleable(
                value = state.isSelected,
                enabled = enabled,
                role = Role.Checkbox,
                onValueChange = { onToggle() },
            )
            .padding(horizontal = 10.dp, vertical = 10.dp)
    }

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = rowModifier,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (state.target.isTemporary) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.padding(horizontal = 6.dp),
                ) {
                    Text(
                        text = "本輪",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                    )
                }
            } else {
                Checkbox(
                    checked = state.isSelected,
                    onCheckedChange = null,
                    enabled = enabled,
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = state.target.roomName,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        color = pillBg,
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Text(
                            text = state.status.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = pillFg,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "嘗試：${state.attemptText}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (state.lastAckTime.isNotEmpty()) {
                        Text(
                            text = state.lastAckTime,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RoomPickerBottomSheet(
    rooms: List<TargetRuntimeState>,
    enabled: Boolean,
    onToggleRoom: (String) -> Unit,
    onSelectAll: () -> Unit,
    onSelectNone: () -> Unit,
    onInvertSelection: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by rememberSaveable { mutableStateOf("") }
    val filtered = remember(rooms, query) {
        val q = query.trim()
        if (q.isEmpty()) rooms
        else rooms.filter {
            it.target.roomName.contains(q, ignoreCase = true) ||
                it.target.roomId.contains(q, ignoreCase = true)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "選擇目標教室（${rooms.count { it.isSelected }} / ${rooms.size}）",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() },
                )
                TextButton(onClick = onDismiss) {
                    Text("完成")
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "清除搜尋")
                        }
                    }
                },
                placeholder = { Text("搜尋教室名稱或 ID") },
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onSelectAll,
                    enabled = enabled && rooms.isNotEmpty(),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.weight(1f),
                ) { Text("全選", maxLines = 1) }
                OutlinedButton(
                    onClick = onSelectNone,
                    enabled = enabled && rooms.isNotEmpty(),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.weight(1f),
                ) { Text("全不選", maxLines = 1) }
                OutlinedButton(
                    onClick = onInvertSelection,
                    enabled = enabled && rooms.isNotEmpty(),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.weight(1f),
                ) { Text("反選", maxLines = 1) }
            }

            HorizontalDivider()

            if (filtered.isEmpty()) {
                Text(
                    text = if (rooms.isEmpty()) "尚未匯入或新增教室清單。" else "找不到相符的教室。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 24.dp),
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                ) {
                    items(filtered, key = { it.target.roomId }) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .toggleable(
                                    value = item.isSelected,
                                    enabled = enabled,
                                    role = Role.Checkbox,
                                    onValueChange = { onToggleRoom(item.target.roomId) },
                                )
                                .padding(horizontal = 4.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = item.isSelected,
                                onCheckedChange = null,
                                enabled = enabled,
                            )
                            Text(
                                text = item.target.roomName,
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 8.dp),
                            )
                            Text(
                                text = item.target.roomId,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdvancedSettingsDialog(
    settings: BroadcastSettings,
    onSave: (retries: String, timeout: String, duration: String) -> String?,
    onDismiss: () -> Unit,
) {
    var retriesText by rememberSaveable(settings) { mutableStateOf(settings.maxRetries.toString()) }
    var timeoutText by rememberSaveable(settings) { mutableStateOf(settings.timeoutMs.toString()) }
    var durationText by rememberSaveable(settings) { mutableStateOf(settings.durationSeconds.toString()) }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("進階設定") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = retriesText,
                    onValueChange = { retriesText = it; errorText = null },
                    singleLine = true,
                    label = { Text("重送次數上限（0–20）") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = timeoutText,
                    onValueChange = { timeoutText = it; errorText = null },
                    singleLine = true,
                    label = { Text("逾時等待（100–60000 ms）") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = durationText,
                    onValueChange = { durationText = it; errorText = null },
                    singleLine = true,
                    label = { Text("舊版接收端停留秒數（3–3600）") },
                    supportingText = { Text("僅舊版接收端會依此秒數自動關閉。") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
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
                    val err = onSave(retriesText, timeoutText, durationText)
                    if (err == null) onDismiss() else errorText = err
                },
            ) {
                Text("儲存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
    )
}

@Composable
private fun ImagePreviewDialog(
    image: PreparedImage,
    onDismiss: () -> Unit,
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            color = Color.Black.copy(alpha = 0.92f),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Image(
                    bitmap = image.preview.asImageBitmap(),
                    contentDescription = image.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val nextScale = (scale * zoom).coerceIn(1f, 4f)
                                scale = nextScale
                                offset = if (nextScale > 1f) offset + pan else Offset.Zero
                            }
                        }
                        .graphicsLayer(
                            scaleX = scale,
                            scaleY = scale,
                            translationX = offset.x,
                            translationY = offset.y,
                        ),
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .background(Color.Black.copy(alpha = 0.55f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = image.name,
                            color = Color.White,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${image.width}×${image.height} · ${"%.1f".format(image.bytes.size / 1024.0)} KiB（雙指可縮放）",
                            color = Color.White.copy(alpha = 0.8f),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "關閉預覽", tint = Color.White)
                    }
                }
            }
        }
    }
}

private fun previewBroadcastUiState(isLanConnected: Boolean = true): SenderUiState {
    val rooms = listOf(
        TargetRuntimeState(
            target = ClassroomTarget(roomId = "R101", roomName = "資訊一甲", ipAddress = "192.0.2.10"),
            isSelected = true,
            status = DeliveryStatus.Displayed,
            attemptCount = 1,
            maxAttempts = 4,
            lastAckTime = "10:15:02",
        ),
        TargetRuntimeState(
            target = ClassroomTarget(roomId = "R102", roomName = "電子一甲", ipAddress = "192.0.2.11"),
            isSelected = true,
            status = DeliveryStatus.Queued,
            attemptCount = 1,
            maxAttempts = 4,
            lastAckTime = "10:15:03",
        ),
        TargetRuntimeState(
            target = ClassroomTarget(roomId = "R103", roomName = "電機一甲", ipAddress = "192.0.2.12"),
            isSelected = true,
            status = DeliveryStatus.Sending,
            attemptCount = 2,
            maxAttempts = 4,
        ),
        TargetRuntimeState(
            target = ClassroomTarget(roomId = "R104", roomName = "機械一甲", ipAddress = "192.0.2.13"),
            isSelected = true,
            status = DeliveryStatus.Unconfirmed,
            attemptCount = 4,
            maxAttempts = 4,
        ),
        TargetRuntimeState(
            target = ClassroomTarget(
                roomId = "R105",
                roomName = "製圖一甲",
                ipAddress = "192.0.2.14",
                defaultSelected = false,
            ),
            isSelected = false,
            status = DeliveryStatus.Idle,
        ),
    )
    return SenderUiState(
        rooms = rooms,
        lastRoundKeys = setOf("R101", "R102", "R103", "R104"),
        messageContent = "請各班班長於下節下課至教務處領取段考通知單。",
        isLanConnected = isLanConnected,
    )
}

@Preview(name = "手機直向 - 淺色", showBackground = true, widthDp = 412, heightDp = 880)
@Composable
private fun BroadcastScreenPhoneLightPreview() {
    ClassroomBroadcastTheme(darkTheme = false) {
        Surface(color = MaterialTheme.colorScheme.background) {
            BroadcastScreen(
                uiState = previewBroadcastUiState(isLanConnected = true),
                onToggleRoom = {},
                onSelectAll = {},
                onSelectNone = {},
                onInvertSelection = {},
                onSetTemporaryEnabled = {},
                onSetTemporaryIp = {},
                onSetMessageContent = {},
                onPickImage = {},
                onTakePhoto = {},
                onRemoveAttachment = {},
                onSendBroadcast = {},
                onCancelBroadcast = {},
                onSetResultScope = {},
                onSaveSettings = { _, _, _ -> null },
                onRefreshNetwork = {},
            )
        }
    }
}

@Preview(
    name = "手機直向 - 深色（含離線警告）",
    showBackground = true,
    widthDp = 412,
    heightDp = 880,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun BroadcastScreenPhoneDarkPreview() {
    ClassroomBroadcastTheme(darkTheme = true) {
        Surface(color = MaterialTheme.colorScheme.background) {
            BroadcastScreen(
                uiState = previewBroadcastUiState(isLanConnected = false),
                onToggleRoom = {},
                onSelectAll = {},
                onSelectNone = {},
                onInvertSelection = {},
                onSetTemporaryEnabled = {},
                onSetTemporaryIp = {},
                onSetMessageContent = {},
                onPickImage = {},
                onTakePhoto = {},
                onRemoveAttachment = {},
                onSendBroadcast = {},
                onCancelBroadcast = {},
                onSetResultScope = {},
                onSaveSettings = { _, _, _ -> null },
                onRefreshNetwork = {},
            )
        }
    }
}

@Preview(name = "平板寬螢幕 - 雙欄", showBackground = true, widthDp = 1000, heightDp = 700)
@Composable
private fun BroadcastScreenTabletPreview() {
    ClassroomBroadcastTheme(darkTheme = false) {
        Surface(color = MaterialTheme.colorScheme.background) {
            BroadcastScreen(
                uiState = previewBroadcastUiState(isLanConnected = true),
                onToggleRoom = {},
                onSelectAll = {},
                onSelectNone = {},
                onInvertSelection = {},
                onSetTemporaryEnabled = {},
                onSetTemporaryIp = {},
                onSetMessageContent = {},
                onPickImage = {},
                onTakePhoto = {},
                onRemoveAttachment = {},
                onSendBroadcast = {},
                onCancelBroadcast = {},
                onSetResultScope = {},
                onSaveSettings = { _, _, _ -> null },
                onRefreshNetwork = {},
            )
        }
    }
}
