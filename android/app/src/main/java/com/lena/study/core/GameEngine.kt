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
    private val ALPHA_HYPHEN_RE = Regex("^[A-Za-z-]+$")
    private val VALID_PHRASE_RE = Regex("^[A-Za-z][A-Za-z' -]+[A-Za-z]$")
    private val WS_SPLIT_RE = Regex("\\s+")
    private val JUNK_PHRASES = setOf("ha ha", "bye bye", "oh no", "oh my")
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
        "^(?:['’]s\\b|\\s+(?:said|told|asked|replied|smiled|cried|shouted|laughed|whispered|nodded|answered|knows|knew|wants|wanted|likes|liked|loves|loved|lives|lived|works|worked|went|came|has|had|was|is|can|will|would|could|should|did|didn't|doesn't)\\b)",
        RegexOption.IGNORE_CASE,
    )

    fun isValidAgentPhrase(phrase: String, zh: String): Boolean {
        val clean = phrase.trim()
        val cleanClue = zh.trim()
        if (clean.length !in 5..42 || cleanClue.length < 2) return false
        if (!VALID_PHRASE_RE.matches(clean)) return false
        val parts = clean.split(WS_SPLIT_RE)
        if (parts.size !in 2..5) return false
        return clean.lowercase() !in JUNK_PHRASES
    }

    fun isLikelyProperNameMatch(sentence: String, matchIndex: Int, matchedText: String, baseTarget: String): Boolean {
        val baseFirst = baseTarget.trim().firstOrNull() ?: return false
        val matchedFirst = matchedText.firstOrNull() ?: return false
        if (baseFirst !in 'a'..'z' || matchedFirst !in 'A'..'Z') return false
        if (matchIndex > 0) return true
        if (baseTarget.trim().lowercase() in AMBIGUOUS_PROPER_NAMES) return true
        val after = sentence.substring((matchIndex + matchedText.length).coerceAtMost(sentence.length))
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

    fun pickWordleCandidate(words: List<Word>, exclude: Set<String>, seed: String? = null): Word? {
        val primary = words.filter { it.w.length in 5..7 && PURE_ALPHA.matches(it.w) && !exclude.contains(it.w) }
        val fallback = words.filter { it.w.length in 4..8 && PURE_ALPHA.matches(it.w) && !exclude.contains(it.w) }
        val list = when {
            primary.isNotEmpty() -> primary
            fallback.isNotEmpty() -> fallback
            else -> words.filter { it.w.length in 4..8 && PURE_ALPHA.matches(it.w) }
        }
        if (list.isEmpty()) return null
        val rng = if (seed != null) Random(seed.hashCode()) else Random.Default
        return list[rng.nextInt(list.size)]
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
                if (!seen.add(low) || !seenZh.add(zLow)) continue
                if (kotlin.math.abs(low.split(WS_SPLIT_RE).size - ansWordCount) <= 1) sameLen.add(clean)
                else otherLen.add(clean)
                break
            }
        }

        for (w in pool.shuffled(rng)) {
            val k = WordDetailsHelper.resolveEntryKey(details, w.w)
            consider(w.w, k?.let { details[it]?.p })
            if (sameLen.size >= 12) break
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

        if (validPhrases.isNotEmpty()) {
            val sentKey = WordDetailsHelper.resolveEntryKey(sentences, word.w)
            val sentList = sentKey?.let { sentences[it] }.orEmpty()

            // 1. 优先：例句中完整包含多词短语，整条抠空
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
                    val distractors = buildPhraseDistractors(word, m.value, zh, pool, details, rng)
                    if (distractors.size < 3) continue
                    val options = (distractors + m.value).shuffled(rng)
                    return AgentQuestion(
                        word = word,
                        kind = "phrase-sentence",
                        before = before,
                        answer = m.value,
                        after = after,
                        clueZh = if (sentZh.isNotBlank()) "$sentZh（短语：$zh）" else zh,
                        options = options,
                        correctIndex = options.indexOf(m.value),
                    )
                }
            }

            // 2. 其次：按短语中文释义四选一选整条英文短语
            for (pair in validPhrases) {
                val cleanPhrase = pair[0].trim()
                val zh = pair[1].trim()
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

        // 3. 回退：真语料双语例句挖空（严格防人名/专有名词、重复出现与连字符误抠）
        val wordRegex = Regex("(?<![A-Za-z'-])${Regex.escape(word.w)}(?![A-Za-z'-])", RegexOption.IGNORE_CASE)
        val sentKey = WordDetailsHelper.resolveEntryKey(sentences, word.w)
        val sentList = sentKey?.let { sentences[it] }.orEmpty()
        for (pair in sentList) {
            if (pair.size < 2) continue
            val en = pair[0]
            val zh = pair[1]
            val matches = wordRegex.findAll(en).toList()
            if (matches.size != 1) continue
            val m = matches[0]
            if (isLikelyProperNameMatch(en, m.range.first, m.value, word.w)) continue
            val distractors = buildDistractors(word, pool, m.value, rng)
            if (distractors.size < 3) continue
            val options = (distractors + m.value).shuffled(rng)
            return AgentQuestion(
                word = word,
                kind = "sentence",
                before = en.substring(0, m.range.first),
                answer = m.value,
                after = en.substring(m.range.last + 1),
                clueZh = zh,
                options = options,
                correctIndex = options.indexOf(m.value),
            )
        }
        return null
    }

    private fun buildDistractors(target: Word, pool: List<Word>, answer: String, rng: Random): List<String> {
        val ansLow = answer.lowercase()
        val pos = target.pos.split(':').first().trimEnd('.').lowercase()
        val samePos = pool.filter {
            it.w != target.w && it.w.lowercase() != ansLow &&
                it.pos.split(':').first().trimEnd('.').lowercase() == pos &&
                ALPHA_HYPHEN_RE.matches(it.w)
        }
        val fallback = pool.filter {
            it.w != target.w && it.w.lowercase() != ansLow && ALPHA_HYPHEN_RE.matches(it.w)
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
