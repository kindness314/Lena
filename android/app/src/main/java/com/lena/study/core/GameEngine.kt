package com.lena.study.core

import kotlin.random.Random

enum class WordleMark { CORRECT, PRESENT, ABSENT }

data class BlitzPair(
    val id: String,
    val word: Word,
    val en: String,
    val zh: String,
    val isPhrase: Boolean,
)

data class AgentQuestion(
    val word: Word,
    val kind: String,
    val before: String,
    val answer: String,
    val after: String,
    val clueZh: String,
    val options: List<String>,
    val correctIndex: Int,
)

object GameEngine {
    private val PURE_ALPHA = Regex("^[a-zA-Z]+$")
    private val LOWER_WORD_RE = Regex("^[a-z][a-z-]+$")
    private val LOWER_SENT_TARGET_RE = Regex("^[a-z][a-z-]{2,}$")
    private val VALID_PHRASE_RE = Regex("^[a-z][a-z' -]+[a-z]$")
    private val WS_SPLIT_RE = Regex("\\s+")
    private val JUNK_PHRASES = setOf(
        "ha ha", "bye bye", "oh no", "oh my", "bye now", "not a", "not an", "not the",
        "not absolutely", "he is", "he has", "she is", "she has", "it is", "there is",
        "there are", "this is", "that is", "very well", "very good", "very fast",
        "very much", "so many", "so much", "too bad", "how many", "how much", "how long",
        "how old", "how far", "allow me", "follow me", "excuse me", "pardon me",
        "good morning", "good night", "good evening", "thank you", "no more", "no less",
        "any more", "mean to",
    )
    private val WEAK_PHRASE_RE = Regex(
        "^(?:(?:he|she|it|we|they|you|there|this|that)\\s+(?:is|are|was|were|has|have|had|can|will|do|does|did)|(?:very|too|so|how)\\s+(?:well|good|bad|fast|slow|much|many|long|big|small|old|new|far)|not\\s+(?:a|an|the|very|so|too))$",
        RegexOption.IGNORE_CASE,
    )
    private val TRAILING_DET_RE = Regex("\\s+(?:a|an|the)$", RegexOption.IGNORE_CASE)
    private val PLACEHOLDER_PHRASE_RE = Regex("\\b(?:sb|sth|oneself|one's|somebody|something)\\b", RegexOption.IGNORE_CASE)
    private val STOPWORD_ONLY_SET = setOf(
        "a", "an", "the", "is", "are", "was", "were", "be", "am", "he", "she", "it",
        "we", "they", "you", "i", "me", "him", "her", "us", "them", "this", "that",
        "these", "those", "there", "here", "not", "no", "yes", "very", "so", "too",
        "how", "what", "who", "which", "when", "where", "why", "my", "your", "his",
        "its", "our", "their", "of", "to", "in", "on", "at", "for", "by", "with",
    )
    private val DIRTY_CLUE_RE = Regex("[\\r\\n=]|[A-Za-z]{3}|(?:的变形|interj\\.|abbr\\.)", RegexOption.IGNORE_CASE)
    private val LEADING_PUNCT_RE = Regex("^[，,；;：:。]")
    private val ALL_CAPS_RE = Regex("^[A-Z]{2,}$")
    private val HONORIFIC_BEFORE_RE = Regex(
        "\\b(?:Mr|Mrs|Ms|Dr|Prof|Sir|Lord|Lady|King|Queen|Prince|Princess|Captain|Capt|Uncle|Aunt|Saint|St|Mount|Mt|President|Mayor|General|Col|Colonel|Rev)\\.?$",
        RegexOption.IGNORE_CASE,
    )
    private val SENTENCE_START_RE = Regex("(?:^|[.!?][\"'”’)]?\\s+|^\\s*[\"'“‘(]\\s*)$")
    private val AFTER_CAP_WORD_RE = Regex("^\\s+[A-Z][a-z]+")
    private val AFTER_PRONOUN_I_RE = Regex("^\\s+I(?:'|\\b)")
    private val TRAILING_PREP_RE = Regex(
        "\\s+(?:in|on|at|to|for|with|of|from|by|into|onto|over|about|after|against|between|through|under|up|down|off|out)$",
        RegexOption.IGNORE_CASE,
    )
    private val LEADING_PREP_RE = Regex(
        "^(?:in|on|at|by|for|with|as|from|under|over|into|onto|after|before|between|through|without|within|out|up|down|off)\\s+",
        RegexOption.IGNORE_CASE,
    )
    private val NOUN_MODIFIER_BEFORE_RE = Regex(
        "\\b(?:a|an|the|this|that|these|those|my|your|his|her|its|our|their|some|any|no|each|every|another|other|much|many|most|more|less|few|several|what|which|whose|important|major|main|key|big|small|good|bad|best|worst|great|new|old|high|low|long|short|strong|weak|deep|real|true|special|certain|different|same|first|last|next|only|own|whole|entire|single|total|full|primary|central|critical|crucial|essential|significant|beautiful|pretty|ugly|familiar|strange|friendly|pale|red|sad|happy)\\s+$",
        RegexOption.IGNORE_CASE,
    )
    private val PARENT_PHRASE_PREFIX_RE = Regex(
        "\\b(?:in|on|at|by|for|with|into|onto|go|went|gone|come|came|have a|had a|has a|take a|took a|make a|made a|give a|gave a|get a|got a)\\s+$",
        RegexOption.IGNORE_CASE,
    )
    private val NEXT_PREP_RE = Regex("^\\s+(?:with|to|of|for|from)\\b", RegexOption.IGNORE_CASE)
    private val PARTICLE_PREP_RE = Regex(
        "^(?:down|up|out|off|back|away|over)\\s+(?:on|in|at|to|of|for|with|from|into|by)$",
        RegexOption.IGNORE_CASE,
    )
    private val LINKING_VERB_BEFORE_RE = Regex(
        "\\b(?:be|is|am|are|was|were|been|being|get|got|gets|seem|seems|seemed|feel|feels|felt|stay|stays|stayed)\\s+(?:so\\s+|very\\s+|too\\s+|really\\s+)?$",
        RegexOption.IGNORE_CASE,
    )
    private val AMBIGUOUS_PROPER_NAMES = setOf(
        "may", "mark", "bill", "frank", "grace", "grant", "jack", "rose", "will", "rob", "sue", "pat",
        "art", "dean", "drew", "faith", "hope", "joy", "lily", "max", "miles", "nick", "ray", "reed",
        "rich", "victor", "wade", "warren", "chase", "june", "april", "august", "march", "china",
        "turkey", "polish", "jordan", "ben", "bob", "dan", "don", "tom", "sam", "lee", "guy", "van",
        "dale", "earl", "glen", "gene", "kent", "lane", "neal", "paul", "pete", "ross", "roy", "ward",
        "clay", "cole", "finn", "ford", "gage", "gray", "hart", "kane", "kirk", "kyle", "luke", "mack",
        "nash", "owen", "page", "park", "pierce", "quinn", "sage", "sean", "seth", "shaw", "todd",
        "troy", "west", "iris", "jade", "ruby", "amber", "hazel", "olive", "pearl", "penny", "robin",
        "angel", "carol", "dawn", "eve", "fern", "gail", "holly", "ivy", "jean", "joan", "jill",
        "kate", "kay", "kim", "lois", "lynn", "mary", "meg", "mona", "nina", "nora", "pam", "rita",
        "ruth", "sara", "tina", "vera", "zoe", "miss", "brown", "black", "white", "green", "smith",
        "king", "young", "long", "short", "little", "cook", "baker", "miller", "taylor", "turner",
        "walker", "wright", "hill", "wood", "stone", "brook", "cross", "bell", "hall", "camp", "bush",
        "fox", "wolf", "lamb", "bird", "fish", "bear",
    )
    private val PERSON_SUBJECT_FOLLOW_RE = Regex(
        "^(?:['’]s\\b|\\s+(?:said|told|asked|replied|smiled|cried|shouted|laughed|whispered|nodded|answered|frowned|sighed|grinned|stared|glanced|married|divorced)\\b)",
        RegexOption.IGNORE_CASE,
    )
    private val CURLY_APOS_RE = Regex("[’‘`]")

