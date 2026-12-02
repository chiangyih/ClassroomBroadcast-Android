package tw.edu.hhvs.classroombroadcast.sender

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import tw.edu.hhvs.classroombroadcast.sender.ui.SenderApp
import tw.edu.hhvs.classroombroadcast.sender.ui.SenderViewModel
import tw.edu.hhvs.classroombroadcast.sender.ui.theme.ClassroomBroadcastTheme
import java.io.File
import java.io.IOException
import java.util.UUID

class MainActivity : ComponentActivity() {
    private val viewModel: SenderViewModel by viewModels()

    private var pendingCameraUri: Uri? = null

    private val pickImageLauncher = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            viewModel.attachImageFromUri(uri)
        }
    }

    private val takePhotoLauncher = registerForActivityResult(
        ActivityResultContracts.TakePicture(),
    ) { success ->
        val uri = pendingCameraUri
        pendingCameraUri = null
        if (success && uri != null) {
            viewModel.attachImageFromUri(uri)
        } else if (uri != null) {
            lifecycleScope.launch(Dispatchers.IO) {
                deleteCameraFileForUri(uri)
            }
        }
    }

    private val importFileLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.prepareImportFromUri(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingCameraUri = savedInstanceState?.getString(KEY_PENDING_CAMERA_URI)?.let(Uri::parse)
        val activePendingUri = pendingCameraUri
        val isFreshLaunch = savedInstanceState == null
        lifecycleScope.launch(Dispatchers.IO) {
            cleanupCameraCache(freshLaunch = isFreshLaunch, activePendingUri = activePendingUri)
        }
        if (savedInstanceState == null) {
            handleIncomingIntent(intent)
        }

        setContent {
            ClassroomBroadcastTheme {
                SenderApp(
                    viewModel = viewModel,
                    onPickImage = {
                        try {
                            pickImageLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        } catch (_: ActivityNotFoundException) {
                            viewModel.notifyActionUnavailable(
                                "無法選擇圖片",
                                "此裝置找不到可用的系統相簿或圖片選擇器。",
                            )
                        }
                    },
                    onTakePhoto = ::launchCameraCapture,
                    onPickImportFile = {
                        try {
                            importFileLauncher.launch(
                                arrayOf(
                                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                    "application/json",
                                    "application/octet-stream",
                                    "*/*",
                                ),
                            )
                        } catch (_: ActivityNotFoundException) {
                            viewModel.notifyActionUnavailable(
                                "無法選擇檔案",
                                "此裝置找不到可用的系統檔案選擇器。",
                            )
                        }
                    },
                )
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        pendingCameraUri?.let { outState.putString(KEY_PENDING_CAMERA_URI, it.toString()) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshNetworkStatus()
    }

    private fun launchCameraCapture() {
        var tempFile: File? = null
        try {
            val dir = File(cacheDir, CAMERA_CACHE_DIR).apply { mkdirs() }
            val file = File(dir, "$CAMERA_FILE_PREFIX${UUID.randomUUID().toString().replace("-", "").take(8)}$CAMERA_FILE_SUFFIX")
            tempFile = file
            val uri = FileProvider.getUriForFile(this, "${BuildConfig.APPLICATION_ID}.fileprovider", file)
            pendingCameraUri = uri
            takePhotoLauncher.launch(uri)
        } catch (_: ActivityNotFoundException) {
            pendingCameraUri = null
            tempFile?.delete()
            viewModel.notifyActionUnavailable(
                "無法開啟相機",
                "此裝置找不到可用的相機應用程式，請改用「選擇附圖」。",
            )
        } catch (_: IllegalArgumentException) {
            pendingCameraUri = null
            tempFile?.delete()
            viewModel.notifyActionUnavailable(
                "無法開啟相機",
                "建立拍照暫存檔失敗，請稍後再試或改用「選擇附圖」。",
            )
        } catch (_: SecurityException) {
            pendingCameraUri = null
            tempFile?.delete()
            viewModel.notifyActionUnavailable(
                "無法開啟相機",
                "建立拍照暫存檔失敗，請稍後再試或改用「選擇附圖」。",
            )
        } catch (_: IOException) {
            pendingCameraUri = null
            tempFile?.delete()
            viewModel.notifyActionUnavailable(
                "無法開啟相機",
                "建立拍照暫存檔失敗，請稍後再試或改用「選擇附圖」。",
            )
        }
    }

    private fun cleanupCameraCache(freshLaunch: Boolean, activePendingUri: Uri?) {
        val cameraDir = File(cacheDir, CAMERA_CACHE_DIR)
        if (!cameraDir.isDirectory) return
        val activeFileName = activePendingUri?.lastPathSegment
        val cutoffMillis = System.currentTimeMillis() - CAMERA_CACHE_MAX_AGE_MS
        cameraDir.listFiles()?.forEach { file ->
            if (!file.isFile) return@forEach
            val name = file.name
            if (!name.startsWith(CAMERA_FILE_PREFIX) || !name.endsWith(CAMERA_FILE_SUFFIX)) return@forEach
            if (activeFileName != null && name == activeFileName) return@forEach
            if (freshLaunch || file.lastModified() < cutoffMillis) {
                file.delete()
            }
        }
    }

    private fun deleteCameraFileForUri(uri: Uri) {
        val name = uri.lastPathSegment ?: return
        if (!name.startsWith(CAMERA_FILE_PREFIX) ||
            !name.endsWith(CAMERA_FILE_SUFFIX) ||
            name.contains('/') ||
            name.contains('\\')
        ) {
            return
        }
        val file = File(File(cacheDir, CAMERA_CACHE_DIR), name)
        if (file.isFile) {
            file.delete()
        }
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val mime = intent.type ?: return
        var handled = false
        when {
            mime.startsWith("image/") -> {
                val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                if (uri != null) {
                    viewModel.attachImageFromUri(uri)
                    handled = true
                }
                intent.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { it.isNotBlank() }?.let {
                    viewModel.handleSharedText(it)
                    handled = true
                }
            }
            mime == "text/plain" -> {
                intent.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { it.isNotBlank() }?.let {
                    viewModel.handleSharedText(it)
                    handled = true
                }
            }
        }
        if (handled) {
            viewModel.requestNavigateToBroadcast()
        }
    }

    private companion object {
        const val KEY_PENDING_CAMERA_URI = "pending_camera_uri"
        const val CAMERA_CACHE_DIR = "camera"
        const val CAMERA_FILE_PREFIX = "capture_"
        const val CAMERA_FILE_SUFFIX = ".jpg"
        const val CAMERA_CACHE_MAX_AGE_MS = 24L * 60 * 60 * 1000
    }
}
