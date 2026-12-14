package com.lena.study.core

data class StoryCgEntry(
    val id: String,
    val book: String,
    val chapterIdx: Int, // -1 通用；0..5 所属章节
    val missionIdx: Int = -1, // -1 表示任意路线均触发；0..3 绑定对应主线支线
    val beatHint: Int = -1, // >= 0 表示关键节拍强锚定；-1 表示纯语义驱动
    val kind: String = "cg", // "cg" | "scene" | "char" | "sprite"
    val titleZh: String,
    val titleEn: String,
    val captionZh: String,
    val filePath: String, // 相对 art/story/ 或扩展图包根目录
    val isBundled: Boolean = true,
    val unlockHint: String,
    val keywords: List<String> = emptyList(),
    val speakers: List<String> = emptyList(),
    val moods: List<String> = emptyList(),
)

data class StoryQuest(
    val id: String,
    val title: String,
    val subtitle: String,
    val current: Int,
    val target: Int,
    val category: String, // "主线" | "CG收集" | "语境任务" | "支线探索"
) {
    val done: Boolean get() = current >= target
    val progress: Float get() = if (target <= 0) 1f else (current.toFloat() / target.toFloat()).coerceIn(0f, 1f)
}

object StoryCgCatalog {
    /** 内置精选 CG 与透明立绘（随 APK 离线可用）；下载扩展图包后会自动合并包内 100+ CG/场景清单。 */
    val bundledCgs: List<StoryCgEntry> = listOf(
        StoryCgEntry(
            id = "cg_cet6_01_station_rain",
            book = "cet6",
            chapterIdx = 0,
            missionIdx = -1,
            beatHint = 0,
            titleZh = "冻雨中的黄铜钥匙",
            titleEn = "A Brass Key in December Rain",
            captionZh = "十二月第一场冻雨落下，大衣衬里缝着的黄铜钥匙与明天的车票，重新打开了七年前的南埠站。",
            filePath = "cg/cg_cet6_01_station_rain.webp",
            unlockHint = "进入六级第 1 章《迟到七年的潮位》解锁",
            keywords = listOf("nanbu station", "brass key", "ticket", "freezing rain", "coat", "lining", "funeral", "platform", "南埠站", "车站", "黄铜钥匙", "车票", "冻雨", "大衣", "衬里"),
            moods = listOf("sad", "neutral"),
        ),
        StoryCgEntry(
            id = "cg_cet6_02_tide_paper",
            book = "cet6",
            chapterIdx = 0,
            missionIdx = -1,
            beatHint = -1,
            titleZh = "潮纸与一碗白粥",
            titleEn = "Tide Paper and Warm Porridge",
            captionZh = "调度台旁铅封拆开，00:43 的陆线记录紧挨着 00:40 的撤离单，墙上那道盐水潮位线再也藏不住了。",
            filePath = "cg/cg_cet6_02_tide_paper.webp",
            unlockHint = "读至六级第 1 章核对潮纸与白粥时解锁",
            keywords = listOf("porridge", "rice porridge", "tide paper", "lead seal", "dispatch desk", "00:43", "00:40", "clearance form", "salt water", "landline", "白粥", "潮纸", "铅封", "调度台", "撤离完成单", "盐水", "铁柜"),
            speakers = listOf("Su"),
            moods = listOf("think", "neutral"),
        ),
        StoryCgEntry(
            id = "cg_cet6_03_ferry_crossing",
            book = "cet6",
            chapterIdx = 2,
            missionIdx = 0,
            beatHint = -1,
            titleZh = "船尾旧盐秤与红灯",
            titleEn = "Salt Scales at the Stern",
            captionZh = "薄雾与暗潮间，闻芦把旧盐秤挪到船尾，护桩上的红灯映出二十六级浸在海水里的石阶。",
            filePath = "cg/cg_cet6_03_ferry_crossing.webp",
            unlockHint = "第 2 章选择「随闻芦跑最后一趟渡船」进入第 3 章解锁",
            keywords = listOf("ferry", "stern", "salt scale", "piling", "red lamp", "gangplank", "crossing", "wharf", "boat", "渡船", "盐秤", "船尾", "护桩", "码头", "渡口", "跳板"),
            speakers = listOf("Wen Lu", "Qin"),
            moods = listOf("sad", "neutral"),
        ),
        StoryCgEntry(
            id = "cg_cet6_04_gatehouse_lamp",
            book = "cet6",
            chapterIdx = 2,
            missionIdx = 1,
            beatHint = -1,
            titleZh = "发条灯下的三分钟",
            titleEn = "Three Minutes Slow",
            captionZh = "闸房窗台上的发条灯亮起，备用控制箱吐出的机器纸带与梁松的工作本拼出了开闸前的三分钟。",
            filePath = "cg/cg_cet6_04_gatehouse_lamp.webp",
            unlockHint = "第 2 章选择「陪阿岑取回控制箱记录」进入第 3 章解锁",
            keywords = listOf("gatehouse", "wind-up lamp", "machine print", "rivet", "work notebook", "gauge", "cable trench", "sluice", "liang song", "闸房", "发条灯", "备用柜", "控制箱", "工作本", "开闸", "梁松"),
            speakers = listOf("Cen", "Liang Song"),
            moods = listOf("think", "sad"),
        ),
        StoryCgEntry(
            id = "cg_cet6_08_school_corridor",
            book = "cet6",
            chapterIdx = 2,
            missionIdx = 2,
            beatHint = -1,
            titleZh = "走廊里晾干的练习簿",
            titleEn = "Notebooks in the Rainy Corridor",
            captionZh = "教室腾给了避潮的街坊，走廊墙上留着童年比个头的铅笔记号与七年前的借读申请。",
            filePath = "cg/cg_cet6_08_school_corridor.webp",
            unlockHint = "第 2 章选择安晴支线进入第 3 章解锁",
            keywords = listOf("school", "corridor", "classroom", "register", "roll call", "exercise book", "blackboard", "an qing", "学校", "走廊", "教室", "借读", "名册", "点名", "练习簿", "安晴"),
            speakers = listOf("An Qing"),
            moods = listOf("neutral", "think"),
        ),
        StoryCgEntry(
            id = "cg_cet6_07_clinic_cup",
            book = "cet6",
            chapterIdx = 2,
            missionIdx = 3,
            beatHint = -1,
            titleZh = "第一只干净的杯子",
            titleEn = "The First Clean Cup",
            captionZh = "氧气瓶编号一一系好记号，那只七年前递给呛水街坊的干净茶杯，如今成了最早入诊的时间证词。",
            filePath = "cg/cg_cet6_07_clinic_cup.webp",
            unlockHint = "第 2 章选择「和罗医生转运留观病人」进入第 3 章解锁",
            keywords = listOf("clinic", "dr. luo", "patient", "oxygen", "teacup", "clean cup", "ward", "medicine", "hospital", "observation", "admission", "诊所", "医务室", "罗医生", "病人", "氧气", "茶杯", "留观"),
            speakers = listOf("Luo"),
            moods = listOf("neutral", "sad"),
        ),
        StoryCgEntry(
            id = "cg_cet6_05_cadastral_hearing",
            book = "cet6",
            chapterIdx = 3,
            missionIdx = -1,
            beatHint = -1,
            titleZh = "面向会场的地籍图",
            titleEn = "Turning the Map to the Hall",
            captionZh = "听证会场长桌前，地籍图转向观众，被仓房正门遮住的窄巷与七十三户人家的门牌重见天日。",
            filePath = "cg/cg_cet6_05_cadastral_hearing.webp",
            unlockHint = "抵达六级第 4 章《谁来作证》听证会解锁",
            keywords = listOf("hearing", "council", "cadastral", "clerk", "meeting minutes", "vote", "representative", "microphone", "manifest", "testimony", "听证", "议事会", "地籍图", "表决", "记录员", "证词"),
            moods = listOf("angry", "think"),
        ),
        StoryCgEntry(
            id = "cg_cet6_06_salt_dawn_ending",
            book = "cet6",
            chapterIdx = 5,
            missionIdx = -1,
            beatHint = 0,
            titleZh = "盐线以北的破晓",
            titleEn = "Dawn North of the Salt Line",
            captionZh = "风暴潮退去后的清晨，海堤上的金色霞光照亮平静的海湾，每一条走过的证词都有了落脚处。",
            filePath = "cg/cg_cet6_06_salt_dawn_ending.webp",
            unlockHint = "通关六级任意一条完整结局路线解锁",
            keywords = listOf("dawn", "sea wall", "bay", "salt pond", "sunlight", "relocation", "new keys", "horizon", "破晓", "海堤", "海湾", "盐池", "霞光", "结局"),
            moods = listOf("smile", "neutral"),
        ),
        // 以下两张已提取为透明底二次元立绘（kind = "sprite"），仅用于人物叠加层与画廊典藏，绝不替代场景底图出现白底出戏
        StoryCgEntry(
            id = "char_lena_winter_coat",
            book = "cet6",
            chapterIdx = 1,
            missionIdx = -1,
            beatHint = -1,
            kind = "sprite",
            titleZh = "二次元立绘 · 冬日大衣的 Lena",
            titleEn = "Anime Standee · Lena in Winter Coat",
            captionZh = "手握黄铜钥匙与皮面笔记的冬装透明立绘，可随任意章节场景动态组合出场。",
            filePath = "anime_sprites/lena_winter_neutral.webp",
            unlockHint = "推进至六级第 2 章《黄铜钥匙只开一扇门》解锁",
            keywords = listOf("brass key", "notebook", "sleeve"),
            speakers = listOf("Lena"),
            moods = listOf("think", "neutral"),
        ),
        StoryCgEntry(
            id = "char_lena_umbrella_smile",
            book = "cet6",
            chapterIdx = 4,
            missionIdx = -1,
            beatHint = -1,
            kind = "sprite",
            titleZh = "二次元立绘 · 雨后微笑的 Lena",
            titleEn = "Anime Standee · Lena After the Rain",
            captionZh = "收起透明雨伞露出温和微笑的透明立绘，可随晴朗/尾声场景动态组合出场。",
            filePath = "anime_sprites/lena_winter_smile.webp",
            unlockHint = "推进至六级第 5 章解锁",
            keywords = listOf("umbrella"),
            speakers = listOf("Lena"),
            moods = listOf("smile", "blush"),
        ),
    )