    fun clueLeaksAnswer(clue: String, answer: String): Boolean {
        val normAns = answer.lowercase().replace(CURLY_APOS_RE, "'").replace(WS_SPLIT_RE, " ").trim()
        val normClue = clue.lowercase().replace(CURLY_APOS_RE, "'").replace(WS_SPLIT_RE, " ").trim()
        if (normAns.isEmpty() || normClue.isEmpty()) return false
        val re = Regex("(?<![a-z0-9-])${Regex.escape(normAns)}(?![a-z0-9-])", RegexOption.IGNORE_CASE)
        return re.containsMatchIn(normClue)
    }

    fun isValidAgentPhrase(phrase: String, zh: String): Boolean {
        val clean = phrase.trim()
        val cleanClue = zh.trim()
        if (clean.length !in 5..42 || cleanClue.length < 2) return false
        if (!VALID_PHRASE_RE.matches(clean)) return false
        if (PLACEHOLDER_PHRASE_RE.containsMatchIn(clean)) return false
        val parts = clean.split(WS_SPLIT_RE)
        if (parts.size !in 2..5) return false
        val low = clean.lowercase()
        if (low in JUNK_PHRASES || WEAK_PHRASE_RE.matches(low) || TRAILING_DET_RE.containsMatchIn(low)) return false
        if (parts.all { it in STOPWORD_ONLY_SET }) return false
        val zhCount = cleanClue.count { it in '\u4E00'..'\u9FFF' }
        if (zhCount < 2) return false
        if (DIRTY_CLUE_RE.containsMatchIn(cleanClue) || LEADING_PUNCT_RE.containsMatchIn(cleanClue)) return false
        return true
    }

