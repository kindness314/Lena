package com.lena.study

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.MotionEvent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.lena.study.core.MAX_BACKUP_BYTES
import com.lena.study.core.MAX_IMPORT_TEXT_BYTES
import com.lena.study.core.SrsEngine
import com.lena.study.ui.LenaNavHost
import com.lena.study.ui.LenaViewModel
import com.lena.study.ui.theme.LenaTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream

class MainActivity : ComponentActivity() {
    private val vm: LenaViewModel by viewModels()
    private var pendingAudioPermCallback: ((Boolean) -> Unit)? = null
    private var pendingNotifyPermCallback: ((Boolean) -> Unit)? = null
    private var pendingStoryPackBook: String? = null
    private var activeToast: Toast? = null

    private fun showInstantToast(msg: String, duration: Int = Toast.LENGTH_SHORT) {
        activeToast?.cancel()
        activeToast = Toast.makeText(this, msg, duration).also { it.show() }
    }

    private fun sanitizeActivityError(err: Throwable?, fallback: String): String {
        val raw = err?.message?.trim().orEmpty()
        if (raw.isEmpty() || raw.contains("/data/") || raw.contains("/storage/") ||
            raw.contains("Exception") || raw.contains("java.") || raw.contains("kotlin.") || raw.contains("android.")
        ) {
            return fallback
        }
        return raw.replace(Regex("[\\u0000-\\u001F\\u007F\\u200E\\u200F\\u061C\\u202A-\\u202E\\u2066-\\u2069]"), " ")
            .trim().take(100).ifEmpty { fallback }
    }

