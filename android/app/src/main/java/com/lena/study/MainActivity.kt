package com.lena.study

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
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
import com.lena.study.core.SrsEngine
import com.lena.study.ui.LenaNavHost
import com.lena.study.ui.LenaViewModel
import com.lena.study.ui.theme.LenaTheme

class MainActivity : ComponentActivity() {
    private val vm: LenaViewModel by viewModels()
    private var pendingAudioPermCallback: ((Boolean) -> Unit)? = null
    private var pendingNotifyPermCallback: ((Boolean) -> Unit)? = null

    private val exportLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        runCatching {
            val payload = vm.exportBackupJson()
            contentResolver.openOutputStream(uri)?.use { out ->
                out.write(payload.toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: error("无法写入目标文件")
        }.onSuccess {
            Toast.makeText(this, "备份已导出成功", Toast.LENGTH_SHORT).show()
        }.onFailure { err ->
            Toast.makeText(this, "导出失败：${err.message}", Toast.LENGTH_LONG).show()
        }
    }

    private val importLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        runCatching {
            contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                ?: error("无法读取所选文件")
        }.onSuccess { raw ->
            vm.importBackupJson(raw)
                .onSuccess { msg -> Toast.makeText(this, msg, Toast.LENGTH_LONG).show() }
                .onFailure { err -> Toast.makeText(this, "导入失败：${err.message}", Toast.LENGTH_LONG).show() }
        }.onFailure { err ->
            Toast.makeText(this, "读取失败：${err.message}", Toast.LENGTH_LONG).show()
        }
    }

    private val importTextLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        runCatching {
            val text = contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                ?: error("无法读取该文档")
            val name = queryDisplayName(uri)?.removeSuffix(".txt")?.removeSuffix(".md") ?: ""
            vm.importUserArticle(title = name, rawBody = text, openReaderTab = true)
        }.onFailure { err ->
            Toast.makeText(this, "导入文档失败：${err.message}", Toast.LENGTH_LONG).show()
        }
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

    private fun queryDisplayName(uri: Uri): String? = runCatching {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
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
        if (intent?.action != Intent.ACTION_SEND) return
        if (intent.type?.startsWith("text/") != true) return
        val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
        if (sharedText.isEmpty()) return
        val title = intent.getStringExtra(Intent.EXTRA_SUBJECT)?.trim().orEmpty()
        vm.importUserArticle(title = title, rawBody = sharedText, openReaderTab = true)
        intent.removeExtra(Intent.EXTRA_TEXT)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleShareIntent(intent)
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
                    Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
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

    override fun onResume() {
        super.onResume()
        vm.checkOvernightRollover()
    }

    override fun onPause() {
        vm.stopTts()
        super.onPause()
    }
}
