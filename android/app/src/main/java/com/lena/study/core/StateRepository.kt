package com.lena.study.core

import android.content.Context
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

class StateRepository(context: Context) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    private val stateFile = File(context.filesDir, "lena_state_v1.json")
    private val campaignFile = File(context.filesDir, "lena_campaign_v2.json")
    private val wordleFile = File(context.filesDir, "lena_wordle_daily_v1.json")

    private fun writeAtomic(file: File, content: String) {
        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.writeText(content, Charsets.UTF_8)
        if (!tmp.renameTo(file)) {
            file.writeText(content, Charsets.UTF_8)
            tmp.delete()
        }
    }

    fun loadState(): AppState {
        if (!stateFile.exists()) return AppState()
        return runCatching {
            json.decodeFromString<AppState>(stateFile.readText(Charsets.UTF_8))
        }.getOrDefault(AppState())
    }

    fun saveState(state: AppState) {
        runCatching { writeAtomic(stateFile, json.encodeToString(state)) }
    }

    fun loadCampaign(): BookCampaign {
        if (!campaignFile.exists()) return BookCampaign()
        return runCatching {
            json.decodeFromString<BookCampaign>(campaignFile.readText(Charsets.UTF_8))
        }.getOrDefault(BookCampaign())
    }

    fun saveCampaign(campaign: BookCampaign) {
        runCatching { writeAtomic(campaignFile, json.encodeToString(campaign)) }
    }

    fun loadDailyWordle(): DailyWordleRecord {
        if (!wordleFile.exists()) return DailyWordleRecord()
        return runCatching {
            json.decodeFromString<DailyWordleRecord>(wordleFile.readText(Charsets.UTF_8))
        }.getOrDefault(DailyWordleRecord())
    }

    fun saveDailyWordle(record: DailyWordleRecord) {
        runCatching { writeAtomic(wordleFile, json.encodeToString(record)) }
    }

    /** 导出与 Web 版 Lena v2.1 完全互通的 JSON 备份。 */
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
        val cleanState = AppState(
            v = 1,
            words = backup.words,
            chat = backup.chat,
            storySeen = backup.storySeen.coerceAtLeast(0),
            storySceneId = backup.storySceneId,
            bookChats = backup.bookChats,
            gameQueue = backup.gameQueue.takeLast(200),
            goals = backup.goals.take(50),
            settings = backup.settings.copy(quota = clampedQuota, newCap = clampedNewCap),
            reads = backup.reads,
            tasks = backup.tasks,
            visitDays = backup.visitDays.distinct().sorted().takeLast(365),
        )
        val camp = backup.campaign?.takeIf { it.version == 2 }
        return cleanState to camp
    }
}
