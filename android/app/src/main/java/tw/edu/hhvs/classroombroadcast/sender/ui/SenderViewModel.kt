package tw.edu.hhvs.classroombroadcast.sender.ui

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import tw.edu.hhvs.classroombroadcast.sender.data.ClassroomImportException
import tw.edu.hhvs.classroombroadcast.sender.data.ClassroomLoadResult
import tw.edu.hhvs.classroombroadcast.sender.data.ClassroomRepository
import tw.edu.hhvs.classroombroadcast.sender.data.ImageAttachmentException
import tw.edu.hhvs.classroombroadcast.sender.data.ImageAttachmentProcessor
import tw.edu.hhvs.classroombroadcast.sender.data.JsonClassroomParser
import tw.edu.hhvs.classroombroadcast.sender.data.PreparedImage
import tw.edu.hhvs.classroombroadcast.sender.data.SenderPreferences
import tw.edu.hhvs.classroombroadcast.sender.data.TargetValidator
import tw.edu.hhvs.classroombroadcast.sender.data.XlsxClassroomParser
import tw.edu.hhvs.classroombroadcast.sender.model.BroadcastSettings
import tw.edu.hhvs.classroombroadcast.sender.model.ClassroomTarget
import tw.edu.hhvs.classroombroadcast.sender.model.DeliveryStatus
import tw.edu.hhvs.classroombroadcast.sender.model.ResultScope
import tw.edu.hhvs.classroombroadcast.sender.model.TargetRuntimeState
import tw.edu.hhvs.classroombroadcast.sender.network.TargetDeliveryUpdate
import tw.edu.hhvs.classroombroadcast.sender.network.TcpImageBroadcastService
import tw.edu.hhvs.classroombroadcast.sender.network.UdpBroadcastService
import tw.edu.hhvs.classroombroadcast.sender.protocol.BroadcastPacket
import tw.edu.hhvs.classroombroadcast.sender.protocol.PacketCodec
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.time.Instant

data class AlertDialogState(
    val title: String,
    val message: String,
)

data class PendingImport(
    val fileName: String,
    val formatLabel: String,
    val rooms: List<ClassroomTarget>,
)

data class SenderUiState(
    val rooms: List<TargetRuntimeState> = emptyList(),
    val temporaryResult: TargetRuntimeState? = null,
    val lastRoundKeys: Set<String> = emptySet(),
    val lastBroadcastIncludedImage: Boolean = false,
    val temporaryEnabled: Boolean = false,
    val temporaryIp: String = "",
    val messageContent: String = "",
    val attachment: PreparedImage? = null,
    val attachmentBusy: Boolean = false,
    val attachmentError: String? = null,
    val settings: BroadcastSettings = BroadcastSettings(),
    val resultScope: ResultScope = ResultScope.All,
    val isSending: Boolean = false,
    val nameDrafts: Map<String, String> = emptyMap(),
    val namesStatusMessage: String = "沒有未儲存的變更",
    val pendingImport: PendingImport? = null,
    val isLanConnected: Boolean = true,
    val alertDialog: AlertDialogState? = null,
    val snackbarMessage: String? = null,
    val navigateToBroadcastTick: Int = 0,
) {
    val selectedRoomCount: Int
        get() = rooms.count { it.isSelected }

    val totalTargetCount: Int
        get() = selectedRoomCount + if (temporaryEnabled) 1 else 0

    val allDisplayTargets: List<TargetRuntimeState>
        get() = if (temporaryResult != null) listOf(temporaryResult) + rooms else rooms

    val lastRoundTargets: List<TargetRuntimeState>
        get() = allDisplayTargets.filter { it.target.key in lastRoundKeys }

    val filteredTargets: List<TargetRuntimeState>
        get() = when (resultScope) {
            ResultScope.All -> allDisplayTargets
            ResultScope.Selected -> rooms.filter { it.isSelected }
            ResultScope.LastRound -> lastRoundTargets
            ResultScope.Issues -> lastRoundTargets.filter { it.status.needsAttention }
        }

    val hasUnsavedNameChanges: Boolean
        get() = rooms.any { state ->
            val draft = nameDrafts[state.target.roomId]
            draft != null && draft != state.target.roomName
        }

    val estimatedUdpPacketBytes: Int
        get() {
            if (messageContent.isBlank()) return 0
            val sample = BroadcastPacket(
                messageId = "20261130-120000-00000000",
                content = messageContent,
                durationSeconds = settings.durationSeconds,
                timestamp = 1_764_500_000L,
            )
            return PacketCodec.encodeBroadcast(sample).size
        }

    val summaryText: String
        get() {
            val roundTargets = lastRoundTargets
            if (roundTargets.isEmpty()) return "尚未發送"
            val round = if (roundTargets.any { it.status == DeliveryStatus.Sending }) "發送中" else "本輪結果"
            val transport = if (lastBroadcastIncludedImage) "附圖" else "文字"
            val displayed = roundTargets.count { it.status == DeliveryStatus.Displayed }
            val queued = roundTargets.count { it.status == DeliveryStatus.Queued }
            val issues = roundTargets.count { it.status.needsAttention }
            return "$round（$transport）${roundTargets.size}　已顯示 $displayed　已排隊 $queued　未確認／失敗 $issues"
        }
}

class SenderViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = ClassroomRepository(application.filesDir)
    private val preferences = SenderPreferences(application)

    private val _uiState = MutableStateFlow(
        SenderUiState(
            settings = preferences.loadSettings(),
            isLanConnected = checkLanConnected(application),
        ),
    )
    val uiState: StateFlow<SenderUiState> = _uiState.asStateFlow()

    private var sendJob: Job? = null
    private val repositoryMutex = Mutex()

    init {
        loadInitialRooms()
    }

    private fun loadInitialRooms() {
        viewModelScope.launch {
            repositoryMutex.withLock {
                val result = withContext(Dispatchers.IO) { repository.load() }
                when (result) {
                    ClassroomLoadResult.Empty -> replaceRoomsState(emptyList())
                    is ClassroomLoadResult.Loaded -> replaceRoomsState(result.rooms)
                    is ClassroomLoadResult.Corrupted -> {
                        replaceRoomsState(emptyList())
                        showAlert("設定檔錯誤", result.message)
                    }
                }
            }
        }
    }

    private fun replaceRoomsState(rooms: List<ClassroomTarget>, statusMessage: String = "沒有未儲存的變更") {
        val runtimes = rooms.map { TargetRuntimeState(target = it, isSelected = it.defaultSelected) }
        val drafts = rooms.associate { it.roomId to it.roomName }
        _uiState.update { state ->
            state.copy(
                rooms = runtimes,
                temporaryResult = null,
                lastRoundKeys = emptySet(),
                lastBroadcastIncludedImage = false,
                resultScope = ResultScope.All,
                nameDrafts = drafts,
                namesStatusMessage = statusMessage,
            )
        }
    }

    fun refreshNetworkStatus() {
        val connected = checkLanConnected(getApplication())
        _uiState.update { it.copy(isLanConnected = connected) }
    }

    fun toggleRoomSelection(roomId: String) {
        if (_uiState.value.isSending) return
        _uiState.update { state ->
            state.copy(
                rooms = state.rooms.map { item ->
                    if (item.target.roomId == roomId) item.copy(isSelected = !item.isSelected) else item
                },
            )
        }
    }

    fun selectAllRooms() = changeAllSelection { true }
    fun selectNoRooms() = changeAllSelection { false }
    fun invertRoomSelection() = changeAllSelection { !it.isSelected }

    private fun changeAllSelection(selector: (TargetRuntimeState) -> Boolean) {
        if (_uiState.value.isSending) return
        _uiState.update { state ->
            state.copy(rooms = state.rooms.map { it.copy(isSelected = selector(it)) })
        }
    }

    fun setTemporaryEnabled(enabled: Boolean) {
        if (_uiState.value.isSending) return
        _uiState.update { it.copy(temporaryEnabled = enabled) }
    }

    fun setTemporaryIp(ip: String) {
        if (_uiState.value.isSending) return
        _uiState.update { it.copy(temporaryIp = ip) }
    }

    fun setMessageContent(content: String) {
        val trimmed = if (content.length > PacketCodec.MAX_CONTENT_LENGTH) {
            content.take(PacketCodec.MAX_CONTENT_LENGTH)
        } else {
            content
        }
        _uiState.update { it.copy(messageContent = trimmed) }
    }

    fun handleSharedText(text: String) {
        if (text.isBlank()) return
        setMessageContent(text)
        showSnackbar("已帶入分享的文字內容")
    }

    fun requestNavigateToBroadcast() {
        _uiState.update { it.copy(navigateToBroadcastTick = it.navigateToBroadcastTick + 1) }
    }

    fun attachImageFromUri(uri: Uri) {
        if (_uiState.value.isSending || _uiState.value.attachmentBusy) return
        _uiState.update { it.copy(attachmentBusy = true, attachmentError = null) }
        viewModelScope.launch {
            try {
                val prepared = withContext(Dispatchers.IO) {
                    ImageAttachmentProcessor.fromUri(getApplication(), uri)
                }
                _uiState.update { state ->
                    state.copy(
                        attachment = prepared,
                        attachmentBusy = false,
                        attachmentError = null,
                    )
                }
                if (prepared.wasCompressed) {
                    showSnackbar("圖片已自動調整為 ${prepared.width}×${prepared.height}（${"%.1f".format(prepared.bytes.size / 1024.0)} KiB）")
                }
            } catch (e: ImageAttachmentException) {
                _uiState.update { state ->
                    val retained = state.attachment?.let { "（保留 ${it.name}）" }.orEmpty()
                    state.copy(
                        attachmentBusy = false,
                        attachmentError = "無法附圖：${e.message}$retained",
                    )
                }
            } catch (_: Exception) {
                _uiState.update { state ->
                    val retained = state.attachment?.let { "（保留 ${it.name}）" }.orEmpty()
                    state.copy(
                        attachmentBusy = false,
                        attachmentError = "無法讀取圖片，請確認檔案格式與存取權限。$retained",
                    )
                }
            }
        }
    }

    fun removeAttachment() {
        if (_uiState.value.isSending) return
        _uiState.update { state ->
            state.copy(attachment = null, attachmentError = null)
        }
    }

    fun setResultScope(scope: ResultScope) {
        val state = _uiState.value
        if ((scope == ResultScope.LastRound || scope == ResultScope.Issues) && state.lastRoundKeys.isEmpty()) {
            return
        }
        _uiState.update { it.copy(resultScope = scope) }
    }

    fun saveSettings(retriesText: String, timeoutText: String, durationText: String): String? {
        if (_uiState.value.isSending) return "發送中無法修改進階設定。"
        val retries = retriesText.trim().toIntOrNull()
        val timeout = timeoutText.trim().toIntOrNull()
        val duration = durationText.trim().toIntOrNull()
        if (retries == null || retries !in 0..20 ||
            timeout == null || timeout !in 100..60_000 ||
            duration == null || duration !in 3..3600
        ) {
            return "請輸入有效數值：重送次數 0–20、逾時等待 100–60000 毫秒、舊版接收端停留秒數 3–3600。"
        }
        val next = BroadcastSettings(maxRetries = retries, timeoutMs = timeout, durationSeconds = duration)
        preferences.saveSettings(next)
        _uiState.update { it.copy(settings = next) }
        showSnackbar("已更新進階設定")
        return null
    }

    fun sendBroadcast() {
        val state = _uiState.value
        if (state.isSending || state.attachmentBusy) return

        refreshNetworkStatus()

        val selectedTargets = state.rooms.filter { it.isSelected }.map { it.target }.toMutableList()
        var temporaryTarget: ClassroomTarget? = null
        if (state.temporaryEnabled) {
            val tempResult = TargetValidator.createTemporaryTarget(state.temporaryIp, state.rooms)
            temporaryTarget = tempResult.getOrElse { err ->
                showAlert("臨時目標無效", err.message ?: "臨時目標 IPv4 格式不正確。")
                return
            }
            selectedTargets.add(temporaryTarget)
        }

        if (selectedTargets.isEmpty() || state.messageContent.isBlank()) {
            showAlert("無法發送", "請選擇至少一間教室或啟用臨時目標，並輸入廣播內容。")
            return
        }

        val attachment = state.attachment
        if (attachment != null && TargetValidator.hasDuplicateIpForImage(selectedTargets)) {
            showAlert("附圖目標重複", "附圖固定傳到 TCP 55000。請每個 IP 只勾選一個目標。")
            return
        }

        val settings = state.settings
        if (!settings.isValid()) {
            showAlert("無法發送", "請先修正進階設定中的有效數值。")
            return
        }

        val messageId = PacketCodec.newMessageId()
        val packet = BroadcastPacket(
            messageId = messageId,
            content = state.messageContent,
            durationSeconds = settings.durationSeconds,
            timestamp = Instant.now().epochSecond,
        )
        val udpBytes = if (attachment == null) PacketCodec.encodeBroadcast(packet) else null
        if (udpBytes != null && udpBytes.size > PacketCodec.MAX_BYTES) {
            showAlert("無法發送", "訊息封包為 ${udpBytes.size} bytes，超過 1400 bytes；請縮短內容。")
            return
        }

        val selectedKeys = selectedTargets.map { it.key }.toSet()
        val maxAttempts = settings.maxRetries + 1
        val tempRuntime = temporaryTarget?.let {
            TargetRuntimeState(
                target = it,
                isSelected = true,
                status = DeliveryStatus.Sending,
                attemptCount = 0,
                maxAttempts = maxAttempts,
            )
        }

        _uiState.update { current ->
            val updatedRooms = current.rooms.map { item ->
                val included = item.target.key in selectedKeys
                item.copy(
                    status = if (included) DeliveryStatus.Sending else DeliveryStatus.Idle,
                    attemptCount = 0,
                    maxAttempts = if (included) maxAttempts else 0,
                    remoteClientId = "",
                    lastAckTime = "",
                )
            }
            val nextScope = if (temporaryTarget != null && current.resultScope == ResultScope.Selected) {
                ResultScope.LastRound
            } else {
                current.resultScope
            }
            current.copy(
                rooms = updatedRooms,
                temporaryResult = tempRuntime,
                lastRoundKeys = selectedKeys,
                lastBroadcastIncludedImage = attachment != null,
                resultScope = nextScope,
                isSending = true,
                temporaryEnabled = if (temporaryTarget != null) false else current.temporaryEnabled,
                temporaryIp = if (temporaryTarget != null) "" else current.temporaryIp,
            )
        }

        sendJob = viewModelScope.launch {
            try {
                if (attachment != null) {
                    TcpImageBroadcastService.send(
                        targets = selectedTargets,
                        packet = packet,
                        image = attachment.bytes,
                        maxRetries = settings.maxRetries,
                        timeoutMs = settings.timeoutMs,
                        onUpdate = ::applyDeliveryUpdate,
                    )
                } else {
                    UdpBroadcastService.send(
                        targets = selectedTargets,
                        payload = udpBytes!!,
                        messageId = messageId,
                        maxRetries = settings.maxRetries,
                        timeoutMs = settings.timeoutMs,
                        onUpdate = ::applyDeliveryUpdate,
                    )
                }
            } catch (_: CancellationException) {
                // Statuses already marked Cancelled by the transport service.
            } catch (e: Exception) {
                markRemainingSendingAsUnconfirmed(selectedKeys)
                showAlert("發送失敗", "網路錯誤（${e.message ?: e.javaClass.simpleName}）。請檢查 Wi-Fi 與目標設定後再試。")
            } finally {
                _uiState.update { it.copy(isSending = false) }
                sendJob = null
            }
        }
    }

    fun cancelBroadcast() {
        sendJob?.cancel()
    }

    private fun applyDeliveryUpdate(update: TargetDeliveryUpdate) {
        _uiState.update { state ->
            val updatedTemp = state.temporaryResult?.let { temp ->
                if (temp.target.key == update.targetKey) temp.applyUpdate(update) else temp
            }
            val updatedRooms = if (state.rooms.any { it.target.key == update.targetKey }) {
                state.rooms.map { item ->
                    if (item.target.key == update.targetKey) item.applyUpdate(update) else item
                }
            } else {
                state.rooms
            }
            state.copy(rooms = updatedRooms, temporaryResult = updatedTemp)
        }
    }

    private fun TargetRuntimeState.applyUpdate(update: TargetDeliveryUpdate): TargetRuntimeState = copy(
        status = update.status ?: status,
        attemptCount = update.attemptCount ?: attemptCount,
        remoteClientId = update.remoteClientId ?: remoteClientId,
        lastAckTime = update.lastAckTime ?: lastAckTime,
    )

    private fun markRemainingSendingAsUnconfirmed(selectedKeys: Set<String>) {
        _uiState.update { state ->
            val updatedTemp = state.temporaryResult?.let { temp ->
                if (temp.target.key in selectedKeys && temp.status == DeliveryStatus.Sending) {
                    temp.copy(status = DeliveryStatus.Unconfirmed)
                } else temp
            }
            val updatedRooms = state.rooms.map { item ->
                if (item.target.key in selectedKeys && item.status == DeliveryStatus.Sending) {
                    item.copy(status = DeliveryStatus.Unconfirmed)
                } else item
            }
            state.copy(rooms = updatedRooms, temporaryResult = updatedTemp)
        }
    }

    // --- Classroom Management ---

    fun updateNameDraft(roomId: String, newName: String) {
        if (_uiState.value.isSending) return
        _uiState.update { state ->
            val nextDrafts = state.nameDrafts.toMutableMap().apply { put(roomId, newName) }
            val dirty = state.rooms.any { nextDrafts[it.target.roomId] != it.target.roomName }
            state.copy(
                nameDrafts = nextDrafts,
                namesStatusMessage = if (dirty) "有尚未儲存的變更" else "沒有未儲存的變更",
            )
        }
    }

    fun resetNameDrafts() {
        if (_uiState.value.isSending) return
        _uiState.update { state ->
            state.copy(
                nameDrafts = state.rooms.associate { it.target.roomId to it.target.roomName },
                namesStatusMessage = "沒有未儲存的變更",
            )
        }
    }

    fun saveNameDrafts() {
        val snapshot = _uiState.value
        if (snapshot.isSending || snapshot.rooms.isEmpty()) return

        viewModelScope.launch {
            repositoryMutex.withLock {
                val current = _uiState.value
                if (current.isSending || current.rooms.isEmpty()) return@withLock

                val invalid = current.rooms.firstOrNull { room ->
                    val candidate = current.nameDrafts[room.target.roomId] ?: room.target.roomName
                    !TargetValidator.isValidRoomName(candidate)
                }
                if (invalid != null) {
                    showAlert(
                        "無法儲存",
                        "教室 ${invalid.target.roomId} 的名稱無效。名稱不可空白、超過 100 個字元或包含換行等控制字元。",
                    )
                    return@withLock
                }

                val updatedTargets = current.rooms.map { item ->
                    val nextName = (current.nameDrafts[item.target.roomId] ?: item.target.roomName).trim()
                    item.target.copy(roomName = nextName)
                }

                try {
                    withContext(Dispatchers.IO) { repository.saveRooms(updatedTargets) }
                    _uiState.update { latest ->
                        val nameMap = updatedTargets.associate { it.roomId to it.roomName }
                        latest.copy(
                            rooms = latest.rooms.map { item ->
                                val newName = nameMap[item.target.roomId] ?: item.target.roomName
                                item.copy(target = item.target.copy(roomName = newName))
                            },
                            nameDrafts = nameMap,
                            namesStatusMessage = "名稱已儲存",
                        )
                    }
                    showSnackbar("教室名稱已儲存")
                } catch (e: IOException) {
                    _uiState.update { it.copy(namesStatusMessage = "儲存失敗，未儲存的變更仍保留") }
                    showAlert("儲存失敗", "無法儲存教室名稱：${e.message}")
                }
            }
        }
    }

    fun addClassroom(
        roomId: String,
        roomName: String,
        ipText: String,
        portText: String,
        defaultSelected: Boolean,
    ): String? {
        val state = _uiState.value
        if (state.isSending) return "發送中無法新增教室。"
        if (state.rooms.size >= 1000) return "最多可儲存 1,000 間教室。"

        TargetValidator.validateNewClassroom(
            roomId = roomId,
            roomName = roomName,
            ipText = ipText,
            portText = portText,
            defaultSelected = defaultSelected,
            existingRooms = state.rooms.map { it.target },
        ).getOrElse { return it.message ?: "資料格式不正確。" }

        viewModelScope.launch {
            repositoryMutex.withLock {
                val current = _uiState.value
                if (current.isSending) {
                    showAlert("新增失敗", "發送中無法新增教室。")
                    return@withLock
                }
                if (current.rooms.size >= 1000) {
                    showAlert("新增失敗", "最多可儲存 1,000 間教室。")
                    return@withLock
                }
                val existing = current.rooms.map { it.target }
                val created = TargetValidator.validateNewClassroom(
                    roomId = roomId,
                    roomName = roomName,
                    ipText = ipText,
                    portText = portText,
                    defaultSelected = defaultSelected,
                    existingRooms = existing,
                ).getOrElse { err ->
                    showAlert("新增失敗", err.message ?: "資料格式不正確。")
                    return@withLock
                }

                val updatedTargets = existing + created
                try {
                    withContext(Dispatchers.IO) { repository.saveRooms(updatedTargets) }
                    _uiState.update { latest ->
                        latest.copy(
                            rooms = latest.rooms + TargetRuntimeState(target = created, isSelected = created.defaultSelected),
                            nameDrafts = latest.nameDrafts + (created.roomId to created.roomName),
                        )
                    }
                    showSnackbar("已新增教室「${created.roomName}」")
                } catch (e: IOException) {
                    showAlert("新增失敗", "無法寫入設定檔：${e.message}")
                }
            }
        }
        return null
    }

    fun deleteClassroom(roomId: String) {
        if (_uiState.value.isSending) return

        viewModelScope.launch {
            repositoryMutex.withLock {
                val current = _uiState.value
                if (current.isSending) return@withLock
                val remaining = current.rooms.filterNot { it.target.roomId == roomId }
                if (remaining.size == current.rooms.size) return@withLock
                val remainingTargets = remaining.map { it.target }

                try {
                    withContext(Dispatchers.IO) { repository.saveRooms(remainingTargets) }
                    _uiState.update { latest ->
                        val updatedRooms = latest.rooms.filterNot { it.target.roomId == roomId }
                        val nextDrafts = latest.nameDrafts - roomId
                        val dirty = updatedRooms.any { nextDrafts[it.target.roomId] != it.target.roomName }
                        latest.copy(
                            rooms = updatedRooms,
                            lastRoundKeys = latest.lastRoundKeys - roomId,
                            nameDrafts = nextDrafts,
                            namesStatusMessage = if (dirty) "有尚未儲存的變更" else "沒有未儲存的變更",
                        )
                    }
                    showSnackbar("已刪除教室 $roomId")
                } catch (e: IOException) {
                    showAlert("刪除失敗", "無法更新設定檔：${e.message}")
                }
            }
        }
    }

    fun prepareImportFromUri(uri: Uri) {
        if (_uiState.value.isSending) return
        viewModelScope.launch {
            try {
                val context = getApplication<Application>()
                val fileName = resolveFileName(context, uri)
                val parsed = withContext(Dispatchers.IO) {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { readImportBytesBounded(it) }
                        ?: throw ClassroomImportException("無法讀取所選檔案。")
                    val isZip = bytes.size >= 2 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()
                    when {
                        isZip || fileName.endsWith(".xlsx", ignoreCase = true) -> {
                            "Excel (.xlsx)" to XlsxClassroomParser.parse(ByteArrayInputStream(bytes))
                        }
                        fileName.endsWith(".json", ignoreCase = true) || startsWithJsonArray(bytes) -> {
                            "JSON (classrooms.json)" to JsonClassroomParser.parseBytes(bytes)
                        }
                        else -> throw ClassroomImportException("不支援的檔案格式，請選擇 .xlsx 或 Windows 版 classrooms.json。")
                    }
                }
                _uiState.update {
                    it.copy(
                        pendingImport = PendingImport(
                            fileName = fileName,
                            formatLabel = parsed.first,
                            rooms = parsed.second,
                        ),
                    )
                }
            } catch (e: ClassroomImportException) {
                showAlert("匯入失敗", "無法匯入教室清單：${e.message}\n目前設定與畫面未改變。")
            } catch (e: IOException) {
                showAlert("匯入失敗", "無法讀取檔案：${e.message}\n目前設定與畫面未改變。")
            } catch (_: SecurityException) {
                showAlert("匯入失敗", "沒有讀取該檔案的權限。")
            }
        }
    }

    fun confirmImport() {
        val pending = _uiState.value.pendingImport ?: return
        _uiState.update { it.copy(pendingImport = null) }
        viewModelScope.launch {
            repositoryMutex.withLock {
                if (_uiState.value.isSending) {
                    showAlert("匯入失敗", "發送中無法匯入教室清單。")
                    return@withLock
                }
                try {
                    withContext(Dispatchers.IO) { repository.saveImported(pending.rooms) }
                    replaceRoomsState(pending.rooms, statusMessage = "沒有未儲存的變更")
                    showSnackbar("已匯入 ${pending.rooms.size} 筆教室資料")
                } catch (e: IOException) {
                    showAlert("匯入失敗", "無法寫入教室清單：${e.message}")
                }
            }
        }
    }

    fun dismissImport() {
        _uiState.update { it.copy(pendingImport = null) }
    }

    fun dismissAlert() {
        _uiState.update { it.copy(alertDialog = null) }
    }

    fun notifyActionUnavailable(title: String, message: String) {
        showAlert(title, message)
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    private fun showAlert(title: String, message: String) {
        _uiState.update { it.copy(alertDialog = AlertDialogState(title, message)) }
    }

    private fun showSnackbar(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    override fun onCleared() {
        sendJob?.cancel()
        super.onCleared()
    }

    private fun startsWithJsonArray(bytes: ByteArray): Boolean {
        var idx = if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte()
        ) 3 else 0
        while (idx < bytes.size) {
            val b = bytes[idx].toInt() and 0xFF
            if (b == '['.code) return true
            if (!b.toChar().isWhitespace()) return false
            idx++
        }
        return false
    }

    private fun checkLanConnected(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
    }

    private fun resolveFileName(context: Context, uri: Uri): String {
        val cursor = try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        } catch (_: SecurityException) {
            null
        }
        cursor?.use {
            if (it.moveToFirst()) {
                val idx = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    val name = it.getString(idx)
                    if (!name.isNullOrBlank()) return name
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "import"
    }

    companion object {
        internal const val MAX_IMPORT_FILE_BYTES = 10L * 1024 * 1024

        @Throws(IOException::class)
        internal fun readImportBytesBounded(
            input: InputStream,
            maxBytes: Long = MAX_IMPORT_FILE_BYTES,
        ): ByteArray {
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0L
            while (true) {
                val read = input.read(buf)
                if (read == -1) break
                total += read
                if (total > maxBytes) {
                    throw ClassroomImportException("匯入檔案不可超過 10 MB。")
                }
                out.write(buf, 0, read)
            }
            return out.toByteArray()
        }
    }
}