    private fun capitalizeFirst(text: String): String =
        if (text.isEmpty()) text else text[0].uppercaseChar() + text.substring(1)

    private fun isSentenceStartBlank(before: String): Boolean =
        before.isEmpty() || SENTENCE_START_RE.containsMatchIn(before)

    private fun isAwkwardPhraseCut(before: String, after: String, cleanPhrase: String): Boolean {
        val parts = cleanPhrase.split(WS_SPLIT_RE)
        val endsWithPrep = TRAILING_PREP_RE.containsMatchIn(cleanPhrase)
        val startsWithPrep = LEADING_PREP_RE.containsMatchIn(cleanPhrase)
        if (parts.size == 2 && endsWithPrep && NOUN_MODIFIER_BEFORE_RE.containsMatchIn(before)) return true
        if (!startsWithPrep && endsWithPrep && PARENT_PHRASE_PREFIX_RE.containsMatchIn(before)) return true
        if (startsWithPrep && !endsWithPrep && parts.size <= 4 && NEXT_PREP_RE.containsMatchIn(after)) return true
        if (parts.size == 2 && PARTICLE_PREP_RE.matches(cleanPhrase) && !LINKING_VERB_BEFORE_RE.containsMatchIn(before)) return true
        return false
    }

    fun isLikelyProperNameMatch(sentence: String, matchIndex: Int, matchedText: String, baseTarget: String): Boolean {
        val baseTrim = baseTarget.trim()
        val baseFirst = baseTrim.firstOrNull() ?: return false
        val matchedFirst = matchedText.firstOrNull() ?: return false
        if (baseFirst in 'A'..'Z') return true
        if (ALL_CAPS_RE.matches(matchedText)) return true
        if (matchedText.split(WS_SPLIT_RE).drop(1).any { tok ->
                tok.firstOrNull()?.let { it in 'A'..'Z' } == true && tok != "I" && !tok.startsWith("I'")
            }
        ) return true
        val safeIdx = matchIndex.coerceIn(0, sentence.length)
        val before = sentence.substring(0, safeIdx)
        val after = sentence.substring((safeIdx + matchedText.length).coerceAtMost(sentence.length))
        if (HONORIFIC_BEFORE_RE.containsMatchIn(before.trimEnd())) return true
        if (matchedFirst !in 'A'..'Z') return false
        if (!isSentenceStartBlank(before)) return true
        if (AFTER_CAP_WORD_RE.containsMatchIn(after) && !AFTER_PRONOUN_I_RE.containsMatchIn(after)) return true
        if (baseTrim.lowercase() in AMBIGUOUS_PROPER_NAMES) return true
        return PERSON_SUBJECT_FOLLOW_RE.containsMatchIn(after)
    }

