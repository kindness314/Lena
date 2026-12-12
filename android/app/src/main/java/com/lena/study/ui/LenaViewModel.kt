package com.lena.study.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lena.study.LenaApp
import com.lena.study.core.*
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.random.Random

data class WordSheetRequest(
    val word: String,
    val surface: String? = null,
    val contextEn: String? = null,
    val contextZh: String? = null,
)

data class LenaUiState(
    val loading: Boolean = true,
    val error: String? = null,
    val state: AppState = AppState(),
    val campaign: BookCampaign = BookCampaign(),
    val dailyWordle: DailyWordleRecord = DailyWordleRecord(),
    val words: List<Word> = emptyList(),
    val targets: Set<String> = emptySet(),
    val bookCounts: Map<String, Int> = emptyMap(),
    val forms: Map<String, String> = emptyMap(),
    val lookup: Map<String, LookupEntry> = emptyMap(),
    val details: Map<String, WordDetail> = emptyMap(),
    val sentences: Map<String, List<List<String>>> = emptyMap(),
    val chatExamples: Map<String, List<ChatContextExample>> = emptyMap(),
    val story: BookStory? = null,
    val sprites: SpriteCatalogFile = SpriteCatalogFile(),
    val articlesIndex: List<ArticleSummary> = emptyList(),
    val feed: List<FeedEntry> = emptyList(),
    val coverGids: Set<String> = emptySet(),
    val wordSheet: WordSheetRequest? = null,
    val toastMessage: String? = null,
)

class LenaViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as LenaApp
    val dataRepo: DataRepository = app.dataRepo
    val stateRepo: StateRepository = app.stateRepo
    val tts: TtsManager = app.tts

    private val _ui = MutableStateFlow(LenaUiState())
    val ui: StateFlow<LenaUiState> = _ui.asStateFlow()

    init {
        boot()
    }

    private fun boot() {
        viewModelScope.launch {
            runCatching {
                val savedState = stateRepo.loadState()
                val savedCampaign = stateRepo.loadCampaign()
                val dailyWordle = stateRepo.loadDailyWordle()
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
                    val counts = BOOK_IDS.associateWith { id ->
                        if (id == "cet6") baseWords.size else wb.books[id]?.size ?: 0
                    }
                    val sentences = sentencesDef.await()
                    val preparedState = ensureTodayChat(savedState, words, sentences)
                    if (preparedState != savedState) stateRepo.saveState(preparedState)

                    _ui.update {
                        it.copy(
                            loading = false,
                            state = preparedState,
                            campaign = savedCampaign,
                            dailyWordle = dailyWordle,
                            words = words,
                            targets = words.map { w -> w.id }.toSet(),
                            bookCounts = counts,
                            forms = formsDef.await(),
                            lookup = lookupDef.await(),
                            details = detailsDef.await(),
                            sentences = sentences,
                            chatExamples = chatExDef.await(),
                        )
                    }
                }
            }.onFailure { err ->
                _ui.update { it.copy(loading = false, error = err.message ?: "数据加载失败") }
            }
        }
    }

    fun ensureStoryLoaded() {
        val book = _ui.value.state.settings.book
        viewModelScope.launch {
            runCatching {
                val story = dataRepo.loadStory(book)
                val sprites = dataRepo.loadSprites()
                _ui.update { it.copy(story = story, sprites = sprites) }
            }
        }
    }

    fun ensureReaderLoaded() {
        if (_ui.value.articlesIndex.isNotEmpty() && _ui.value.feed.isNotEmpty()) return
        viewModelScope.launch {
            runCatching {
                val idx = dataRepo.loadArticlesIndex()
                val feed = dataRepo.loadFeed()
                val covers = dataRepo.loadCoverGids()
                _ui.update { it.copy(articlesIndex = idx, feed = feed, coverGids = covers) }
            }
        }
    }

    suspend fun loadArticle(id: String): Article? = dataRepo.loadArticleById(id)

    fun speak(text: String) {
        val s = _ui.value.state.settings
        tts.speak(
            text = text,
            enabled = s.sound,
            rate = s.speechRate,
            accent = s.accent,
            onlineAudio = s.onlineAudio,
        )
    }

    fun stopTts() {
        tts.stop()
    }

    fun openWordModal(word: String, surface: String? = null, contextEn: String? = null, contextZh: String? = null) {
        _ui.update { it.copy(wordSheet = WordSheetRequest(word, surface, contextEn, contextZh)) }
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

    private fun updateState(transform: (AppState) -> AppState) {
        val next = transform(_ui.value.state)
        stateRepo.saveState(next)
        _ui.update { it.copy(state = next) }
    }

    private fun withVisitToday(st: AppState, now: Long): AppState {
        val day = SrsEngine.localDay(now)
        if (st.visitDays.contains(day)) return st
        return st.copy(visitDays = (st.visitDays + day).distinct().sorted().takeLast(365))
    }

    fun touchTodayTask() {
        val now = System.currentTimeMillis()
        val day = SrsEngine.localDay(now)
        updateState { st ->
            val nextMarked = st.tasks[day] != true
            val nextTasks = st.tasks + (day to nextMarked)
            val updated = st.copy(tasks = nextTasks)
            if (nextMarked) withVisitToday(updated, now) else updated
        }
    }

    fun dueWords(now: Long = System.currentTimeMillis()): List<Word> {
        val snap = _ui.value
        return snap.words
            .filter { w ->
                val ws = snap.state.words[w.w]
                SrsEngine.isTouched(ws) && ws != null && ws.due <= now
            }
            .sortedBy { snap.state.words[it.w]?.due ?: Long.MAX_VALUE }
    }

    fun mistakeWords(): List<Word> {
        val snap = _ui.value
        return snap.words
            .filter { w ->
                val ws = snap.state.words[w.w] ?: return@filter false
                if (ws.wrong <= 0) return@filter false
                val total = ws.seen + ws.wrong
                val errRate = if (total > 0) ws.wrong.toDouble() / total else 1.0
                !(ws.box >= 4 && errRate < 0.35)
            }
            .sortedByDescending { snap.state.words[it.w]?.wrong ?: 0 }
    }

    fun recentWords(now: Long = System.currentTimeMillis()): List<Word> {
        val snap = _ui.value
        return snap.words
            .filter { w ->
                val ws = snap.state.words[w.w]
                SrsEngine.isTouched(ws) && ws != null && ws.due > now
            }
            .sortedBy { snap.state.words[it.w]?.due ?: Long.MAX_VALUE }
    }

    fun makeChatMsg(
        word: Word,
        pool: List<Word>,
        sentences: Map<String, List<List<String>>>,
        seed: String,
        isReview: Boolean = false,
    ): ChatMsg {
        val rng = Random(seed.hashCode())
        val zh = GameEngine.cleanZh(word.zh).ifEmpty { word.zh }
        val distractors = pool
            .asSequence()
            .filter { it.w != word.w && GameEngine.cleanZh(it.zh) != zh && it.zh.isNotBlank() }
            .map { GameEngine.cleanZh(it.zh) }
            .distinct()
            .take(40)
            .toList()
            .shuffled(rng)
            .take(3)
        val opts = (distractors + zh).shuffled(rng)
        val sentKey = WordDetailsHelper.resolveEntryKey(sentences, word.w)
        val sent = sentKey?.let { sentences[it]?.firstOrNull() }
        return ChatMsg(
            id = "${seed}:${word.w}",
            w = word.w,
            en = sent?.getOrNull(0).orEmpty(),
            exampleZh = sent?.getOrNull(1),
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
        now: Long = System.currentTimeMillis(),
    ): AppState {
        val day = SrsEngine.localDay(now)
        if (st.chat.day == day && st.chat.msgs.isNotEmpty()) return st
        val quota = st.settings.quota.coerceIn(5, 30)
        val newCap = st.settings.newCap.coerceIn(1, quota)
        val fresh = words.filter { !SrsEngine.isTouched(st.words[it.w]) }.take(newCap)
        val dueLimit = (quota - fresh.size).coerceAtLeast(0)
        val due = words
            .filter { w ->
                val ws = st.words[w.w]
                SrsEngine.isTouched(ws) && ws != null && ws.due <= now
            }
            .sortedBy { st.words[it.w]?.due ?: Long.MAX_VALUE }
            .take(dueLimit)
        val msgs = buildList {
            due.forEach { add(makeChatMsg(it, words, sentences, "$day:due", isReview = true)) }
            fresh.forEach { add(makeChatMsg(it, words, sentences, "$day:new", isReview = false)) }
        }
        return st.copy(chat = ChatSession(day = day, msgs = msgs, idx = 0))
    }

    fun answerCurrentChat(pick: Int) {
        val now = System.currentTimeMillis()
        val snap = _ui.value
        val chat = snap.state.chat
        val msg = chat.msgs.getOrNull(chat.idx) ?: return
        val correct = pick == msg.correct
        val updatedMsgs = chat.msgs.toMutableList()
        updatedMsgs[chat.idx] = msg.copy(picked = pick)
        val nextIdx = chat.idx + 1
        val prevWs = snap.state.words[msg.w] ?: WordState(box = 0, due = now)
        val nextWs = SrsEngine.answerBox(prevWs, correct, now)
        updateState { st ->
            val tasks = if (nextIdx >= updatedMsgs.size) st.tasks + (chat.day to true) else st.tasks
            withVisitToday(
                st.copy(
                    words = st.words + (msg.w to nextWs),
                    chat = chat.copy(msgs = updatedMsgs, idx = nextIdx),
                    gameQueue = st.gameQueue.filterNot { it == msg.w },
                    tasks = tasks,
                ),
                now,
            )
        }
    }

    fun addMoreChat(count: Int = 5): Int {
        val snap = _ui.value
        val existing = snap.state.chat.msgs.map { it.w }.toSet()
        val extras = snap.words
            .filter { !SrsEngine.isTouched(snap.state.words[it.w]) && !existing.contains(it.w) }
            .take(count)
        if (extras.isEmpty()) return 0
        val day = snap.state.chat.day.ifEmpty { SrsEngine.localDay() }
        val newMsgs = extras.map { makeChatMsg(it, snap.words, snap.sentences, "$day:more:${it.w}") }
        updateState { st ->
            st.copy(chat = st.chat.copy(day = day, msgs = st.chat.msgs + newMsgs))
        }
        return extras.size
    }

    fun enqueueWordToChat(word: Word): Boolean {
        val snap = _ui.value
        val day = SrsEngine.localDay()
        val base = ensureTodayChat(snap.state, snap.words, snap.sentences)
        if (base.chat.msgs.any { it.w == word.w }) return false
        val msg = makeChatMsg(word, snap.words, snap.sentences, "$day:add:${word.w}")
        updateState {
            base.copy(chat = base.chat.copy(msgs = base.chat.msgs + msg))
        }
        return true
    }

    fun enqueueWordToGame(word: Word): Boolean {
        val snap = _ui.value
        if (snap.state.gameQueue.contains(word.w)) return false
        updateState { st ->
            st.copy(gameQueue = (st.gameQueue + word.w).takeLast(200))
        }
        return true
    }

    fun rateWord(word: String, rating: RecallRating, softLapse: Boolean = false): WordState {
        val now = System.currentTimeMillis()
        val prev = _ui.value.state.words[word] ?: WordState(box = 0, due = now)
        val next = SrsEngine.rateBox(prev, rating, now, softLapse = softLapse)
        updateState { st ->
            val trimmedChat = removePendingFromChat(st.chat, word)
            withVisitToday(
                st.copy(
                    words = st.words + (word to next),
                    chat = trimmedChat,
                    gameQueue = st.gameQueue.filterNot { it == word },
                ),
                now,
            )
        }
        return next
    }

    fun restoreWordState(word: String, prev: WordState?) {
        updateState { st ->
            val nextWords = if (prev != null) st.words + (word to prev) else st.words - word
            st.copy(words = nextWords)
        }
    }

    private fun removePendingFromChat(chat: ChatSession, word: String): ChatSession {
        if (chat.idx >= chat.msgs.size) return chat
        val kept = chat.msgs.filterIndexed { i, m -> i < chat.idx || m.w != word }
        return chat.copy(msgs = kept)
    }

    fun markDailyWordleDone(key: String) {
        val next = DailyWordleRecord(_ui.value.dailyWordle.completedKeys + key)
        stateRepo.saveDailyWordle(next)
        _ui.update { it.copy(dailyWordle = next) }
    }

    fun selectBook(bookId: String) {
        if (bookId !in BOOK_IDS || bookId == _ui.value.state.settings.book) return
        viewModelScope.launch {
            val prevBook = _ui.value.state.settings.book
            val day = SrsEngine.localDay()
            val words = dataRepo.wordsForBook(bookId)
            val sentences = dataRepo.loadSentences(bookId)
            val chatEx = dataRepo.loadChatExamples(bookId)

            updateState { st ->
                val savedChats = st.bookChats.toMutableMap()
                if (st.chat.day == day) savedChats[prevBook] = BookChatSnapshot(st.chat, st.storySeen)
                val restored = savedChats.remove(bookId)
                val switched = st.copy(
                    settings = st.settings.copy(book = bookId),
                    bookChats = savedChats,
                    chat = if (restored?.chat?.day == day) restored.chat else ChatSession(),
                    storySeen = if (restored?.chat?.day == day) restored.storySeen else 0,
                )
                ensureTodayChat(switched, words, sentences)
            }
            _ui.update {
                it.copy(
                    words = words,
                    targets = words.map { w -> w.id }.toSet(),
                    sentences = sentences,
                    chatExamples = chatEx,
                    story = null,
                )
            }
            ensureStoryLoaded()
        }
    }

    fun updateSettings(transform: (Settings) -> Settings) {
        updateState { st ->
            val next = transform(st.settings)
            val quota = next.quota.coerceIn(5, 30)
            val newCap = next.newCap.coerceIn(1, quota)
            st.copy(settings = next.copy(quota = quota, newCap = newCap))
        }
    }

    fun addGoal(name: String, dateIso: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        val goal = Goal(id = "g_${System.currentTimeMillis()}", name = clean, date = dateIso)
        updateState { st -> st.copy(goals = (st.goals + goal).take(50)) }
    }

    fun deleteGoal(id: String) {
        updateState { st -> st.copy(goals = st.goals.filterNot { it.id == id }) }
    }

    fun markArticleRead(id: String, pos: Int = 1) {
        updateState { st ->
            st.copy(reads = st.reads + (id to pos.coerceAtLeast(1)))
        }
    }

    fun saveStoryBeat(book: String, path: List<Int>, beatIdx: Int) {
        val key = "gal:$book:${path.joinToString(".")}"
        updateState { st -> st.copy(reads = st.reads + (key to beatIdx)) }
    }

    fun chooseStoryBranch(book: String, choiceIndex: Int) {
        val camp = _ui.value.campaign
        val current = camp.books[book] ?: BookRouteSave()
        val nextPath = current.path + choiceIndex
        val nextCompleted = if (nextPath.size >= 5 && !current.completed.contains(nextPath)) {
            current.completed + listOf(nextPath)
        } else current.completed
        val nextForks = if (current.path.isNotEmpty() && !current.forks.contains(current.path)) {
            (current.forks + listOf(current.path)).takeLast(12)
        } else current.forks
        val nextSave = current.copy(path = nextPath, forks = nextForks, completed = nextCompleted)
        val nextCamp = camp.copy(books = camp.books + (book to nextSave))
        stateRepo.saveCampaign(nextCamp)
        _ui.update { it.copy(campaign = nextCamp) }
    }

    fun rewindStory(book: String, targetPath: List<Int>) {
        val camp = _ui.value.campaign
        val current = camp.books[book] ?: BookRouteSave()
        val nextCamp = camp.copy(books = camp.books + (book to current.copy(path = targetPath)))
        stateRepo.saveCampaign(nextCamp)
        val readKey = "gal:$book:${targetPath.joinToString(".")}"
        updateState { st -> st.copy(reads = st.reads - readKey) }
        _ui.update { it.copy(campaign = nextCamp) }
    }

    fun exportBackupJson(): String = stateRepo.exportBackupJson(_ui.value.state, _ui.value.campaign)

    fun importBackupJson(raw: String): Result<String> = runCatching {
        val (restoredState, restoredCamp) = stateRepo.parseBackupJson(raw)
        stateRepo.saveState(restoredState)
        if (restoredCamp != null) stateRepo.saveCampaign(restoredCamp)
        _ui.update {
            it.copy(
                state = restoredState,
                campaign = restoredCamp ?: it.campaign,
            )
        }
        val active = restoredState.settings.book.takeIf { it in BOOK_IDS } ?: "cet6"
        viewModelScope.launch {
            val words = dataRepo.wordsForBook(active)
            val sentences = dataRepo.loadSentences(active)
            val chatEx = dataRepo.loadChatExamples(active)
            _ui.update {
                it.copy(
                    words = words,
                    targets = words.map { w -> w.id }.toSet(),
                    sentences = sentences,
                    chatExamples = chatEx,
                    story = null,
                )
            }
        }
        "备份已恢复（共 ${restoredState.words.size} 个单词记录）"
    }
}
