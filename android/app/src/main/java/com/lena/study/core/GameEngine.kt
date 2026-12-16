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
    private val HAS_LETTER_RE = Regex("[A-Za-z]")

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

    fun buildAgentQuestion(
        word: Word,
        pool: List<Word>,
        sentences: Map<String, List<List<String>>>,
        details: Map<String, WordDetail>,
        rng: Random = Random.Default,
    ): AgentQuestion? {
        val detailKey = WordDetailsHelper.resolveEntryKey(details, word.w)
        val phrases = detailKey?.let { details[it]?.p }.orEmpty()
        val wordRegex = Regex("(?<![A-Za-z])${Regex.escape(word.w)}(?![A-Za-z])", RegexOption.IGNORE_CASE)

        for (pair in phrases) {
            if (pair.size < 2) continue
            val phrase = pair[0]
            val zh = pair[1]
            val m = wordRegex.find(phrase) ?: continue
            val before = phrase.substring(0, m.range.first)
            val after = phrase.substring(m.range.last + 1)
            if (!HAS_LETTER_RE.containsMatchIn(before + after)) continue
            val distractors = buildDistractors(word, pool, m.value, rng)
            if (distractors.size < 3) continue
            val options = (distractors + m.value).shuffled(rng)
            return AgentQuestion(
                word = word,
                kind = "phrase",
                before = before,
                answer = m.value,
                after = after,
                clueZh = zh,
                options = options,
                correctIndex = options.indexOf(m.value),
            )
        }

        val sentKey = WordDetailsHelper.resolveEntryKey(sentences, word.w)
        val sentList = sentKey?.let { sentences[it] }.orEmpty()
        for (pair in sentList) {
            if (pair.size < 2) continue
            val en = pair[0]
            val zh = pair[1]
            val m = wordRegex.find(en) ?: continue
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