    private val exportLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        vm.exportBackupToUri(uri)
    }

    private val importLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        lifecycleScope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val declared = queryFileSize(uri)
                    if (declared != null && declared > MAX_BACKUP_BYTES) {
                        error("备份文件超过 6 MB 上限")
                    }
                    contentResolver.openInputStream(uri)?.use { input ->
                        readUtf8WithByteLimit(input, MAX_BACKUP_BYTES, "备份文件超过 6 MB 上限")
                    } ?: error("无法读取所选文件")
                }
            }
            res.onSuccess { raw ->
                vm.prepareBackupImport(raw)
            }.onFailure { err ->
                showInstantToast("读取备份失败：${sanitizeActivityError(err, "文件无法读取")}", Toast.LENGTH_LONG)
            }
        }
    }

    private val importTextLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        lifecycleScope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val declared = queryFileSize(uri)
                    if (declared != null && declared > MAX_IMPORT_TEXT_BYTES) {
                        error("文档超过 512 KB 上限，请拆分成较小章节导入")
                    }
                    val text = contentResolver.openInputStream(uri)?.use { input ->
                        readUtf8WithByteLimit(input, MAX_IMPORT_TEXT_BYTES, "文档超过 512 KB 上限")
                    } ?: error("无法读取该文档")
                    val name = queryDisplayName(uri)?.removeSuffix(".txt")?.removeSuffix(".md") ?: ""
                    name to text
                }
            }
            res.onSuccess { (name, text) ->
                vm.importUserArticle(title = name, rawBody = text, openReaderTab = true)
            }.onFailure { err ->
                showInstantToast("导入文档失败：${sanitizeActivityError(err, "文档无法读取")}", Toast.LENGTH_LONG)
            }
        }
    }

    private val importKokoroLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        vm.importKokoroModelArchive { contentResolver.openInputStream(uri) }
    }

    private val importStoryPackLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        val book = pendingStoryPackBook ?: vm.ui.value.state.settings.book.let { if (it == "cet6_full") "cet6" else it }
        pendingStoryPackBook = null
        if (uri == null) return@registerForActivityResult
        vm.importStoryPackZip(book) { contentResolver.openInputStream(uri) }
    }

    private val audioPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        pendingAudioPermCallback?.invoke(granted)
        pendingAudioPermCallback = null
    }

    private val notifyPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        pendingNotifyPermCallback?.invoke(granted)
        pendingNotifyPermCallback = null
    }

    private val importLive2dModelLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        lifecycleScope.launch {
            val name = withContext(Dispatchers.IO) { queryDisplayName(uri) } ?: "live2d-model.zip"
            vm.importLive2dModelZip(uri, name)
        }
    }

    private val importLive2dCoreLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        vm.importLive2dCoreJs(uri)
    }

    private fun readUtf8WithByteLimit(input: InputStream, maxBytes: Int, overLimitMsg: String): String {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            total += read
            if (total > maxBytes) throw IllegalArgumentException(overLimitMsg)
            out.write(buf, 0, read)
        }
        return out.toString(Charsets.UTF_8.name())
    }

    private fun queryDisplayName(uri: Uri): String? = runCatching {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()

    private fun queryFileSize(uri: Uri): Long? = runCatching {
        contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else null
        }
    }.getOrNull()

    private fun requestAudioPermission(onResult: (Boolean) -> Unit) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            onResult(true)
            return
        }
        pendingAudioPermCallback = onResult
        audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun requestNotificationPermission(onResult: (Boolean) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            onResult(true)
            return
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
            onResult(true)
            return
        }
        pendingNotifyPermCallback = onResult
        notifyPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun handleShareIntent(intent: Intent?) {
        if (intent == null) return
        if ((intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return
        if (intent.action != Intent.ACTION_SEND) return
        if (intent.type?.startsWith("text/") != true) return
        val extracted = runCatching {
            val text = intent.getStringExtra(Intent.EXTRA_TEXT)
                ?.replace(Regex("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F\\u007F\\u200E\\u200F\\u061C\\u202A-\\u202E\\u2066-\\u2069]"), "")
                ?.trim().orEmpty().take(60_000)
            val title = intent.getStringExtra(Intent.EXTRA_SUBJECT)
                ?.replace(Regex("[\\u0000-\\u001F\\u007F\\u200E\\u200F\\u061C\\u202A-\\u202E\\u2066-\\u2069]"), " ")
                ?.replace(Regex("\\s+"), " ")
                ?.trim().orEmpty().take(80)
            title to text
        }.getOrNull() ?: return
        val (title, sharedText) = extracted
        if (sharedText.isEmpty()) return
        vm.prepareShareImport(title = title, rawBody = sharedText) { persisted ->
            if (persisted) {
                runCatching {
                    intent.removeExtra(Intent.EXTRA_TEXT)
                    intent.removeExtra(Intent.EXTRA_SUBJECT)
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        pendingStoryPackBook?.let { outState.putString("pending_story_pack_book", it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingStoryPackBook = savedInstanceState?.getString("pending_story_pack_book")
        window.decorView.filterTouchesWhenObscured = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { window.setHideOverlayWindows(true) }
        }
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            handleShareIntent(intent)
        }
        setContent {
            val ui by vm.ui.collectAsState()
            val themeMode = ui.state.settings.theme
            val dark = when (themeMode) {
                "dark" -> true
                "light" -> false
                else -> isSystemInDarkTheme()
            }
            LaunchedEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = if (dark) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (dark) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                )
            }
            LaunchedEffect(ui.toastMessage) {
                ui.toastMessage?.let { msg ->
                    showInstantToast(msg, Toast.LENGTH_SHORT)
                    vm.clearToast()
                }
            }
            LenaTheme(themeMode = themeMode) {
                LenaNavHost(
                    vm = vm,
                    onExportBackup = {
                        exportLauncher.launch("lena-backup-${SrsEngine.localDay()}.json")
                    },
                    onImportBackup = {
                        importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                    },
                    onImportTextFile = {
                        importTextLauncher.launch(arrayOf("text/plain", "text/markdown", "*/*"))
                    },
                    onImportKokoroArchive = {
                        importKokoroLauncher.launch(arrayOf("application/x-bzip2", "application/octet-stream", "*/*"))
                    },
                    onImportStoryPackZip = { book ->
                        pendingStoryPackBook = book
                        importStoryPackLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
                    },
                    onImportLive2dModelZip = {
                        importLive2dModelLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
                    },
                    onImportLive2dCoreJs = {
                        importLive2dCoreLauncher.launch(arrayOf("application/javascript", "text/javascript", "text/plain", "*/*"))
                    },
                    onRequestAudioPermission = ::requestAudioPermission,
                    onRequestNotificationPermission = ::requestNotificationPermission,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShareIntent(intent)
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            Build.VERSION.SDK_INT <= Build.VERSION_CODES.R &&
            (ev.flags and MotionEvent.FLAG_WINDOW_IS_PARTIALLY_OBSCURED) != 0
        ) {
            return false
        }
        return super.dispatchTouchEvent(ev)
    }

    override fun onResume() {
        super.onResume()
        vm.checkOvernightRollover()
    }

    override fun onPause() {
        vm.stopTts()
        super.onPause()
    }

    override fun onStop() {
        vm.flushPendingWrites()
        super.onStop()
    }
}