    private val NOISE_EN_STOPWORDS: Set<String> = setOf(
        "a", "an", "the", "and", "or", "but", "if", "in", "on", "at", "to", "of", "by", "as", "for", "from", "with",
        "into", "onto", "over", "under", "above", "below", "between", "through", "across", "around", "about",
        "is", "are", "was", "were", "be", "been", "being", "have", "has", "had", "do", "does", "did",
        "go", "goes", "went", "gone", "going", "get", "got", "make", "made", "take", "took", "give", "gave",
        "come", "came", "keep", "kept", "put", "set", "let", "run", "ran", "see", "saw", "say", "said",
        "ask", "asked", "tell", "told", "talk", "speak", "call", "called", "look", "watch", "hear", "listen",
        "know", "knew", "think", "thought", "find", "found", "use", "used", "try", "tried", "need", "want",
        "move", "moved", "turn", "turned", "hold", "held", "wait", "walk", "stand", "standing", "sit", "stay",
        "work", "play", "open", "close", "closed", "start", "stop", "end", "begin", "continue", "leave", "left",
        "read", "write", "written", "check", "checked", "notice", "noticed", "clear", "clean", "pass", "push",
        "pull", "carry", "bring", "send", "help", "assist", "care", "save", "meet", "show", "follow", "reach",
        "who", "what", "when", "where", "why", "how", "this", "that", "these", "those", "here", "there",
        "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "first", "second", "last",
        "next", "other", "another", "same", "different", "new", "old", "young", "good", "bad", "great", "small",
        "large", "big", "little", "long", "short", "high", "low", "early", "late", "fast", "slow", "hard", "easy",
        "far", "near", "full", "empty", "free", "real", "true", "safe", "sure", "ready", "still", "again", "already",
        "out", "up", "down", "off", "away", "back", "front", "side", "top", "inside", "outside", "own", "all",
        "any", "some", "many", "much", "few", "more", "most", "every", "each", "both", "very", "just", "only",
        "now", "then", "today", "tomorrow", "yesterday", "before", "after", "while", "during", "until", "since",
        "day", "time", "year", "hour", "minute", "moment", "morning", "afternoon", "evening", "night", "dusk",
        "way", "place", "part", "thing", "point", "area", "group", "team", "world", "life", "home", "house",
        "room", "door", "wall", "floor", "window", "light", "dark", "bright", "warm", "cold", "cool", "dry", "wet",
        "quiet", "silent", "calm", "soft", "gentle", "kind", "glad", "happy", "smile", "smiling", "laugh", "sad",
        "worry", "worried", "angry", "hope", "relief", "thank", "thanks", "peace", "comfort", "surprise", "suddenly",
        "people", "person", "man", "woman", "men", "women", "child", "children", "boy", "girl", "family", "friend",
        "neighbor", "neighbour", "everyone", "somebody", "someone", "nobody", "hand", "eye", "eyes", "face", "voice",
        "head", "word", "words", "name", "names", "line", "page", "paper", "note", "list", "copy", "form", "mark",
        "sign", "signed", "file", "record", "plan", "air", "sky", "water", "rain", "wind", "sun", "lena",
        "could", "would", "should", "might", "must", "shall", "will", "something", "anything", "nothing",
        "everything", "public", "student", "teacher", "recording", "station", "panel",
    )

