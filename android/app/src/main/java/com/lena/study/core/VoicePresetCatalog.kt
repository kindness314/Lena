package com.lena.study.core

enum class VoiceGenderHint { ANY, FEMALE, MALE }

enum class VoicePresetCategory { CHARACTER, GENERAL }

data class KokoroSpeaker(
    val sid: Int,
    val code: String,
    val label: String,
    val accent: String, // "US" or "GB"
    val gender: VoiceGenderHint,
    val styleNote: String,
)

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
    val kokoroSid: Int,
    val kokoroRateMultiplier: Float = 1.0f,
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

    /** kokoro-int8-multi-lang-v1_0 官方 28 位英美原生神经说话人（sid 0..27）。 */
    val kokoroSpeakers: List<KokoroSpeaker> = listOf(
        KokoroSpeaker(0, "af_alloy", "Alloy", "US", VoiceGenderHint.FEMALE, "清亮均衡美音女声"),
        KokoroSpeaker(1, "af_aoede", "Aoede", "US", VoiceGenderHint.FEMALE, "优雅叙事美音女声"),
        KokoroSpeaker(2, "af_bella", "Bella", "US", VoiceGenderHint.FEMALE, "自然明澈美音女声"),
        KokoroSpeaker(3, "af_heart", "Heart", "US", VoiceGenderHint.FEMALE, "轻柔甜暖女声（高人气）"),
        KokoroSpeaker(4, "af_jessica", "Jessica", "US", VoiceGenderHint.FEMALE, "干练现代美音女声"),
        KokoroSpeaker(5, "af_kore", "Kore", "US", VoiceGenderHint.FEMALE, "清脆利落美音女声"),
        KokoroSpeaker(6, "af_nicole", "Nicole", "US", VoiceGenderHint.FEMALE, "轻声柔和耳语女声"),
        KokoroSpeaker(7, "af_nova", "Nova", "US", VoiceGenderHint.FEMALE, "明快活力美音女声"),
        KokoroSpeaker(8, "af_river", "River", "US", VoiceGenderHint.FEMALE, "低柔松弛女声"),
        KokoroSpeaker(9, "af_sarah", "Sarah", "US", VoiceGenderHint.FEMALE, "标准播音美音女声"),
        KokoroSpeaker(10, "af_sky", "Sky", "US", VoiceGenderHint.FEMALE, "轻盈元气少女音"),
        KokoroSpeaker(11, "am_adam", "Adam", "US", VoiceGenderHint.MALE, "清亮稳健美音男声"),
        KokoroSpeaker(12, "am_echo", "Echo", "US", VoiceGenderHint.MALE, "温和清爽美音男声"),
        KokoroSpeaker(13, "am_eric", "Eric", "US", VoiceGenderHint.MALE, "自然口语美音男声"),
        KokoroSpeaker(14, "am_fenrir", "Fenrir", "US", VoiceGenderHint.MALE, "厚实沉着美音男声"),
        KokoroSpeaker(15, "am_liam", "Liam", "US", VoiceGenderHint.MALE, "年轻明朗美音男声"),
        KokoroSpeaker(16, "am_michael", "Michael", "US", VoiceGenderHint.MALE, "醇厚美式播音男声"),
        KokoroSpeaker(17, "am_onyx", "Onyx", "US", VoiceGenderHint.MALE, "低沉磁性电台男声"),
        KokoroSpeaker(18, "am_puck", "Puck", "US", VoiceGenderHint.MALE, "活泼机敏美音男声"),
        KokoroSpeaker(19, "am_santa", "Santa", "US", VoiceGenderHint.MALE, "慈祥低缓长者男声"),
        KokoroSpeaker(20, "bf_alice", "Alice", "GB", VoiceGenderHint.FEMALE, "清冷理性英音女声"),
        KokoroSpeaker(21, "bf_emma", "Emma", "GB", VoiceGenderHint.FEMALE, "端庄凛然英音女声"),
        KokoroSpeaker(22, "bf_isabella", "Isabella", "GB", VoiceGenderHint.FEMALE, "温润偏低英音女声"),
        KokoroSpeaker(23, "bf_lily", "Lily", "GB", VoiceGenderHint.FEMALE, "典雅明澈英伦女声"),
        KokoroSpeaker(24, "bm_daniel", "Daniel", "GB", VoiceGenderHint.MALE, "沉稳绅士英音男声"),
        KokoroSpeaker(25, "bm_fable", "Fable", "GB", VoiceGenderHint.MALE, "学术叙事英音男声"),
        KokoroSpeaker(26, "bm_george", "George", "GB", VoiceGenderHint.MALE, "低沉沧桑英音大叔"),
        KokoroSpeaker(27, "bm_lewis", "Lewis", "GB", VoiceGenderHint.MALE, "爽朗英式男声"),
    )

    fun findKokoroSpeaker(sid: Int): KokoroSpeaker? = kokoroSpeakers.firstOrNull { it.sid == sid }

    val presets: List<VoicePreset> = listOf(
        // 5 位角色气质声线（装好 Kokoro 后走独立原生神经说话人，彻底告别系统 TTS 变声）
        VoicePreset(
            id = "ling",
            name = "令 · 慵懒清雅",
            subtitle = "Kokoro bf_isabella · 温润偏低英音女声，语速从容优雅",
            category = VoicePresetCategory.CHARACTER,
            gender = VoiceGenderHint.FEMALE,
            preferredLocale = "en-GB",
            pitch = 0.85f,
            rateMultiplier = 0.87f,
            voiceSlot = 2,
            voiceNameHints = listOf("gbc", "iog", "sfg"),
            defaultProviderVoice = "ling",
            openaiFallbackVoice = "shimmer",
            kokoroSid = 22, // bf_isabella
            kokoroRateMultiplier = 0.92f,
            previewEn = "A cup of wine beneath the autumn moon, and a thousand miles of river mist unfold in quiet verse.",
        ),
        VoicePreset(
            id = "nearl",
            name = "耀光 · 凛然炽明",
            subtitle = "Kokoro bf_emma · 端庄明朗英音女声，吐字铿锵利落",
            category = VoicePresetCategory.CHARACTER,
            gender = VoiceGenderHint.FEMALE,
            preferredLocale = "en-GB",
            pitch = 0.96f,
            rateMultiplier = 1.04f,
            voiceSlot = 1,
            voiceNameHints = listOf("gba", "tpf", "fis"),
            defaultProviderVoice = "nearl",
            openaiFallbackVoice = "coral",
            kokoroSid = 21, // bf_emma
            kokoroRateMultiplier = 1.02f,
            previewEn = "Stand firm beside me; even in the darkest night, the radiant dawn shall break across the horizon.",
        ),
        VoicePreset(
            id = "mlynar",
            name = "玛恩纳 · 疲惫低沉",
            subtitle = "Kokoro bm_george · 低沉沧桑英音男声，克制带威严与倦意",
            category = VoicePresetCategory.CHARACTER,
            gender = VoiceGenderHint.MALE,
            preferredLocale = "en-GB",
            pitch = 0.74f,
            rateMultiplier = 0.88f,
            voiceSlot = 0,
            voiceNameHints = listOf("gbd", "rjs", "iom", "iol"),
            defaultProviderVoice = "mlynar",
            openaiFallbackVoice = "onyx",
            kokoroSid = 26, // bm_george
            kokoroRateMultiplier = 0.91f,
            previewEn = "The rain has not stopped since dusk. Put away the newspaper; some burdens are never spoken lightly.",
        ),
        VoicePreset(
            id = "kaltsit",
            name = "凯尔希 · 冷静理性",
            subtitle = "Kokoro bf_alice · 清冷克制英音女声，节奏干脆精准",
            category = VoicePresetCategory.CHARACTER,
            gender = VoiceGenderHint.FEMALE,
            preferredLocale = "en-GB",
            pitch = 0.91f,
            rateMultiplier = 1.09f,
            voiceSlot = 0,
            voiceNameHints = listOf("fis", "tpc", "gba"),
            defaultProviderVoice = "kaltsit",
            openaiFallbackVoice = "sage",
            kokoroSid = 20, // bf_alice
            kokoroRateMultiplier = 1.05f,
            previewEn = "Observe the variables carefully before drawing conclusions. History rarely forgives impulse mistaken for reason.",
        ),
        VoicePreset(
            id = "lemuen",
            name = "蕾缪安 · 轻柔淡雅",
            subtitle = "Kokoro af_heart · 轻柔甜暖女声，语调舒缓带着笑意",
            category = VoicePresetCategory.CHARACTER,
            gender = VoiceGenderHint.FEMALE,
            preferredLocale = "en-US",
            pitch = 1.13f,
            rateMultiplier = 0.93f,
            voiceSlot = 3,
            voiceNameHints = listOf("iob", "tpf", "sfg"),
            defaultProviderVoice = "lemuen",
            openaiFallbackVoice = "nova",
            kokoroSid = 3, // af_heart
            kokoroRateMultiplier = 0.95f,
            previewEn = "Take a slow breath by the window, and let the afternoon breeze carry away every lingering worry.",
        ),
        // 11 种通用喜闻乐见英文声线（各自映射独立 Kokoro 神经说话人）
        VoicePreset(
            id = "std_us_f",
            name = "标准美音女声",
            subtitle = "Kokoro af_bella · 自然清晰美式女声，适合日常精听",
            category = VoicePresetCategory.GENERAL,
            gender = VoiceGenderHint.FEMALE,
            preferredLocale = "en-US",
            pitch = 1.00f,
            rateMultiplier = 1.00f,
            voiceSlot = 0,
            voiceNameHints = listOf("sfg", "tpf"),
            defaultProviderVoice = "nova",
            openaiFallbackVoice = "nova",
            kokoroSid = 2, // af_bella
            kokoroRateMultiplier = 1.00f,
            previewEn = "Every small conversation adds up when you listen closely to the rhythm of natural English.",
        ),
        VoicePreset(
            id = "std_gb_f",
            name = "标准英音女声",
            subtitle = "Kokoro bf_lily · 典雅英伦女声，词重音与连读清晰",
            category = VoicePresetCategory.GENERAL,
            gender = VoiceGenderHint.FEMALE,
            preferredLocale = "en-GB",
            pitch = 1.00f,
            rateMultiplier = 0.98f,
            voiceSlot = 0,
            voiceNameHints = listOf("gba", "gbc"),
            defaultProviderVoice = "shimmer",
            openaiFallbackVoice = "shimmer",
            kokoroSid = 23, // bf_lily
            kokoroRateMultiplier = 0.98f,
            previewEn = "A quiet afternoon in London is the finest time to read a chapter without checking the clock.",
        ),
        VoicePreset(
            id = "std_us_m",
            name = "清亮美音男声",
            subtitle = "Kokoro am_adam · 明朗干净美式男声，听力磨耳朵",
            category = VoicePresetCategory.GENERAL,
            gender = VoiceGenderHint.MALE,
            preferredLocale = "en-US",
            pitch = 0.94f,
            rateMultiplier = 1.00f,
            voiceSlot = 0,
            voiceNameHints = listOf("iol", "tpd"),
            defaultProviderVoice = "echo",
            openaiFallbackVoice = "echo",
            kokoroSid = 11, // am_adam
            kokoroRateMultiplier = 1.00f,
            previewEn = "Let's walk through the main idea step by step and see how the word works in real speech.",
        ),
        VoicePreset(
            id = "std_gb_m",
            name = "沉稳英音男声",
            subtitle = "Kokoro bm_daniel · 绅士质感英式男声，叙事与小说朗读",
            category = VoicePresetCategory.GENERAL,
            gender = VoiceGenderHint.MALE,
            preferredLocale = "en-GB",
            pitch = 0.86f,
            rateMultiplier = 0.95f,
            voiceSlot = 1,
            voiceNameHints = listOf("gbb", "rjs"),
            defaultProviderVoice = "fable",
            openaiFallbackVoice = "fable",
            kokoroSid = 24, // bm_daniel
            kokoroRateMultiplier = 0.96f,
            previewEn = "The train pulled out of the station just as the fog began to settle along the harbour.",
        ),
        VoicePreset(
            id = "warm_healing",
            name = "温柔治愈女声",
            subtitle = "Kokoro af_nicole · 轻柔暖色调，伴读不累耳",
            category = VoicePresetCategory.GENERAL,
            gender = VoiceGenderHint.FEMALE,
            preferredLocale = "en-US",
            pitch = 1.06f,
            rateMultiplier = 0.91f,
            voiceSlot = 1,
            voiceNameHints = listOf("tpf", "iob"),
            defaultProviderVoice = "alloy",
            openaiFallbackVoice = "alloy",
            kokoroSid = 6, // af_nicole
            kokoroRateMultiplier = 0.94f,
            previewEn = "There is no rush today; learn a few words gently and let them stay with you.",
        ),
        VoicePreset(
            id = "news_anchor",
            name = "干练播音女声",
            subtitle = "Kokoro af_sarah · 清晰利落新闻腔，适合六级/雅思听力",
            category = VoicePresetCategory.GENERAL,
            gender = VoiceGenderHint.FEMALE,
            preferredLocale = "en-US",
            pitch = 0.98f,
            rateMultiplier = 1.07f,
            voiceSlot = 2,
            voiceNameHints = listOf("tpc", "sfg"),
            defaultProviderVoice = "coral",
            openaiFallbackVoice = "coral",
            kokoroSid = 9, // af_sarah
            kokoroRateMultiplier = 1.05f,
            previewEn = "Researchers announced a practical breakthrough in clean energy storage earlier this morning.",
        ),
        VoicePreset(
            id = "bright_girl",
            name = "元气少女",
            subtitle = "Kokoro af_sky · 清脆明快少女音，轻松有趣不犯困",
            category = VoicePresetCategory.GENERAL,
            gender = VoiceGenderHint.FEMALE,
            preferredLocale = "en-US",
            pitch = 1.19f,
            rateMultiplier = 1.05f,
            voiceSlot = 3,
            voiceNameHints = listOf("iob", "tpf"),
            defaultProviderVoice = "nova",
            openaiFallbackVoice = "nova",
            kokoroSid = 10, // af_sky
            kokoroRateMultiplier = 1.04f,
            previewEn = "Hey, that new phrase actually sounds super natural once you say it out loud twice!",
        ),
        VoicePreset(
            id = "deep_radio",
            name = "低沉电台男声",
            subtitle = "Kokoro am_onyx · 深夜广播低音炮，沉静有氛围感",
            category = VoicePresetCategory.GENERAL,
            gender = VoiceGenderHint.MALE,
            preferredLocale = "en-US",
            pitch = 0.78f,
            rateMultiplier = 0.91f,
            voiceSlot = 1,
            voiceNameHints = listOf("iom", "tpd"),
            defaultProviderVoice = "onyx",
            openaiFallbackVoice = "onyx",
            kokoroSid = 17, // am_onyx
            kokoroRateMultiplier = 0.92f,
            previewEn = "Late-night streets are quiet enough to hear every footstep echo down the avenue.",
        ),
        VoicePreset(
            id = "bedtime_soft",
            name = "柔和晚安慢读",
            subtitle = "Kokoro af_river · 低柔松弛慢语速，适合睡前跟读",
            category = VoicePresetCategory.GENERAL,
            gender = VoiceGenderHint.FEMALE,
            preferredLocale = "en-GB",
            pitch = 0.93f,
            rateMultiplier = 0.82f,
            voiceSlot = 2,
            voiceNameHints = listOf("gbc", "gba"),
            defaultProviderVoice = "shimmer",
            openaiFallbackVoice = "shimmer",
            kokoroSid = 8, // af_river
            kokoroRateMultiplier = 0.85f,
            previewEn = "Close the window, listen slowly, and let each syllable settle in your memory.",
        ),
        VoicePreset(
            id = "academic_uk",
            name = "学术讲座英音",
            subtitle = "Kokoro bm_fable · 克制清晰的英式学术口吻，托福/雅思精读",
            category = VoicePresetCategory.GENERAL,
            gender = VoiceGenderHint.MALE,
            preferredLocale = "en-GB",
            pitch = 0.90f,
            rateMultiplier = 0.98f,
            voiceSlot = 0,
            voiceNameHints = listOf("gbd", "gbb"),
            defaultProviderVoice = "ash",
            openaiFallbackVoice = "ash",
            kokoroSid = 25, // bm_fable
            kokoroRateMultiplier = 0.98f,
            previewEn = "To evaluate this argument, we must distinguish correlation from causal evidence.",
        ),
        VoicePreset(
            id = "sunny_au",
            name = "爽朗英式男声",
            subtitle = "Kokoro bm_lewis · 明朗英伦男声，拓展真实多口音听力",
            category = VoicePresetCategory.GENERAL,
            gender = VoiceGenderHint.MALE,
            preferredLocale = "en-GB",
            pitch = 1.02f,
            rateMultiplier = 1.02f,
            voiceSlot = 0,
            voiceNameHints = listOf("aua", "auc", "aub"),
            defaultProviderVoice = "ballad",
            openaiFallbackVoice = "alloy",
            kokoroSid = 27, // bm_lewis
            kokoroRateMultiplier = 1.02f,
            previewEn = "The coastal breeze makes the morning walk feel effortless from start to finish.",
        ),
    )

    val characterPresets: List<VoicePreset> = presets.filter { it.category == VoicePresetCategory.CHARACTER }
    val generalPresets: List<VoicePreset> = presets.filter { it.category == VoicePresetCategory.GENERAL }

    fun find(id: String?): VoicePreset? {
        if (id.isNullOrBlank() || id == AUTO_PRESET_ID) return null
        return presets.firstOrNull { it.id == id }
    }

    fun resolveKokoroSid(
        presetId: String,
        accent: String,
        explicitSpeakerId: Int = -1,
    ): Int {
        if (explicitSpeakerId in 0 until kokoroSpeakers.size) return explicitSpeakerId
        val preset = find(presetId)
        if (preset != null) return preset.kokoroSid
        return if (accent == "gb") 21 else 3 // bf_emma (GB) or af_heart (US)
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

        if (scored.first().hintScore > 0) return scored.first().voice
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