    fun hasValidPhrases(word: Word, details: Map<String, WordDetail>): Boolean {
        val key = WordDetailsHelper.resolveEntryKey(details, word.w) ?: return false
        return details[key]?.p.orEmpty().any { it.size >= 2 && isValidAgentPhrase(it[0], it[1]) }
    }

    fun evaluateWordleGuess(guessRaw: String, targetRaw: String): List<WordleMark> {
        val guess = guessRaw.lowercase()
        val target = targetRaw.lowercase()
        val n = target.length
        val result = MutableList(n) { WordleMark.ABSENT }
        val pool = IntArray(26)

        for (i in 0 until n) {
            val tc = target[i]
            val gc = guess.getOrElse(i) { ' ' }
            if (gc == tc) {
                result[i] = WordleMark.CORRECT
            } else if (tc in 'a'..'z') {
                pool[tc - 'a']++
            }
        }
        for (i in 0 until n) {
            if (result[i] == WordleMark.CORRECT) continue
            val gc = guess.getOrElse(i) { ' ' }
            if (gc in 'a'..'z' && pool[gc - 'a'] > 0) {
                result[i] = WordleMark.PRESENT
                pool[gc - 'a']--
            }
        }
        return result
    }

    /** 与 Web `src/core/random.ts` 完全一致的 FNV-1a + Mulberry32 确定性随机数，确保跨端每日猜词同题。 */
    internal fun webSeededUnitFloat(seed: String): Double {
        var h = 2166136261L.toInt()
        for (i in seed.indices) {
            h = h xor seed[i].code
            h *= 16777619
        }
        val a = h + 0x6D2B79F5
        var t = (a xor (a ushr 15)) * (a or 1)
        t = (t + ((t xor (t ushr 7)) * (t or 61))) xor t
        val u32 = (t xor (t ushr 14)).toUInt().toDouble()
        return u32 / 4294967296.0
    }

    fun pickWordleCandidate(words: List<Word>, exclude: Set<String>, seed: String? = null): Word? {
        val primary = words.filter { it.w.length in 5..7 && PURE_ALPHA.matches(it.w) && !exclude.contains(it.w) }
        val fallback = words.filter { it.w.length in 4..8 && PURE_ALPHA.matches(it.w) && !exclude.contains(it.w) }
        val list = when {
            primary.isNotEmpty() -> primary
            fallback.isNotEmpty() -> fallback
            else -> words.filter { it.w.length in 4..8 && PURE_ALPHA.matches(it.w) }
        }
        if (list.isEmpty()) return null
        val idx = if (seed != null) {
            kotlin.math.floor(webSeededUnitFloat(seed) * list.size).toInt().coerceIn(0, list.lastIndex)
        } else {
            Random.Default.nextInt(list.size)
        }
        return list[idx]
    }