    private val NOISE_ZH_STOPWORDS: Set<String> = setOf(
        "微笑", "温暖", "安静", "清晨", "黄昏", "夜晚", "时间", "记录", "核对", "阅读", "翻看", "等待",
        "希望", "感谢", "发现", "突然", "沉默", "担心", "离开", "出发", "回来", "进入", "打开", "关门",
        "大家", "人们", "朋友", "家人", "这里", "那里", "开始", "结束", "最后", "第一", "孩子", "妇人",
        "路线", "道路", "工作", "办法", "事情", "地方", "问题", "回答", "声音", "今天", "明天", "昨天",
        "欣慰", "陪伴", "倾听", "平静", "晴朗", "晴天", "平安", "协助", "人手", "出门", "时刻", "期限",
        "名字", "姓名", "名单", "副本", "文件", "纸张", "窗户", "门口", "房间", "屋里", "外面", "里面",
        "五点", "四个人", "两个时间", "早上", "晚上", "下午", "中午",
    )

    // 6 本词书登场角色 -> 透明底精致二次元立绘原型映射（可与任意章节场景底图自由组合）
    private val SPEAKER_ANIME_ROLE: Map<String, String> = mapOf(
        "母亲" to "elder_woman",
        "妈妈" to "elder_woman",
        "Grandma" to "elder_woman",
        "Su" to "elder_woman",
        "Auntie Su" to "elder_woman",
        "Esther" to "elder_woman",
        "Fang" to "elder_woman",
        "Ma" to "elder_woman",
        "Ruth" to "gentle_woman",
        "Min" to "gentle_woman",
        "Ada" to "gentle_woman",
        "Elena" to "gentle_woman",
        "Qiao" to "gentle_woman",
        "Yun" to "gentle_woman",
        "Inez" to "gentle_woman",
        "Celia" to "gentle_woman",
        "Rose" to "gentle_woman",
        "An Qing" to "gentle_woman",
        "Lena" to "lena",
        "Ning" to "lena",
        "Mei" to "young_woman",
        "Jia" to "young_woman",
        "Lian" to "young_woman",
        "Nia" to "young_woman",
        "Huan" to "young_woman",
        "Lan" to "young_woman",
        "Teresa" to "young_woman",
        "Mina" to "young_woman",
        "June" to "young_woman",
        "Nessa" to "young_woman",
        "Bo" to "youth_boy",
        "Ben" to "youth_boy",
        "Jian" to "youth_boy",
        "Noah" to "youth_boy",
        "Jun" to "youth_boy",
        "Rui" to "youth_boy",
        "An" to "youth_boy",
        "Lin" to "youth_boy",
        "Fan" to "youth_boy",
        "Ke" to "youth_boy",
        "Sal" to "youth_boy",
        "Eli" to "youth_boy",
        "Omar" to "youth_boy",
        "Dev" to "youth_boy",
        "Mel" to "senior_man",
        "Wen" to "senior_man",
        "Wen Lu" to "senior_man",
        "Cen" to "senior_man",
        "Qian" to "senior_man",
        "Qin" to "senior_man",
        "Liang" to "senior_man",
        "Liang Song" to "senior_man",
        "Ren" to "senior_man",
        "Du" to "senior_man",
        "Pavel" to "senior_man",
        "Abe" to "doctor_man",
        "Luo" to "doctor_man",
        "Li" to "doctor_man",
        "Wei" to "doctor_man",
        "Jo" to "doctor_man",
        "Martin" to "doctor_man",
    )

