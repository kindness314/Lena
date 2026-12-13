package com.lena.study.core

data class StructuredWordInfo(
    val senses: List<Pair<String, String>>,
    val phrases: List<Pair<String, String>>,
    val forms: List<String>,
)

data class AdvancedHook(
    val kind: String,
    val text: String,
    val zh: String,
)

data class TextToken(
    val text: String,
    val lemma: String? = null,
    val isTarget: Boolean = false,
    val startOffset: Int = 0,
)

object WordDetailsHelper {
    private val WORD_REGEX = Regex("[A-Za-z]+(?:['’\\-][A-Za-z]+)*")

    fun <T> resolveEntryKey(map: Map<String, T>, word: String): String? {
        if (word.isEmpty()) return null
        if (map.containsKey(word)) return word
        val low = word.lowercase()
        if (map.containsKey(low)) return low
        val cap = low.replaceFirstChar { it.uppercaseChar() }
        if (map.containsKey(cap)) return cap
        return null
    }

    fun resolveWord(surface: String, forms: Map<String, String>, lookup: Map<String, LookupEntry>): String? {
        val clean = surface.trim().replace("’", "'")
        if (clean.isEmpty()) return null
        resolveEntryKey(lookup, clean)?.let { return it }
        val low = clean.lowercase()
        forms[low]?.let { lemma ->
            return resolveEntryKey(lookup, lemma) ?: lemma
        }
        return null
    }

    fun getWordInfo(
        word: String,
        lookup: Map<String, LookupEntry>,
        details: Map<String, WordDetail>,
        fallbackZh: String? = null,
    ): StructuredWordInfo {
        val detailKey = resolveEntryKey(details, word)
        val detail = detailKey?.let { details[it] }
        val lookupKey = resolveEntryKey(lookup, word)
        val entry = lookupKey?.let { lookup[it] }

        val senses = if (!detail?.s.isNullOrEmpty()) {
            detail!!.s.mapNotNull { pair ->
                if (pair.size >= 2) pair[0] to pair[1] else null
            }
        } else {
            val raw = (entry?.zh?.takeIf { it.isNotBlank() } ?: fallbackZh.orEmpty())
                .split('；', ';', '\n')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            val defaultPos = entry?.pos?.trim()?.takeIf { it.isNotEmpty() }?.let {
                if (it.endsWith(".")) it else "$it."
            }.orEmpty()
            raw.mapIndexed { i, zh -> (if (i == 0) defaultPos else "") to zh }
        }

        val phrases = detail?.p.orEmpty().mapNotNull { pair ->
            if (pair.size >= 2) pair[0] to pair[1] else null
        }

        return StructuredWordInfo(
            senses = senses,
            phrases = phrases,
            forms = detail?.x.orEmpty(),
        )
    }

    fun pickAdvancedHook(info: StructuredWordInfo): AdvancedHook? {
        info.phrases.firstOrNull()?.let { (en, zh) ->
            return AdvancedHook("phrase", en, zh)
        }
        if (info.senses.size >= 2) {
            val (pos, zh) = info.senses[1]
            return AdvancedHook("sense", pos.ifEmpty { "拓展义" }, zh)
        }
        return null
    }

    fun annotateText(
        text: String,
        forms: Map<String, String>,
        lookup: Map<String, LookupEntry>,
        targets: Set<String>,
    ): List<TextToken> {
        val out = mutableListOf<TextToken>()
        var cursor = 0
        for (m in WORD_REGEX.findAll(text)) {
            if (m.range.first > cursor) {
                out.add(TextToken(text.substring(cursor, m.range.first), startOffset = cursor))
            }
            val raw = m.value
            val lemma = resolveWord(raw, forms, lookup) ?: raw.lowercase()
            val hit = targets.contains(lemma) || targets.contains(raw) || targets.contains(raw.lowercase())
            out.add(TextToken(text = raw, lemma = lemma, isTarget = hit, startOffset = m.range.first))
            cursor = m.range.last + 1
        }
        if (cursor < text.length) {
            out.add(TextToken(text.substring(cursor), startOffset = cursor))
        }
        return out
    }

    /** 从整段英文中按点击偏移优先定位包含目标词形的完整原句，避免同段多次出现同一词时总抽第一句。 */
    fun extractContextSentence(paragraph: String, surface: String, charOffset: Int = -1): String? {
        val trimmed = paragraph.trim()
        val cleanSurface = surface.trim()
        if (trimmed.isEmpty() || cleanSurface.isEmpty()) return null
        val sentences = GalgameEngine.splitEnSentences(trimmed)
        if (charOffset >= 0 && sentences.size > 1) {
            var searchFrom = 0
            for (s in sentences) {
                val idx = paragraph.indexOf(s, searchFrom)
                if (idx >= 0) {
                    val end = idx + s.length
                    if (charOffset in idx..end) return s
                    searchFrom = end
                }
            }
        }
        val targetRe = Regex("(?<![A-Za-z])${Regex.escape(cleanSurface)}(?![A-Za-z])", RegexOption.IGNORE_CASE)
        return sentences.firstOrNull { targetRe.containsMatchIn(it) } ?: trimmed.take(240)
    }
}
