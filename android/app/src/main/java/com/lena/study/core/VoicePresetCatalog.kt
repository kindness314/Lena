package com.lena.study.core

enum class VoiceGenderHint { ANY, FEMALE, MALE }

enum class VoicePresetCategory { CHARACTER, GENERAL }

data class VoicePreset(
    val id: String,
    val name: String,
    val subtitle: String,
    val category: VoicePresetCategory,
    val gender: VoiceGenderHint,
    val preferredLocale: String, // "en-US", "en-GB", "en-AU"
    val pitch: Float,
    val rateMultiplier: Float,
    val voiceSlot: Int = 0,
    val voiceNameHints: List<String> = emptyList(),
    val defaultProviderVoice: String,
    val openaiFallbackVoice: String,
    val previewEn: String,
)

data class SystemVoiceInfo(
    val name: String,
    val localeTag: String,
    val country: String,
    val isNetworkRequired: Boolean,
    val quality: Int,
    val features: Set<String> = emptySet(),
)

object VoicePresetCatalog {
    const val AUTO_PRESET_ID = "auto"

    private val KNOWN_MALE_TOKENS = listOf(
        "male", "-iom-", "-iol-", "-tpd-", "-gbb-", "-gbd-", "-rjs-", "-aub-", "-aud-", "-inm-", "baritone", "man",
    )
    private val KNOWN_FEMALE_TOKENS = listOf(
        "female", "-sfg-", "-tpf-", "-tpc-", "-iob-", "-iog-", "-gba-", "-gbc-", "-fis-", "-aua-", "-auc-", "woman",
    )