    private val CAST_MODE_ANIME_ROLE: Map<String, String> = mapOf(
        "lena" to "lena",
        "minako" to "elder_woman",
        "codel" to "gentle_woman",
        "ayano" to "young_woman",
        "manager" to "senior_man",
        "mustafa" to "doctor_man",
        "sora" to "youth_boy",
        "ken" to "youth_boy",
    )

    /**
     * 可组合二次元立绘层（Layer 2）：
     * - 仅当底图（Layer 1）是纯场景（`activeCg == null || activeCg.kind == "scene"`）时才叠加透明立绘；
     * - 当底图是完整事件 CG（`kind == "cg"`）或自带场景的角色特写（`kind == "char"`）时返回 null，绝不叠人；
     * - 自动模式下纯环境旁白（无明确说话人/登场角色）返回 null，让场景氛围自然呼吸，避免生硬贴人。
     */
    fun resolveAnimeSpritePath(
        book: String,
        beat: GalBeat,
        activeStageCg: StoryCgEntry?,
        castMode: String = "auto",
    ): String? {
        if (activeStageCg != null && activeStageCg.kind != "scene") return null

        val role = if (castMode != "auto") {
            CAST_MODE_ANIME_ROLE[castMode] ?: "lena"
        } else {
            val spk = beat.speakerName?.trim()
            when {
                !spk.isNullOrEmpty() -> SPEAKER_ANIME_ROLE[spk] ?: "lena"
                beat.speaker == "对话" -> "lena"
                else -> return null // 纯环境旁白不硬塞立绘
            }
        }

        val mood = beat.mood.trim().lowercase()
        val normalizedBook = if (book == "cet6_full") "cet6" else book
        return when (role) {
            "elder_woman" -> if (mood == "smile" || mood == "smile-blush" || mood == "blush") {
                "anime_sprites/elder_woman_warm.webp"
            } else {
                "anime_sprites/elder_woman_serious.webp"
            }
            "gentle_woman" -> if (mood == "smile" || mood == "smile-blush") {
                "anime_sprites/gentle_woman_smile.webp"
            } else {
                "anime_sprites/gentle_woman_calm.webp"
            }
            "young_woman" -> "anime_sprites/young_woman_bright.webp"
            "senior_man" -> "anime_sprites/senior_man_steady.webp"
            "doctor_man" -> "anime_sprites/doctor_man_calm.webp"
            "youth_boy" -> if (mood == "angry" || mood == "sad" || mood == "think") {
                "anime_sprites/youth_boy_serious.webp"
            } else {
                "anime_sprites/youth_boy_bright.webp"
            }
            else -> when (normalizedBook) {
                "zk", "gk" -> if (mood == "think" || mood == "sad" || mood == "angry") {
                    "anime_sprites/lena_school_think.webp"
                } else {
                    "anime_sprites/lena_school_smile.webp"
                }
                "cet4", "ielts", "toefl" -> when (mood) {
                    "think" -> "anime_sprites/lena_winter_think.webp"
                    "smile", "smile-blush" -> "anime_sprites/lena_school_smile.webp"
                    else -> "anime_sprites/lena_casual_calm.webp"
                }
                else -> when (mood) {
                    "smile", "smile-blush", "blush" -> "anime_sprites/lena_winter_smile.webp"
                    "sad", "angry" -> "anime_sprites/lena_winter_sad.webp"
                    "think", "surprise" -> "anime_sprites/lena_winter_think.webp"
                    else -> "anime_sprites/lena_winter_neutral.webp"
                }
            }
        }
    }

    fun cgsForBook(book: String, manifest: StoryPackManifest?): List<StoryCgEntry> {
        val normalizedBook = if (book == "cet6_full") "cet6" else book
        val base = bundledCgs.filter { it.book == normalizedBook }
        val extra = manifest?.cgs.orEmpty().map { item ->
            StoryCgEntry(
                id = item.id,
                book = normalizedBook,
                chapterIdx = item.chapterIdx,
                missionIdx = item.missionIdx,
                beatHint = item.beatHint,
                kind = item.kind.ifBlank { "cg" },
                titleZh = item.titleZh.ifBlank { item.id },
                titleEn = item.titleEn,
                captionZh = item.captionZh,
                filePath = item.filePath,
                isBundled = false,
                unlockHint = item.unlockHint.ifBlank {
                    if (item.chapterIdx >= 0) "推进第 ${item.chapterIdx + 1} 章剧情解锁"
                    else if (item.kind == "char") "阅读本册角色对话解锁"
                    else "阅读本册剧情场景解锁"
                },
                keywords = item.keywords,
                speakers = item.speakers,
                moods = item.moods,
            )
        }
        val byId = LinkedHashMap<String, StoryCgEntry>()
        for (c in base) byId[c.id] = c
        for (c in extra) byId[c.id] = c
        return byId.values.toList()
    }