    fun isValidEnglishGuess(
        guess: String,
        targetWord: String,
        lookup: Map<String, LookupEntry>,
        forms: Map<String, String>,
        words: List<Word>,
    ): Boolean {
        val low = guess.lowercase()
        if (low == targetWord.lowercase()) return true
        if (WordDetailsHelper.resolveEntryKey(lookup, low) != null || forms.containsKey(low)) return true
        return words.any { it.w.equals(low, ignoreCase = true) }
    }

    fun scrambleWord(word: String, rng: Random = Random.Default): List<Char> {
        val chars = word.lowercase().toList()
        if (chars.toSet().size <= 1) return chars
        repeat(8) {
            val shuffled = chars.shuffled(rng)
            if (shuffled.joinToString("") != word.lowercase()) return shuffled
        }
        return chars.reversed()
    }

    fun cleanZh(zh: String): String {
        val first = zh.split('；', ';', '\n').firstOrNull()?.trim().orEmpty()
        return if (first.length > 16) first.take(15) + "…" else first.ifEmpty { zh }
    }

    fun buildBlitzPairs(words: List<Word>, details: Map<String, WordDetail>): List<BlitzPair> {
        val pairs = mutableListOf<BlitzPair>()
        val usedZh = mutableSetOf<String>()
        for (word in words) {
            val detailKey = WordDetailsHelper.resolveEntryKey(details, word.w)
            val phrase = detailKey?.let { details[it]?.p?.firstOrNull() }
            var en = word.w
            var zh = cleanZh(word.zh)
            var isPhrase = false
            if (phrase != null && phrase.size >= 2 &&
                phrase[0].length <= 18 && phrase[1].length <= 14 &&
                !usedZh.contains(phrase[1]) && (pairs.size % 3 == 1)
            ) {
                en = phrase[0]
                zh = phrase[1]
                isPhrase = true
            }
            if (!usedZh.add(zh)) continue
            pairs.add(BlitzPair(id = "${word.w}:${pairs.size}", word = word, en = en, zh = zh, isPhrase = isPhrase))
        }
        return pairs
    }

    private fun buildPhraseDistractors(
        target: Word,
        answerPhrase: String,
        answerZh: String,
        pool: List<Word>,
        details: Map<String, WordDetail>,
        rng: Random,
    ): List<String> {
        val ansLow = answerPhrase.trim().lowercase()
        val ansWordCount = ansLow.split(WS_SPLIT_RE).size
        val ansZhLow = answerZh.trim().lowercase()
        val sameLen = mutableListOf<String>()
        val otherLen = mutableListOf<String>()
        val seen = mutableSetOf(ansLow)
        val seenZh = mutableSetOf(ansZhLow)

        fun consider(owner: String, phrases: List<List<String>>?) {
            if (phrases.isNullOrEmpty() || owner.equals(target.w, ignoreCase = true)) return
            for (pair in phrases) {
                if (pair.size < 2 || !isValidAgentPhrase(pair[0], pair[1])) continue
                val clean = pair[0].trim()
                val low = clean.lowercase()
                val zLow = pair[1].trim().lowercase()
                if (low in seen || zLow in seenZh) continue
                seen.add(low)
                seenZh.add(zLow)
                if (kotlin.math.abs(low.split(WS_SPLIT_RE).size - ansWordCount) <= 1) sameLen.add(clean)
                else otherLen.add(clean)
                break
            }
        }

        val poolSize = pool.size
        if (poolSize <= 160) {
            for (w in pool.shuffled(rng)) {
                val k = WordDetailsHelper.resolveEntryKey(details, w.w)
                consider(w.w, k?.let { details[it]?.p })
                if (sameLen.size >= 12) break
            }
        } else {
            val visited = HashSet<Int>(160)
            var step = 0
            while (step < 160 && sameLen.size < 12) {
                step++
                val idx = rng.nextInt(poolSize)
                if (!visited.add(idx)) continue
                val w = pool[idx]
                val k = WordDetailsHelper.resolveEntryKey(details, w.w)
                consider(w.w, k?.let { details[it]?.p })
            }
        }
        if (sameLen.size + otherLen.size < 3) {
            for ((k, v) in details) {
                consider(k, v.p)
                if (sameLen.size + otherLen.size >= 12) break
            }
        }
        return (sameLen.shuffled(rng) + otherLen.shuffled(rng)).take(3)
    }

