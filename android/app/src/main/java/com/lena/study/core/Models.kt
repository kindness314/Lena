package com.lena.study.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

val BOOK_IDS = listOf("zk", "gk", "cet4", "cet6", "cet6_full", "ielts", "toefl")
const val MIN_SPEECH_RATE = 0.6f
const val MAX_SPEECH_RATE = 1.35f
const val MAX_BACKUP_BYTES = 6 * 1024 * 1024
const val MAX_IMPORT_TEXT_BYTES = 512 * 1024
const val MAX_IMPORT_CHARS = 120_000
const val MAX_IMPORT_ARTICLES = 60

val BOOK_LABELS = mapOf(
    "zk" to "中考",
    "gk" to "高考",
    "cet4" to "四级",
    "cet6" to "六级",
    "cet6_full" to "全六级",
    "ielts" to "雅思",
    "toefl" to "托福",
)

val SENTENCE_SOURCE_LABELS = mapOf(
    "tatoeba" to "Tatoeba",
    "unpc" to "联合国平行语料",
    "wikimatrix" to "维基双语",
    "opensubtitles" to "影视字幕",
    "story" to "剧情语境",
)

@Serializable
data class Word(
    val id: String,
    val w: String,
    val ph: String = "",
    val pos: String = "",
    val zh: String = "",
    val freq: Int = 0,
    val tier: String = "core",
    val forms: List<String> = emptyList(),
)

@Serializable
data class LookupEntry(
    val ph: String = "",
    val pos: String = "",
    val zh: String = "",
)

@Serializable
data class WordDetail(
    val s: List<List<String>> = emptyList(),
    val p: List<List<String>> = emptyList(),
    val x: List<String> = emptyList(),
)

@Serializable
data class WordbooksFile(
    val source: JsonElement? = null,
    val books: Map<String, List<String>> = emptyMap(),
    val entries: Map<String, JsonArray> = emptyMap(),
) {
    fun entryAsWord(word: String, index: Int): Word {
        val arr = entries[word]
        val ph = arr?.getOrNull(0)?.jsonPrimitive?.content.orEmpty()
        val pos = arr?.getOrNull(1)?.jsonPrimitive?.content.orEmpty()
        val zh = arr?.getOrNull(2)?.jsonPrimitive?.content.orEmpty()
        val freq = arr?.getOrNull(3)?.jsonPrimitive?.intOrNull ?: (index + 1)
        return Word(id = word, w = word, ph = ph, pos = pos, zh = zh, freq = freq)
    }
}

@Serializable
data class WordState(
    val box: Int = 0,
    val due: Long = 0L,
    val seen: Int = 0,
    val wrong: Int = 0,
    val s: Double? = null,
    val d: Double? = null,
    val lapses: Int? = null,
    val last: Long? = null,
)

@Serializable
data class ChatMsg(
    val id: String = "",
    val w: String = "",
    val en: String = "",
    val exampleZh: String? = null,
    val zh: String = "",
    val opts: List<String> = emptyList(),
    val correct: Int = 0,
    val picked: Int? = null,
    val isReview: Boolean = false,
)

@Serializable
data class ChatSession(
    val day: String = "",
    val msgs: List<ChatMsg> = emptyList(),
    val idx: Int = 0,
)

@Serializable
data class BookChatSnapshot(
    val chat: ChatSession = ChatSession(),
    val storySeen: Int = 0,
)

@Serializable
data class Goal(
    val id: String = "",
    val name: String = "",
    val date: String = "",
)

@Serializable
data class Settings(
    val quota: Int = 12,
    val newCap: Int = 8,
    val sound: Boolean = true,
    val sfx: Boolean = true,
    val speechRate: Float = 1.0f,
    val accent: String = "us",
    val onlineAudio: Boolean = true,
    val theme: String = "auto",
    val blindChat: Boolean = false,
    val book: String = "cet6",
)

@Serializable
data class InboxItem(
    val w: String,
    val addedAt: Long = 0L,
    val source: String? = null,
    val ctxEn: String? = null,
    val ctxZh: String? = null,
)

@Serializable
data class AppState(
    val v: Int = 1,
    val words: Map<String, WordState> = emptyMap(),
    val chat: ChatSession = ChatSession(),
    val storySeen: Int = 0,
    val storySceneId: String = "",
    val bookChats: Map<String, BookChatSnapshot> = emptyMap(),
    val gameQueue: List<String> = emptyList(),
    val inbox: List<InboxItem> = emptyList(),
    val goals: List<Goal> = emptyList(),
    val settings: Settings = Settings(),
    val reads: Map<String, Int> = emptyMap(),
    val tasks: Map<String, Boolean> = emptyMap(),
    val visitDays: List<String> = emptyList(),
    val log: List<JsonElement> = emptyList(),
    val story: JsonElement? = null,
    val prefs: JsonElement? = null,
)