    const val ART_STYLE_ANIME = "anime"
    const val ART_STYLE_CLASSIC = "classic"

    private data class CompiledEntry(
        val entry: StoryCgEntry,
        val asciiRegexes: List<Regex>,
        val cjkKeywords: List<String>,
        val speakersLower: Set<String>,
        val moodsLower: Set<String>,
    )

    private fun isAsciiText(s: String): Boolean = s.all { it.code < 128 }

    private fun buildAsciiWordRegex(word: String): Regex {
        val pattern = when {
            word.length >= 4 && word.endsWith("y") && word[word.length - 2] !in "aeiou" ->
                "\\b${Regex.escape(word.dropLast(1))}(?:y|ies|ied|ying)\\b"
            word.length >= 4 && word.endsWith("e") && !word.endsWith("ee") ->
                "\\b${Regex.escape(word.dropLast(1))}(?:e|es|ed|ing)\\b"
            else ->
                "\\b${Regex.escape(word)}(?:s|es|ed|ing)?\\b"
        }
        return Regex(pattern)
    }

    private fun buildAsciiPhraseRegex(phrase: String): Regex {
        val parts = phrase.split(Regex("[\\s-]+")).filter { it.isNotEmpty() }
        val escaped = parts.mapIndexed { idx, p ->
            if (idx == parts.lastIndex) "${Regex.escape(p)}(?:s|es)?" else Regex.escape(p)
        }
        return Regex("\\b${escaped.joinToString("[\\s-]+")}\\b")
    }