    fun buildAgentQuestion(
        word: Word,
        pool: List<Word>,
        sentences: Map<String, List<List<String>>>,
        details: Map<String, WordDetail>,
        rng: Random = Random.Default,
    ): AgentQuestion? {
        val detailKey = WordDetailsHelper.resolveEntryKey(details, word.w)
        val validPhrases = detailKey?.let { details[it]?.p }.orEmpty()
            .filter { it.size >= 2 && isValidAgentPhrase(it[0], it[1]) }
            .sortedWith(
                compareByDescending<List<String>> { it[0].trim().split(WS_SPLIT_RE).size }
                    .thenByDescending { it[0].trim().length },
            )

        if (validPhrases.isNotEmpty()) {
            val sentKey = WordDetailsHelper.resolveEntryKey(sentences, word.w)
            val sentList = sentKey?.let { sentences[it] }.orEmpty()

            // 1. 优先：例句中完整包含多词短语，按最长搭配优先整条抠空并同步句首大小写
            for (pair in validPhrases) {
                val cleanPhrase = pair[0].trim()
                val zh = pair[1].trim()
                val phraseRe = Regex("(?<![A-Za-z'-])${Regex.escape(cleanPhrase)}(?![A-Za-z'-])", RegexOption.IGNORE_CASE)
                for (sent in sentList) {
                    if (sent.size < 2) continue
                    val en = sent[0]
                    val sentZh = sent[1]
                    val matches = phraseRe.findAll(en).toList()
                    if (matches.size != 1) continue
                    val m = matches[0]
                    if (isLikelyProperNameMatch(en, m.range.first, m.value, cleanPhrase)) continue
                    val before = en.substring(0, m.range.first)
                    val after = en.substring(m.range.last + 1)
                    if ((before + after).count { it in 'A'..'Z' || it in 'a'..'z' } < 8) continue
                    if (isAwkwardPhraseCut(before, after, cleanPhrase)) continue
                    val safeSentZh = if (sentZh.isNotBlank() && !clueLeaksAnswer(sentZh, cleanPhrase)) sentZh else ""
                    val finalClueZh = if (safeSentZh.isNotBlank()) "$safeSentZh（短语：$zh）" else zh
                    if (clueLeaksAnswer(finalClueZh, cleanPhrase)) continue
                    val rawDistractors = buildPhraseDistractors(word, cleanPhrase, zh, pool, details, rng)
                    if (rawDistractors.size < 3) continue
                    val atStart = isSentenceStartBlank(before)
                    val answerDisplay = if (atStart) capitalizeFirst(cleanPhrase) else cleanPhrase
                    val distractors = if (atStart) rawDistractors.map { capitalizeFirst(it) } else rawDistractors
                    val options = (distractors + answerDisplay).shuffled(rng)
                    return AgentQuestion(
                        word = word,
                        kind = "phrase-sentence",
                        before = before,
                        answer = answerDisplay,
                        after = after,
                        clueZh = finalClueZh,
                        options = options,
                        correctIndex = options.indexOf(answerDisplay),
                    )
                }
            }

            // 2. 其次：按短语中文释义四选一选整条英文短语
            for (pair in validPhrases) {
                val cleanPhrase = pair[0].trim()
                val zh = pair[1].trim()
                if (clueLeaksAnswer(zh, cleanPhrase)) continue
                val distractors = buildPhraseDistractors(word, cleanPhrase, zh, pool, details, rng)
                if (distractors.size < 3) continue
                val options = (distractors + cleanPhrase).shuffled(rng)
                return AgentQuestion(
                    word = word,
                    kind = "phrase",
                    before = "",
                    answer = cleanPhrase,
                    after = "",
                    clueZh = zh,
                    options = options,
                    correctIndex = options.indexOf(cleanPhrase),
                )
            }
        }

        // 3. 回退：真语料双语例句挖空（仅匹配原形词 + 大小写同步 + 严禁中文线索泄题与人名/专名/短词）
        val baseWord = word.w.trim()
        if (LOWER_SENT_TARGET_RE.matches(baseWord)) {
            val wordRegex = Regex("(?<![A-Za-z'-])${Regex.escape(baseWord)}(?![A-Za-z'-])", RegexOption.IGNORE_CASE)
            val sentKey = WordDetailsHelper.resolveEntryKey(sentences, baseWord)
            val sentList = sentKey?.let { sentences[it] }.orEmpty()
            for (pair in sentList) {
                if (pair.size < 2) continue
                val en = pair[0]
                val zh = pair[1]
                val matches = wordRegex.findAll(en).toList()
                if (matches.size != 1) continue
                val m = matches[0]
                if (isLikelyProperNameMatch(en, m.range.first, m.value, baseWord)) continue
                val before = en.substring(0, m.range.first)
                val after = en.substring(m.range.last + 1)
                if ((before + after).count { it in 'A'..'Z' || it in 'a'..'z' } < 8) continue
                val finalClueZh = zh.ifBlank { cleanZh(word.zh) }
                if (clueLeaksAnswer(finalClueZh, baseWord)) continue
                val rawDistractors = buildDistractors(word, pool, baseWord, rng)
                if (rawDistractors.size < 3) continue
                val atStart = isSentenceStartBlank(before)
                val answerDisplay = if (atStart) capitalizeFirst(baseWord) else baseWord
                val distractors = if (atStart) rawDistractors.map { capitalizeFirst(it) } else rawDistractors
                val options = (distractors + answerDisplay).shuffled(rng)
                return AgentQuestion(
                    word = word,
                    kind = "sentence",
                    before = before,
                    answer = answerDisplay,
                    after = after,
                    clueZh = finalClueZh,
                    options = options,
                    correctIndex = options.indexOf(answerDisplay),
                )
            }
        }
        return null
    }

