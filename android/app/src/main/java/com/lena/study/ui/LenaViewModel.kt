package com.lena.study.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lena.study.LenaApp
import com.lena.study.core.*
import com.lena.study.widget.LenaWidgetProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.coroutineContext
import kotlin.random.Random

/** 计算导入文章内容指纹（标题 + 正文 SHA-1），流式馈入 Digest 避免构造大 StringBuilder。 */
fun importedArticleContentHash(title: String, paragraphs: List<String>): String {
    val digest = MessageDigest.getInstance("SHA-1")
    val nl = byteArrayOf('\n'.code.toByte())
    digest.update(title.trim().toByteArray(Charsets.UTF_8))
    digest.update(nl)
    for (p in paragraphs) {
        digest.update(p.trim().toByteArray(Charsets.UTF_8))
        digest.update(nl)
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}

data class PendingShareImport(
    val id: String = java.util.UUID.randomUUID().toString(),
    val title: String,
    val rawBody: String,
)

data class WordSheetRequest(
    val word: String,
    val surface: String? = null,
    val contextEn: String? = null,
    val contextZh: String? = null,
    val isUserImported: Boolean = false,
    val sourceType: String? = null,
    val sourceId: String? = null,
    val sourceTitle: String? = null,
)

data class LenaUiState(
    val loading: Boolean = true,
    val error: String? = null,
    val state: AppState = AppState(),
    val campaign: BookCampaign = BookCampaign(),
    val dailyWordle: DailyWordleRecord = DailyWordleRecord(),
    val nativePrefs: NativePrefs = NativePrefs(),
    val importedArticles: List<ImportedArticle> = emptyList(),
    val wordContexts: Map<String, List<SavedWordContext>> = emptyMap(),
    val words: List<Word> = emptyList(),
    val targets: Set<String> = emptySet(),
    val bookCounts: Map<String, Int> = emptyMap(),
    val forms: Map<String, String> = emptyMap(),
    val lookup: Map<String, LookupEntry> = emptyMap(),
    val details: Map<String, WordDetail> = emptyMap(),
    val sentences: Map<String, List<List<String>>> = emptyMap(),
    val chatExamples: Map<String, List<ChatContextExample>> = emptyMap(),
    val story: BookStory? = null,
    val storyLetters: StoryLettersFile? = null,
    val sprites: SpriteCatalogFile = SpriteCatalogFile(),
    val articlesIndex: List<ArticleSummary> = emptyList(),
    val feed: List<FeedEntry> = emptyList(),
    val coverGids: Set<String> = emptySet(),
    val wordSheet: WordSheetRequest? = null,
    val toastMessage: String? = null,
    val pendingOpenTab: MainTab? = null,
    val pendingOpenArticleId: String? = null,
    val corruptedNotice: String? = null,
    val corruptedState: Boolean = false,
    val corruptedCampaign: Boolean = false,
    val pendingBackupImport: PendingBackupImport? = null,
    val pendingShareImport: PendingShareImport? = null,
    val hasPreImportSnapshot: Boolean = false,
    val bookSwitching: Boolean = false,
    val stateTransitionBusy: Boolean = false,
    val storyError: String? = null,
    val readerError: String? = null,
    val voiceConfig: VoiceConfig = VoiceConfig(),
    val voiceHasTokenInMemory: Boolean = false,
    val voiceHasSavedToken: Boolean = false,
    val voiceChatVerified: Boolean = false,
    val voiceTurns: List<Pair<String, String>> = emptyList(),
    val voiceTargetWords: List<String> = emptyList(),
    val voiceHitWords: Set<String> = emptySet(),
    val voiceCachedTokens: Int? = null,
    val voiceAudioStats: VoiceAudioCacheStats = VoiceAudioCacheStats(),
    val voiceBusyLabel: String? = null,
    val voiceStatusText: String = "",
    val kokoroState: KokoroInstallState = KokoroInstallState.NotInstalled,
    val storyPackStates: Map<String, StoryPackInstallState> = emptyMap(),
    val storyPackManifests: Map<String, StoryPackManifest> = emptyMap(),
    val storyPackRevisions: Map<String, Int> = emptyMap(),
)

class LenaViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as LenaApp
    val dataRepo: DataRepository = app.dataRepo
    val stateRepo: StateRepository = app.stateRepo
    val voiceSecrets: VoiceSecretStore = app.voiceSecrets
    val kokoro: KokoroTtsEngine = app.kokoro
    val storyArtPacks: StoryArtPackManager = app.storyArtPacks
    val live2dModels: Live2dModelManager = app.live2dModels
    val tts: TtsManager = app.tts
    val sfx: SfxManager = app.sfx

    private val _ui = MutableStateFlow(LenaUiState())
    val ui: StateFlow<LenaUiState> = _ui.asStateFlow()

    private data class ColdShareItem(
        val shareId: String?,
        val title: String,
        val rawBody: String,
        val openTab: Boolean,
    )

    private val shareLock = Any()
    private val pendingShareTouched = AtomicBoolean(false)
    private val pendingColdShares = mutableListOf<ColdShareItem>()
    private val voiceSecretMutex = Mutex()
    private val voiceSecretOpSeq = AtomicLong(0L)
    private val voiceSessionGen = AtomicLong(0L)
    private val workspaceGen = AtomicLong(0L)
    private val activeVoiceJobs = ConcurrentHashMap.newKeySet<Job>()
    private val importedArticlesMutex = Mutex()
    private var live2dImportJob: Job? = null
    private var bootJob: Job? = null
    private var bootFinished = false
    private val stateTransitionLock = Mutex()
    private var bookSwitchJob: Job? = null
    private var pendingBookTarget: String? = null
    private val bookSwitchSeq = AtomicLong(0L)
    private val backupPreviewSeq = AtomicLong(0L)
    private var storyLoadJob: Job? = null

    private val voiceConversation = VoiceConversation()
    private val voiceAudioCache = VoiceAudioCache()
    @Volatile
    private var voiceTokenInMemory: String = ""
    private var voiceClient: VoiceClient? = null
    private var voiceOpJob: Job? = null
    private var kokoroJob: Job? = null
    private val storyPackJobs = mutableMapOf<String, Job>()

    companion object {
        private val WS_COLLAPSE_RE = Regex("\\s+")
        private val PARA_SPLIT_RE = Regex("\\n\\s*\\n+")
        private val ISO_DAY_RE = Regex("^\\d{4}-\\d{2}-\\d{2}$")
        private val CTRL_BIDI_RE = Regex("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F\\u007F\\u200E\\u200F\\u061C\\u202A-\\u202E\\u2066-\\u2069]")
        private val TITLE_CTRL_BIDI_RE = Regex("[\\u0000-\\u001F\\u007F\\u200E\\u200F\\u061C\\u202A-\\u202E\\u2066-\\u2069]")
        private const val MAX_CHAT_MSGS = 200
        private const val MAX_JOURNAL_ROWS = 30_000
    }

    private fun safeUserError(err: Throwable?, fallback: String): String {
        val raw = err?.message?.trim().orEmpty()
        if (raw.isEmpty()) return fallback
        if (
            raw.contains("/data/") ||
            raw.contains("/storage/") ||
            raw.contains("Exception") ||
            raw.contains("java.") ||
            raw.contains("kotlin.") ||
            raw.contains("kotlinx.") ||
            raw.contains("android.") ||
            raw.contains("javax.")
        ) {
            return fallback
        }
        return raw.replace(TITLE_CTRL_BIDI_RE, " ").replace(WS_COLLAPSE_RE, " ").trim().take(100).ifEmpty { fallback }
    }

    init {
        stateRepo.onWriteError = { msg -> showToast(msg) }
        tts.onOfflineUnavailable = { msg -> showToast(msg) }
        boot()
    }

    fun retryBoot() {
        bootJob?.cancel()
        _ui.update { it.copy(loading = true, error = null) }
        boot()
    }

    private fun boot() {
        bootJob?.cancel()
        bootJob = viewModelScope.launch {
            runCatching {
                val bootSnap = withContext(Dispatchers.IO) {
                    live2dModels.refreshFromDisk()
                    val loadedStateRes = stateRepo.loadStateResult()
                    val activeBookOnBoot = (loadedStateRes as? LoadResult.Ok)?.value?.settings?.book ?: "cet6"
                    val activePackKey = if (activeBookOnBoot == "cet6_full") "cet6" else activeBookOnBoot
                    val loadedVoiceConfig = stateRepo.loadVoiceConfig()
                    val expectedVoiceUrl = runCatching { normalizeVoiceBaseUrl(loadedVoiceConfig.baseUrl) }.getOrDefault("")
                    val loadedVoiceToken = if (loadedVoiceConfig.persistToken && expectedVoiceUrl.isNotEmpty()) {
                        voiceSecrets.loadToken(expectedVoiceUrl).orEmpty()
                    } else {
                        voiceSecrets.clearToken()
                        ""
                    }
                    val hasMatchingVoiceToken = loadedVoiceConfig.persistToken && loadedVoiceToken.isNotEmpty()
                    val loadedPendingShare = stateRepo.loadPendingShare()?.let { (id, t, b) ->
                        PendingShareImport(id = id, title = t, rawBody = b)
                    }
                    BootSnapshot(
                        stateRes = loadedStateRes,
                        campRes = stateRepo.loadCampaignResult(),
                        dailyWordle = stateRepo.loadDailyWordle(),
                        nativePrefs = stateRepo.loadNativePrefs(),
                        importedRes = stateRepo.loadImportedArticlesResult(),
                        wordContexts = stateRepo.loadWordContexts(),
                        hasSnapshot = stateRepo.hasPreImportSnapshot(),
                        voiceConfig = loadedVoiceConfig,
                        voiceToken = loadedVoiceToken,
                        voiceHasSavedToken = hasMatchingVoiceToken,
                        kokoroState = kokoro.currentInstallState(),
                        storyPackStates = mapOf(activePackKey to storyArtPacks.currentPackState(activePackKey)),
                        storyPackManifests = storyArtPacks.loadDownloadedManifest(activePackKey)?.let { mapOf(activePackKey to it) } ?: emptyMap(),
                        pendingShare = loadedPendingShare,
                    )
                }
                val (stateRes, campRes, dailyWordle, nativePrefs, importedRes, loadedWordContexts, hasSnapshot, loadedVoiceConfig, loadedVoiceToken, loadedHasSavedToken, loadedKokoroState, loadedPackStates, loadedPackManifests, loadedPendingShare) = bootSnap
                voiceTokenInMemory = loadedVoiceToken
                voiceClient = if (loadedVoiceConfig.isConfigured()) {
                    runCatching { VoiceClient(loadedVoiceConfig, loadedVoiceToken) }.getOrNull()
                } else null

                var corruptionMsg: String? = null
                var isStateCorrupt = false
                var isCampaignCorrupt = false
                var recoveredBanner: String? = null
                val savedState = when (stateRes) {
                    is LoadResult.Ok -> {
                        if (stateRes.recoveredFromBackup) recoveredBanner = "已从自动备份副本恢复学习记录"
                        stateRes.value
                    }
                    is LoadResult.Missing -> AppState()
                    is LoadResult.Corrupted -> {
                        isStateCorrupt = true
                        corruptionMsg = "本地学习记录文件损坏（已原样保留损坏副本，未自动覆盖）。你可以导入之前的备份恢复，或点击「重新开始」。"
                        AppState()
                    }
                }
                val savedCampaign = when (campRes) {
                    is LoadResult.Ok -> {
                        if (campRes.recoveredFromBackup && recoveredBanner == null) {
                            recoveredBanner = "已从自动备份副本恢复主线剧情进度"
                        }
                        campRes.value
                    }
                    is LoadResult.Missing -> BookCampaign()
                    is LoadResult.Corrupted -> {
                        isCampaignCorrupt = true
                        val campHint = "本地主线剧情存档损坏（已保留损坏副本，已暂停自动覆盖）。你可以导入备份恢复，或点击「重置剧情存档」。"
                        corruptionMsg = if (corruptionMsg == null) campHint else "$corruptionMsg $campHint"
                        BookCampaign()
                    }
                }
                val loadedImported = when (importedRes) {
                    is LoadResult.Ok -> importedRes.value
                    else -> emptyList()
                }
                val activeBook = savedState.settings.book.takeIf { it in BOOK_IDS } ?: "cet6"

                coroutineScope {
                    val wordsDef = async { dataRepo.wordsForBook(activeBook) }
                    val baseDef = async { dataRepo.loadBaseWords() }
                    val wbDef = async { dataRepo.loadWordbooks() }
                    val formsDef = async { dataRepo.loadForms() }
                    val lookupDef = async { dataRepo.loadLookup() }
                    val detailsDef = async { dataRepo.loadWordDetails() }
                    val sentencesDef = async { dataRepo.loadSentences(activeBook) }
                    val chatExDef = async { dataRepo.loadChatExamples(activeBook) }

                    val words = wordsDef.await()
                    val baseWords = baseDef.await()
                    val wb = wbDef.await()
                    val forms = formsDef.await()
                    val lookup = lookupDef.await()
                    val details = detailsDef.await()
                    val counts = BOOK_IDS.associateWith { id ->
                        if (id == "cet6") baseWords.size else wb.books[id]?.size ?: 0
                    }
                    val sentences = sentencesDef.await()
                    val chatEx = chatExDef.await()
                    val preparedState = ensureTodayChat(savedState, words, sentences, chatEx, lookup = lookup)
                    // 仅当存档非损坏态时才自动落盘，彻底杜绝损坏存档被空白状态覆盖
                    if (corruptionMsg == null && preparedState != savedState) {
                        stateRepo.saveState(preparedState)
                    }

                    // 先取出已排队的冷启动分享，保持 bootFinished = false 直到 _ui 发布后再开放实时导入并补放晚到分享
                    val queuedShares = synchronized(shareLock) {
                        pendingColdShares.toList().also { pendingColdShares.clear() }
                    }
                    var mergedImported = loadedImported
                    var bootState = preparedState
                    var bootPrefs = nativePrefs
                    var bootWordContexts = loadedWordContexts
                    var openTabAfterShare: MainTab? = null
                    var openArticleIdAfterShare: String? = null
                    var shareToast: String? = null
                    if (queuedShares.isNotEmpty()) {
                        val succeededShareIds = mutableListOf<String>()
                        val (nextImported, nextOpenTab, nextOpenArtId, nextToast) = withContext(Dispatchers.Default) {
                            var acc = loadedImported
                            var tab: MainTab? = null
                            var artId: String? = null
                            var toast: String? = null
                            val existingByHash = acc.associateBy { importedArticleContentHash(it.title, it.paragraphs) }.toMutableMap()
                            for (item in queuedShares) {
                                val built = buildImportedArticle(item.title, item.rawBody)
                                if (built != null) {
                                    val h = importedArticleContentHash(built.first.title, built.first.paragraphs)
                                    val existing = existingByHash[h]
                                    val targetId = if (existing != null) {
                                        existing.id
                                    } else {
                                        val candidate = (listOf(built.first) + acc).take(MAX_IMPORT_ARTICLES)
                                        if (stateRepo.checkImportedArticlesByteBudget(candidate).isFailure) {
                                            toast = "自导入文章总容量已达上限，部分分享未导入"
                                            continue
                                        }
                                        existingByHash[h] = built.first
                                        acc = candidate
                                        built.first.id
                                    }
                                    item.shareId?.let { succeededShareIds.add(it) }
                                    if (item.openTab) {
                                        tab = MainTab.READ
                                        artId = targetId
                                    }
                                    toast = if (existing != null) "《${existing.title}》已导入过，无需重复导入" else built.second
                                }
                            }
                            ColdShareBatchResult(acc, tab, artId, toast)
                        }
                        val persistRes = if (nextImported != loadedImported) {
                            withContext(Dispatchers.IO) {
                                stateRepo.saveImportedArticlesSync(nextImported)
                            }
                        } else {
                            Result.success(Unit)
                        }
                        if (persistRes.isSuccess) {
                            succeededShareIds.forEach { sid ->
                                stateRepo.clearPendingShare(expectedId = sid)
                            }
                            mergedImported = nextImported
                            openTabAfterShare = nextOpenTab
                            openArticleIdAfterShare = nextOpenArtId
                            shareToast = nextToast
                            val keptIds = mergedImported.mapTo(HashSet()) { it.id }
                            val evictedIds = loadedImported.map { it.id }.filterTo(HashSet()) { it !in keptIds }
                            if (evictedIds.isNotEmpty()) {
                                val cleanedCtx = pruneWordContextsBySourceIds(bootWordContexts, evictedIds)
                                if (cleanedCtx !== bootWordContexts) {
                                    bootWordContexts = cleanedCtx
                                    stateRepo.saveWordContexts(bootWordContexts)
                                }
                                if (evictedIds.any { it == bootPrefs.readerLastId || bootPrefs.readerPositions.containsKey(it) }) {
                                    bootPrefs = bootPrefs.copy(
                                        readerLastId = if (bootPrefs.readerLastId in evictedIds) "" else bootPrefs.readerLastId,
                                        readerLastSource = if (bootPrefs.readerLastId in evictedIds) "" else bootPrefs.readerLastSource,
                                        readerLastTitle = if (bootPrefs.readerLastId in evictedIds) "" else bootPrefs.readerLastTitle,
                                        readerPositions = bootPrefs.readerPositions - evictedIds,
                                    )
                                    stateRepo.saveNativePrefs(bootPrefs)
                                }
                                if (evictedIds.any { bootState.reads.containsKey(it) }) {
                                    bootState = bootState.copy(reads = bootState.reads - evictedIds)
                                    if (corruptionMsg == null) stateRepo.saveState(bootState)
                                }
                            }
                        } else {
                            shareToast = persistRes.exceptionOrNull()?.message ?: "自导入文章总容量已达上限，未写入"
                        }
                    }
                    // 启动时清理异常退出残留的录音与临时播放文件
                    viewModelScope.launch(Dispatchers.IO) {
                        runCatching {
                            app.cacheDir.listFiles()?.forEach { f ->
                                if (f.isFile && (
                                        f.name.startsWith("voice_upload_") ||
                                        f.name == "lena_voice_turn.m4a" ||
                                        f.name == "lena_voice_warmup.m4a" ||
                                        f.name == "lena_shadow_rec.m4a" ||
                                        f.name == "voice_reply_play.mp3"
                                    )
                                ) {
                                    runCatching { f.delete() }
                                }
                            }
                            java.io.File(app.cacheDir, "audio").listFiles()?.forEach { f ->
                                if (f.isFile && f.name.startsWith("voice_reply_") && f.name.endsWith(".mp3")) {
                                    runCatching { f.delete() }
                                }
                            }
                        }
                    }

                    _ui.update {
                        it.copy(
                            loading = false,
                            state = bootState,
                            campaign = savedCampaign,
                            dailyWordle = dailyWordle,
                            nativePrefs = bootPrefs,
                            importedArticles = mergedImported,
                            wordContexts = bootWordContexts,
                            words = words,
                            targets = words.map { w -> w.id }.toSet(),
                            bookCounts = counts,
                            forms = forms,
                            lookup = lookup,
                            details = details,
                            sentences = sentences,
                            chatExamples = chatEx,
                            corruptedNotice = corruptionMsg,
                            corruptedState = isStateCorrupt,
                            corruptedCampaign = isCampaignCorrupt,
                            hasPreImportSnapshot = hasSnapshot,
                            pendingOpenTab = openTabAfterShare ?: it.pendingOpenTab,
                            pendingOpenArticleId = openArticleIdAfterShare ?: it.pendingOpenArticleId,
                            pendingShareImport = it.pendingShareImport ?: if (pendingShareTouched.get()) null else loadedPendingShare,
                            toastMessage = shareToast ?: recoveredBanner ?: it.toastMessage,
                            voiceConfig = loadedVoiceConfig,
                            voiceHasTokenInMemory = loadedVoiceToken.isNotEmpty(),
                            voiceHasSavedToken = loadedHasSavedToken,
                            kokoroState = loadedKokoroState,
                            storyPackStates = loadedPackStates,
                            storyPackManifests = loadedPackManifests,
                        )
                    }
                    val lateShares = synchronized(shareLock) {
                        bootFinished = true
                        pendingColdShares.toList().also { pendingColdShares.clear() }
                    }
                    for (item in lateShares) {
                        val imported = importUserArticle(item.title, item.rawBody, item.openTab, pendingShareId = item.shareId)
                        if (imported != null && item.shareId != null) {
                            stateRepo.clearPendingShare(expectedId = item.shareId)
                        }
                    }
                    LenaWidgetProvider.requestUpdate(app, snapshot = bootState)
                    // 后台异步扫描其余词书扩展图包，不阻塞冷启动首帧
                    viewModelScope.launch(Dispatchers.IO) {
                        val activePackKey = if (activeBook == "cet6_full") "cet6" else activeBook
                        val otherKeys = BOOK_IDS.map { if (it == "cet6_full") "cet6" else it }.distinct().filter { it != activePackKey }
                        val extraStates = otherKeys.associateWith { k -> storyArtPacks.currentPackState(k) }
                        val extraManifests = otherKeys.mapNotNull { k -> storyArtPacks.loadDownloadedManifest(k)?.let { k to it } }.toMap()
                        _ui.update { cur ->
                            cur.copy(
                                storyPackStates = extraStates + cur.storyPackStates,
                                storyPackManifests = extraManifests + cur.storyPackManifests,
                            )
                        }
                    }
                    // 模型已安装时在后台静默预热 Kokoro，避免首次点击试听冷加载等待
                    if (loadedKokoroState is KokoroInstallState.Ready && bootPrefs.kokoroEnabled) {
                        viewModelScope.launch(Dispatchers.IO) {
                            kokoro.warmup()
                        }
                    }
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                _ui.update { it.copy(loading = false, error = safeUserError(err, "数据加载失败")) }
            }
        }
    }

    private data class BootSnapshot(
        val stateRes: LoadResult<AppState>,
        val campRes: LoadResult<BookCampaign>,
        val dailyWordle: DailyWordleRecord,
        val nativePrefs: NativePrefs,
        val importedRes: LoadResult<List<ImportedArticle>>,
        val wordContexts: Map<String, List<SavedWordContext>>,
        val hasSnapshot: Boolean,
        val voiceConfig: VoiceConfig,
        val voiceToken: String,
        val voiceHasSavedToken: Boolean,
        val kokoroState: KokoroInstallState,
        val storyPackStates: Map<String, StoryPackInstallState>,
        val storyPackManifests: Map<String, StoryPackManifest>,
        val pendingShare: PendingShareImport? = null,
    )

    private data class ColdShareBatchResult(
        val articles: List<ImportedArticle>,
        val openTab: MainTab?,
        val openArticleId: String?,
        val toast: String?,
    )

    fun confirmResetCorruptedState() {
        viewModelScope.launch {
            stateTransitionLock.withLock {
                _ui.update { it.copy(stateTransitionBusy = true) }
                try {
                    bookSwitchSeq.incrementAndGet()
                    bookSwitchJob?.cancel()
                    storyLoadJob?.cancel()
                    pendingBookTarget = null
                    val snap = _ui.value
                    val resetState = snap.corruptedState || !snap.corruptedCampaign
                    val resetCampaign = snap.corruptedCampaign
                    var nextState = snap.state
                    var nextCampaign = snap.campaign
                    val failed = withContext(Dispatchers.IO) {
                        if (resetState) {
                            val fresh = ensureTodayChat(AppState(), snap.words, snap.sentences, snap.chatExamples)
                            if (stateRepo.saveStateSync(fresh, forceUnprotect = true).isFailure) return@withContext "无法重置学习记录"
                            nextState = fresh
                        }
                        if (resetCampaign) {
                            val freshCamp = BookCampaign()
                            if (stateRepo.saveCampaignSync(freshCamp, forceUnprotect = true).isFailure) return@withContext "无法重置剧情存档"
                            nextCampaign = freshCamp
                        }
                        null
                    }
                    if (failed != null) {
                        showToast("$failed，请检查设备存储空间后重试")
                        return@withLock
                    }
                    val msg = when {
                        resetState && resetCampaign -> "已重置损坏的学习记录与主线剧情（原损坏副本仍保留在应用目录）"
                        resetCampaign -> "已重置主线剧情存档，你的背词进度完整保留（原损坏副本已留存）"
                        else -> "已重置为全新学习记录（原损坏副本仍保留在应用目录）"
                    }
                    _ui.update {
                        it.copy(
                            state = nextState,
                            campaign = nextCampaign,
                            corruptedNotice = null,
                            corruptedState = false,
                            corruptedCampaign = false,
                            bookSwitching = false,
                            toastMessage = msg,
                        )
                    }
                    if (resetState) LenaWidgetProvider.requestUpdate(app, snapshot = nextState)
                } finally {
                    _ui.update { it.copy(stateTransitionBusy = false) }
                }
            }
        }
    }

    /** 跨日回到前台时自动切到新一天词单，并把昨天进度归档。 */
    fun checkOvernightRollover() {
        if (isStateTransitioning()) return
        val snap = _ui.value
        if (snap.loading || snap.corruptedState || snap.words.isEmpty()) return
        val today = SrsEngine.localDay()
        if (snap.state.chat.day == today && snap.state.chat.msgs.isNotEmpty()) return
        val prepared = ensureTodayChat(snap.state, snap.words, snap.sentences, snap.chatExamples)
        if (prepared != snap.state) {
            stateRepo.saveState(prepared)
            _ui.update { it.copy(state = prepared) }
            LenaWidgetProvider.requestUpdate(app, snapshot = prepared)
        }
    }

    fun ensureStoryLoaded(forceRetry: Boolean = false) {
        val targetBook = _ui.value.state.settings.book
        if (!forceRetry && _ui.value.story != null && _ui.value.storyError == null) return
        storyLoadJob?.cancel()
        _ui.update { it.copy(storyError = null) }
        storyLoadJob = viewModelScope.launch {
            val storyRes = runCatching { dataRepo.loadStory(targetBook) }
            storyRes.exceptionOrNull()?.let { if (it is CancellationException) throw it }
            val spritesRes = runCatching { dataRepo.loadSprites() }
            spritesRes.exceptionOrNull()?.let { if (it is CancellationException) throw it }
            val lettersRes = runCatching { _ui.value.storyLetters ?: dataRepo.loadStoryLetters() }
            lettersRes.exceptionOrNull()?.let { if (it is CancellationException) throw it }
            // 防止快速切书后旧词书剧情覆盖新词书
            if (_ui.value.state.settings.book != targetBook) return@launch
            if (storyRes.isSuccess) {
                _ui.update {
                    it.copy(
                        story = storyRes.getOrThrow(),
                        sprites = spritesRes.getOrDefault(it.sprites),
                        storyLetters = lettersRes.getOrDefault(it.storyLetters),
                        storyError = null,
                    )
                }
            } else {
                _ui.update {
                    it.copy(storyError = storyRes.exceptionOrNull()?.message ?: "主线剧情加载失败，请点击重试")
                }
            }
        }
    }

    fun ensureReaderLoaded(forceRetry: Boolean = false) {
        if (!forceRetry && _ui.value.articlesIndex.isNotEmpty() && _ui.value.feed.isNotEmpty()) return
        _ui.update { it.copy(readerError = null) }
        viewModelScope.launch {
            runCatching {
                val idx = dataRepo.loadArticlesIndex()
                val feed = dataRepo.loadFeed()
                val covers = dataRepo.loadCoverGids()
                _ui.update { it.copy(articlesIndex = idx, feed = feed, coverGids = covers, readerError = null) }
            }.onFailure { err ->
                _ui.update { it.copy(readerError = err.message ?: "书架与资讯加载失败，请点击重试") }
            }
        }
    }

    /** 统一文章加载入口：同时支持自导入文档、英文资讯与内置 720 篇双语小说。 */
    suspend fun loadArticle(id: String): Article? {
        _ui.value.importedArticles.firstOrNull { it.id == id }?.let { return it.toArticle() }
        val feedEntry = _ui.value.feed.firstOrNull { it.id == id }
            ?: runCatching { dataRepo.loadFeed() }.getOrDefault(emptyList()).firstOrNull { it.id == id }
        if (feedEntry != null) {
            return Article(
                id = feedEntry.id,
                title = feedEntry.title,
                author = feedEntry.author,
                source = feedEntry.source,
                url = feedEntry.url,
                license = feedEntry.license,
                category = feedEntry.topic,
                paragraphs = feedEntry.paragraphs,
            )
        }
        return dataRepo.loadArticleById(id)
    }

    private fun currentProviderTtsRequest(forceOffline: Boolean): ProviderTtsRequest? {
        val snap = _ui.value
        val np = snap.nativePrefs
        if (forceOffline || np.strictOfflineVoice || !np.useProviderTtsGlobally) return null
        val cfg = snap.voiceConfig
        if (!cfg.isConfigured() || cfg.ttsModel.isBlank()) return null
        val voiceName = VoicePresetCatalog.effectiveProviderVoice(
            presetId = np.voicePresetId,
            overrides = np.providerVoiceOverrides,
            fallbackVoice = cfg.voice,
        )
        return ProviderTtsRequest(config = cfg, token = voiceTokenInMemory, voiceName = voiceName)
    }

    fun speak(text: String, forceOffline: Boolean = false) {
        val snap = _ui.value
        val s = snap.state.settings
        val np = snap.nativePrefs
        val strict = forceOffline || np.strictOfflineVoice
        tts.speak(
            text = text,
            enabled = s.sound,
            rate = s.speechRate,
            accent = s.accent,
            onlineAudio = s.onlineAudio && !strict,
            forceOffline = strict,
            presetId = np.voicePresetId,
            systemVoiceName = np.systemVoiceName,
            providerTts = currentProviderTtsRequest(strict),
            kokoroEnabled = np.kokoroEnabled,
            kokoroSpeakerId = np.kokoroSpeakerId,
        )
    }

    suspend fun speakAndAwait(text: String, forceOffline: Boolean = false): Boolean {
        val snap = _ui.value
        val s = snap.state.settings
        val np = snap.nativePrefs
        val strict = forceOffline || np.strictOfflineVoice
        return tts.speakWithHandle(
            text = text,
            enabled = s.sound,
            rate = s.speechRate,
            accent = s.accent,
            onlineAudio = s.onlineAudio && !strict,
            forceOffline = strict,
            presetId = np.voicePresetId,
            systemVoiceName = np.systemVoiceName,
            providerTts = currentProviderTtsRequest(strict),
            kokoroEnabled = np.kokoroEnabled,
            kokoroSpeakerId = np.kokoroSpeakerId,
        ).await()
    }

    fun previewVoicePreset(presetId: String) {
        val snap = _ui.value
        val s = snap.state.settings
        val np = snap.nativePrefs
        val preset = VoicePresetCatalog.find(presetId)
        val text = preset?.previewEn ?: "The freezing rain found every loose seam in the station roof."
        val strict = np.strictOfflineVoice
        val providerReq = if (!strict && np.useProviderTtsGlobally && snap.voiceConfig.isConfigured() && snap.voiceConfig.ttsModel.isNotBlank()) {
            ProviderTtsRequest(
                config = snap.voiceConfig,
                token = voiceTokenInMemory,
                voiceName = VoicePresetCatalog.effectiveProviderVoice(presetId, np.providerVoiceOverrides, snap.voiceConfig.voice),
            )
        } else null
        tts.speak(
            text = text,
            enabled = true,
            rate = s.speechRate,
            accent = s.accent,
            onlineAudio = s.onlineAudio && !strict,
            forceOffline = strict,
            presetId = presetId,
            systemVoiceName = if (preset == null) np.systemVoiceName else "",
            providerTts = providerReq,
            kokoroEnabled = np.kokoroEnabled,
            kokoroSpeakerId = -1,
        )
    }

    fun previewKokoroSpeaker(sid: Int) {
        val snap = _ui.value
        val s = snap.state.settings
        val speaker = VoicePresetCatalog.findKokoroSpeaker(sid)
        val text = "Hello, I am ${speaker?.label ?: "Lena"}. Ready to practice?"
        tts.speak(
            text = text,
            enabled = true,
            rate = s.speechRate,
            accent = if (speaker?.accent == "GB") "gb" else "us",
            onlineAudio = false,
            forceOffline = true,
            presetId = VoicePresetCatalog.AUTO_PRESET_ID,
            systemVoiceName = "",
            providerTts = null,
            kokoroEnabled = true,
            kokoroSpeakerId = sid,
        )
    }

    fun selectKokoroSpeaker(sid: Int) {
        updateNativePrefs {
            it.copy(
                kokoroEnabled = true,
                kokoroSpeakerId = sid,
            )
        }
        if (VoicePresetCatalog.findKokoroSpeaker(sid) != null) {
            previewKokoroSpeaker(sid)
        }
    }

    fun downloadKokoroModel(url: String = KOKORO_OFFICIAL_URL) {
        if (kokoroJob?.isActive == true) return
        kokoroJob = viewModelScope.launch {
            val res = kokoro.downloadAndInstall(url) { st ->
                _ui.update { it.copy(kokoroState = st) }
            }
            res.onSuccess { ready ->
                updateNativePrefs { it.copy(kokoroEnabled = true) }
                _ui.update { it.copy(kokoroState = ready) }
                showToast("Kokoro 离线神经语音包已就绪（${ready.speakerCount} 种真神经音色）")
                launch(Dispatchers.IO) { kokoro.warmup() }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                val msg = safeUserError(err, "下载或解压失败")
                _ui.update { it.copy(kokoroState = KokoroInstallState.Failed(msg)) }
                showToast("模型安装失败：$msg")
            }
        }
    }

    fun cancelKokoroDownload() {
        val prev = kokoroJob
        kokoroJob = viewModelScope.launch {
            prev?.cancel()
            prev?.join()
            val st = withContext(Dispatchers.IO) { kokoro.currentInstallState() }
            _ui.update { it.copy(kokoroState = st) }
            showToast("已取消模型下载")
        }
    }

    fun importKokoroModelArchive(openStream: () -> java.io.InputStream?) {
        if (kokoroJob?.isActive == true) {
            showToast("已有模型任务正在进行中")
            return
        }
        kokoroJob = viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                val stream = openStream() ?: return@withContext Result.failure<KokoroInstallState.Ready>(
                    IllegalStateException("无法打开所选模型文件"),
                )
                stream.use { ins ->
                    kokoro.installFromTarBz2Stream(ins) { st ->
                        _ui.update { it.copy(kokoroState = st) }
                    }
                }
            }
            res.onSuccess { ready ->
                updateNativePrefs { it.copy(kokoroEnabled = true) }
                _ui.update { it.copy(kokoroState = ready) }
                showToast("离线神经语音包导入成功（${ready.speakerCount} 种真神经音色）")
                launch(Dispatchers.IO) { kokoro.warmup() }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                val msg = safeUserError(err, "导入失败")
                _ui.update { it.copy(kokoroState = KokoroInstallState.Failed(msg)) }
                showToast("导入失败：$msg")
            }
        }
    }

    fun deleteKokoroModel() {
        val prev = kokoroJob
        tts.stop()
        kokoroJob = viewModelScope.launch(Dispatchers.IO) {
            prev?.cancel()
            prev?.join()
            kokoro.deleteModel()
            val next = kokoro.currentInstallState()
            _ui.update { it.copy(kokoroState = next) }
            showToast("已删除 Kokoro 离线神经语音包")
        }
    }

    fun resolveStoryArtModel(book: String, relativePath: String): Any =
        storyArtPacks.resolveStoryArtModel(book, relativePath)

    fun unlockStoryCg(cgId: String) {
        if (cgId in _ui.value.nativePrefs.unlockedCgs) return
        updateNativePrefs { it.copy(unlockedCgs = it.unlockedCgs + cgId) }
    }

    fun downloadStoryPack(book: String, customUrl: String = "") {
        val key = if (book.equals("cet6_full", ignoreCase = true)) "cet6" else book.lowercase()
        if (storyPackJobs[key]?.isActive == true) {
            showToast("当前词书图包正在下载中")
            return
        }
        storyPackJobs[key] = viewModelScope.launch {
            val res = storyArtPacks.downloadAndInstallPack(key, customUrl) { st ->
                _ui.update { it.copy(storyPackStates = it.storyPackStates + (key to st)) }
            }
            res.onSuccess { ready ->
                val manifest = withContext(Dispatchers.IO) { storyArtPacks.loadDownloadedManifest(key) }
                _ui.update { cur ->
                    val nextManifests = if (manifest != null) cur.storyPackManifests + (key to manifest) else cur.storyPackManifests - key
                    val nextRev = (cur.storyPackRevisions[key] ?: 0) + 1
                    cur.copy(
                        storyPackStates = cur.storyPackStates + (key to ready),
                        storyPackManifests = nextManifests,
                        storyPackRevisions = cur.storyPackRevisions + (key to nextRev),
                    )
                }
                showToast("已安装 ${BOOK_LABELS[key] ?: key} 扩展图包（${ready.imageCount} 张高清图）")
            }.onFailure { err ->
                if (err is kotlinx.coroutines.CancellationException) throw err
                val msg = safeUserError(err, "图包下载失败")
                val diskState = withContext(Dispatchers.IO) { storyArtPacks.currentPackState(key) }
                val uiState = if (diskState is StoryPackInstallState.Ready) diskState else StoryPackInstallState.Failed(msg)
                _ui.update { it.copy(storyPackStates = it.storyPackStates + (key to uiState)) }
                showToast(msg)
            }
        }
    }

    fun cancelStoryPackDownload(book: String) {
        val key = if (book.equals("cet6_full", ignoreCase = true)) "cet6" else book.lowercase()
        val prevJob = storyPackJobs[key]
        storyPackJobs[key] = viewModelScope.launch {
            prevJob?.cancel()
            prevJob?.join()
            val st = withContext(Dispatchers.IO) { storyArtPacks.currentPackState(key) }
            _ui.update { it.copy(storyPackStates = it.storyPackStates + (key to st)) }
            showToast("已取消图包下载")
        }
    }

    fun importStoryPackZip(book: String, openStream: () -> java.io.InputStream?) {
        val key = if (book.equals("cet6_full", ignoreCase = true)) "cet6" else book.lowercase()
        if (storyPackJobs[key]?.isActive == true) {
            showToast("当前词书图包任务正在进行中")
            return
        }
        storyPackJobs[key] = viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                try {
                    val ins = openStream() ?: return@withContext Result.failure<StoryPackInstallState.Ready>(
                        IllegalStateException("无法打开所选 .zip 图包"),
                    )
                    ins.use { stream ->
                        storyArtPacks.installFromZipStream(key, stream) { st ->
                            _ui.update { it.copy(storyPackStates = it.storyPackStates + (key to st)) }
                        }
                    }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    Result.failure(e)
                }
            }
            res.onSuccess { ready ->
                val manifest = withContext(Dispatchers.IO) { storyArtPacks.loadDownloadedManifest(key) }
                _ui.update { cur ->
                    val nextManifests = if (manifest != null) cur.storyPackManifests + (key to manifest) else cur.storyPackManifests - key
                    val nextRev = (cur.storyPackRevisions[key] ?: 0) + 1
                    cur.copy(
                        storyPackStates = cur.storyPackStates + (key to ready),
                        storyPackManifests = nextManifests,
                        storyPackRevisions = cur.storyPackRevisions + (key to nextRev),
                    )
                }
                showToast("本地导入成功（${ready.imageCount} 张高清图）")
            }.onFailure { err ->
                if (err is kotlinx.coroutines.CancellationException) throw err
                val msg = safeUserError(err, "图包导入失败")
                val diskState = withContext(Dispatchers.IO) { storyArtPacks.currentPackState(key) }
                val uiState = if (diskState is StoryPackInstallState.Ready) diskState else StoryPackInstallState.Failed(msg)
                _ui.update { it.copy(storyPackStates = it.storyPackStates + (key to uiState)) }
                showToast(msg)
            }
        }
    }

    fun deleteStoryPack(book: String) {
        val key = if (book.equals("cet6_full", ignoreCase = true)) "cet6" else book.lowercase()
        val prevJob = storyPackJobs[key]
        storyPackJobs[key] = viewModelScope.launch {
            prevJob?.cancel()
            prevJob?.join()
            val (deleted, diskState, manifest) = withContext(Dispatchers.IO) {
                val ok = storyArtPacks.deletePack(key)
                Triple(ok, storyArtPacks.currentPackState(key), storyArtPacks.loadDownloadedManifest(key))
            }
            _ui.update { cur ->
                val nextManifests = if (manifest != null) cur.storyPackManifests + (key to manifest) else cur.storyPackManifests - key
                val nextRev = (cur.storyPackRevisions[key] ?: 0) + 1
                cur.copy(
                    storyPackStates = cur.storyPackStates + (key to diskState),
                    storyPackManifests = nextManifests,
                    storyPackRevisions = cur.storyPackRevisions + (key to nextRev),
                )
            }
            if (deleted && diskState is StoryPackInstallState.NotInstalled) {
                showToast("已删除 ${BOOK_LABELS[key] ?: key} 扩展图包")
            } else {
                showToast("未能完全删除图包文件，请稍后重试")
            }
        }
    }

    fun availableSystemEnglishVoices(): List<SystemVoiceInfo> = tts.availableEnglishVoices()

    fun selectVoicePreset(presetId: String) {
        val preset = VoicePresetCatalog.find(presetId)
        updateNativePrefs {
            it.copy(
                voicePresetId = presetId,
                kokoroSpeakerId = -1,
                systemVoiceName = if (preset != null) "" else it.systemVoiceName,
            )
        }
    }

    fun setProviderVoiceOverride(presetId: String, voiceName: String) {
        val clean = voiceName.trim()
        updateNativePrefs { prefs ->
            val nextMap = if (clean.isEmpty()) {
                prefs.providerVoiceOverrides - presetId
            } else {
                prefs.providerVoiceOverrides + (presetId to clean)
            }
            prefs.copy(providerVoiceOverrides = nextMap)
        }
    }

    fun isVoiceProviderReady(): Boolean = voiceClient != null && _ui.value.voiceConfig.isConfigured()

    fun isAutoSendAfterSttEnabled(): Boolean = _ui.value.voiceConfig.autoSendAfterStt

    fun activeVoiceForDialog(): String {
        val cfgVoice = _ui.value.voiceConfig.voice.trim()
        return cfgVoice.ifEmpty { "alloy" }
    }

    suspend fun verifyVoiceProviderChat(rawConfig: VoiceConfig, rawTokenInput: String): Result<String> = runCatching {
        if (_ui.value.nativePrefs.strictOfflineVoice) {
            throw VoiceProviderException("已开启离线隐私模式，禁止连接外部语音供应商。")
        }
        val opGen = voiceSessionGen.get()
        val normalizedUrl = normalizeVoiceBaseUrl(rawConfig.baseUrl)
        val effectiveToken = if (rawTokenInput.trim().isNotEmpty()) {
            validateVoiceBearerToken(rawTokenInput)
        } else {
            val prevCfg = _ui.value.voiceConfig
            if (prevCfg.baseUrl.isNotBlank() && runCatching { normalizeVoiceBaseUrl(prevCfg.baseUrl) }.getOrNull() == normalizedUrl) {
                voiceTokenInMemory
            } else {
                ""
            }
        }
        val client = VoiceClient(rawConfig.copy(baseUrl = normalizedUrl), effectiveToken)
        val myJob = coroutineContext[Job]
        if (myJob != null) activeVoiceJobs.add(myJob)
        try {
            if (voiceSessionGen.get() != opGen || _ui.value.nativePrefs.strictOfflineVoice) {
                throw VoiceProviderException("语音会话或令牌已变更，测试已取消。")
            }
            val reply = client.verifyChat(timeoutMs = 15_000)
            if (voiceSessionGen.get() != opGen || _ui.value.nativePrefs.strictOfflineVoice) {
                throw VoiceProviderException("语音会话或令牌已变更，测试结果已丢弃。")
            }
            reply
        } finally {
            if (myJob != null) activeVoiceJobs.remove(myJob)
        }
    }.onFailure { err ->
        if (err is CancellationException) throw err
    }

    fun applyVoiceProviderConfig(
        rawConfig: VoiceConfig,
        rawTokenInput: String,
        chatVerified: Boolean,
    ): Result<String> = runCatching {
        val normalizedUrl = normalizeVoiceBaseUrl(rawConfig.baseUrl)
        val cleanConfig = rawConfig.copy(
            baseUrl = normalizedUrl,
            chatModel = rawConfig.chatModel.trim().ifEmpty { throw VoiceProviderException("请填写对话模型名称。") },
            sttModel = rawConfig.sttModel.trim(),
            ttsModel = rawConfig.ttsModel.trim(),
            voice = rawConfig.voice.trim().ifEmpty { "alloy" },
        )
        val prevCfg = _ui.value.voiceConfig
        val prevToken = voiceTokenInMemory
        val effectiveToken = if (rawTokenInput.trim().isNotEmpty()) {
            validateVoiceBearerToken(rawTokenInput)
        } else if (prevCfg.baseUrl.isNotBlank() && runCatching { normalizeVoiceBaseUrl(prevCfg.baseUrl) }.getOrNull() == normalizedUrl) {
            voiceTokenInMemory
        } else {
            ""
        }
        val client = VoiceClient(cleanConfig, effectiveToken)
        val sameConversationContext =
            prevCfg.baseUrl == cleanConfig.baseUrl &&
                prevCfg.chatModel == cleanConfig.chatModel &&
                prevToken == effectiveToken
        val sameSession =
            sameConversationContext &&
                prevCfg.sttModel == cleanConfig.sttModel &&
                prevCfg.ttsModel == cleanConfig.ttsModel
        voiceTokenInMemory = effectiveToken
        voiceClient = client

        val shouldPersist = cleanConfig.persistToken && effectiveToken.isNotEmpty()
        val secretOpSeq = voiceSecretOpSeq.incrementAndGet()
        viewModelScope.launch(Dispatchers.IO) {
            voiceSecretMutex.withLock {
                if (voiceSecretOpSeq.get() != secretOpSeq) return@withLock
                if (shouldPersist) {
                    val saved = voiceSecrets.saveToken(effectiveToken, normalizedUrl)
                    if (!saved) showToast("本机加密保存令牌失败，本次仅保留在内存中")
                    if (voiceSecretOpSeq.get() == secretOpSeq) {
                        _ui.update { it.copy(voiceHasSavedToken = saved && voiceSecrets.hasSavedToken()) }
                    }
                } else {
                    voiceSecrets.clearToken()
                    if (voiceSecretOpSeq.get() == secretOpSeq) {
                        _ui.update { it.copy(voiceHasSavedToken = false) }
                    }
                }
            }
        }
        stateRepo.saveVoiceConfig(cleanConfig)

        if (!sameSession) {
            // 切换供应商、令牌或任意语音模型时立即中止全部在途语音/翻译请求并递增会话代号，防止旧回复跨会话写入
            invalidateVoiceSession()
        }
        if (!sameConversationContext) {
            voiceConversation.clear()
        }
        viewModelScope.launch {
            voiceAudioCache.clear()
            val stats = voiceAudioCache.stats()
            _ui.update { it.copy(voiceAudioStats = stats) }
        }
        val msg = if (sameConversationContext) "已更新语音供应商设置（保留当前对话）" else "已应用语音供应商 · ${client.origin}"
        _ui.update {
            it.copy(
                voiceConfig = cleanConfig,
                voiceHasTokenInMemory = effectiveToken.isNotEmpty(),
                voiceHasSavedToken = shouldPersist,
                voiceChatVerified = chatVerified,
                voiceTurns = voiceConversation.turns(),
                voiceCachedTokens = if (sameConversationContext) it.voiceCachedTokens else null,
                voiceBusyLabel = if (sameSession) it.voiceBusyLabel else null,
                voiceStatusText = msg,
            )
        }
        msg
    }

    fun currentVoiceSessionGen(): Long = voiceSessionGen.get()

    private fun invalidateVoiceSession() {
        voiceSessionGen.incrementAndGet()
        voiceOpJob?.cancel()
        voiceOpJob = null
        val snapshotJobs = activeVoiceJobs.toList()
        activeVoiceJobs.clear()
        for (job in snapshotJobs) {
            job.cancel()
        }
        tts.stop()
    }

    fun clearSavedVoiceToken() {
        invalidateVoiceSession()
        voiceConversation.clear()
        voiceTokenInMemory = ""
        val cfg = _ui.value.voiceConfig
        voiceClient = if (cfg.isConfigured()) runCatching { VoiceClient(cfg, "") }.getOrNull() else null
        viewModelScope.launch {
            voiceAudioCache.clear()
            val stats = voiceAudioCache.stats()
            _ui.update { it.copy(voiceAudioStats = stats) }
        }
        _ui.update {
            it.copy(
                voiceHasTokenInMemory = false,
                voiceHasSavedToken = false,
                voiceChatVerified = false,
                voiceTurns = emptyList(),
                voiceCachedTokens = null,
                voiceBusyLabel = null,
                voiceStatusText = "已清除本机加密保存的访问令牌",
            )
        }
        val secretOpSeq = voiceSecretOpSeq.incrementAndGet()
        viewModelScope.launch(Dispatchers.IO) {
            voiceSecretMutex.withLock {
                if (voiceSecretOpSeq.get() != secretOpSeq) return@withLock
                voiceSecrets.clearToken()
            }
        }
        showToast("已清除已保存的访问令牌")
    }

    private fun pickVoiceTargetWords(): List<String> {
        val out = mutableListOf<String>()
        val seen = HashSet<String>()
        fun addWord(w: String) {
            val clean = w.trim()
            if (clean.isEmpty() || out.size >= 5 || !seen.add(clean.lowercase())) return
            out.add(clean)
        }
        for (w in dueWords(scopeAll = true)) {
            if (out.size >= 5) break
            addWord(w.w)
        }
        for (m in _ui.value.state.chat.msgs) {
            if (out.size >= 5) break
            addWord(m.w)
        }
        for (w in _ui.value.words) {
            if (out.size >= 5) break
            addWord(w.w)
        }
        return out
    }

    fun ensureVoiceTargetWords() {
        val existing = _ui.value.voiceTargetWords
        if (existing.isNotEmpty()) {
            voiceConversation.setTargetWords(existing)
            return
        }
        val picked = pickVoiceTargetWords()
        voiceConversation.setTargetWords(picked)
        _ui.update { it.copy(voiceTargetWords = picked) }
    }

    private fun recordVoiceTargetHits(utterance: String) {
        val targets = _ui.value.voiceTargetWords
        if (targets.isEmpty()) return
        val snap = _ui.value
        val tokens = Regex("[a-z]+(?:[-'][a-z]+)*").findAll(utterance.lowercase()).map { it.value }.toList()
        val lemmas = HashSet<String>()
        for (tok in tokens) {
            lemmas.add(tok)
            WordDetailsHelper.resolveWord(tok, snap.forms, snap.lookup)?.let { lemmas.add(it.lowercase()) }
        }
        val prevHits = snap.voiceHitWords
        val nextHits = prevHits.toMutableSet()
        var newlyHit = 0
        for (target in targets) {
            val key = target.lowercase()
            if (key !in nextHits && key in lemmas) {
                nextHits.add(key)
                rateWord(target, RecallRating.GOOD)
                newlyHit++
            }
        }
        if (newlyHit > 0) {
            _ui.update { it.copy(voiceHitWords = nextHits) }
        }
    }

    fun clearVoiceConversation() {
        invalidateVoiceSession()
        voiceConversation.clear()
        val nextTargets = pickVoiceTargetWords()
        voiceConversation.setTargetWords(nextTargets)
        viewModelScope.launch {
            voiceAudioCache.clear()
            val stats = voiceAudioCache.stats()
            _ui.update {
                it.copy(
                    voiceTurns = emptyList(),
                    voiceTargetWords = nextTargets,
                    voiceHitWords = emptySet(),
                    voiceCachedTokens = null,
                    voiceAudioStats = stats,
                    voiceBusyLabel = null,
                    voiceStatusText = "已开始新对话",
                )
            }
        }
    }

    fun transcribeVoiceFile(
        audioFile: java.io.File,
        promptHint: String,
        expectedSessionGen: Long? = null,
        onTranscribed: (String) -> Unit,
    ) {
        if (expectedSessionGen != null && expectedSessionGen != voiceSessionGen.get()) {
            runCatching { audioFile.delete() }
            return
        }
        if (_ui.value.nativePrefs.strictOfflineVoice) {
            runCatching { audioFile.delete() }
            showToast("已开启离线隐私模式，禁止上传录音到外部语音供应商")
            return
        }
        val client = voiceClient ?: run {
            runCatching { audioFile.delete() }
            showToast("请先配置语音供应商")
            return
        }
        voiceOpJob?.cancel()
        val opGen = voiceSessionGen.get()
        if (expectedSessionGen != null && expectedSessionGen != opGen) {
            runCatching { audioFile.delete() }
            return
        }
        // 先将录音文件原子移交给本次上传任务专属临时文件，避免界面退出 onDispose 提前删除造成竞态
        val ownedUploadFile = java.io.File(app.cacheDir, "voice_upload_${java.util.UUID.randomUUID()}.m4a")
        val targetFile = if (audioFile.exists() && audioFile.renameTo(ownedUploadFile)) {
            ownedUploadFile
        } else {
            runCatching { audioFile.copyTo(ownedUploadFile, overwrite = true) }.getOrNull() ?: audioFile
        }
        val shouldCleanupOwned = targetFile == ownedUploadFile
        _ui.update { it.copy(voiceBusyLabel = "正在转写英文录音…", voiceStatusText = "正在上传并转写录音…") }
        voiceOpJob = viewModelScope.launch {
            try {
                runCatching {
                    client.transcribeFile(targetFile, promptHint)
                }.onSuccess { text ->
                    if (voiceSessionGen.get() != opGen) return@launch
                    _ui.update {
                        it.copy(
                            voiceBusyLabel = null,
                            voiceStatusText = "转写完成，可修改草稿后发送",
                        )
                    }
                    onTranscribed(text)
                }.onFailure { err ->
                    if (err is kotlinx.coroutines.CancellationException) throw err
                    if (voiceSessionGen.get() != opGen) return@launch
                    val msg = safeUserError(err, "转写失败，请重试或手动输入英文")
                    _ui.update { it.copy(voiceBusyLabel = null, voiceStatusText = msg) }
                    showToast(msg)
                }
            } finally {
                if (shouldCleanupOwned) runCatching { ownedUploadFile.delete() }
            }
        }
    }

    fun updateVoiceModePrefs(transform: (VoiceConfig) -> VoiceConfig) {
        val prev = _ui.value.voiceConfig
        val next = transform(prev)
        stateRepo.saveVoiceConfig(next)
        voiceClient = if (next.isConfigured()) {
            runCatching { VoiceClient(next, voiceTokenInMemory) }.getOrNull()
        } else {
            null
        }
        val clearedPersist = prev.persistToken && !next.persistToken
        if (clearedPersist) {
            val secretOpSeq = voiceSecretOpSeq.incrementAndGet()
            viewModelScope.launch(Dispatchers.IO) {
                voiceSecretMutex.withLock {
                    if (voiceSecretOpSeq.get() != secretOpSeq) return@withLock
                    voiceSecrets.clearToken()
                }
            }
        }
        _ui.update {
            it.copy(
                voiceConfig = next,
                voiceHasSavedToken = if (!next.persistToken) false else it.voiceHasSavedToken,
            )
        }
    }

    fun sendVoiceChat(userText: String, autoPlayReply: Boolean = true, onSent: () -> Unit = {}) {
        if (_ui.value.nativePrefs.strictOfflineVoice) {
            showToast("已开启离线隐私模式，禁止向外部语音供应商发送对话")
            return
        }
        val client = voiceClient ?: run {
            showToast("请先配置语音供应商")
            return
        }
        val clean = userText.trim()
        if (clean.isEmpty()) return
        if (voiceConversation.full) {
            showToast("已达 $VOICE_TURN_LIMIT 轮上限，请点击「新对话」继续")
            return
        }
        voiceOpJob?.cancel()
        ensureVoiceTargetWords()
        val opGen = voiceSessionGen.get()
        _ui.update { it.copy(voiceBusyLabel = "正在等待 Lena 回复…", voiceStatusText = "已发给 AI：$clean") }
        voiceOpJob = viewModelScope.launch {
            runCatching {
                val reqMsgs = voiceConversation.request(clean)
                client.chat(reqMsgs)
            }.onSuccess { reply ->
                if (voiceSessionGen.get() != opGen) return@launch
                voiceConversation.append(clean, reply.text)
                recordVoiceTargetHits(clean)
                onSent()
                val cfg = _ui.value.voiceConfig
                _ui.update {
                    it.copy(
                        voiceTurns = voiceConversation.turns(),
                        voiceCachedTokens = reply.cachedTokens,
                        voiceBusyLabel = null,
                        voiceStatusText = if (voiceConversation.full) {
                            "已完成 $VOICE_TURN_LIMIT 轮，点「新对话」继续练习"
                        } else {
                            "收到 AI 回复"
                        },
                    )
                }
                if (autoPlayReply) {
                    if (cfg.replyTtsSource == "provider" && cfg.ttsModel.isNotBlank()) {
                        playVoiceReply(reply.text)
                    } else {
                        speak(reply.text)
                    }
                }
            }.onFailure { err ->
                if (err is kotlinx.coroutines.CancellationException) throw err
                if (voiceSessionGen.get() != opGen) return@launch
                val msg = safeUserError(err, "发送失败，请检查网络或配置")
                _ui.update { it.copy(voiceBusyLabel = null, voiceStatusText = msg) }
                showToast(msg)
            }
        }
    }

    fun playVoiceReply(replyText: String) {
        val cfg = _ui.value.voiceConfig
        val client = voiceClient
        if (_ui.value.nativePrefs.strictOfflineVoice || cfg.replyTtsSource != "provider" || client == null || cfg.ttsModel.isBlank()) {
            speak(replyText)
            return
        }
        val voiceName = activeVoiceForDialog()
        val rate = _ui.value.state.settings.speechRate
        val cacheKey = "${client.config.ttsModel}:$voiceName:$replyText"
        voiceOpJob?.cancel()
        val opGen = voiceSessionGen.get()
        _ui.update { it.copy(voiceBusyLabel = "正在合成语音…", voiceStatusText = "正在获取供应商语音（音色：$voiceName）…") }
        voiceOpJob = viewModelScope.launch {
            runCatching {
                val clip = voiceAudioCache.get(cacheKey) { client.speech(replyText, voiceOverride = voiceName) }
                if (voiceSessionGen.get() != opGen) return@launch
                val stats = voiceAudioCache.stats()
                _ui.update {
                    it.copy(
                        voiceAudioStats = stats,
                        voiceBusyLabel = null,
                        voiceStatusText = "正在播放供应商语音（$voiceName）",
                    )
                }
                tts.playAudioBytes(clip.bytes, rate = rate).await()
            }.onFailure { err ->
                if (err is kotlinx.coroutines.CancellationException) throw err
                if (voiceSessionGen.get() != opGen) return@launch
                val msg = safeUserError(err, "供应商语音合成失败")
                _ui.update { it.copy(voiceBusyLabel = null, voiceStatusText = "$msg，已改用本机朗读") }
                showToast("$msg，已回退本机朗读")
                speak(replyText)
            }
        }
    }

    fun stopTts() {
        tts.stop()
    }

    fun importLive2dModelZip(uri: android.net.Uri, displayName: String) {
        if (live2dImportJob?.isActive == true) {
            showToast("Live2D 模型正在导入中，请稍候")
            return
        }
        live2dImportJob = viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    app.contentResolver.openInputStream(uri)?.use { stream ->
                        live2dModels.importModelZip(stream, displayName).getOrThrow()
                    } ?: error("无法读取所选 Live2D 模型压缩包")
                }
            }
            res.onSuccess { entry ->
                updateNativePrefs { it.copy(galArtStyle = StoryCgCatalog.ART_STYLE_LIVE2D) }
                val coreTip = if (live2dModels.hasCubismCore.value) {
                    "已导入并启用 Live2D 模型「${entry.name}」"
                } else {
                    "已导入「${entry.name}」，请通过独立入口导入官方 live2dcubismcore.min.js 解锁 .moc3 渲染"
                }
                showToast(coreTip)
            }.onFailure { err ->
                if (err is CancellationException) throw err
                showToast("导入 Live2D 模型失败：${safeUserError(err, "格式错误")}")
            }
        }
    }

    fun importLive2dCoreJs(uri: android.net.Uri) {
        if (live2dImportJob?.isActive == true) {
            showToast("Live2D 资源正在导入中，请稍候")
            return
        }
        live2dImportJob = viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    app.contentResolver.openInputStream(uri)?.use { stream ->
                        live2dModels.importCubismCoreJs(stream).getOrThrow()
                    } ?: error("无法读取 live2dcubismcore.min.js")
                }
            }
            res.onSuccess {
                showToast("已导入 Live2D Cubism Core，.moc3 模型现已就绪")
            }.onFailure { err ->
                if (err is CancellationException) throw err
                showToast("导入 Cubism Core 失败：${safeUserError(err, "文件无效")}")
            }
        }
    }

    fun selectLive2dModel(modelId: String?) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) { live2dModels.setActiveModel(modelId) }
            res.onFailure { err -> showToast("切换 Live2D 模型失败：${safeUserError(err, "存储异常")}") }
        }
    }

    fun setLive2dModelRole(modelId: String, targetRole: String) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) { live2dModels.updateTargetRole(modelId, targetRole) }
            res.onFailure { err -> showToast("更新模型作用范围失败：${safeUserError(err, "存储异常")}") }
        }
    }

    fun deleteLive2dModel(modelId: String) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) { live2dModels.deleteModel(modelId) }
            res.onSuccess { showToast("已删除该 Live2D 模型") }
                .onFailure { err -> showToast("删除模型失败：${safeUserError(err, "存储异常")}") }
        }
    }

    fun playSfx(kind: SfxManager.Kind, streak: Int = 1) {
        sfx.play(kind = kind, enabled = _ui.value.state.settings.sfx, streak = streak)
    }

    fun audioCacheStats(): Pair<Int, Long> = tts.audioCacheStats()

    fun clearAudioCache(): Int {
        val removed = tts.clearAudioCache()
        showToast("已清理 $removed 条本地语音缓存")
        return removed
    }

    fun openWordModal(
        word: String,
        surface: String? = null,
        contextEn: String? = null,
        contextZh: String? = null,
        isUserImported: Boolean = false,
        sourceType: String? = null,
        sourceId: String? = null,
        sourceTitle: String? = null,
    ) {
        _ui.update {
            it.copy(
                wordSheet = WordSheetRequest(
                    word = word,
                    surface = surface,
                    contextEn = contextEn,
                    contextZh = contextZh,
                    isUserImported = isUserImported,
                    sourceType = sourceType,
                    sourceId = sourceId,
                    sourceTitle = sourceTitle,
                ),
            )
        }
    }

    fun saveWordContext(
        word: String,
        sentence: String,
        surface: String? = null,
        sourceType: String = "read",
        sourceId: String = "",
        sourceTitle: String? = null,
        isUserImported: Boolean = false,
    ) {
        if (isStateTransitioning()) {
            showToast("正在切换或恢复存档，请稍候")
            return
        }
        val cleanWord = word.replace(TITLE_CTRL_BIDI_RE, "").trim().take(64)
        val cleanSent = sentence.replace(TITLE_CTRL_BIDI_RE, " ").trim().replace(WS_COLLAPSE_RE, " ").take(280)
        val cleanId = sourceId.replace(TITLE_CTRL_BIDI_RE, "").trim().take(96)
        if (cleanWord.isEmpty() || cleanSent.length < 4 || cleanId.isEmpty()) return
        val entry = SavedWordContext(
            sentence = cleanSent,
            surface = surface?.replace(TITLE_CTRL_BIDI_RE, "")?.trim()?.takeIf { it.isNotEmpty() }?.take(64),
            sourceType = sourceType.trim().ifEmpty { "read" }.take(24),
            sourceId = cleanId,
            sourceTitle = sourceTitle?.replace(TITLE_CTRL_BIDI_RE, " ")?.trim()?.takeIf { it.isNotEmpty() }?.take(80),
            addedAt = System.currentTimeMillis(),
            isUserImported = isUserImported || sourceType == "imported" || cleanId.startsWith("user_") || cleanId.startsWith("own"),
        )
        _ui.update { cur ->
            val map = LinkedHashMap<String, List<SavedWordContext>>(cur.wordContexts.size + 1)
            map.putAll(cur.wordContexts)
            val existingKey = map.keys.firstOrNull { it.equals(cleanWord, ignoreCase = true) } ?: cleanWord
            val prev = map[existingKey].orEmpty()
            val nextList = (listOf(entry) + prev.filterNot { it.sentence.equals(cleanSent, ignoreCase = true) }).take(3)
            map[existingKey] = nextList
            // 单次增量裁剪与 StateRepository.sanitizeWordContexts 保持 1000 词上限一致
            if (map.size > 1_000) {
                val iter = map.keys.iterator()
                while (map.size > 1_000 && iter.hasNext()) {
                    val k = iter.next()
                    if (k != existingKey) iter.remove()
                }
            }
            cur.copy(wordContexts = map)
        }
        stateRepo.saveWordContexts(_ui.value.wordContexts)
    }

    fun closeWordModal() {
        _ui.update { it.copy(wordSheet = null) }
    }

    fun showToast(msg: String) {
        _ui.update { it.copy(toastMessage = msg) }
    }

    fun clearToast() {
        _ui.update { it.copy(toastMessage = null) }
    }

    fun consumePendingOpenTab() {
        _ui.update { it.copy(pendingOpenTab = null) }
    }

    fun consumePendingOpenArticleId() {
        _ui.update { it.copy(pendingOpenArticleId = null) }
    }

    fun flushPendingWrites() {
        stateRepo.flushPendingWrites()
    }

    private fun isStateTransitioning(): Boolean = _ui.value.stateTransitionBusy || stateTransitionLock.isLocked

    private fun updateState(updateWidget: Boolean = false, transform: (AppState) -> AppState): Boolean {
        if (isStateTransitioning()) return false
        _ui.update { cur -> cur.copy(state = transform(cur.state)) }
        val snapshot = _ui.value.state
        stateRepo.saveStateDebounced(snapshot)
        if (updateWidget) LenaWidgetProvider.requestUpdate(app, snapshot = snapshot)
        return true
    }

    fun updateNativePrefs(transform: (NativePrefs) -> NativePrefs) {
        if (isStateTransitioning()) return
        val prevStrict = _ui.value.nativePrefs.strictOfflineVoice
        _ui.update { cur -> cur.copy(nativePrefs = transform(cur.nativePrefs)) }
        val snapshot = _ui.value.nativePrefs
        if (!prevStrict && snapshot.strictOfflineVoice) {
            // 启用严格离线隐私模式时立即失效并中止一切在途在线语音与翻译操作
            invalidateVoiceSession()
            _ui.update { it.copy(voiceBusyLabel = null) }
        }
        stateRepo.saveNativePrefs(snapshot)
    }

    fun updateHighScore(mode: String, score: Int): Boolean {
        val prev = _ui.value.nativePrefs.arcadeBest[mode] ?: 0
        if (score <= prev) return false
        updateNativePrefs { p -> p.copy(arcadeBest = p.arcadeBest + (mode to score)) }
        return true
    }

    fun setReminder(enabled: Boolean, hour: Int = _ui.value.nativePrefs.reminderHour) {
        val safeHour = hour.coerceIn(7, 23)
        updateNativePrefs { it.copy(reminderEnabled = enabled, reminderHour = safeHour) }
        ReminderWorker.schedule(app, enabled, safeHour)
        showToast(if (enabled) "已开启每日 ${safeHour}:00 温和提醒" else "已关闭每日提醒")
    }

    private fun withVisitToday(st: AppState, now: Long): AppState {
        val day = SrsEngine.localDay(now)
        if (st.visitDays.contains(day)) return st
        return st.copy(visitDays = (st.visitDays + day).distinct().sorted().takeLast(SharedSpec.VISIT_DAYS_MAX))
    }

    fun touchTodayTask() {
        val now = System.currentTimeMillis()
        val day = SrsEngine.localDay(now)
        updateState(updateWidget = true) { st ->
            val nextMarked = st.tasks[day] != true
            val nextTasks = st.tasks + (day to nextMarked)
            val updated = st.copy(tasks = nextTasks)
            if (nextMarked) withVisitToday(updated, now) else updated
        }
    }

    /** 统一统计今天全部学习作答数（优先计入 log 当日全来源：聊天/复习/游戏/语音，兼容无 log 旧存档）。 */
    fun todayStudyBreakdown(now: Long = System.currentTimeMillis()): Triple<Int, Int, Int> {
        val st = _ui.value.state
        val day = SrsEngine.localDay(now)
        val cur = if (st.chat.day == day) st.chat.idx else 0
        val others = st.bookChats.values.sumOf { snap ->
            if (snap.chat.day == day) snap.chat.idx else 0
        }
        val chatAnswered = cur + others
        var logToday = 0
        for (elem in st.log) {
            val row = elem as? JsonArray ?: continue
            val ts = (row.getOrNull(1) as? JsonPrimitive)?.longOrNull ?: continue
            if (SrsEngine.localDay(ts) == day) logToday++
        }
        val total = maxOf(logToday, chatAnswered)
        return Triple(total, chatAnswered, (total - chatAnswered).coerceAtLeast(0))
    }

    /** 统计今天累计学习作答总条数（跨词书、跨模式不丢统计）。 */
    fun todayTotalAnswered(now: Long = System.currentTimeMillis()): Int =
        todayStudyBreakdown(now).first

    /** 全局解析单词：优先命中当前词书，其次回退全局 lookup 合成 Word，防止跨词书/生词本词汇在复习中丢失。 */
    private fun resolveGlobalWord(
        wordKey: String,
        wordsByKey: Map<String, Word>,
        lookup: Map<String, LookupEntry>,
    ): Word? {
        wordsByKey[wordKey]?.let { return it }
        val entry = lookup[wordKey] ?: lookup[wordKey.lowercase()] ?: return null
        if (entry.zh.isBlank()) return null
        return Word(
            id = wordKey,
            w = wordKey,
            ph = entry.ph,
            pos = entry.pos,
            zh = entry.zh,
            freq = 99_999,
        )
    }

    /** 今天尚未在聊天中回答过的词（避免在小游戏里提前剧透）。 */
    fun pendingChatWords(): Set<String> {
        val chat = _ui.value.state.chat
        if (chat.idx >= chat.msgs.size) return emptySet()
        return chat.msgs.drop(chat.idx).map { it.w }.toSet()
    }

    /** O(N) 零排序统计待复习数（默认全局已学词，避免换词书后旧词遗忘断链）。 */
    fun countDueWords(now: Long = System.currentTimeMillis(), scopeAll: Boolean = true): Int {
        val snap = _ui.value
        val states = snap.state.words
        val seen = HashSet<String>()
        var count = 0
        for (w in snap.words) {
            val ws = states[w.w]
            if (SrsEngine.isTouched(ws) && ws != null && ws.due <= now && seen.add(w.w)) count++
        }
        if (scopeAll) {
            for ((key, ws) in states) {
                if (seen.contains(key)) continue
                if (!SrsEngine.isTouched(ws) || ws.due > now) continue
                val entry = snap.lookup[key] ?: snap.lookup[key.lowercase()]
                if (entry != null && entry.zh.isNotBlank()) {
                    seen.add(key)
                    count++
                }
            }
        }
        return count
    }

    /** O(N) 查找最早下次到期时间（供导航角标定时刷新使用）。 */
    fun minUpcomingDue(now: Long = System.currentTimeMillis(), scopeAll: Boolean = true): Long? {
        val snap = _ui.value
        val states = snap.state.words
        var minDue = Long.MAX_VALUE
        val seen = HashSet<String>()
        for (w in snap.words) {
            seen.add(w.w)
            val ws = states[w.w]
            if (SrsEngine.isTouched(ws) && ws != null && ws.due > now && ws.due < minDue) {
                minDue = ws.due
            }
        }
        if (scopeAll) {
            for ((key, ws) in states) {
                if (seen.contains(key)) continue
                if (!SrsEngine.isTouched(ws) || ws.due <= now || ws.due >= minDue) continue
                val entry = snap.lookup[key] ?: snap.lookup[key.lowercase()]
                if (entry != null && entry.zh.isNotBlank()) minDue = ws.due
            }
        }
        return if (minDue == Long.MAX_VALUE) null else minDue
    }

    fun dueWords(now: Long = System.currentTimeMillis(), scopeAll: Boolean = true): List<Word> {
        val snap = _ui.value
        val byKey = LinkedHashMap<String, Word>()
        val activeMap = snap.words.associateBy { it.w }
        for (w in snap.words) {
            val ws = snap.state.words[w.w]
            if (SrsEngine.isTouched(ws) && ws != null && ws.due <= now) byKey[w.w] = w
        }
        if (scopeAll) {
            for ((key, ws) in snap.state.words) {
                if (byKey.containsKey(key) || !SrsEngine.isTouched(ws) || ws.due > now) continue
                resolveGlobalWord(key, activeMap, snap.lookup)?.let { byKey[key] = it }
            }
        }
        return byKey.values.sortedWith(
            compareBy<Word>({ snap.state.words[it.w]?.due ?: Long.MAX_VALUE }, { it.freq }, { it.w }),
        )
    }

    fun mistakeWords(scopeAll: Boolean = true): List<Word> {
        val snap = _ui.value
        val byKey = LinkedHashMap<String, Word>()
        val activeMap = snap.words.associateBy { it.w }
        fun accept(ws: WordState?): Boolean {
            if (ws == null || ws.wrong <= 0) return false
            val total = ws.seen + ws.wrong
            val errRate = if (total > 0) ws.wrong.toDouble() / total else 1.0
            return !(ws.box >= 4 && errRate < 0.35)
        }
        for (w in snap.words) {
            if (accept(snap.state.words[w.w])) byKey[w.w] = w
        }
        if (scopeAll) {
            for ((key, ws) in snap.state.words) {
                if (byKey.containsKey(key) || !accept(ws)) continue
                resolveGlobalWord(key, activeMap, snap.lookup)?.let { byKey[key] = it }
            }
        }
        // 与 Web 一致：按历史错误率降序 -> 错误次数降序 -> 词频升序
        return byKey.values.sortedWith(
            compareByDescending<Word> {
                val ws = snap.state.words[it.w]
                if (ws == null) 0.0 else ws.wrong.toDouble() / maxOf(1, ws.seen + ws.wrong)
            }.thenByDescending { snap.state.words[it.w]?.wrong ?: 0 }
                .thenBy { it.freq }
                .thenBy { it.w },
        )
    }

    fun recentWords(now: Long = System.currentTimeMillis(), scopeAll: Boolean = true): List<Word> {
        val snap = _ui.value
        val byKey = LinkedHashMap<String, Word>()
        val activeMap = snap.words.associateBy { it.w }
        for (w in snap.words) {
            val ws = snap.state.words[w.w]
            if (SrsEngine.isTouched(ws) && ws != null && ws.due > now) byKey[w.w] = w
        }
        if (scopeAll) {
            for ((key, ws) in snap.state.words) {
                if (byKey.containsKey(key) || !SrsEngine.isTouched(ws) || ws.due <= now) continue
                resolveGlobalWord(key, activeMap, snap.lookup)?.let { byKey[key] = it }
            }
        }
        // 与 Web 一致：先按 box 升序，再按 due 升序
        return byKey.values.sortedWith(
            compareBy<Word>({ snap.state.words[it.w]?.box ?: 0 }, { snap.state.words[it.w]?.due ?: Long.MAX_VALUE }, { it.freq }, { it.w }),
        )
    }

    fun makeChatMsg(
        word: Word,
        pool: List<Word>,
        sentences: Map<String, List<List<String>>>,
        chatExamples: Map<String, List<ChatContextExample>> = _ui.value.chatExamples,
        seed: String,
        isReview: Boolean = false,
    ): ChatMsg {
        val rng = Random(seed.hashCode())
        val zh = GameEngine.cleanZh(word.zh).ifEmpty { word.zh }
        val targetPos = word.pos.split(':').first().trimEnd('.').lowercase()

        // 在全词性池中随机采样，避免长期反复出现前 40 词
        val samePosPool = if (targetPos.isNotEmpty()) {
            pool.asSequence()
                .filter {
                    it.w != word.w &&
                        it.pos.split(':').first().trimEnd('.').lowercase() == targetPos &&
                        GameEngine.cleanZh(it.zh) != zh &&
                        it.zh.isNotBlank()
                }
                .map { GameEngine.cleanZh(it.zh) }
                .distinct()
                .toList()
        } else emptyList()

        val fallbackPool = pool.asSequence()
            .filter { it.w != word.w && GameEngine.cleanZh(it.zh) != zh && it.zh.isNotBlank() }
            .map { GameEngine.cleanZh(it.zh) }
            .distinct()
            .toList()

        val distractors = (if (samePosPool.size >= 3) samePosPool else fallbackPool)
            .shuffled(rng)
            .take(3)
        val opts = (distractors + zh).shuffled(rng)

        // 整句对为单位回退：绝不把一条英文与另一条例句的中文拼接在一起
        val chatEx = WordDetailsHelper.resolveEntryKey(chatExamples, word.w)
            ?.let { chatExamples[it]?.firstOrNull() }
        val sent = WordDetailsHelper.resolveEntryKey(sentences, word.w)
            ?.let { sentences[it]?.firstOrNull() }

        val (enLine, zhLine) = when {
            chatEx != null && chatEx.en.isNotBlank() -> chatEx.en to chatEx.zh.takeIf { it.isNotBlank() }
            sent != null && sent.getOrNull(0).orEmpty().isNotBlank() -> sent[0] to sent.getOrNull(1)?.takeIf { it.isNotBlank() }
            else -> "" to null
        }

        return ChatMsg(
            id = "${seed}:${word.w}",
            w = word.w,
            en = enLine,
            exampleZh = zhLine,
            zh = zh,
            opts = opts,
            correct = opts.indexOf(zh).coerceAtLeast(0),
            isReview = isReview,
        )
    }

    private fun ensureTodayChat(
        st: AppState,
        words: List<Word>,
        sentences: Map<String, List<List<String>>>,
        chatExamples: Map<String, List<ChatContextExample>>,
        now: Long = System.currentTimeMillis(),
        lookup: Map<String, LookupEntry> = _ui.value.lookup,
    ): AppState {
        val day = SrsEngine.localDay(now)
        if (st.chat.day == day && st.chat.msgs.isNotEmpty()) return st
        val quota = st.settings.quota.coerceIn(SharedSpec.QUOTA_MIN, SharedSpec.QUOTA_MAX)
        val newCap = st.settings.newCap.coerceIn(1, quota)
        val activeMap = words.associateBy { it.w }
        val fresh = mutableListOf<Word>()
        val freshSeen = HashSet<String>()
        // 优先从持久生词本取未学词
        for (item in st.inbox) {
            if (fresh.size >= newCap) break
            if (SrsEngine.isTouched(st.words[item.w]) || !freshSeen.add(item.w)) continue
            resolveGlobalWord(item.w, activeMap, lookup)?.let { fresh.add(it) }
        }
        for (w in words) {
            if (fresh.size >= newCap) break
            if (!SrsEngine.isTouched(st.words[w.w]) && freshSeen.add(w.w)) fresh.add(w)
        }
        val dueLimit = (quota - fresh.size).coerceAtLeast(0)
        val due = words
            .filter { w ->
                val ws = st.words[w.w]
                SrsEngine.isTouched(ws) && ws != null && ws.due <= now
            }
            .sortedBy { st.words[it.w]?.due ?: Long.MAX_VALUE }
            .take(dueLimit)
        val msgs = buildList {
            due.forEach { add(makeChatMsg(it, words, sentences, chatExamples, "$day:due", isReview = true)) }
            fresh.forEach { add(makeChatMsg(it, words, sentences, chatExamples, "$day:new", isReview = false)) }
        }
        return st.copy(chat = ChatSession(day = day, msgs = msgs, idx = 0))
    }

    fun answerCurrentChat(pick: Int, expectedMsgId: String? = null): Boolean {
        if (isStateTransitioning()) {
            showToast("正在切换或恢复存档，请稍候")
            return false
        }
        val now = System.currentTimeMillis()
        val today = SrsEngine.localDay(now)
        val snap = _ui.value
        val activeState = ensureTodayChat(snap.state, snap.words, snap.sentences, snap.chatExamples, now)
        // 若持续前台跨过零点导致词单刷新，先发布今日新词单并提示，不把昨天的点击误作用于今天第一题
        if (activeState.chat.day != snap.state.chat.day) {
            stateRepo.saveState(activeState)
            _ui.update { it.copy(state = activeState) }
            LenaWidgetProvider.requestUpdate(app, snapshot = activeState)
            showToast("已跨过零点，已为你刷新今日新词单")
            return false
        }
        val chat = activeState.chat
        val msg = chat.msgs.getOrNull(chat.idx) ?: return false
        if (expectedMsgId != null && msg.id != expectedMsgId) return false
        if (pick !in msg.opts.indices) return false
        val correct = pick == msg.correct
        val updatedMsgs = chat.msgs.toMutableList()
        updatedMsgs[chat.idx] = msg.copy(picked = pick)
        val nextIdx = chat.idx + 1
        val prevWs = activeState.words[msg.w] ?: WordState(box = 0, due = now)
        val isEarly = prevWs.due > now && (prevWs.seen > 0 || prevWs.wrong > 0)
        val nextWs = if (correct && isEarly) {
            SrsEngine.rateBox(prevWs, RecallRating.GOOD, now, early = true)
        } else {
            SrsEngine.answerBox(prevWs, correct, now)
        }
        val logEntry = buildReviewLogEntry(msg.w, prevWs, if (correct) 2 else 0, now)
        playSfx(if (correct) SfxManager.Kind.GOOD else SfxManager.Kind.BAD)
        updateState(updateWidget = true) { st ->
            val synced = ensureTodayChat(st, snap.words, snap.sentences, snap.chatExamples, now)
            val cleanedOthers = removePendingFromOtherBooks(synced.bookChats, msg.w)
            val tasks = if (nextIdx >= updatedMsgs.size) synced.tasks + (today to true) else synced.tasks
            val nextLog = (synced.log + listOf(logEntry)).let { l -> if (l.size > 5_000) l.takeLast(5_000) else l }
            withVisitToday(
                synced.copy(
                    words = synced.words + (msg.w to nextWs),
                    chat = chat.copy(msgs = updatedMsgs, idx = nextIdx),
                    bookChats = cleanedOthers,
                    gameQueue = synced.gameQueue.filterNot { it == msg.w },
                    inbox = synced.inbox.filterNot { it.w == msg.w },
                    tasks = tasks,
                    log = nextLog,
                ),
                now,
            )
        }
        return correct
    }

    fun addMoreChat(count: Int = 5): Int {
        if (isStateTransitioning()) {
            showToast("正在切换或恢复存档，请稍候")
            return 0
        }
        val now = System.currentTimeMillis()
        val snap = _ui.value
        val base = ensureTodayChat(snap.state, snap.words, snap.sentences, snap.chatExamples, now)
        val room = (MAX_CHAT_MSGS - base.chat.msgs.size).coerceAtLeast(0)
        if (room == 0) {
            showToast("今日聊天词单已达 $MAX_CHAT_MSGS 词上限")
            return 0
        }
        val existing = base.chat.msgs.map { it.w }.toMutableSet()
        val limit = count.coerceAtMost(room)
        val activeMap = snap.words.associateBy { it.w }
        val extras = mutableListOf<Word>()
        for (item in base.inbox) {
            if (extras.size >= limit) break
            if (SrsEngine.isTouched(base.words[item.w]) || !existing.add(item.w)) continue
            resolveGlobalWord(item.w, activeMap, snap.lookup)?.let { extras.add(it) }
        }
        for (w in snap.words) {
            if (extras.size >= limit) break
            if (!SrsEngine.isTouched(base.words[w.w]) && existing.add(w.w)) extras.add(w)
        }
        if (extras.isEmpty()) return 0
        val day = base.chat.day.ifEmpty { SrsEngine.localDay(now) }
        val newMsgs = extras.map { makeChatMsg(it, snap.words, snap.sentences, snap.chatExamples, "$day:more:${it.w}") }
        if (!updateState(updateWidget = true) {
                base.copy(chat = base.chat.copy(day = day, msgs = base.chat.msgs + newMsgs))
            }
        ) return 0
        return extras.size
    }

    fun addToInbox(
        wordKey: String,
        source: String = "manual",
        ctxEn: String? = null,
        ctxZh: String? = null,
    ): Boolean {
        if (isStateTransitioning()) return false
        val clean = wordKey.trim().take(80)
        if (clean.isEmpty()) return false
        val snap = _ui.value
        if (snap.state.inbox.any { it.w == clean }) return false
        val item = InboxItem(
            w = clean,
            addedAt = System.currentTimeMillis(),
            source = source,
            ctxEn = ctxEn?.trim()?.take(500)?.ifEmpty { null },
            ctxZh = ctxZh?.trim()?.take(500)?.ifEmpty { null },
        )
        return updateState { st ->
            st.copy(inbox = (st.inbox + item).takeLast(SharedSpec.INBOX_MAX))
        }
    }

    fun removeFromInbox(wordKey: String): Boolean {
        if (isStateTransitioning()) return false
        val snap = _ui.value
        if (snap.state.inbox.none { it.w == wordKey }) return false
        return updateState { st ->
            st.copy(inbox = st.inbox.filterNot { it.w == wordKey })
        }
    }

    fun enqueueWordToChat(
        word: Word,
        source: String = "read",
        ctxEn: String? = null,
        ctxZh: String? = null,
    ): Boolean = enqueueWordsToChat(listOf(word), source, ctxEn, ctxZh) > 0

    /** 单次批量加入今日聊天队列并同步持久化到生词本（跨天不丢失）。 */
    fun enqueueWordsToChat(
        wordsToAdd: List<Word>,
        source: String = "read",
        ctxEn: String? = null,
        ctxZh: String? = null,
    ): Int {
        if (wordsToAdd.isEmpty()) return 0
        if (isStateTransitioning()) {
            showToast("正在切换或恢复存档，请稍候")
            return 0
        }
        val now = System.currentTimeMillis()
        val snap = _ui.value
        val day = SrsEngine.localDay(now)
        val base = ensureTodayChat(snap.state, snap.words, snap.sentences, snap.chatExamples, now)
        val room = (MAX_CHAT_MSGS - base.chat.msgs.size).coerceAtLeast(0)
        val existing = base.chat.msgs.map { it.w }.toMutableSet()
        val freshMsgs = mutableListOf<ChatMsg>()
        val inboxExisting = base.inbox.map { it.w }.toMutableSet()
        val addedInbox = mutableListOf<InboxItem>()
        for (word in wordsToAdd) {
            if (!SrsEngine.isTouched(base.words[word.w]) && inboxExisting.add(word.w)) {
                addedInbox.add(
                    InboxItem(
                        w = word.w,
                        addedAt = now,
                        source = source,
                        ctxEn = ctxEn?.trim()?.take(500)?.ifEmpty { null },
                        ctxZh = ctxZh?.trim()?.take(500)?.ifEmpty { null },
                    ),
                )
            }
            if (freshMsgs.size >= room) continue
            if (!existing.add(word.w)) continue
            freshMsgs.add(makeChatMsg(word, snap.words, snap.sentences, snap.chatExamples, "$day:add:${word.w}"))
        }
        if (freshMsgs.isEmpty() && addedInbox.isEmpty()) return 0
        val nextInbox = if (addedInbox.isEmpty()) base.inbox else (base.inbox + addedInbox).takeLast(SharedSpec.INBOX_MAX)
        if (!updateState(updateWidget = true) {
                base.copy(
                    chat = base.chat.copy(msgs = base.chat.msgs + freshMsgs),
                    inbox = nextInbox,
                )
            }
        ) return 0
        return freshMsgs.size
    }

    fun enqueueWordToGame(
        word: Word,
        source: String = "game",
        ctxEn: String? = null,
        ctxZh: String? = null,
    ): Boolean {
        if (isStateTransitioning()) return false
        val snap = _ui.value
        val inGame = snap.state.gameQueue.contains(word.w)
        val needInbox = !SrsEngine.isTouched(snap.state.words[word.w]) && snap.state.inbox.none { it.w == word.w }
        if (inGame && !needInbox) return false
        val now = System.currentTimeMillis()
        updateState { st ->
            val nextInbox = if (needInbox) {
                (st.inbox + InboxItem(
                    w = word.w,
                    addedAt = now,
                    source = source,
                    ctxEn = ctxEn?.trim()?.take(500)?.ifEmpty { null },
                    ctxZh = ctxZh?.trim()?.take(500)?.ifEmpty { null },
                )).takeLast(SharedSpec.INBOX_MAX)
            } else st.inbox
            val nextQueue = if (inGame) st.gameQueue else (st.gameQueue + word.w).takeLast(200)
            st.copy(gameQueue = nextQueue, inbox = nextInbox)
        }
        return !inGame
    }

    private fun buildReviewLogEntry(word: String, prev: WordState, ratingCode: Int, now: Long): JsonArray {
        val prevLast = prev.last
        val intervalDays = if (prevLast != null && prevLast > 0L && now >= prevLast) {
            (kotlin.math.round(((now - prevLast).toDouble() / SrsEngine.DAY_MS) * 10.0) / 10.0).coerceIn(0.0, 3650.0)
        } else 0.0
        return JsonArray(
            listOf(
                JsonPrimitive(word),
                JsonPrimitive(now),
                JsonPrimitive(ratingCode),
                JsonPrimitive(intervalDays),
            ),
        )
    }

    fun rateWord(word: String, rating: RecallRating, softLapse: Boolean = false): WordState {
        val now = System.currentTimeMillis()
        val prev = _ui.value.state.words[word] ?: WordState(box = 0, due = now)
        if (isStateTransitioning()) {
            showToast("正在切换或恢复存档，请稍候")
            return prev
        }
        val next = SrsEngine.rateBox(prev, rating, now, softLapse = softLapse)
        val ratingCode = when (rating) {
            RecallRating.AGAIN -> 0
            RecallRating.HARD -> 1
            RecallRating.GOOD -> 2
            RecallRating.EASY -> 3
        }
        val logEntry = buildReviewLogEntry(word, prev, ratingCode, now)
        updateState(updateWidget = true) { st ->
            val trimmedChat = removePendingFromChat(st.chat, word)
            val trimmedOtherBooks = removePendingFromOtherBooks(st.bookChats, word)
            val nextLog = (st.log + listOf(logEntry)).let { l -> if (l.size > 5_000) l.takeLast(5_000) else l }
            withVisitToday(
                st.copy(
                    words = st.words + (word to next),
                    chat = trimmedChat,
                    bookChats = trimmedOtherBooks,
                    gameQueue = st.gameQueue.filterNot { it == word },
                    inbox = st.inbox.filterNot { it.w == word },
                    log = nextLog,
                ),
                now,
            )
        }
        return next
    }

    /** 完整撤销复习评分：同时还原 WordState、chat、bookChats、gameQueue 与作答日志 log。 */
    fun restoreWordSnapshot(
        word: String,
        prevWord: WordState?,
        prevChat: ChatSession,
        prevGameQueue: List<String>,
        prevBookChats: Map<String, BookChatSnapshot> = _ui.value.state.bookChats,
        prevLog: List<JsonElement>? = null,
    ) {
        updateState(updateWidget = true) { st ->
            val nextWords = if (prevWord != null) st.words + (word to prevWord) else st.words - word
            st.copy(
                words = nextWords,
                chat = prevChat,
                bookChats = prevBookChats,
                gameQueue = prevGameQueue,
                log = prevLog ?: st.log,
            )
        }
    }

    private fun removePendingFromChat(chat: ChatSession, word: String): ChatSession {
        if (chat.idx >= chat.msgs.size) return chat
        val kept = chat.msgs.filterIndexed { i, m -> i < chat.idx || m.w != word }
        return chat.copy(msgs = kept)
    }

    private fun removePendingFromOtherBooks(
        bookChats: Map<String, BookChatSnapshot>,
        word: String,
    ): Map<String, BookChatSnapshot> {
        if (bookChats.isEmpty()) return bookChats
        return bookChats.mapValues { (_, snap) ->
            val trimmed = removePendingFromChat(snap.chat, word)
            if (trimmed === snap.chat) snap else snap.copy(chat = trimmed)
        }
    }

    fun markDailyWordleDone(key: String) {
        if (isStateTransitioning()) return
        val cleanKey = key.replace(TITLE_CTRL_BIDI_RE, "").trim().take(48)
        if (cleanKey.isEmpty()) return
        val nextKeys = (_ui.value.dailyWordle.completedKeys + cleanKey).toList().takeLast(400).toSet()
        val next = DailyWordleRecord(nextKeys)
        stateRepo.saveDailyWordle(next)
        _ui.update { it.copy(dailyWordle = next) }
    }

    fun selectBook(bookId: String) {
        if (bookId !in BOOK_IDS) return
        if (bookId == _ui.value.state.settings.book && pendingBookTarget == null) return
        if (bookId == _ui.value.state.settings.book && pendingBookTarget != null) {
            // 用户快速 A -> B -> A，取消进行中的 B 切换任务并回到 A
            bookSwitchSeq.incrementAndGet()
            bookSwitchJob?.cancel()
            pendingBookTarget = null
            _ui.update { it.copy(bookSwitching = false) }
            return
        }
        pendingBookTarget = bookId
        val seq = bookSwitchSeq.incrementAndGet()
        bookSwitchJob?.cancel()
        storyLoadJob?.cancel()
        _ui.update { it.copy(bookSwitching = true) }
        bookSwitchJob = viewModelScope.launch {
            stateTransitionLock.withLock {
                _ui.update { it.copy(stateTransitionBusy = true) }
                try {
                    runCatching {
                        val words = dataRepo.wordsForBook(bookId)
                        val sentences = dataRepo.loadSentences(bookId)
                        val chatEx = dataRepo.loadChatExamples(bookId)
                        if (bookSwitchSeq.get() != seq) return@runCatching
                        val day = SrsEngine.localDay()
                        val curState = _ui.value.state
                        val actualPrevBook = curState.settings.book
                        val savedChats = curState.bookChats.toMutableMap()
                        if (curState.chat.day == day && actualPrevBook != bookId) {
                            savedChats[actualPrevBook] = BookChatSnapshot(curState.chat, curState.storySeen)
                        }
                        val restored = savedChats.remove(bookId)
                        val switched = curState.copy(
                            settings = curState.settings.copy(book = bookId),
                            bookChats = savedChats,
                            chat = if (restored?.chat?.day == day) restored.chat else ChatSession(),
                            storySeen = if (restored?.chat?.day == day) restored.storySeen else 0,
                        )
                        val nextState = ensureTodayChat(switched, words, sentences, chatEx)
                        stateRepo.saveState(nextState)
                        pendingBookTarget = null
                        _ui.update {
                            it.copy(
                                state = nextState,
                                words = words,
                                targets = words.map { w -> w.id }.toSet(),
                                sentences = sentences,
                                chatExamples = chatEx,
                                story = null,
                                storyError = null,
                                bookSwitching = false,
                            )
                        }
                        LenaWidgetProvider.requestUpdate(app, snapshot = nextState)
                        ensureStoryLoaded(forceRetry = true)
                    }.onFailure { err ->
                        if (err is kotlinx.coroutines.CancellationException) throw err
                        if (bookSwitchSeq.get() == seq) {
                            pendingBookTarget = null
                            _ui.update { it.copy(bookSwitching = false) }
                            showToast("切换词书失败：${safeUserError(err, "请稍后重试")}")
                        }
                    }
                } finally {
                    _ui.update { it.copy(stateTransitionBusy = false) }
                }
            }
        }
    }

    fun updateSettings(transform: (Settings) -> Settings) {
        updateState(updateWidget = true) { st ->
            val next = transform(st.settings)
            val quota = next.quota.coerceIn(5, 30)
            val newCap = next.newCap.coerceIn(1, quota)
            val rate = next.speechRate.coerceIn(MIN_SPEECH_RATE, MAX_SPEECH_RATE)
            st.copy(settings = next.copy(quota = quota, newCap = newCap, speechRate = rate))
        }
    }

    fun addGoal(name: String, dateIso: String) {
        val clean = name.replace(TITLE_CTRL_BIDI_RE, " ").trim().replace(WS_COLLAPSE_RE, " ").take(80)
        val cleanDate = dateIso.trim().take(10)
        if (clean.isEmpty() || !ISO_DAY_RE.matches(cleanDate)) return
        if (_ui.value.state.goals.size >= 50) {
            showToast("目标提醒已达 50 个上限，请先删除旧目标")
            return
        }
        val goal = Goal(id = "g_${System.currentTimeMillis()}", name = clean, date = cleanDate)
        updateState { st -> st.copy(goals = st.goals + goal) }
    }

    fun restoreGoal(goal: Goal) {
        updateState { st ->
            if (st.goals.any { it.id == goal.id }) st
            else st.copy(goals = (st.goals + goal).take(50))
        }
    }

    fun deleteGoal(id: String): Goal? {
        val target = _ui.value.state.goals.firstOrNull { it.id == id } ?: return null
        updateState { st -> st.copy(goals = st.goals.filterNot { it.id == id }) }
        return target
    }

    fun saveReaderPosition(
        id: String,
        source: String,
        title: String,
        paraIndex: Int,
        scrollOffset: Int,
        totalParas: Int,
    ) {
        val safePara = paraIndex.coerceAtLeast(0)
        val completed = totalParas > 0 && safePara >= (totalParas - 2).coerceAtLeast(0)
        val prevPos = _ui.value.nativePrefs.readerPositions[id]
        val nextPos = ReaderPos(
            paraIndex = safePara,
            scrollOffset = scrollOffset.coerceAtLeast(0),
            totalParas = totalParas.coerceAtLeast(0),
            completed = completed || (prevPos?.completed == true),
        )
        updateNativePrefs { np ->
            np.copy(
                readerLastId = id,
                readerLastSource = source,
                readerLastTitle = title,
                readerPositions = np.readerPositions + (id to nextPos),
            )
        }
        // 自导入私有文章仅保存在本机 nativePrefs，不写入可云同步的 state.reads，避免私密文档 ID 泄漏
        val isPrivateImported = source == "imported" || id.startsWith("user_") || id.startsWith("own")
        if (!isPrivateImported && !_ui.value.state.reads.containsKey(id)) {
            updateState { st -> st.copy(reads = st.reads + (id to 1)) }
        }
    }

    private fun pruneWordContextsBySourceIds(
        contexts: Map<String, List<SavedWordContext>>,
        removedIds: Set<String>,
    ): Map<String, List<SavedWordContext>> {
        if (removedIds.isEmpty() || contexts.isEmpty()) return contexts
        var changed = false
        val next = LinkedHashMap<String, List<SavedWordContext>>(contexts.size)
        for ((word, list) in contexts) {
            val filtered = list.filterNot { it.sourceId in removedIds }
            if (filtered.size != list.size) changed = true
            if (filtered.isNotEmpty()) next[word] = filtered
        }
        return if (changed) next else contexts
    }

    private fun buildOnlineZhHints(): List<OnlineZhHint> {
        val seen = HashSet<String>()
        val out = mutableListOf<OnlineZhHint>()
        val gidRegex = Regex("gutenberg\\.org/ebooks/(\\d+)")
        for (a in _ui.value.articlesIndex) {
            val en = a.bookTitle.ifBlank { a.title }.trim()
            val zh = a.bookTitleZh.trim()
            if (en.isEmpty() || zh.isEmpty() || !seen.add(en)) continue
            val gid = gidRegex.find(a.url)?.groupValues?.getOrNull(1)
            out.add(OnlineZhHint(titleEn = en, titleZh = zh, author = a.author, gutenbergId = gid))
        }
        return out
    }

    /** 在线公版书库中英双语检索（Gutenberg / Wikisource），严格遵守离线隐私开关与公版白名单。 */
    suspend fun searchOnlineNovels(source: OnlineNovelSource, query: String): Result<List<OnlineNovelItem>> = runCatching {
        if (_ui.value.nativePrefs.strictOfflineVoice) {
            throw IllegalStateException("已开启离线隐私模式，禁止联网检索在线书库")
        }
        OnlineNovelRepository.search(source, query, buildOnlineZhHints())
    }.fold(
        onSuccess = { Result.success(it) },
        onFailure = { err ->
            if (err is CancellationException) throw err
            Result.failure(IllegalStateException(safeUserError(err, "在线检索失败，请检查网络连接")))
        },
    )

    /** 加载指定在线公版书目的章节目录（Gutenberg 自动分章；Wikisource 分页枚举全部章节）。 */
    suspend fun fetchOnlineBookChapters(item: OnlineNovelItem): Result<OnlineBookDirectory> = runCatching {
        if (_ui.value.nativePrefs.strictOfflineVoice) {
            throw IllegalStateException("已开启离线隐私模式，禁止联网加载在线书目目录")
        }
        OnlineNovelRepository.fetchBookChapters(item)
    }.fold(
        onSuccess = { Result.success(it) },
        onFailure = { err ->
            if (err is CancellationException) throw err
            Result.failure(IllegalStateException(safeUserError(err, "加载书目章节目录失败，请稍后重试")))
        },
    )

    /** 拉取在线公版小说指定章节并收入本地自导入书架（支持离线反复阅读与按需 BYOK 双语翻译）。 */
    suspend fun pullOnlineBookChapter(item: OnlineNovelItem, entry: OnlineBookChapterEntry): Result<ImportedArticle> = runCatching {
        if (_ui.value.nativePrefs.strictOfflineVoice) {
            throw IllegalStateException("已开启离线隐私模式，禁止联网拉取在线小说")
        }
        val chapter = OnlineNovelRepository.fetchChapterContent(item, entry)
        val rawBody = chapter.paragraphs.joinToString("\n\n")
        val saved = withContext(Dispatchers.Main) {
            importUserArticle(title = chapter.title, rawBody = rawBody, openReaderTab = false)
        } ?: error("未能保存到本机书架，请检查存储空间")
        saved
    }.fold(
        onSuccess = { Result.success(it) },
        onFailure = { err ->
            if (err is CancellationException) throw err
            Result.failure(IllegalStateException(safeUserError(err, "拉取在线章节失败，请稍后重试")))
        },
    )

    /** 拉取在线公版小说首章并收入本地自导入书架（兼容直接拉取入口）。 */
    suspend fun pullOnlineNovel(item: OnlineNovelItem): Result<ImportedArticle> = runCatching {
        if (_ui.value.nativePrefs.strictOfflineVoice) {
            throw IllegalStateException("已开启离线隐私模式，禁止联网拉取在线小说")
        }
        val chapter = OnlineNovelRepository.fetchChapter(item)
        val rawBody = chapter.paragraphs.joinToString("\n\n")
        val saved = withContext(Dispatchers.Main) {
            importUserArticle(title = chapter.title, rawBody = rawBody, openReaderTab = false)
        } ?: error("未能保存到本机书架，请检查存储空间")
        saved
    }.fold(
        onSuccess = { Result.success(it) },
        onFailure = { err ->
            if (err is CancellationException) throw err
            Result.failure(IllegalStateException(safeUserError(err, "拉取在线章节失败，请稍后重试")))
        },
    )

    private fun ensureVoiceSessionActive(opGen: Long) {
        if (voiceSessionGen.get() != opGen || _ui.value.nativePrefs.strictOfflineVoice) {
            throw IllegalStateException("语音接口配置或隐私模式已变更，翻译已中止")
        }
    }

    /** 复用用户自配 BYOK 对话接口，按需逐段生成自然中文双语对照（零内置密钥，严格遵守离线隐私模式）。 */
    suspend fun translateArticleParagraphs(
        articleId: String,
        paragraphs: List<String>,
        onProgress: (Int, Int) -> Unit,
    ): Result<List<String>> = runCatching {
        if (_ui.value.nativePrefs.strictOfflineVoice) {
            throw IllegalStateException("已开启离线隐私模式，禁止连接外部 AI 翻译接口")
        }
        val opGen = voiceSessionGen.get()
        val startWorkspaceGen = workspaceGen.get()
        val client = voiceClient
            ?: throw IllegalStateException("请先在「聊天 → 英语口语 → 设置」中配置你的 OpenAI 兼容接口")
        if (paragraphs.isEmpty()) return@runCatching emptyList()
        val myJob = coroutineContext[Job]
        if (myJob != null) activeVoiceJobs.add(myJob)
        try {
            val batchSize = 5
            val maxBatchChars = 4500
            val total = paragraphs.size
            val paraParts = Array(total) { mutableListOf<String>() }
            val paraRemaining = IntArray(total)
            val chunks = mutableListOf<Pair<Int, String>>()
            for (i in paragraphs.indices) {
                val pieces = OnlineNovelRepository.splitParagraphForTranslation(paragraphs[i], 1500)
                paraRemaining[i] = pieces.size
                for (piece in pieces) {
                    chunks.add(i to piece)
                }
            }
            var completedParas = paraRemaining.count { it == 0 }
            val sysPrompt =
                "You are a literary English-to-Simplified-Chinese translator. Translate each numbered English paragraph faithfully and naturally into Simplified Chinese. Preserve every marker [[[0]]], [[[1]]], ... exactly in order, with no extra commentary."

            var cursor = 0
            while (cursor < chunks.size) {
                ensureVoiceSessionActive(opGen)
                val batch = mutableListOf<Pair<Int, String>>()
                var batchChars = 0
                while (cursor < chunks.size && batch.size < batchSize) {
                    val next = chunks[cursor]
                    if (batch.isNotEmpty() && batchChars + next.second.length > maxBatchChars) break
                    batch.add(next)
                    batchChars += next.second.length
                    cursor++
                }
                val prompt = batch.mapIndexed { idx, (_, text) -> "[[[$idx]]] $text" }.joinToString("\n\n")
                val reply = client.chat(
                    listOf(
                        VoiceChatMessage("system", sysPrompt),
                        VoiceChatMessage("user", prompt),
                    ),
                )
                ensureVoiceSessionActive(opGen)
                val parsed = if (reply.truncated) null else OnlineNovelRepository.parseNumberedTranslationBatch(reply.text, batch.size)
                if (parsed != null) {
                    for (i in parsed.indices) {
                        val pIdx = batch[i].first
                        paraParts[pIdx].add(parsed[i])
                        if (--paraRemaining[pIdx] == 0) completedParas++
                    }
                } else {
                    for (i in batch.indices) {
                        ensureVoiceSessionActive(opGen)
                        val single = client.chat(
                            listOf(
                                VoiceChatMessage("system", "Translate the English paragraph into natural Simplified Chinese. Output only the Chinese translation."),
                                VoiceChatMessage("user", batch[i].second),
                            ),
                        )
                        ensureVoiceSessionActive(opGen)
                        if (single.truncated) {
                            throw IllegalStateException("模型输出达到长度上限，译文被截断，请更换输出上限更高的模型后重试")
                        }
                        val pIdx = batch[i].first
                        paraParts[pIdx].add(single.text.trim())
                        if (--paraRemaining[pIdx] == 0) completedParas++
                    }
                }
                onProgress(minOf(total, completedParas), total)
            }
            ensureVoiceSessionActive(opGen)
            val result = paraParts.map { parts ->
                val joined = parts.joinToString("")
                if (joined.length > 4000) {
                    throw IllegalStateException("单段译文超过 4000 字持久化上限，请将长段拆分后再翻译")
                }
                joined
            }

            // 在 importedArticlesMutex 串行事务内复核未处于存档切换态、存档代际未变且正文未被替换，落盘与内存更新受 NonCancellable 保护
            importedArticlesMutex.withLock {
                ensureVoiceSessionActive(opGen)
                if (isStateTransitioning() || workspaceGen.get() != startWorkspaceGen) {
                    throw IllegalStateException("存档已切换或恢复，译文写回已中止")
                }
                val curImports = _ui.value.importedArticles
                val matched = curImports.firstOrNull { it.id == articleId }
                if (matched != null && matched.paragraphs == paragraphs) {
                    val updated = curImports.map { imp ->
                        if (imp.id == articleId) imp.copy(paragraphsZh = result) else imp
                    }
                    withContext(NonCancellable) {
                        withContext(Dispatchers.IO) {
                            stateRepo.saveImportedArticlesSync(updated).getOrThrow()
                        }
                        _ui.update { it.copy(importedArticles = updated) }
                    }
                }
            }
            result
        } finally {
            if (myJob != null) activeVoiceJobs.remove(myJob)
        }
    }.fold(
        onSuccess = { Result.success(it) },
        onFailure = { err ->
            if (err is CancellationException) throw err
            Result.failure(IllegalStateException(safeUserError(err, "AI 双语翻译失败，请检查语音供应商配置")))
        },
    )

    fun deleteImportedArticle(id: String) {
        if (isStateTransitioning()) {
            showToast("正在切换或恢复存档，请稍候")
            return
        }
        viewModelScope.launch {
            importedArticlesMutex.withLock {
                if (isStateTransitioning()) {
                    showToast("正在切换或恢复存档，请稍候")
                    return@withLock
                }
                val next = _ui.value.importedArticles.filterNot { it.id == id }
                val saveRes = withContext(NonCancellable) {
                    val res = withContext(Dispatchers.IO) {
                        stateRepo.saveImportedArticlesSync(next)
                    }
                    if (res.isSuccess) {
                        val np = _ui.value.nativePrefs
                        val cleanedPrefs = if (np.readerLastId == id || np.readerPositions.containsKey(id)) {
                            np.copy(
                                readerLastId = if (np.readerLastId == id) "" else np.readerLastId,
                                readerLastSource = if (np.readerLastId == id) "" else np.readerLastSource,
                                readerLastTitle = if (np.readerLastId == id) "" else np.readerLastTitle,
                                readerPositions = np.readerPositions - id,
                            )
                        } else np
                        if (cleanedPrefs != np) stateRepo.saveNativePrefs(cleanedPrefs)
                        val curState = _ui.value.state
                        val cleanedState = if (curState.reads.containsKey(id)) {
                            curState.copy(reads = curState.reads - id).also { stateRepo.saveState(it) }
                        } else curState
                        val curContexts = _ui.value.wordContexts
                        val cleanedContexts = pruneWordContextsBySourceIds(curContexts, setOf(id))
                        if (cleanedContexts !== curContexts) stateRepo.saveWordContexts(cleanedContexts)
                        _ui.update {
                            it.copy(
                                importedArticles = next,
                                nativePrefs = cleanedPrefs,
                                state = cleanedState,
                                wordContexts = cleanedContexts,
                            )
                        }
                    }
                    res
                }
                if (saveRes.isFailure) {
                    showToast("删除文章失败，请稍后重试")
                    return@withLock
                }
                showToast("已删除自导入文章")
            }
        }
    }

    private fun buildImportedArticle(title: String, rawBody: String): Pair<ImportedArticle, String>? {
        val normalized = rawBody.replace("\r\n", "\n").trim()
        if (normalized.isEmpty()) return null
        val truncatedByChars = normalized.length > MAX_IMPORT_CHARS
        val clipped = if (truncatedByChars) normalized.take(MAX_IMPORT_CHARS) else normalized

        val rawParas = clipped
            .split(PARA_SPLIT_RE)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .ifEmpty {
                clipped.lines().map { it.trim() }.filter { it.isNotEmpty() }
            }
        if (rawParas.isEmpty()) return null

        // 避免单段过长导致渲染卡顿：先按句拆，无句号的超长文本再按 2400 字硬分块
        val splitParas = mutableListOf<String>()
        for (p in rawParas) {
            if (p.length <= 3000) {
                splitParas.add(p)
            } else {
                val sents = GalgameEngine.splitEnSentences(p).flatMap { s ->
                    if (s.length <= 2400) listOf(s) else s.chunked(2400)
                }
                val sb = StringBuilder()
                for (s in sents) {
                    if (sb.isNotEmpty() && sb.length + s.length > 2400) {
                        splitParas.add(sb.toString().trim())
                        sb.setLength(0)
                    }
                    if (sb.isNotEmpty()) sb.append(' ')
                    sb.append(s)
                }
                if (sb.isNotEmpty()) splitParas.add(sb.toString().trim())
            }
        }
        val truncatedByParas = splitParas.size > 400
        val finalParas = splitParas.take(400)
        val cleanTitle = title.trim().ifEmpty {
            finalParas.first().take(32).trimEnd('.', ',', ';', ' ')
        }
        val article = ImportedArticle(
            id = "user_${System.currentTimeMillis()}_${Random.nextInt(1000, 9999)}",
            title = cleanTitle,
            createdAt = System.currentTimeMillis(),
            paragraphs = finalParas,
        )
        val note = when {
            truncatedByChars || truncatedByParas -> "已导入《$cleanTitle》（超出上限部分已截断，保留 ${finalParas.size} 段）"
            else -> "已导入《$cleanTitle》（${finalParas.size} 段）"
        }
        return article to note
    }

    fun prepareShareImport(title: String, rawBody: String, onPersisted: ((Boolean) -> Unit)? = null) {
        val cleanBody = rawBody.replace(CTRL_BIDI_RE, "").trim().take(60_000)
        if (cleanBody.isEmpty()) {
            onPersisted?.invoke(false)
            return
        }
        val cleanTitle = title.replace(TITLE_CTRL_BIDI_RE, " ").trim().replace(WS_COLLAPSE_RE, " ").take(80)
        val pending = PendingShareImport(title = cleanTitle, rawBody = cleanBody)
        val seq = stateRepo.nextPendingShareSeq()
        pendingShareTouched.set(true)
        _ui.update { it.copy(pendingShareImport = pending) }
        viewModelScope.launch(Dispatchers.IO) {
            val res = stateRepo.savePendingShareSync(pending.id, cleanTitle, cleanBody, seq)
            val persisted = res.getOrDefault(false)
            if (res.isFailure) {
                showToast("分享草稿暂存失败，请尽快确认导入")
            }
            withContext(Dispatchers.Main) {
                onPersisted?.invoke(persisted)
            }
        }
    }

    fun dismissShareImport() {
        val pendingId = _ui.value.pendingShareImport?.id
        pendingShareTouched.set(true)
        stateRepo.clearPendingShare(expectedId = pendingId)
        _ui.update { it.copy(pendingShareImport = null) }
    }

    fun confirmShareImport() {
        val pending = _ui.value.pendingShareImport ?: return
        pendingShareTouched.set(true)
        viewModelScope.launch {
            val wasBooted = synchronized(shareLock) { bootFinished }
            val imported = importUserArticle(
                title = pending.title,
                rawBody = pending.rawBody,
                openReaderTab = true,
                pendingShareId = pending.id,
            )
            if (imported != null) {
                stateRepo.clearPendingShare(expectedId = pending.id)
                _ui.update { cur ->
                    if (cur.pendingShareImport?.id == pending.id) cur.copy(pendingShareImport = null) else cur
                }
            } else if (!wasBooted) {
                // 冷启动尚未结束：已带 shareId 排入 pendingColdShares，保留磁盘草稿直至 boot() 真正持久化文章后再清除
                _ui.update { cur ->
                    if (cur.pendingShareImport?.id == pending.id) cur.copy(pendingShareImport = null) else cur
                }
            }
        }
    }

    suspend fun importUserArticle(
        title: String,
        rawBody: String,
        openReaderTab: Boolean = false,
        pendingShareId: String? = null,
    ): ImportedArticle? {
        synchronized(shareLock) {
            if (!bootFinished) {
                pendingColdShares.add(ColdShareItem(pendingShareId, title, rawBody, openReaderTab))
                return null
            }
        }
        return importedArticlesMutex.withLock {
            if (isStateTransitioning()) {
                showToast("正在切换或恢复存档，请稍候")
                return@withLock null
            }
            val built = buildImportedArticle(title, rawBody)
            if (built == null) {
                showToast("文本内容为空，未导入")
                return@withLock null
            }
            val (article, msg) = built
            val newHash = importedArticleContentHash(article.title, article.paragraphs)
            val curList = _ui.value.importedArticles
            val duplicate = curList.firstOrNull { importedArticleContentHash(it.title, it.paragraphs) == newHash }
            if (duplicate != null) {
                if (openReaderTab) {
                    _ui.update { it.copy(pendingOpenTab = MainTab.READ, pendingOpenArticleId = duplicate.id) }
                }
                showToast("《${duplicate.title}》已导入过，无需重复导入")
                return@withLock duplicate
            }
            val combined = listOf(article) + curList
            val next = combined.take(MAX_IMPORT_ARTICLES)
            val evictedIds = combined.drop(MAX_IMPORT_ARTICLES).mapTo(HashSet()) { it.id }
            val droppedOld = evictedIds.isNotEmpty()
            val saveRes = withContext(NonCancellable) {
                val res = withContext(Dispatchers.IO) {
                    stateRepo.saveImportedArticlesSync(next)
                }
                if (res.isSuccess) {
                    val curContexts = _ui.value.wordContexts
                    val cleanedContexts = pruneWordContextsBySourceIds(curContexts, evictedIds)
                    if (cleanedContexts !== curContexts) stateRepo.saveWordContexts(cleanedContexts)
                    val np = _ui.value.nativePrefs
                    val cleanedPrefs = if (evictedIds.any { it == np.readerLastId || np.readerPositions.containsKey(it) }) {
                        np.copy(
                            readerLastId = if (np.readerLastId in evictedIds) "" else np.readerLastId,
                            readerLastSource = if (np.readerLastId in evictedIds) "" else np.readerLastSource,
                            readerLastTitle = if (np.readerLastId in evictedIds) "" else np.readerLastTitle,
                            readerPositions = np.readerPositions - evictedIds,
                        ).also { stateRepo.saveNativePrefs(it) }
                    } else np
                    val curState = _ui.value.state
                    val cleanedState = if (evictedIds.any { curState.reads.containsKey(it) }) {
                        curState.copy(reads = curState.reads - evictedIds).also { stateRepo.saveState(it) }
                    } else curState
                    _ui.update {
                        it.copy(
                            importedArticles = next,
                            nativePrefs = cleanedPrefs,
                            state = cleanedState,
                            wordContexts = cleanedContexts,
                            pendingOpenTab = if (openReaderTab) MainTab.READ else it.pendingOpenTab,
                            pendingOpenArticleId = if (openReaderTab) article.id else it.pendingOpenArticleId,
                        )
                    }
                }
                res
            }
            if (saveRes.isFailure) {
                showToast(saveRes.exceptionOrNull()?.message ?: "自导入文章总容量已达上限或磁盘写入失败，请稍后重试")
                return@withLock null
            }
            showToast(if (droppedOld) "$msg（已达 $MAX_IMPORT_ARTICLES 篇上限，最旧 1 篇已自动移除）" else msg)
            article
        }
    }


    fun saveStoryBeat(book: String, path: List<Int>, beatIdx: Int) {
        val key = "gal:$book:${path.joinToString(".")}"
        updateState { st -> st.copy(reads = st.reads + (key to beatIdx)) }
    }

    /** 剧情任务簿语境拼写判分：走统一 rateWord，并按 Web `[wordId, attempts, correct]` 协议增量写入 campaign.journal。 */
    fun submitJournalAnswer(word: String, input: String): Boolean? {
        if (isStateTransitioning()) {
            showToast("正在切换或恢复存档，请稍候")
            return null
        }
        val ok = GalgameEngine.journalScore(word, input) ?: return null
        val cleanWord = word.trim().take(64)
        if (cleanWord.isEmpty()) return null
        rateWord(cleanWord, if (ok) RecallRating.GOOD else RecallRating.AGAIN, softLapse = true)
        playSfx(if (ok) SfxManager.Kind.GOOD else SfxManager.Kind.BAD)
        val camp = _ui.value.campaign
        val existingIdx = camp.journal.indexOfFirst { it.firstOrNull()?.content.equals(cleanWord, ignoreCase = true) }
        val nextJournal = camp.journal.toMutableList()
        if (existingIdx >= 0) {
            val prev = nextJournal[existingIdx]
            val prevAttempts = (prev.getOrNull(1)?.longOrNull ?: 0L).coerceIn(0L, 1_000_000L)
            val prevCorrect = (prev.getOrNull(2)?.longOrNull ?: 0L).coerceIn(0L, prevAttempts)
            val nextAttempts = (prevAttempts + 1L).coerceAtMost(1_000_000L)
            val nextCorrect = (prevCorrect + if (ok) 1L else 0L).coerceAtMost(nextAttempts)
            nextJournal[existingIdx] = listOf(
                JsonPrimitive(cleanWord),
                JsonPrimitive(nextAttempts),
                JsonPrimitive(nextCorrect),
            )
        } else {
            if (nextJournal.size >= MAX_JOURNAL_ROWS) {
                nextJournal.removeAt(0)
            }
            nextJournal.add(
                listOf(
                    JsonPrimitive(cleanWord),
                    JsonPrimitive(1L),
                    JsonPrimitive(if (ok) 1L else 0L),
                ),
            )
        }
        val nextCamp = camp.copy(journal = nextJournal)
        stateRepo.saveCampaign(nextCamp)
        _ui.update { it.copy(campaign = nextCamp) }
        return ok
    }

    /** 持久化《雨夜来信》番外进度到 state.story（对齐 Web 规范 `{ scene, page, decisions, endings }`）。 */
    fun saveStoryLettersProgress(
        sceneId: String,
        lineIdx: Int,
        decisions: List<String>,
        endings: Set<String> = emptySet(),
    ) {
        val payload = JsonObject(
            mapOf(
                "scene" to JsonPrimitive(sceneId),
                "page" to JsonPrimitive(lineIdx.coerceAtLeast(0)),
                "decisions" to JsonArray(decisions.take(32).map { JsonPrimitive(it) }),
                "endings" to JsonArray(endings.take(16).map { JsonPrimitive(it) }),
            ),
        )
        updateState { st -> st.copy(story = payload) }
    }

    fun chooseStoryBranch(book: String, choiceIndex: Int) {
        if (isStateTransitioning()) {
            showToast("正在切换或恢复存档，请稍候")
            return
        }
        val camp = _ui.value.campaign
        val current = camp.books[book] ?: BookRouteSave()
        val maxBranchesByDepth = intArrayOf(1, 4, 2, 1, 3)
        val depth = current.path.size
        if (depth >= maxBranchesByDepth.size) return
        if (choiceIndex !in 0 until maxBranchesByDepth[depth]) return
        val nextPath = current.path + choiceIndex
        val nextCompleted = if (nextPath.size >= 5 && !current.completed.contains(nextPath)) {
            current.completed + listOf(nextPath)
        } else current.completed
        // 仅记录真正存在多个选项的分叉节点（depth 1/2/4）
        val isRealFork = maxBranchesByDepth[depth] > 1
        val nextForks = if (isRealFork && !current.forks.contains(current.path)) {
            current.forks + listOf(current.path)
        } else current.forks
        val nextSave = current.copy(path = nextPath, forks = nextForks, completed = nextCompleted)
        val nextCamp = camp.copy(books = camp.books + (book to nextSave))
        stateRepo.saveCampaign(nextCamp)
        _ui.update { it.copy(campaign = nextCamp) }
    }

    fun rewindStory(book: String, targetPath: List<Int>) {
        if (isStateTransitioning()) {
            showToast("正在切换或恢复存档，请稍候")
            return
        }
        if (book !in BOOK_IDS) return
        val safePath = StateRepository.sanitizePath(targetPath)
        val camp = _ui.value.campaign
        val current = camp.books[book] ?: BookRouteSave()
        val nextCamp = camp.copy(books = camp.books + (book to current.copy(path = safePath)))
        stateRepo.saveCampaign(nextCamp)
        val readKey = "gal:$book:${safePath.joinToString(".")}"
        updateState { st -> st.copy(reads = st.reads - readKey) }
        _ui.update { it.copy(campaign = nextCamp) }
    }

    fun exportBackupJson(includePrivateImports: Boolean = true): String {
        val snap = _ui.value
        return stateRepo.exportBackupJson(
            state = snap.state,
            campaign = snap.campaign,
            nativePrefs = snap.nativePrefs,
            importedArticles = snap.importedArticles,
            wordContexts = snap.wordContexts,
            dailyWordle = snap.dailyWordle,
            includePrivateImports = includePrivateImports,
        )
    }

    /** 在 viewModelScope 中流式导出备份到 SAF Uri，避免配置变更/旋转中断 Activity lifecycleScope 造成文件截断。 */
    fun exportBackupToUri(
        uri: android.net.Uri,
        includePrivateImports: Boolean = true,
        onDone: (Result<Unit>) -> Unit = {},
    ) {
        if (_ui.value.loading || isStateTransitioning()) {
            val err = IllegalStateException("数据尚未加载完成或正在切换存档，请稍后再导出")
            showToast(err.message ?: "请稍后再导出")
            onDone(Result.failure(err))
            return
        }
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val payload = exportBackupJson(includePrivateImports = includePrivateImports)
                    app.contentResolver.openOutputStream(uri)?.use { out ->
                        java.io.BufferedWriter(java.io.OutputStreamWriter(out, Charsets.UTF_8), 32 * 1024).use { writer ->
                            writer.write(payload)
                            writer.flush()
                        }
                    } ?: error("无法写入目标文件")
                }
            }
            res.onSuccess {
                showToast("备份已导出成功")
            }.onFailure { err ->
                if (err is CancellationException) throw err
                showToast("导出失败：${safeUserError(err, "写入目标文件失败")}")
            }
            onDone(res)
        }
    }

    /** 第一步：在后台单次解析并校验 JSON 结构、生成预览摘要，缓存解析结果避免二次 6 MB 解析。 */
    fun prepareBackupImport(raw: String) {
        val seq = backupPreviewSeq.incrementAndGet()
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) { stateRepo.inspectAndParseBackup(raw, _ui.value.campaign) }
            if (backupPreviewSeq.get() != seq) return@launch
            res.onSuccess { (preview, parsed) ->
                _ui.update { it.copy(pendingBackupImport = PendingBackupImport(parsed = parsed, preview = preview)) }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                showToast("备份校验失败：${safeUserError(err, "格式不支持")}")
            }
        }
    }

    fun dismissBackupImport() {
        backupPreviewSeq.incrementAndGet()
        _ui.update { it.copy(pendingBackupImport = null) }
    }

    /** 第二步：与切书共用互斥锁；先落盘三份导入前快照，再事务式提交，任意失败自动回滚磁盘。 */
    fun confirmBackupImport() {
        val pending = _ui.value.pendingBackupImport ?: return
        backupPreviewSeq.incrementAndGet()
        _ui.update { it.copy(pendingBackupImport = null) }
        viewModelScope.launch {
            stateTransitionLock.withLock {
                importedArticlesMutex.withLock {
                    _ui.update { it.copy(stateTransitionBusy = true) }
                try {
                    bookSwitchSeq.incrementAndGet()
                    bookSwitchJob?.cancel()
                    storyLoadJob?.cancel()
                    pendingBookTarget = null
                    runCatching {
                        val curSnap = _ui.value
                        withContext(Dispatchers.IO) {
                            stateRepo.savePreImportSnapshot(
                                state = curSnap.state,
                                campaign = curSnap.campaign,
                                nativePrefs = curSnap.nativePrefs,
                                importedArticles = curSnap.importedArticles,
                                wordContexts = curSnap.wordContexts,
                                dailyWordle = curSnap.dailyWordle,
                            ).getOrThrow()
                        }
                        val parsed = pending.parsed
                        val restoredState = parsed.state
                        val restoredCamp = parsed.campaign
                        val active = restoredState.settings.book.takeIf { it in BOOK_IDS } ?: "cet6"
                        val words = dataRepo.wordsForBook(active)
                        val sentences = dataRepo.loadSentences(active)
                        val chatEx = dataRepo.loadChatExamples(active)
                        val preparedState = ensureTodayChat(restoredState, words, sentences, chatEx)
                        val nextCamp = restoredCamp ?: curSnap.campaign
                        val nextImports = parsed.imports ?: curSnap.importedArticles
                        val nextContexts = parsed.contexts ?: curSnap.wordContexts
                        val importedWordleKeys = StateRepository.extractWordleDailyKeys(preparedState.prefs)
                        val nextDailyWordle = if (importedWordleKeys.isNotEmpty()) {
                            DailyWordleRecord((curSnap.dailyWordle.completedKeys + importedWordleKeys).toList().takeLast(400).toSet())
                        } else curSnap.dailyWordle
                        var mergedNativePrefs = StateRepository.applyWebPrefsToNative(preparedState.prefs, curSnap.nativePrefs)
                        if (parsed.imports != null) {
                            val keptImportIds = nextImports.mapTo(HashSet()) { it.id }
                            val staleImportPosKeys = mergedNativePrefs.readerPositions.keys.filter { k ->
                                (k.startsWith("user_") || k.startsWith("own")) && k !in keptImportIds
                            }.toSet()
                            val lastIsStaleImport = (mergedNativePrefs.readerLastSource == "imported" ||
                                mergedNativePrefs.readerLastId.startsWith("user_") ||
                                mergedNativePrefs.readerLastId.startsWith("own")) &&
                                mergedNativePrefs.readerLastId !in keptImportIds
                            if (staleImportPosKeys.isNotEmpty() || lastIsStaleImport) {
                                mergedNativePrefs = mergedNativePrefs.copy(
                                    readerLastId = if (lastIsStaleImport) "" else mergedNativePrefs.readerLastId,
                                    readerLastSource = if (lastIsStaleImport) "" else mergedNativePrefs.readerLastSource,
                                    readerLastTitle = if (lastIsStaleImport) "" else mergedNativePrefs.readerLastTitle,
                                    readerPositions = mergedNativePrefs.readerPositions - staleImportPosKeys,
                                )
                            }
                        }

                        withContext(Dispatchers.IO) {
                            stateRepo.commitWorkspaceTransaction(
                                state = preparedState,
                                campaign = restoredCamp,
                                nativePrefs = mergedNativePrefs,
                                rollbackState = curSnap.state,
                                rollbackCampaign = curSnap.campaign,
                                rollbackPrefs = curSnap.nativePrefs,
                                importedArticles = parsed.imports,
                                wordContexts = parsed.contexts,
                                rollbackImports = if (parsed.imports != null) curSnap.importedArticles else null,
                                rollbackContexts = if (parsed.contexts != null) curSnap.wordContexts else null,
                                dailyWordle = nextDailyWordle,
                                rollbackDailyWordle = curSnap.dailyWordle,
                            ).getOrThrow()
                        }
                        _ui.update {
                            it.copy(
                                state = preparedState,
                                campaign = nextCamp,
                                dailyWordle = nextDailyWordle,
                                nativePrefs = mergedNativePrefs,
                                importedArticles = nextImports,
                                wordContexts = nextContexts,
                                words = words,
                                targets = words.map { w -> w.id }.toSet(),
                                sentences = sentences,
                                chatExamples = chatEx,
                                story = null,
                                storyError = null,
                                bookSwitching = false,
                                corruptedNotice = null,
                                corruptedState = false,
                                corruptedCampaign = false,
                                hasPreImportSnapshot = true,
                            )
                        }
                        LenaWidgetProvider.requestUpdate(app, snapshot = preparedState)
                        workspaceGen.incrementAndGet()
                        "备份已恢复（共 ${preparedState.words.size} 个单词记录，支持一键回退）"
                    }.onSuccess { msg ->
                        showToast(msg)
                    }.onFailure { err ->
                        if (err is CancellationException) throw err
                        val msg = safeUserError(err, "写入异常")
                        if (err is PartialRollbackException) {
                            showToast("恢复失败且部分回滚未完成：$msg")
                        } else {
                            showToast("恢复失败，已回滚原数据：$msg")
                        }
                    }
                } finally {
                    _ui.update { it.copy(stateTransitionBusy = false) }
                }
                }
            }
        }
    }

    fun rollbackLastImport() {
        viewModelScope.launch {
            stateTransitionLock.withLock {
                importedArticlesMutex.withLock {
                    _ui.update { it.copy(stateTransitionBusy = true) }
                try {
                    bookSwitchSeq.incrementAndGet()
                    bookSwitchJob?.cancel()
                    storyLoadJob?.cancel()
                    pendingBookTarget = null
                    runCatching {
                        val curSnap = _ui.value
                        val snap = withContext(Dispatchers.IO) {
                            stateRepo.loadPreImportSnapshotFull().getOrThrow()
                        }
                        val prevState = snap.state
                        val prevCamp = snap.campaign
                        val prevPrefs = snap.nativePrefs
                        val active = prevState.settings.book.takeIf { it in BOOK_IDS } ?: "cet6"
                        val words = dataRepo.wordsForBook(active)
                        val sentences = dataRepo.loadSentences(active)
                        val chatEx = dataRepo.loadChatExamples(active)
                        val prepared = ensureTodayChat(prevState, words, sentences, chatEx)
                        val nextCamp = prevCamp ?: curSnap.campaign
                        val nextPrefs = prevPrefs ?: curSnap.nativePrefs
                        val nextImports = snap.importedArticles ?: curSnap.importedArticles
                        val nextContexts = snap.wordContexts ?: curSnap.wordContexts
                        val nextDailyWordle = snap.dailyWordle ?: curSnap.dailyWordle
                        withContext(Dispatchers.IO) {
                            stateRepo.commitWorkspaceTransaction(
                                state = prepared,
                                campaign = prevCamp,
                                nativePrefs = nextPrefs,
                                rollbackState = curSnap.state,
                                rollbackCampaign = curSnap.campaign,
                                rollbackPrefs = curSnap.nativePrefs,
                                importedArticles = snap.importedArticles,
                                wordContexts = snap.wordContexts,
                                rollbackImports = if (snap.importedArticles != null) curSnap.importedArticles else null,
                                rollbackContexts = if (snap.wordContexts != null) curSnap.wordContexts else null,
                                dailyWordle = nextDailyWordle,
                                rollbackDailyWordle = curSnap.dailyWordle,
                            ).getOrThrow()
                        }
                        _ui.update {
                            it.copy(
                                state = prepared,
                                campaign = nextCamp,
                                dailyWordle = nextDailyWordle,
                                nativePrefs = nextPrefs,
                                importedArticles = nextImports,
                                wordContexts = nextContexts,
                                words = words,
                                targets = words.map { w -> w.id }.toSet(),
                                sentences = sentences,
                                chatExamples = chatEx,
                                story = null,
                                storyError = null,
                                bookSwitching = false,
                            )
                        }
                        LenaWidgetProvider.requestUpdate(app, snapshot = prepared)
                        workspaceGen.incrementAndGet()
                        "已回退到导入前快照（${prepared.words.size} 个单词记录）"
                    }.onSuccess { msg ->
                        showToast(msg)
                    }.onFailure { err ->
                        if (err is CancellationException) throw err
                        showToast("回退失败：${safeUserError(err, "无法读取快照")}")
                    }
                } finally {
                    _ui.update { it.copy(stateTransitionBusy = false) }
                }
                }
            }
        }
    }
}