@Serializable
data class BookRouteSave(
    val path: List<Int> = emptyList(),
    val forks: List<List<Int>> = emptyList(),
    val completed: List<List<Int>> = emptyList(),
    val readChapters: List<Int> = emptyList(),
)

@Serializable
data class BookCampaign(
    val version: Int = 2,
    val translation: Boolean = true,
    val books: Map<String, BookRouteSave> = emptyMap(),
    val journal: List<List<JsonPrimitive>> = emptyList(),
)

@Serializable
data class SavedWordContext(
    val sentence: String,
    val surface: String? = null,
    val sourceType: String = "read",
    val sourceId: String = "",
    val sourceTitle: String? = null,
    val addedAt: Long = 0L,
    val isUserImported: Boolean = false,
)

@Serializable
data class WorkspaceBackup(
    val v: Int = 1,
    val words: Map<String, WordState> = emptyMap(),
    val chat: JsonElement? = null,
    val storySeen: Int = 0,
    val storySceneId: String = "",
    val bookChats: Map<String, BookChatSnapshot> = emptyMap(),
    val gameQueue: List<String> = emptyList(),
    val inbox: List<InboxItem> = emptyList(),
    val goals: List<Goal> = emptyList(),
    val settings: Settings = Settings(),
    val reads: Map<String, Int> = emptyMap(),
    val tasks: Map<String, Boolean> = emptyMap(),
    val visitDays: List<String> = emptyList(),
    val log: List<JsonElement> = emptyList(),
    val story: JsonElement? = null,
    val prefs: JsonElement? = null,
    val campaign: JsonElement? = null,
    val imports: JsonElement? = null,
    val contexts: JsonElement? = null,
)

@Serializable
data class ArticleSummary(
    val id: String,
    val title: String,
    val bookKey: String = "",
    val bookTitle: String = "",
    val bookTitleZh: String = "",
    val author: String = "",
    val source: String = "",
    val url: String = "",
    val license: String = "",
    val category: String = "",
    val era: String = "经典",
    val level: String = "",
    val wordCount: Int = 0,
    val targetWords: Int = 0,
    val keyWords: List<String> = emptyList(),
    val catFile: String = "",
    val hasTranslation: Boolean = false,
)

@Serializable
data class Article(
    val id: String,
    val title: String,
    val bookKey: String = "",
    val bookTitle: String = "",
    val bookTitleZh: String = "",
    val author: String = "",
    val source: String = "",
    val url: String = "",
    val license: String = "",
    val category: String = "",
    val era: String = "经典",
    val level: String = "",
    val wordCount: Int = 0,
    val keyWords: List<String> = emptyList(),
    val paragraphs: List<String> = emptyList(),
    val paragraphsZh: List<String> = emptyList(),
)

@Serializable
data class FeedEntry(
    val id: String,
    val title: String,
    val author: String = "",
    val source: String = "",
    val kind: String = "news",
    val date: String = "",
    val url: String = "",
    val license: String = "",
    val topic: String = "",
    val paragraphs: List<String> = emptyList(),
)

@Serializable
data class StoryChapter(
    val title: List<String> = emptyList(),
    val text: List<List<String>> = emptyList(),
)

@Serializable
data class StoryChoice(
    val label: List<String> = emptyList(),
    val consequence: List<String> = emptyList(),
)

@Serializable
data class ApproachResolution(
    val index: Int = 0,
    val choice: StoryChoice = StoryChoice(),
)

@Serializable
data class StoryApproach(
    val choice: StoryChoice = StoryChoice(),
    val hearing: List<List<String>> = emptyList(),
    val proceed: StoryChoice = StoryChoice(),
    val decisionLead: List<String> = emptyList(),
    val resolution: ApproachResolution? = null,
    val aftermath: List<String> = emptyList(),
    val outcomes: List<List<List<String>>> = emptyList(),
)

@Serializable
data class StoryMission(
    val choice: StoryChoice = StoryChoice(),
    val chapter: StoryChapter = StoryChapter(),
    val approaches: List<StoryApproach> = emptyList(),
)