    val presets: List<VoicePreset> = listOf(
        // 5 位角色气质声线（风格调音预设 + 默认供应商音色映射）
        VoicePreset(
            id = "ling",
            name = "令 · 慵懒清雅",
            subtitle = "偏低舒缓女声 · 语速从容带诗意韵味（风格调音）",
            category = VoicePresetCategory.CHARACTER,
            gender = VoiceGenderHint.FEMALE,
            preferredLocale = "en-GB",
            pitch = 0.85f,
            rateMultiplier = 0.87f,
            voiceSlot = 2,
            voiceNameHints = listOf("gbc", "iog", "sfg"),
            defaultProviderVoice = "ling",
            openaiFallbackVoice = "shimmer",
            previewEn = "A cup of wine beneath the autumn moon, and a thousand miles of river mist unfold in quiet verse.",
        ),
        VoicePreset(
            id = "nearl",
            name = "耀光 · 凛然炽明",
            subtitle = "清亮笃定女声 · 吐字铿锵利落（风格调音）",
            category = VoicePresetCategory.CHARACTER,
            gender = VoiceGenderHint.FEMALE,
            preferredLocale = "en-GB",
            pitch = 0.96f,
            rateMultiplier = 1.04f,
            voiceSlot = 1,
            voiceNameHints = listOf("gba", "tpf", "fis"),
            defaultProviderVoice = "nearl",
            openaiFallbackVoice = "coral",
            previewEn = "Stand firm beside me; even in the darkest night, the radiant dawn shall break across the horizon.",
        ),
        VoicePreset(
            id = "mlynar",
            name = "玛恩纳 · 疲惫低沉",
            subtitle = "低沉克制男声 · 语速沉稳带倦意与威严（风格调音）",
            category = VoicePresetCategory.CHARACTER,
            gender = VoiceGenderHint.MALE,
            preferredLocale = "en-GB",
            pitch = 0.74f,
            rateMultiplier = 0.88f,
            voiceSlot = 0,
            voiceNameHints = listOf("gbd", "rjs", "iom", "iol"),
            defaultProviderVoice = "mlynar",
            openaiFallbackVoice = "onyx",
            previewEn = "The rain has not stopped since dusk. Put away the newspaper; some burdens are never spoken lightly.",
        ),
        VoicePreset(
            id = "kaltsit",
            name = "凯尔希 · 冷静理性",
            subtitle = "清冷平直女声 · 吐字干脆、节奏偏快（风格调音）",
            category = VoicePresetCategory.CHARACTER,
            gender = VoiceGenderHint.FEMALE,
            preferredLocale = "en-GB",
            pitch = 0.91f,
            rateMultiplier = 1.09f,
            voiceSlot = 0,
            voiceNameHints = listOf("fis", "tpc", "gba"),
            defaultProviderVoice = "kaltsit",
            openaiFallbackVoice = "sage",
            previewEn = "Observe the variables carefully before drawing conclusions. History rarely forgives impulse mistaken for reason.",
        ),
        VoicePreset(
            id = "lemuen",
            name = "蕾缪安 · 轻柔淡雅",
            subtitle = "轻柔清甜女声 · 语调舒缓带着笑意（风格调音）",
            category = VoicePresetCategory.CHARACTER,
            gender = VoiceGenderHint.FEMALE,
            preferredLocale = "en-US",
            pitch = 1.13f,
            rateMultiplier = 0.93f,
            voiceSlot = 3,
            voiceNameHints = listOf("iob", "tpf", "sfg"),
            defaultProviderVoice = "lemuen",
            openaiFallbackVoice = "nova",
            previewEn = "Take a slow breath by the window, and let the afternoon breeze carry away every lingering worry.",
        ),
        // 11 种通用喜闻乐见英文声线
        VoicePreset(
            id = "std_us_f",
            name = "标准美音女声",
            subtitle = "自然清晰美式女声 · 适合日常精听",
            category = VoicePresetCategory.GENERAL,
            gender = VoiceGenderHint.FEMALE,
            preferredLocale = "en-US",
            pitch = 1.00f,
            rateMultiplier = 1.00f,
            voiceSlot = 0,
            voiceNameHints = listOf("sfg", "tpf"),
            defaultProviderVoice = "nova",
            openaiFallbackVoice = "nova",
            previewEn = "Every small conversation adds up when you listen closely to the rhythm of natural English.",
        ),
        VoicePreset(
            id = "std_gb_f",
            name = "标准英音女声",
            subtitle = "典雅英伦女声 · 词重音与连读清晰",
            category = VoicePresetCategory.GENERAL,
            gender = VoiceGenderHint.FEMALE,
            preferredLocale = "en-GB",
            pitch = 1.00f,
            rateMultiplier = 0.98f,
            voiceSlot = 0,
            voiceNameHints = listOf("gba", "gbc"),
            defaultProviderVoice = "shimmer",
            openaiFallbackVoice = "shimmer",
            previewEn = "A quiet afternoon in London is the finest time to read a chapter without checking the clock.",
        ),
        VoicePreset(
            id = "std_us_m",
            name = "清亮美音男声",
            subtitle = "明朗干净美式男声 · 听力磨耳朵",
            category = VoicePresetCategory.GENERAL,
            gender = VoiceGenderHint.MALE,
            preferredLocale = "en-US",
            pitch = 0.94f,
            rateMultiplier = 1.00f,
            voiceSlot = 0,
            voiceNameHints = listOf("iol", "tpd"),
            defaultProviderVoice = "echo",
            openaiFallbackVoice = "echo",
            previewEn = "Let's walk through the main idea step by step and see how the word works in real speech.",
        ),
        VoicePreset(
            id = "std_gb_m",
            name = "沉稳英音男声",
            subtitle = "绅士质感英式男声 · 叙事与小说朗读",
            category = VoicePresetCategory.GENERAL,
            gender = VoiceGenderHint.MALE,
            preferredLocale = "en-GB",
            pitch = 0.86f,
            rateMultiplier = 0.95f,
            voiceSlot = 1,
            voiceNameHints = listOf("gbb", "rjs"),
            defaultProviderVoice = "fable",
            openaiFallbackVoice = "fable",
            previewEn = "The train pulled out of the station just as the fog began to settle along the harbour.",
        ),
        VoicePreset(
            id = "warm_healing",
            name = "温柔治愈女声",
            subtitle = "柔和暖色调 · 轻声伴读不累耳",
            category = VoicePresetCategory.GENERAL,
            gender = VoiceGenderHint.FEMALE,
            preferredLocale = "en-US",
            pitch = 1.06f,
            rateMultiplier = 0.91f,
            voiceSlot = 1,
            voiceNameHints = listOf("tpf", "iob"),
            defaultProviderVoice = "alloy",
            openaiFallbackVoice = "alloy",
            previewEn = "There is no rush today; learn a few words gently and let them stay with you.",
        ),
        VoicePreset(
            id = "news_anchor",
            name = "干练播音女声",
            subtitle = "清晰利落新闻腔 · 适合六级/雅思听力",
            category = VoicePresetCategory.GENERAL,
            gender = VoiceGenderHint.FEMALE,
            preferredLocale = "en-US",
            pitch = 0.98f,
            rateMultiplier = 1.07f,
            voiceSlot = 2,
            voiceNameHints = listOf("tpc", "sfg"),
            defaultProviderVoice = "coral",
            openaiFallbackVoice = "coral",
            previewEn = "Researchers announced a practical breakthrough in clean energy storage earlier this morning.",
        ),
        VoicePreset(
            id = "bright_girl",
            name = "元气少女",
            subtitle = "清脆明快高音 · 轻松有趣不犯困",
            category = VoicePresetCategory.GENERAL,
            gender = VoiceGenderHint.FEMALE,
            preferredLocale = "en-US",
            pitch = 1.19f,
            rateMultiplier = 1.05f,
            voiceSlot = 3,
            voiceNameHints = listOf("iob", "tpf"),
            defaultProviderVoice = "nova",
            openaiFallbackVoice = "nova",
            previewEn = "Hey, that new phrase actually sounds super natural once you say it out loud twice!",
        ),
        VoicePreset(
            id = "deep_radio",
            name = "低沉电台男声",
            subtitle = "深夜广播低音炮 · 沉静有氛围感",
            category = VoicePresetCategory.GENERAL,
            gender = VoiceGenderHint.MALE,
            preferredLocale = "en-US",
            pitch = 0.78f,
            rateMultiplier = 0.91f,
            voiceSlot = 1,
            voiceNameHints = listOf("iom", "tpd"),
            defaultProviderVoice = "onyx",
            openaiFallbackVoice = "onyx",
            previewEn = "Late-night streets are quiet enough to hear every footstep echo down the avenue.",
        ),
        VoicePreset(
            id = "bedtime_soft",
            name = "柔和晚安慢读",
            subtitle = "睡前轻缓低语速 · 适合跟读拆音节",
            category = VoicePresetCategory.GENERAL,
            gender = VoiceGenderHint.FEMALE,
            preferredLocale = "en-GB",
            pitch = 0.93f,
            rateMultiplier = 0.82f,
            voiceSlot = 2,
            voiceNameHints = listOf("gbc", "gba"),
            defaultProviderVoice = "shimmer",
            openaiFallbackVoice = "shimmer",
            previewEn = "Close the window, listen slowly, and let each syllable settle in your memory.",
        ),
        VoicePreset(
            id = "academic_uk",
            name = "学术讲座英音",
            subtitle = "克制清晰的英式学术口吻 · 托福/雅思精读",
            category = VoicePresetCategory.GENERAL,
            gender = VoiceGenderHint.MALE,
            preferredLocale = "en-GB",
            pitch = 0.90f,
            rateMultiplier = 0.98f,
            voiceSlot = 0,
            voiceNameHints = listOf("gbd", "gbb"),
            defaultProviderVoice = "ash",
            openaiFallbackVoice = "ash",
            previewEn = "To evaluate this argument, we must distinguish correlation from causal evidence.",
        ),
        VoicePreset(
            id = "sunny_au",
            name = "爽朗澳音",
            subtitle = "明朗澳洲英语 · 拓展真实多口音听力",
            category = VoicePresetCategory.GENERAL,
            gender = VoiceGenderHint.ANY,
            preferredLocale = "en-AU",
            pitch = 1.02f,
            rateMultiplier = 1.02f,
            voiceSlot = 0,
            voiceNameHints = listOf("aua", "auc", "aub"),
            defaultProviderVoice = "ballad",
            openaiFallbackVoice = "alloy",
            previewEn = "The coastal breeze makes the morning walk feel effortless from start to finish.",
        ),
    )