    private fun buildDistractors(target: Word, pool: List<Word>, answer: String, rng: Random): List<String> {
        val ansLow = answer.lowercase()
        val pos = target.pos.split(':').first().trimEnd('.').lowercase()
        val samePos = pool.filter {
            it.w != target.w && it.w.lowercase() != ansLow &&
                it.pos.split(':').first().trimEnd('.').lowercase() == pos &&
                LOWER_WORD_RE.matches(it.w)
        }
        val fallback = pool.filter {
            it.w != target.w && it.w.lowercase() != ansLow && LOWER_WORD_RE.matches(it.w)
        }
        val source = if (samePos.size >= 3) samePos else fallback
        if (source.isEmpty()) return emptyList()
        val picks = mutableListOf<String>()
        val used = mutableSetOf(ansLow)
        var guard = 0
        while (picks.size < 3 && guard < 80) {
            guard++
            val cand = source[rng.nextInt(source.size)]
            if (used.add(cand.w.lowercase())) picks.add(cand.w)
        }
        return picks
    }

    fun comboMultiplier(streak: Int): Int = when {
        streak >= 10 -> 4
        streak >= 6 -> 3
        streak >= 3 -> 2
        else -> 1
    }

    fun agentRank(score: Int): String = when {
        score >= 20 -> "词海宗师"
        score >= 15 -> "破译大师"
        score >= 10 -> "语境猎手"
        score >= 5 -> "熟练译员"
        else -> "见习特工"
    }
}