    private fun compileEntries(entries: List<StoryCgEntry>): List<CompiledEntry> = entries.map { e ->
        val ascii = mutableListOf<Regex>()
        val cjk = mutableListOf<String>()
        val seen = HashSet<String>()
        for (kw in e.keywords) {
            val clean = kw.trim().lowercase()
            if (clean.isEmpty() || !seen.add(clean)) continue
            if (isAsciiText(clean)) {
                if (!clean.contains(' ') && !clean.contains('-')) {
                    if (clean.length < 3 || clean in NOISE_EN_STOPWORDS) continue
                    ascii.add(buildAsciiWordRegex(clean))
                } else {
                    val toks = clean.split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }
                    if (toks.isEmpty() || toks.all { it.length <= 2 || it in NOISE_EN_STOPWORDS }) continue
                    ascii.add(buildAsciiPhraseRegex(clean))
                }
            } else {
                // 中文词必须 >= 2 字且不在泛词停用表，杜绝单字“面/门/走/夜/雨/亮”全篇误触
                if (clean.length < 2 || clean in NOISE_ZH_STOPWORDS) continue
                cjk.add(clean)
            }
        }
        CompiledEntry(
            entry = e,
            asciiRegexes = ascii,
            cjkKeywords = cjk,
            speakersLower = e.speakers.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet(),
            moodsLower = e.moods.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet(),
        )
    }

    private val compiledCache = java.util.concurrent.ConcurrentHashMap<String, List<CompiledEntry>>()

    private fun compileEntriesCached(cacheKey: String, entries: List<StoryCgEntry>): List<CompiledEntry> {
        if (compiledCache.size > 24) compiledCache.clear()
        return compiledCache.getOrPut(cacheKey) { compileEntries(entries) }
    }

    private fun contentFingerprint(entries: List<StoryCgEntry>): Int {
        var h = 17
        for (e in entries) {
            h = 31 * h + e.id.hashCode()
            h = 31 * h + e.kind.hashCode()
            h = 31 * h + e.filePath.hashCode()
            h = 31 * h + e.keywords.hashCode()
            h = 31 * h + e.speakers.hashCode()
            h = 31 * h + e.moods.hashCode()
            h = 31 * h + e.chapterIdx
            h = 31 * h + e.missionIdx
            h = 31 * h + e.beatHint
        }
        return h
    }

    private fun countNonOverlappingAscii(regexes: List<Regex>, textLower: String): Int {
        val spans = mutableListOf<IntRange>()
        for (rx in regexes) {
            val m = rx.find(textLower) ?: continue
            val r = m.range
            if (spans.none { it.first <= r.last && r.first <= it.last }) {
                spans.add(r)
            }
        }
        return spans.size
    }

    private fun countNonOverlappingCjk(keywords: List<String>, textLower: String): Int {
        val spans = mutableListOf<IntRange>()
        for (sub in keywords) {
            val idx = textLower.indexOf(sub)
            if (idx < 0) continue
            val r = idx until (idx + sub.length)
            if (spans.none { it.first <= r.last && r.first <= it.last }) {
                spans.add(r)
            }
        }
        return spans.size
    }

    private fun countKeywordHits(c: CompiledEntry, textLower: String): Int =
        countNonOverlappingAscii(c.asciiRegexes, textLower) + countNonOverlappingCjk(c.cjkKeywords, textLower)

    private fun maxLanguageHits(c: CompiledEntry, textLower: String): Int =
        maxOf(countNonOverlappingAscii(c.asciiRegexes, textLower), countNonOverlappingCjk(c.cjkKeywords, textLower))

    /** 独立的永久收藏解锁资格判定：避免跨章或共通段语义借用提前剧透或误解锁其他支线/结局 CG。 */
    fun canUnlockCgOnBeat(cg: StoryCgEntry, path: List<Int>, isCommon: Boolean = false): Boolean {
        val chapterIdx = path.size
        val missionIdx = path.getOrNull(1) ?: -1
        if (cg.chapterIdx >= 0 && cg.chapterIdx != chapterIdx) return false
        if (isCommon && cg.missionIdx != -1) return false
        if (cg.missionIdx != -1 && (chapterIdx < 2 || cg.missionIdx != missionIdx)) return false
        return true
    }

    /**
     * 整章语义驱动 + 分层可组合配图规划器（精致二次元模式核心）：
     * 1. 严格章节与支线隔离：他章 CG/场景硬屏蔽（0% 跨章串图），透明立绘（kind="sprite"）绝不替代背景；
     * 2. 段落级上下文窗口：结合当前句高权重 + 同段上下文辅助权重，避免纯对话句丢场景、避免扩展段打乱锚点；
     * 3. 事件 CG vs 场景底图分层：有明确情节命中的事件 CG 直接全幅演出；无事件 CG 命中时选用本章最贴合的
     *    纯场景图（或返回 null 回退至上下文高清场景底图），并由 Layer 2 透明二次元立绘动态组合人物出场，
     *    彻底消除“白底出戏”与“单张人物图重复绑死背景”。
     */
    fun planAnimeArtForChapter(
        book: String,
        path: List<Int>,
        beats: List<GalBeat>,
        manifest: StoryPackManifest?,
        packRev: Int = 0,
    ): List<StoryCgEntry?> {
        if (beats.isEmpty()) return emptyList()
        val allBookCgs = cgsForBook(book, manifest)
        if (allBookCgs.isEmpty()) return List(beats.size) { null }

        val chapterIdx = path.size
        val missionIdx = path.getOrNull(1) ?: -1
        val normalizedBook = if (book == "cet6_full") "cet6" else book
        val fp = contentFingerprint(allBookCgs)
        val cacheKey = "$normalizedBook:v6:r$packRev:${manifest?.version ?: 0}:${allBookCgs.size}:$fp"
        val compiledAll = compileEntriesCached(cacheKey, allBookCgs)

        // 严格过滤 Layer 1 候选池：
        // - 屏蔽 sprite（仅用于 Layer 2 透明人物叠加）
        // - 仅允许当前章（及匹配支线）的 CG/scene/char，彻底消除跨章串图
        // - 区分共通段纯场景池与支线纯场景池，共通段绝不借用支线室内图
        val chapterEntries = compiledAll.filter { c ->
            val e = c.entry
            e.kind != "sprite" &&
                e.chapterIdx == chapterIdx &&
                (e.missionIdx == -1 || (chapterIdx >= 2 && e.missionIdx == missionIdx))
        }
        val globalScenes = compiledAll.filter { c ->
            val e = c.entry
            e.kind == "scene" && e.chapterIdx == -1 && e.missionIdx == -1
        }
        val globalCharCutins = compiledAll.filter { c ->
            val e = c.entry
            e.kind == "char" && e.chapterIdx == -1 && e.missionIdx == -1
        }
        if (chapterEntries.isEmpty() && globalScenes.isEmpty() && globalCharCutins.isEmpty()) return List(beats.size) { null }

        // 仅在开篇为正文首段的章节（0/1/3/5）允许 beatHint == 0 锚定（避免旧版图包中被扩充段推移的 beatHint 误触发）
        val beatZeroAllowsHint = chapterIdx in setOf(0, 1, 3, 5)

        val result = ArrayList<StoryCgEntry?>(beats.size)
        val lastUsedBeat = HashMap<String, Int>()
        var current: CompiledEntry? = null
        var currentPara = -1
        var prevIsCommon = false
        // 因果向后窗口：只累积当前段落「已读过」的句子，绝不提前偷看未读后文导致段内剧透！
        val seenParaBuf = StringBuilder()

        for (i in beats.indices) {
            val beat = beats[i]
            val pIdx = beat.paragraphIndex
            val exitedCommon = prevIsCommon && !beat.isCommon
            val samePara = pIdx == currentPara && !exitedCommon
            if (!samePara) {
                seenParaBuf.setLength(0)
            }
            if (exitedCommon) {
                // 共通段→支线跃迁：强制清空共通段 CG 残留
                current = null
            }

            val semZh = beat.semanticZh
            val narrEn = GalgameEngine.stripEnQuotes(beat.en)
            val narrZh = GalgameEngine.stripZhQuotes(semZh)
            val nonPresent = GalgameEngine.isNonPresentNarration(narrEn, narrZh)
            val beatLower = "${beat.en} $semZh".lowercase()
            val narrLower = "$narrEn $narrZh".lowercase()
            val (quotedEnRaw, quotedZhRaw) = GalgameEngine.extractQuotedByLang(beat.en, semZh)
            val quotedEnLower = quotedEnRaw.lowercase()
            val quotedZhLower = quotedZhRaw.lowercase()
            if (seenParaBuf.isNotEmpty()) seenParaBuf.append(' ')
            seenParaBuf.append(beatLower)
            val seenLower = seenParaBuf.toString()
            val speakerLower = beat.speakerName?.trim()?.lowercase().orEmpty()
            val moodLower = beat.mood.trim().lowercase()

            // 1) 在当前章事件 CG / 场景中寻找真实因果语义命中
            var bestMatch: CompiledEntry? = null
            var bestScore = Int.MIN_VALUE
            var bestDirectHits = 0
            var currentScore = Int.MIN_VALUE

            for (c in chapterEntries) {
                val e = c.entry
                // 共通段支线硬隔离：绝不触发 missionIdx != -1 的支线 CG/场景
                if (beat.isCommon && e.missionIdx != -1) continue

                val narrHits = countKeywordHits(c, narrLower)
                val fullHits = countKeywordHits(c, beatLower)
                // 按单语言独立统计引语内命中取 max，防止中英互译同一词在引语里被算作 2 次
                val quoteOnlyHits = if (narrHits == 0) {
                    maxOf(countKeywordHits(c, quotedEnLower), countKeywordHits(c, quotedZhLower))
                } else {
                    (fullHits - narrHits).coerceAtLeast(0)
                }
                val seenHits = if (samePara) countKeywordHits(c, seenLower) else fullHits
                val isCanonicalBeatZero = i == 0 && (e.id == "cg_cet6_01_station_rain" || e.id == "cg_cet6_06_salt_dawn_ending")
                val isBeatZeroAnchor = i == 0 && beatZeroAllowsHint && e.beatHint == 0 && e.missionIdx == -1 &&
                    (narrHits > 0 || isCanonicalBeatZero)

                // 首次触发事件 CG 必须满足：非回忆/计划时态（仅延续或两张指定开篇/结局锚定可豁免），且旁白直接命中（或引语内命中 >= 2 强词，或同段延续/真值首拍锚定）
                val isContinuingSame = samePara && current != null && e.id == current.entry.id && seenHits > 0
                if (!isContinuingSame && !isCanonicalBeatZero && nonPresent) continue
                if (narrHits == 0 && quoteOnlyHits < 2 && !isContinuingSame && !isBeatZeroAnchor) continue

                var score = 0
                if (e.missionIdx != -1 && e.missionIdx == missionIdx) score += 16
                else score += 10
                if (e.kind == "cg") score += 6
                if (isBeatZeroAnchor) score += 48

                if (narrHits > 0) {
                    score += (26 + (narrHits - 1) * 12).coerceAtMost(62)
                }
                if (quoteOnlyHits > 0) {
                    score += (12 + (quoteOnlyHits - 1) * 8).coerceAtMost(28)
                }
                if (seenHits > fullHits) {
                    score += (10 + (seenHits - fullHits - 1) * 5).coerceAtMost(20)
                }
                if (speakerLower.isNotEmpty() && speakerLower in c.speakersLower) score += 10
                if (moodLower.isNotEmpty() && moodLower in c.moodsLower) score += 4

                if (current != null && e.id == current.entry.id) {
                    if (samePara) score += 18
                    else score += 4
                } else {
                    val prevUse = lastUsedBeat[e.id]
                    if (prevUse != null && !samePara && i - prevUse <= 14) {
                        score -= 10
                    }
                }

                if (current != null && e.id == current.entry.id) {
                    currentScore = score
                }
                if (score > bestScore) {
                    bestScore = score
                    bestMatch = c
                    bestDirectHits = narrHits + (quoteOnlyHits / 2)
                }
            }

            // 2) 若当前章无直接命中，依次检查全局带场景角色特写（严格约束角色/旁白情绪，绝不跨角误触）与全局环境场景（带引语降权）
            if (bestMatch == null && globalCharCutins.isNotEmpty()) {
                for (c in globalCharCutins) {
                    val monoHits = maxLanguageHits(c, beatLower)
                    val totalHits = countKeywordHits(c, beatLower)
                    val speakerOk = speakerLower.isNotEmpty() && speakerLower in c.speakersLower
                    val moodOk = moodLower.isNotEmpty() && moodLower in c.moodsLower
                    val matchedChar = (speakerOk && totalHits >= 1) || (speakerLower.isEmpty() && moodOk && monoHits >= 2)
                    if (matchedChar) {
                        val prevUse = lastUsedBeat[c.entry.id]
                        if (prevUse != null && i - prevUse <= 16) continue
                        val score = 20 + totalHits * 10 + monoHits * 4 + (if (speakerOk) 12 else 0) + (if (moodOk) 4 else 0)
                        if (score > bestScore) {
                            bestScore = score
                            bestMatch = c
                            bestDirectHits = maxOf(monoHits, totalHits)
                        }
                    }
                }
            }
            if (bestMatch == null && globalScenes.isNotEmpty() && !nonPresent) {
                for (c in globalScenes) {
                    val narrHits = countKeywordHits(c, narrLower)
                    val fullHits = countKeywordHits(c, beatLower)
                    val quoteOnlyHits = if (narrHits == 0) {
                        maxOf(countKeywordHits(c, quotedEnLower), countKeywordHits(c, quotedZhLower))
                    } else {
                        (fullHits - narrHits).coerceAtLeast(0)
                    }
                    // 全局场景引语降权门控：若旁白无命中且仅引语命中 < 2，禁止触发
                    if (narrHits == 0 && quoteOnlyHits < 2) continue
                    val prevUse = lastUsedBeat[c.entry.id]
                    if (prevUse != null && i - prevUse <= 12) continue
                    val score = 14 + narrHits * 10 + quoteOnlyHits * 5
                    if (score > bestScore) {
                        bestScore = score
                        bestMatch = c
                        bestDirectHits = narrHits + (quoteOnlyHits / 2)
                    }
                }
            }

            // 3) 场景稳定延续与可组合底图决策：
            //    - 全局 char 特写绝不顺延到后续无关旁白；
            //    - 同段内若当前是本章事件 CG / 场景，保持连贯不乱跳；
            //    - 跨段且无任何事件 CG / 场景关键词命中时，直接返回 null（彻底禁用无关键词盲轮换，
            //      稳定停留在 VN 状态机锁定的当前真实场景底图 + Layer 2 透明二次元立绘）。
            val curIsGlobalChar = current != null && current.entry.chapterIdx == -1 && current.entry.kind == "char"
            val chosen: CompiledEntry? = when {
                bestMatch != null -> {
                    if (current != null && samePara && !curIsGlobalChar && current.entry.id != bestMatch.entry.id) {
                        val curSc = if (currentScore == Int.MIN_VALUE) 0 else currentScore
                        if (bestDirectHits >= 2 && bestScore >= curSc + 12) bestMatch
                        else if (current.entry.kind == "scene" && bestMatch.entry.kind == "cg" && bestDirectHits >= 1) bestMatch
                        else current
                    } else {
                        bestMatch
                    }
                }
                samePara && current != null && !curIsGlobalChar -> current
                else -> null
            }

            current = chosen
            currentPara = pIdx
            prevIsCommon = beat.isCommon
            if (chosen != null) {
                lastUsedBeat[chosen.entry.id] = i
            }
            result.add(chosen?.entry)
        }
        return result
    }

    /** 轻量单拍查询（兼容旧调用与单元测试）。 */
    fun matchCgForBeat(
        book: String,
        path: List<Int>,
        beatIdx: Int,
        manifest: StoryPackManifest?,
    ): StoryCgEntry? {
        val allBookCgs = cgsForBook(book, manifest).filter { it.kind != "sprite" }
        if (allBookCgs.isEmpty()) return null
        val chapterIdx = path.size
        val missionIdx = path.getOrNull(1) ?: -1
        val chapterCgs = allBookCgs
            .filter { cg -> cg.chapterIdx == chapterIdx && (cg.missionIdx == -1 || cg.missionIdx == missionIdx) }
            .sortedWith(compareBy<StoryCgEntry> { if (it.beatHint < 0) Int.MAX_VALUE else it.beatHint }.thenByDescending { it.missionIdx })

        if (chapterCgs.isEmpty()) return null
        val anchored = chapterCgs.filter { it.beatHint >= 0 }
        if (anchored.isNotEmpty() && beatIdx <= anchored.maxOf { it.beatHint } + 4) {
            return anchored.lastOrNull { it.beatHint <= beatIdx } ?: anchored.first()
        }
        return chapterCgs[(beatIdx / 8) % chapterCgs.size]
    }

    /** 生成当前词书的扩充多维剧情任务清单（主线推进 / 支线探索 / CG 收集 / 语境拼写）。 */
    fun evaluateBookQuests(
        book: String,
        routeSave: BookRouteSave,
        journalEntries: List<List<kotlinx.serialization.json.JsonPrimitive>>,
        unlockedCgs: Set<String>,
        allBookCgs: List<StoryCgEntry>,
    ): List<StoryQuest> {
        val chapterReached = (routeSave.path.size + 1).coerceAtMost(6)
        val completedRoutes = routeSave.completed.size
        val distinctMissions = buildSet {
            routeSave.path.getOrNull(1)?.let { add(it) }
            routeSave.completed.forEach { p -> p.getOrNull(1)?.let { add(it) } }
        }.size
        val cgCount = allBookCgs.size.coerceAtLeast(1)
        val unlockedInBook = allBookCgs.count { it.id in unlockedCgs }
        val journalCorrectWords = journalEntries.count { row ->
            val ok = row.getOrNull(2)?.content?.toLongOrNull() ?: 0L
            ok > 0L
        }
        val bookLabel = BOOK_LABELS[book] ?: book

        return listOf(
            StoryQuest(
                id = "$book:q_ch3",
                title = "深入调查（抵达第 3 章）",
                subtitle = "在《$bookLabel》主线中完成前两章抉择并展开现场调查",
                current = chapterReached.coerceAtMost(3),
                target = 3,
                category = "主线",
            ),
            StoryQuest(
                id = "$book:q_route1",
                title = "首次通关一条完整结局",
                subtitle = "走完第 1~6 章完整路线并见证结局",
                current = completedRoutes.coerceAtMost(1),
                target = 1,
                category = "主线",
            ),
            StoryQuest(
                id = "$book:q_missions4",
                title = "走遍 4 条不同支线视角",
                subtitle = "在第 2 章分别跟随 4 位关键人物收集完整证词",
                current = distinctMissions,
                target = 4,
                category = "支线探索",
            ),
            StoryQuest(
                id = "$book:q_routes12",
                title = "半数命运分叉达成（12/24 结局）",
                subtitle = "通过章节回溯体验不同立场带来的后果差异",
                current = completedRoutes.coerceAtMost(12),
                target = 12,
                category = "支线探索",
            ),
            StoryQuest(
                id = "$book:q_cg_first",
                title = "收录首张剧情 CG",
                subtitle = "推进剧情触发精美全幅 CG 演出并收入画廊",
                current = unlockedInBook.coerceAtMost(1),
                target = 1,
                category = "CG收集",
            ),
            StoryQuest(
                id = "$book:q_cg_all",
                title = "集齐当前已安装的全部 CG（$unlockedInBook/$cgCount）",
                subtitle = "下载扩展图包后会自动追加至 100+ 收集目标",
                current = unlockedInBook,
                target = cgCount,
                category = "CG收集",
            ),
            StoryQuest(
                id = "$book:q_journal15",
                title = "语境任务簿拼写达人（15 词）",
                subtitle = "在剧情语境任务簿中正确拼出 15 个章节重点词",
                current = journalCorrectWords.coerceAtMost(15),
                target = 15,
                category = "语境任务",
            ),
        )
    }
}