    val characterPresets: List<VoicePreset> = presets.filter { it.category == VoicePresetCategory.CHARACTER }
    val generalPresets: List<VoicePreset> = presets.filter { it.category == VoicePresetCategory.GENERAL }

    fun find(id: String?): VoicePreset? {
        if (id.isNullOrBlank() || id == AUTO_PRESET_ID) return null
        return presets.firstOrNull { it.id == id }
    }

    fun effectiveProviderVoice(
        presetId: String,
        overrides: Map<String, String>,
        fallbackVoice: String,
    ): String {
        val override = overrides[presetId]?.trim()
        if (!override.isNullOrEmpty()) return override
        val preset = find(presetId)
        return preset?.defaultProviderVoice ?: fallbackVoice.trim().ifEmpty { "alloy" }
    }

    fun inferGender(voice: SystemVoiceInfo): VoiceGenderHint {
        val lowerName = voice.name.lowercase()
        val lowerFeatures = voice.features.joinToString(" ").lowercase()
        val combined = "$lowerName $lowerFeatures"
        if (KNOWN_MALE_TOKENS.any { combined.contains(it) }) return VoiceGenderHint.MALE
        if (KNOWN_FEMALE_TOKENS.any { combined.contains(it) }) return VoiceGenderHint.FEMALE
        return VoiceGenderHint.ANY
    }

