package com.lena.study.core

import android.content.Context
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID
import java.util.concurrent.Executors

class StateRepository(context: Context) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    // 专用单线程串行磁盘写队列：避免主线程卡顿，同时严格保证写入顺序与原子性
    private val ioExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "lena-state-io").apply { isDaemon = true }
    }

    private val stateFile = File(context.filesDir, "lena_state_v1.json")
    private val campaignFile = File(context.filesDir, "lena_campaign_v2.json")
    private val wordleFile = File(context.filesDir, "lena_wordle_daily_v1.json")
    private val prefsFile = File(context.filesDir, "lena_native_prefs_v1.json")
    private val importedFile = File(context.filesDir, "lena_imported_articles_v1.json")

    private fun writeAtomic(file: File, content: String) {
        val tmp = File(file.parentFile, "${file.name}.${UUID.randomUUID()}.tmp")
        tmp.writeText(content, Charsets.UTF_8)
        if (!tmp.renameTo(file)) {
            file.writeText(content, Charsets.UTF_8)
            tmp.delete()
        }
    }

    private fun enqueueWrite(file: File, encoded: String) {
        ioExecutor.execute {
            runCatching { writeAtomic(file, encoded) }
        }
    }

    fun loadState(): AppState {
        if (!stateFile.exists()) return AppState()
        return runCatching {
            json.decodeFromString<AppState>(stateFile.readText(Charsets.UTF_8))
        }.getOrDefault(AppState())
    }

    fun saveState(state: AppState) {
        val encoded = runCatching { json.encodeToString(state) }.getOrNull() ?: return
        enqueueWrite(stateFile, encoded)
    }

    fun loadCampaign(): BookCampaign {
        if (!campaignFile.exists()) return BookCampaign()
        return runCatching {
            json.decodeFromString<BookCampaign>(campaignFile.readText(Charsets.UTF_8))
        }.getOrDefault(BookCampaign())
    }

    fun saveCampaign(campaign: BookCampaign) {
        val encoded = runCatching { json.encodeToString(campaign) }.getOrNull() ?: return
        enqueueWrite(campaignFile, encoded)
    }

    fun loadDailyWordle(): DailyWordleRecord {
        if (!wordleFile.exists()) return DailyWordleRecord()
        return runCatching {
            json.decodeFromString<DailyWordleRecord>(wordleFile.readText(Charsets.UTF_8))
        }.getOrDefault(DailyWordleRecord())
    }

    fun saveDailyWordle(record: DailyWordleRecord) {
        val encoded = runCatching { json.encodeToString(record) }.getOrNull() ?: return
        enqueueWrite(wordleFile, encoded)
    }

    fun loadNativePrefs(): NativePrefs {
        if (!prefsFile.exists()) return NativePrefs()
        return runCatching {
            json.decodeFromString<NativePrefs>(prefsFile.readText(Charsets.UTF_8))
        }.getOrDefault(NativePrefs())
    }

    fun saveNativePrefs(prefs: NativePrefs) {
        val encoded = runCatching { json.encodeToString(prefs) }.getOrNull() ?: return
        enqueueWrite(prefsFile, encoded)
    }

    fun loadImportedArticles(): List<ImportedArticle> {
        if (!importedFile.exists()) return emptyList()
        return runCatching {
            json.decodeFromString<List<ImportedArticle>>(importedFile.readText(Charsets.UTF_8))
        }.getOrDefault(emptyList())
    }

    fun saveImportedArticles(articles: List<ImportedArticle>) {
        val encoded = runCatching { json.encodeToString(articles) }.getOrNull() ?: return
        enqueueWrite(importedFile, encoded)
    }

    /** 导出与 Web 版 Lena v2.1 完全互通的 JSON 备份（完整透传 story 与 prefs 字段）。 */
    fun exportBackupJson(state: AppState, campaign: BookCampaign): String {
        val backup = WorkspaceBackup(
            v = 1,
            words = state.words,
            chat = state.chat,
            storySeen = state.storySeen,
            storySceneId = state.storySceneId,
            bookChats = state.bookChats,
            gameQueue = state.gameQueue,
            goals = state.goals,
            settings = state.settings,
            reads = state.reads,
            tasks = state.tasks,
            visitDays = state.visitDays,
            story = state.story,
            prefs = state.prefs,
            campaign = campaign,
        )
        return json.encodeToString(backup)
    }

    fun parseBackupJson(raw: String): Pair<AppState, BookCampaign?> {
        require(raw.length <= 6 * 1024 * 1024) { "备份文件超过 6 MB 上限" }
        val backup = json.decodeFromString<WorkspaceBackup>(raw)
        require(backup.v == 1) { "不支持的备份版本 v${backup.v}" }
        val clampedQuota = backup.settings.quota.coerceIn(5, 30)
        val clampedNewCap = backup.settings.newCap.coerceIn(1, clampedQuota)
        val clampedRate = backup.settings.speechRate.coerceIn(0.6f, 1.5f)
        val cleanState = AppState(
            v = 1,
            words = backup.words,
            chat = backup.chat,
            storySeen = backup.storySeen.coerceAtLeast(0),
            storySceneId = backup.storySceneId,
            bookChats = backup.bookChats,
            gameQueue = backup.gameQueue.takeLast(200),
            goals = backup.goals.take(50),
            settings = backup.settings.copy(
                quota = clampedQuota,
                newCap = clampedNewCap,
                speechRate = clampedRate,
            ),
            reads = backup.reads,
            tasks = backup.tasks,
            visitDays = backup.visitDays.distinct().sorted().takeLast(365),
            story = backup.story,
            prefs = backup.prefs,
        )
        val camp = backup.campaign?.let { c ->
            when (c.version) {
                2 -> c
                1 -> c.copy(version = 2)
                else -> null
            }
        }
        return cleanState to camp
    }
}
