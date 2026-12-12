package com.lena.study

import android.graphics.Color
import android.os.Bundle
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
import com.lena.study.core.SrsEngine
import com.lena.study.ui.LenaNavHost
import com.lena.study.ui.LenaViewModel
import com.lena.study.ui.theme.LenaTheme

class MainActivity : ComponentActivity() {
    private val vm: LenaViewModel by viewModels()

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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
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
                )
            }
        }
    }

    override fun onPause() {
        vm.stopTts()
        super.onPause()
    }
}