    /**
     * 为指定预设或口音从本机可用英文语音中挑选最契合的发音人。
     * 通过声线特征 + 槽位索引，确保同一手机上有多个英文语音包时，不同角色能真正选中不同发音人。
     */
    fun selectBestSystemVoice(
        voices: List<SystemVoiceInfo>,
        accent: String,
        preset: VoicePreset?,
        strictOffline: Boolean,
        explicitVoiceName: String = "",
    ): SystemVoiceInfo? {
        val englishVoices = voices.filter { it.localeTag.lowercase().startsWith("en") }
        val pool = if (strictOffline) englishVoices.filter { !it.isNetworkRequired } else englishVoices
        if (pool.isEmpty()) return null

        if (explicitVoiceName.isNotBlank()) {
            pool.firstOrNull { it.name == explicitVoiceName }?.let { return it }
        }

        val targetCountry = when {
            preset != null -> preset.preferredLocale.substringAfter('-', "US").uppercase()
            accent == "gb" -> "GB"
            else -> "US"
        }

        if (preset == null) {
            return pool.sortedWith(
                compareByDescending<SystemVoiceInfo> { it.country.equals(targetCountry, ignoreCase = true) }
                    .thenByDescending { !it.isNetworkRequired }
                    .thenByDescending { it.quality }
                    .thenBy { it.name },
            ).firstOrNull()
        }

        // 先按性别与名提示排序，再在同类高分池内用 voiceSlot 区分不同角色
        val scored = pool.map { v ->
            val inferred = inferGender(v)
            val genderScore = when {
                preset.gender == VoiceGenderHint.ANY -> 1
                inferred == preset.gender -> 3
                inferred == VoiceGenderHint.ANY -> 1
                else -> 0
            }
            val hintIdx = preset.voiceNameHints.indexOfFirst { hint ->
                v.name.lowercase().contains(hint.lowercase())
            }
            val hintScore = if (hintIdx >= 0) (preset.voiceNameHints.size - hintIdx) else 0
            val countryScore = if (v.country.equals(targetCountry, ignoreCase = true)) 2 else 0
            val offlineScore = if (!v.isNetworkRequired) 1 else 0
            ScoredVoice(v, genderScore, hintScore, countryScore, offlineScore)
        }.sortedWith(
            compareByDescending<ScoredVoice> { it.genderScore }
                .thenByDescending { it.hintScore }
                .thenByDescending { it.countryScore }
                .thenByDescending { it.offlineScore }
                .thenByDescending { it.voice.quality }
                .thenBy { it.voice.name },
        )

        // 如果直接命中了专属 voiceNameHints，优先返回最匹配的
        if (scored.first().hintScore > 0) return scored.first().voice

        // 否则在性别与口音同档候选中按 voiceSlot 轮选，拉不同角色声线差异
        val topTier = scored.filter { it.genderScore == scored.first().genderScore }
        return topTier[preset.voiceSlot % topTier.size].voice
    }

    private data class ScoredVoice(
        val voice: SystemVoiceInfo,
        val genderScore: Int,
        val hintScore: Int,
        val countryScore: Int,
        val offlineScore: Int,
    )
}