@Serializable
data class BookStory(
    val title: List<String> = emptyList(),
    val opening: StoryChapter = StoryChapter(),
    val openingChoice: StoryChoice = StoryChoice(),
    val briefing: StoryChapter = StoryChapter(),
    val missions: List<StoryMission> = emptyList(),
    val hearingTitle: List<String> = emptyList(),
    val decision: StoryChapter = StoryChapter(),
    val resolutions: List<StoryChoice> = emptyList(),
    val endings: List<List<StoryChapter>> = emptyList(),
    val aftermathPosition: String? = null,
    val expansion: List<List<List<String>>> = emptyList(),
)

@Serializable
data class SpriteEntry(
    val id: String,
    val char: String,
    val charLabel: String,
    val outfit: String,
    val outfitLabel: String,
    val pose: String,
    val poseLabel: String,
    val expr: String,
    val exprLabel: String,
    val file: String,
)

@Serializable
data class LenaOutfitMeta(
    val id: String,
    val label: String,
)

@Serializable
data class SpriteCatalogFile(
    val catalog: List<SpriteEntry> = emptyList(),
    val lenaOutfits: List<LenaOutfitMeta> = emptyList(),
)

@Serializable
data class ChatContextExample(
    val en: String,
    val zh: String,
)

@Serializable
data class DailyWordleRecord(
    val completedKeys: Set<String> = emptySet(),
)

@Serializable
data class ReaderPos(
    val paraIndex: Int = 0,
    val scrollOffset: Int = 0,
    val totalParas: Int = 0,
    val completed: Boolean = false,
)

@Serializable
data class NativePrefs(
    val arcadeBest: Map<String, Int> = emptyMap(),
    val readerFontSize: Int = 18,
    val readerLineScale: Float = 1.65f,
    val readerLastId: String = "",
    val readerLastSource: String = "",
    val readerLastTitle: String = "",
    val readerPositions: Map<String, ReaderPos> = emptyMap(),
    val reviewStyle: String = "flashcard",
    val galArtStyle: String = "anime", // "classic" 兜底漫画版 | "anime" 二次元升级版 | "live2d" Live2D Pro 版
    val galCastMode: String = "auto", // 经典漫画式角色模式
    val galPinnedOutfit: String = "auto",
    val galHideSprite: Boolean = false, // 经典漫画式立绘显隐
    val galAnimeCastMode: String = "auto", // 精致二次元独立角色模式
    val galAnimeHideSprite: Boolean = false, // 精致二次元独立立绘显隐
    val galShowZh: Boolean = true,
    val galBoxOpacity: Float = 0.56f,
    val reminderEnabled: Boolean = false,
    val reminderHour: Int = 20,
    val strictOfflineVoice: Boolean = false,
    val voicePresetId: String = VoicePresetCatalog.AUTO_PRESET_ID,
    val useProviderTtsGlobally: Boolean = false,
    val providerVoiceOverrides: Map<String, String> = emptyMap(),
    val systemVoiceName: String = "",
    val kokoroEnabled: Boolean = true,
    val kokoroSpeakerId: Int = -1,
    val unlockedCgs: Set<String> = emptySet(),
)

private val IMPORTED_WS_RE = Regex("\\s+")

@Serializable
data class ImportedArticle(
    val id: String,
    val title: String,
    val createdAt: Long = 0L,
    val paragraphs: List<String> = emptyList(),
    val paragraphsZh: List<String> = emptyList(),
) {
    fun toArticle(): Article = Article(
        id = id,
        title = title,
        author = "本地导入",
        source = "自导入文档",
        category = "自导入",
        level = "自定义",
        wordCount = paragraphs.sumOf { it.split(IMPORTED_WS_RE).count { w -> w.isNotBlank() } },
        paragraphs = paragraphs,
        paragraphsZh = paragraphsZh,
    )
}

@Serializable
data class StoryLetterChoice(
    val label: String = "",
    val to: String = "",
    val requires: List<String> = emptyList(),
)

@Serializable
data class StoryLetterScene(
    val chapter: Int = 0,
    val backdrop: String = "night",
    val location: String = "",
    val lines: List<List<String?>> = emptyList(),
    val next: String? = null,
    val choices: List<StoryLetterChoice> = emptyList(),
    val ending: String? = null,
)

@Serializable
data class StoryLettersFile(
    val chapters: List<String> = emptyList(),
    val glossary: Map<String, List<String>> = emptyMap(),
    val endings: Map<String, String> = emptyMap(),
    val start: String = "door",
    val scenes: Map<String, StoryLetterScene> = emptyMap(),
)

data class BackupPreview(
    val wordCount: Int,
    val book: String,
    val completedRoutes: Int,
    val readCount: Int,
    val goalCount: Int,
    val warnings: List<String> = emptyList(),
)

data class PendingBackupImport(
    val parsed: StateRepository.ParsedBackup,
    val preview: BackupPreview,
)
