package com.lena.study.core

data class ResolvedScene(
    val titleEn: String,
    val titleZh: String,
    val text: List<Pair<String, String>>,
    val choices: List<StoryChoice>,
    val commonParaStart: Int = 0,
    val commonParaEnd: Int = 0,
    val chapterIdx: Int = -1,
)

data class BackdropInfo(
    val file: String,
    val label: String,
)

data class GalBeat(
    val index: Int,
    val speaker: String,
    val speakerName: String?,
    val en: String,
    val zh: String,
    val backdropFile: String,
    val backdropLabel: String,
    val mood: String,
    val paragraphIndex: Int = 0,
    val classicBackdropFile: String = backdropFile,
    val classicBackdropLabel: String = backdropLabel,
    val isCommon: Boolean = false,
    val zhIsParagraph: Boolean = false,
) {
    val semanticZh: String get() = if (zhIsParagraph) "" else zh
}

object GalgameEngine {
    // 25 张真实存在的公版高清场景背景（全部位于 assets/art/story/）
    private val SCHOOL = BackdropInfo("moon-school.webp", "校门后的教学楼")
    private val SCHOOL_HALL = BackdropInfo("school-hall.webp", "校舍走廊")
    private val SCHOOL_YARD = BackdropInfo("school-yard.webp", "教学楼前操场")
    private val CLASSROOM = BackdropInfo("school-classroom.webp", "教室课桌与黑板")
    private val ART_ROOM = BackdropInfo("school-atelier.webp", "美术教室")
    private val STAGE = BackdropInfo("auditorium.webp", "礼堂空舞台")
    private val STORAGE = BackdropInfo("storage-room.webp", "器材库房")
    private val SHELVES = BackdropInfo("archive-shelves.webp", "档案阅览室书架")
    private val MEETING = BackdropInfo("meeting-room.webp", "会议室")
    private val MICROPHONES = BackdropInfo("microphone-room.webp", "听证与录音长桌")
    private val CLINIC = BackdropInfo("clinic.webp", "医务室")
    private val STATION = BackdropInfo("station.webp", "车站入口广场")
    private val RAINY_STATION = BackdropInfo("salt-station-rain.webp", "雨夜中的南埠站")
    private val HIGH_ROAD = BackdropInfo("salt-upper-road.webp", "阴天围墙长街")
    private val SIDE_STREET = BackdropInfo("riverside-road.webp", "河畔住宅弯道")
    private val SHOPS = BackdropInfo("shopping-street.webp", "沿街商铺步道")
    private val STOREFRONT = BackdropInfo("shopfront.webp", "街边小店")
    private val CAFE = BackdropInfo("cafe-terrace.webp", "咖啡馆露台")
    private val RAIN_STREET = BackdropInfo("rainy-street.webp", "大雨街巷")
    private val RIVER = BackdropInfo("bell-river.webp", "树影河道与木桥")
    private val BRIDGE = BackdropInfo("bridge.webp", "红栏杆桥面")
    private val BANK = BackdropInfo("lake-park.webp", "临水木栈道")
    private val SHIP = BackdropInfo("ship-corridor.webp", "船舱走道")
    private val DECK = BackdropInfo("ship-sunset.webp", "落日船舷与港口")
    private val COAST = BackdropInfo("salt-coast-dusk.webp", "晚霞盐滩与海岸")
    private val HARBOR_MIST = BackdropInfo("bg_cet6_harbor_mist.webp", "晨雾渔港木桩与灯影")
    private val DISPATCH_OFFICE = BackdropInfo("bg_cet6_dispatch_office.webp", "南埠站旧调度室")
    private val HOME_KITCHEN = BackdropInfo("bg_home_kitchen_warm.webp", "温馨室内餐桌")

    val ALL_BACKDROPS: List<BackdropInfo> = listOf(
        SCHOOL, SCHOOL_HALL, SCHOOL_YARD, CLASSROOM, ART_ROOM, STAGE, STORAGE,
        SHELVES, MEETING, MICROPHONES, CLINIC, STATION, RAINY_STATION, HIGH_ROAD,
        SIDE_STREET, SHOPS, STOREFRONT, CAFE, RAIN_STREET, RIVER, BRIDGE, BANK,
        SHIP, DECK, COAST, HARBOR_MIST, DISPATCH_OFFICE, HOME_KITCHEN,
    )

    /**
     * 精致二次元模式专用：25 张经典场景底图 -> 100% 纯无人物 2D 二次元背景映射。
     * 3 张原生纯二次元底图（bg_cet6_dispatch_office / bg_cet6_harbor_mist / bg_home_kitchen_warm）保持原路径；
     * 经典漫画式模式不走此映射，保持原版经典底图与漫画立绘完全独立。
     */
    val ANIME_BACKDROP_MAP: Map<String, String> = mapOf(
        "moon-school.webp" to "anime_bgs/moon-school.webp",
        "school-hall.webp" to "anime_bgs/school-hall.webp",
        "school-yard.webp" to "anime_bgs/school-yard.webp",
        "school-classroom.webp" to "anime_bgs/school-classroom.webp",
        "school-atelier.webp" to "anime_bgs/school-atelier.webp",
        "auditorium.webp" to "anime_bgs/auditorium.webp",
        "storage-room.webp" to "anime_bgs/storage-room.webp",
        "archive-shelves.webp" to "anime_bgs/archive-shelves.webp",
        "meeting-room.webp" to "anime_bgs/meeting-room.webp",
        "microphone-room.webp" to "anime_bgs/microphone-room.webp",
        "clinic.webp" to "anime_bgs/clinic.webp",
        "station.webp" to "anime_bgs/station.webp",
        "salt-station-rain.webp" to "anime_bgs/salt-station-rain.webp",
        "salt-upper-road.webp" to "anime_bgs/salt-upper-road.webp",
        "riverside-road.webp" to "anime_bgs/riverside-road.webp",
        "shopping-street.webp" to "anime_bgs/shopping-street.webp",
        "shopfront.webp" to "anime_bgs/shopfront.webp",
        "cafe-terrace.webp" to "anime_bgs/cafe-terrace.webp",
        "rainy-street.webp" to "anime_bgs/rainy-street.webp",
        "bell-river.webp" to "anime_bgs/bell-river.webp",
        "bridge.webp" to "anime_bgs/bridge.webp",
        "lake-park.webp" to "anime_bgs/lake-park.webp",
        "ship-corridor.webp" to "anime_bgs/ship-corridor.webp",
        "ship-sunset.webp" to "anime_bgs/ship-sunset.webp",
        "salt-coast-dusk.webp" to "anime_bgs/salt-coast-dusk.webp",
    )

    fun animeBackdropFor(file: String): String = ANIME_BACKDROP_MAP[file] ?: file

    private val BOOK_LENA_OUTFITS = mapOf(
        "zk" to "school-uniform",
        "gk" to "jacket-school",
        "cet4" to "jacket-skirt",
        "cet6" to "jacket-pants",
        "cet6_full" to "jacket-pants",
        "ielts" to "dress",
        "toefl" to "casual",
    )

    // 6 本词书 34 位真实登场说话人 -> 8 位日系立绘角色映射（与 Web 版 sprites.ts 一致）
    private val SPEAKER_CAST: Map<String, String> = mapOf(
        "母亲" to "minako",
        "妈妈" to "minako",
        "Grandma" to "minako",
        "Su" to "minako",
        "Esther" to "minako",
        "Ruth" to "codel",
        "Lena" to "lena",
        "Mei" to "ayano",
        "Ning" to "lena",
        "Jia" to "ayano",
        "Min" to "codel",
        "Lian" to "ayano",
        "Ada" to "codel",
        "Elena" to "codel",
        "Nia" to "ayano",
        "Qiao" to "codel",
        "Huan" to "ayano",
        "Bo" to "sora",
        "Ben" to "ken",
        "Jian" to "sora",
        "Noah" to "sora",
        "Jun" to "sora",
        "Rui" to "sora",
        "An" to "ken",
        "Lin" to "sora",
        "Mel" to "manager",
        "Wen" to "manager",
        "Wen Lu" to "manager",
        "Abe" to "mustafa",
        "Cen" to "manager",
        "Luo" to "mustafa",
        "Qian" to "manager",
        "Li" to "mustafa",
        "An Qing" to "manager",
        "Qin" to "manager",
        "Fan" to "ken",
    )

    // 按名称长度降序排列并预编译词边界正则，避免运行期重复分配 Regex
    private val LONG_SPEAKER_REGEXES: List<Pair<String, Regex>> = SPEAKER_CAST.keys
        .filter { it.length >= 3 }
        .sortedByDescending { it.length }
        .map { name -> name to Regex("\\b${Regex.escape(name)}\\b") }
    private val MOTHER_SPEAKER_RE = Regex("\\b(?:your mother|my mother|mother)\\b|母亲|妈妈", RegexOption.IGNORE_CASE)

    private val SPEECH_VERBS = "(?:said|asked|replied|answered|whispered|murmured|called|added|told|laughed|sighed|noted|warned|offered|suggested|promised|explained|read)"
    private val SPEAKER_BEFORE = Regex("\\b([A-Z][a-z]+(?:\\s+[A-Z][a-z]+)?)\\s+$SPEECH_VERBS\\b")
    private val SPEAKER_AFTER = Regex("[”’\"](?:\\s*,\\s*|\\s+)(?:$SPEECH_VERBS\\s+)?([A-Z][a-z]+(?:\\s+[A-Z][a-z]+)?)\\s+$SPEECH_VERBS\\b")
    private val SPEAKER_INVERTED = Regex("\\b$SPEECH_VERBS\\s+([A-Z][a-z]+(?:\\s+[A-Z][a-z]+)?)\\b")
    private val EN_SENTENCE_SPLIT = Regex("(?<!\\b(?:Mr|Ms|Mrs|Dr|St)\\.)(?<=[.!?][”’\"]?)\\s+(?=[A-Z“‘\"])")
    private val ZH_SENTENCE_SPLIT = Regex("(?<=[。！？])(?![”’\"」』])|(?<=[。！？][”’\"」』])(?!(?:[她他我]|[\\u4e00-\\u9fa5]{1,3})(?:说|问|答|道|笑|喊|叫|叹|回|接|补|低声|轻声|笑着|点点头|摇摇头)[，。：])")
    private val QUOTE_RE = Regex("[“”‘’「」\"]")
    private val DIGIT_RE = Regex("\\d")
    private val ZH_NUM_RE = Regex("[\\d零一二三四五六七八九十百千]")
    private val SPEAKER_STOP = setOf(
        "The", "This", "That", "There", "Here", "When", "While", "After", "Before", "Once",
        "Then", "Nobody", "Someone", "Somebody", "Everyone", "Everybody", "Another", "One",
        "Two", "Three", "He", "She", "They", "We", "You", "It", "Her", "His", "Our", "My",
        "Your", "Its", "Both", "Each", "All", "Some", "Most", "Many", "Few", "Still", "Only",
        "An", "A", "In", "On", "At", "To", "Of", "As", "By", "No", "So", "If", "Or",
        "Who", "What", "Which", "Where", "Why", "How",
    )

    private val BLUSH_RE = Regex("\\b(?:blush\\w*|shy\\w*|embarrass\\w*|awkward\\w*|flush\\w*|warmth)\\b|脸红|羞|不好意思", RegexOption.IGNORE_CASE)
    private val ANGRY_RE = Regex("\\b(?:angr\\w*|furious|protest\\w*|refus\\w*|deni\\w*|argued?|shout\\w*|demand\\w*|warn\\w*|sternly|firmly)\\b|生气|怒|抗议|反驳|警告", RegexOption.IGNORE_CASE)
    private val SURPRISE_RE = Regex("\\b(?:surpris\\w*|gasp\\w*|sudden\\w*|shock\\w*|stared|blinked)\\b|惊|突然|愣", RegexOption.IGNORE_CASE)
    private val THINK_RE = Regex("\\b(?:read(?:ing|er|s)?|note(?:s|d|book|pad)?|ledger|letter|page|list|check\\w*|record\\w*|archive|study|studying|wonder\\w*|think\\w*|thought|memor\\w*|script)\\b|翻看|笔记|账本|信纸|核对|记录|思考", RegexOption.IGNORE_CASE)
    private val SMILE_RE = Regex("\\b(?:smil\\w*|laugh\\w*|warm\\w*|glad|relief|relieved|thank\\w*|welcome|bright\\w*|hope\\w*|gentle|kind(?:ly|ness)?|cheer\\w*|grin\\w*|happy|happily)\\b|笑|开心|温暖|感谢|欣慰", RegexOption.IGNORE_CASE)
    private val SAD_RE = Regex("\\b(?:rain\\w*|cold|dark\\w*|sorry|fear\\w*|worri\\w*|anxious|afraid|broken|lost|cry\\w*|tears?|silent|silence|danger\\w*|funeral|storm\\w*|fail\\w*|tired|weary|sad\\w*|trouble\\w*|threat\\w*)\\b|忧|怕|沉默|担心|疲惫|难过|遗憾", RegexOption.IGNORE_CASE)

    /** 精确复刻 `src/views/campaign-art.ts` 的 6 册 × 全章节场景图序列。 */
    fun chapterBackdrops(book: String, path: List<Int>): List<BackdropInfo> {
        val m = path.getOrElse(1) { 0 }.coerceIn(0, 3)
        return when (book) {
            "zk" -> when (path.size) {
                0 -> listOf(SCHOOL, SCHOOL_YARD, SCHOOL_HALL, STAGE)
                1 -> listOf(STAGE, SCHOOL_HALL, ART_ROOM, STORAGE)
                2 -> listOf(
                    listOf(STAGE, SCHOOL_HALL, CLASSROOM),
                    listOf(STAGE, ART_ROOM, STORAGE),
                    listOf(SCHOOL_HALL, SCHOOL, STAGE),
                    listOf(STAGE, STORAGE, SCHOOL_HALL),
                )[m]
                3 -> listOf(STAGE, STORAGE, SCHOOL_HALL)
                4 -> listOf(SCHOOL_HALL, STAGE, SCHOOL)
                else -> listOf(
                    listOf(STAGE, CLASSROOM, SCHOOL_HALL),
                    listOf(STAGE, ART_ROOM, SCHOOL_HALL),
                    listOf(STAGE, SCHOOL_HALL, SCHOOL),
                    listOf(STAGE, STORAGE, SCHOOL_YARD),
                )[m]
            }
            "gk" -> when (path.size) {
                0 -> listOf(STORAGE, MEETING, SHELVES)
                1 -> listOf(SHELVES, STORAGE, MEETING)
                2 -> listOf(
                    listOf(STORAGE, SHELVES, MEETING),
                    listOf(MEETING, SIDE_STREET, STORAGE),
                    listOf(BRIDGE, SIDE_STREET, RIVER),
                    listOf(SHOPS, STOREFRONT, STORAGE),
                )[m]
                3 -> listOf(MEETING, SHELVES, STORAGE)
                4 -> listOf(STORAGE, MEETING, SHOPS)
                else -> listOf(
                    listOf(SHELVES, MEETING, STORAGE),
                    listOf(MEETING, STAGE, CAFE),
                    listOf(BRIDGE, RIVER, SIDE_STREET),
                    listOf(STOREFRONT, SHOPS, STAGE),
                )[m]
            }
            "cet4" -> when (path.size) {
                0 -> listOf(MICROPHONES, SHOPS, MEETING, RAIN_STREET)
                1 -> listOf(MEETING, MICROPHONES, STATION, SHOPS)
                2 -> listOf(
                    listOf(STATION, SIDE_STREET, SHOPS),
                    listOf(STOREFRONT, STORAGE, MICROPHONES),
                    listOf(STAGE, STORAGE, MICROPHONES),
                    listOf(STOREFRONT, SHOPS, CAFE),
                )[m]
                3 -> listOf(MICROPHONES, MEETING, STAGE)
                4 -> listOf(MICROPHONES, STAGE, MEETING)
                else -> listOf(
                    listOf(MICROPHONES, STATION, SIDE_STREET),
                    listOf(MICROPHONES, STOREFRONT, MEETING),
                    listOf(STAGE, MICROPHONES, STORAGE),
                    listOf(MICROPHONES, CAFE, STOREFRONT),
                )[m]
            }
            "ielts" -> when (path.size) {
                0 -> listOf(BANK, SHIP, STATION, CAFE)
                1 -> listOf(SHIP, HARBOR_MIST, MEETING, BANK)
                2 -> listOf(
                    listOf(BANK, BRIDGE, SHIP),
                    listOf(STORAGE, SHIP, BANK),
                    listOf(RIVER, BANK, BRIDGE),
                    listOf(STATION, BANK, SHIP),
                )[m]
                3 -> listOf(MICROPHONES, MEETING, BANK)
                4 -> listOf(MEETING, BRIDGE, BANK, SHIP)
                else -> listOf(
                    listOf(BANK, BRIDGE, STATION),
                    listOf(STORAGE, SHIP, BANK),
                    listOf(RIVER, BANK, BRIDGE),
                    listOf(SHIP, BANK, STATION),
                )[m]
            }
            "toefl" -> when (path.size) {
                0 -> listOf(MICROPHONES, SHELVES, STORAGE)
                1 -> listOf(MEETING, SHELVES, MICROPHONES)
                2 -> listOf(
                    listOf(MICROPHONES, MEETING, SHELVES),
                    listOf(MICROPHONES, SCHOOL_HALL, MEETING),
                    listOf(MICROPHONES, SHELVES, BRIDGE),
                    listOf(SHELVES, STORAGE, MEETING),
                )[m]
                3 -> listOf(MICROPHONES, MEETING, SHELVES)
                4 -> listOf(MEETING, SHELVES, STORAGE, STAGE)
                else -> listOf(
                    listOf(SHELVES, STAGE, MICROPHONES),
                    listOf(MEETING, STAGE, SHELVES),
                    listOf(STAGE, MICROPHONES, SHELVES),
                    listOf(STORAGE, SHELVES, MEETING),
                )[m]
            }
            else -> when (path.size) { // cet6 盐线以北
                0 -> listOf(RAINY_STATION, DISPATCH_OFFICE, HIGH_ROAD)
                1 -> listOf(DISPATCH_OFFICE, STATION, HIGH_ROAD)
                2 -> listOf(
                    listOf(HARBOR_MIST, SHIP, DECK),
                    listOf(STORAGE, BANK, RIVER),
                    listOf(SCHOOL, SCHOOL_HALL, CLASSROOM),
                    listOf(CLINIC, HIGH_ROAD, STATION),
                )[m]
                3 -> listOf(MICROPHONES, DISPATCH_OFFICE, HIGH_ROAD, MEETING)
                4 -> listOf(RAINY_STATION, MEETING, MICROPHONES)
                else -> listOf(
                    listOf(HARBOR_MIST, DECK, COAST),
                    listOf(BANK, STORAGE, HIGH_ROAD),
                    listOf(CLASSROOM, SCHOOL_HALL, HIGH_ROAD),
                    listOf(CLINIC, HIGH_ROAD, STATION),
                )[m]
            }
        }
    }

    /** 共通扩张段（Ch3 / Ch5）独立起手场景底图，双端 100% 一致。 */
    fun commonOpeningBackdrop(book: String, chapterIdx: Int): BackdropInfo? {
        val normBook = if (book == "cet6_full") "cet6" else book
        return when (chapterIdx) {
            2 -> when (normBook) {
                "cet6" -> HIGH_ROAD
                "zk" -> STAGE
                "gk" -> STORAGE
                "cet4" -> RAIN_STREET
                "ielts" -> BANK
                "toefl" -> SHELVES
                else -> null
            }
            4 -> when (normBook) {
                "cet6" -> RAINY_STATION
                "zk" -> STAGE
                "gk" -> STORAGE
                "cet4" -> MICROPHONES
                "ielts" -> HARBOR_MIST
                "toefl" -> MEETING
                else -> null
            }
            else -> null
        }
    }

    // ── 三层 VN 场景状态机：成对引号剥离（支持引语内所有格/缩写撇号 Wen’s / Don't 及复数所有格 students’ 不提前闭合，且不误删旁白撇号）──
    private val STRIP_EN_QUOTES = Regex("\"[^\"]*\"|“[^”]*”|(?<![A-Za-z0-9])‘(?:[^’]|’(?=[A-Za-z])|(?<=[A-Za-z]s)’(?=\\s+[a-z]))*’(?![A-Za-z0-9])|(?<![A-Za-z0-9])'(?:[^']|'(?=[A-Za-z])|(?<=[A-Za-z]s)'(?=\\s+[a-z]))*'(?![A-Za-z0-9])")
    private val STRIP_ZH_QUOTES = Regex("“[^”]*”|‘[^’]*’|「[^」]*」|『[^』]*』|\"[^\"]*\"")

    // 回忆 / 计划时态盾（收紧 used to 排除被动 is/was used to；收紧中文曾排除姓氏；无条件拦截背景与首次 CG/全局场景）
    private val NON_PRESENT_RE = Regex(
        "\\b(?:years? ago|months? ago|weeks? ago|days? ago|long ago|back then|would have|remembered|recalled|memory of|memories of|flashback|had once|once worked|once lived|once stood|tomorrow|next week|next month|next morning|plans? to|planned to|planning to|going to visit|will (?:go to|visit|enter|meet at|head to)|would go to|hoped to|intended to|promised to|supposed to)\\b|(?<!\\bis\\s)(?<!\\bare\\s)(?<!\\bwas\\s)(?<!\\bwere\\s)(?<!\\bbe\\s)(?<!\\bbeen\\s)(?<!\\bbeing\\s)\\bused to\\b|(?:[一二三四五六七八九十两\\d]+年前|七年前|当年|从前|曾经|曾去|曾到|曾在|记得|想起|回忆|明天|明日|次日|打算去|计划去|准备去|要去|将去|改天)",
        RegexOption.IGNORE_CASE,
    )

    // 现时抵达 / 空间在场强锚点（排除静态介词 inside the 等；用于判定强切换与锚点后最近地点优先）
    private val ARRIVAL_ANCHOR_RE = Regex(
        "\\b(?:stepped into|stepped onto|stepped out onto|walked into|walked onto|walked through|entered|arrived at|arrived in|reached|stood in|stood at|stood on|stood beside|stood outside|sat in|sat at|sat on|sat beside|pushed open|opened the door to|returned to|came into|went into|headed into|crossed into|moved into)\\b|走进|步入|踏入|踏上|来到|到达|抵达|推开门|推开|站在|站到|坐在|坐到|坐进|回到|进了|进入|跨进|穿过|停在|守在|身处",
        RegexOption.IGNORE_CASE,
    )

    // 词书强锚定地点词（收紧 hearing 避免误伤 "Hearing a noise"）
    private val STRONG_ANCHOR_RE = Regex(
        "\\b(?:nanbu station|dispatch desk|dispatch room|dispatch cabinet|gatehouse|(?:public|council|committee|formal|open) hearing|hearing (?:room|hall|chamber)|the hearing|listening booth|broadcast studio|recording studio|train station|railway station)\\b|南埠站|调度室|调度台|闸房|听证会|听证|录音室|播音间",
        RegexOption.IGNORE_CASE,
    )

    fun isNonPresentNarration(narrEn: String, narrZh: String): Boolean {
        val combined = "$narrEn $narrZh".trim()
        return combined.isNotEmpty() && NON_PRESENT_RE.containsMatchIn(combined)
    }

    fun stripEnQuotes(en: String): String = STRIP_EN_QUOTES.replace(en, " ")

    fun stripZhQuotes(zh: String): String = STRIP_ZH_QUOTES.replace(zh, " ")

    fun extractQuotedByLang(en: String, zh: String): Pair<String, String> {
        val enSb = StringBuilder()
        for (m in STRIP_EN_QUOTES.findAll(en)) {
            if (enSb.isNotEmpty()) enSb.append(' ')
            enSb.append(m.value)
        }
        val zhSb = StringBuilder()
        for (m in STRIP_ZH_QUOTES.findAll(zh)) {
            if (zhSb.isNotEmpty()) zhSb.append(' ')
            zhSb.append(m.value)
        }
        return enSb.toString() to zhSb.toString()
    }

    fun extractQuotedText(en: String, zh: String): String {
        val (e, z) = extractQuotedByLang(en, zh)
        return "$e $z".trim()
    }

    // ── 全面去噪后的地点规则 + 补齐高频遗漏地点（与 Web story-art.ts 100% 同步）──
    private val BG_DISPATCH_RE = Regex("\\b(?:dispatch desk|dispatch room|dispatch cabinet|tide paper|lead seal|rice porridge|00:43|00:40|clearance form)\\b|调度室|调度台|潮纸|铅封|白粥|调度铁柜")
    private val BG_NANBU_RAIN_RE = Regex("\\b(?:nanbu station|freezing rain)\\b|南埠站|冻雨")
    private val BG_STATION_RE = Regex("\\b(?:(?:train|railway|nanbu|central|underground) station|(?:train|station|railway) platform|railway|train|ticket window|waiting room)\\b|南埠站|火车站|车站|站台|铁轨|列车|候车厅|售票窗")
    private val BG_RAIN_WET_RE = Regex("\\b(?:rain|storm|freezing|wet|umbrella|drip|downpour)\\b|雨|冻雨|暴雨")
    private val BG_HARBOR_MIST_RE = Regex("\\b(?:harbor|harbour|piling|ferry|wharf|pier|gangplank|stern|salt scale|sea fog|harbor mist)\\b|渡口|码头|护桩|渡船|船尾|海雾|渔港")
    private val BG_HEARING_RE = Regex("\\b(?:(?:public|council|committee|formal|open) hearing|hearing (?:room|hall|chamber)|the hearing|council (?:chamber|hall|hearing)|microphone|broadcast (?:studio|booth|room)|recording (?:studio|room|booth)|listening (?:room|booth)|sound booth|radio (?:studio|booth|room)|testif\\w*)\\b|听证|议会大厅|话筒|广播室|广播站|播音间|试听间|试听台|录音室")
    private val BG_CLINIC_RE = Regex("\\b(?:clinic|hospital|ward|medicine|bandage|oxygen|infirmary)\\b|医务室|诊所|医院|病房|氧气")
    private val BG_ARCHIVE_RE = Regex("\\b(?:archive|library|shelf|shelves|ledger|(?:library|card|archive) catalog|reading room|bookshelf|bookshelves)\\b|档案|图书馆|书架|阅览室|账册")
    private val BG_ATELIER_RE = Regex("\\b(?:atelier|art room|art studio|canvas|easel)\\b|美术教室|画室|画架")
    private val BG_CLASSROOM_RE = Regex("\\b(?:classroom|blackboard|chalkboard|lecture hall|homeroom)\\b|教室|黑板|课桌|讲台")
    private val BG_STAGE_RE = Regex("\\b(?:on stage|auditorium stage|backstage|stage curtain|auditorium|rehearsal|spotlight|theater|theatre)\\b|舞台|礼堂|剧场")
    private val BG_YARD_RE = Regex("\\b(?:playground|schoolyard|campus|school gate|school bell)\\b|操场|校门|校园")
    private val BG_CORRIDOR_RE = Regex("\\b(?:corridor|hallway|locker)\\b|走廊|楼道")
    private val BG_STORAGE_RE = Regex("\\b(?:storage|warehouse|basement|crate|supply room|gatehouse|sluice|garage|repair shop|auto shop|workshop|factory|textile mill|foundry)\\b|库房|仓库|器材室|储藏室|闸房|水闸|修车铺|车库|修理间|工坊|工厂|车间|磨坊")
    private val BG_HOME_KITCHEN_RE = Regex("\\b(?:kitchen|stove|breakfast table|dining table|bedroom|living room|apartment|dormitory)\\b|厨房|灶台|餐桌|早餐桌|卧室|客厅|公寓|宿舍")
    private val BG_SHIP_RE = Regex("\\b(?:cabin|cargo|deck|vessel|sailor|ship)\\b|船舱|港口|船舷")
    private val BG_SHIP_IN_RE = Regex("\\b(?:corridor|cabin|inside|door|hall)\\b|船舱|走道")
    private val BG_COAST_RE = Regex("\\b(?:salt pond|coastline|seashore|coast|shore|sea wall|salt marsh|beach|estuary)\\b|盐田|盐池|海岸|海堤|沙滩")
    private val BG_BRIDGE_RE = Regex("\\b(?:bridge|overpass|footbridge)\\b|大桥|桥面|天桥")
    private val BG_RIVER_RE = Regex("\\b(?:river|canal|waterway|creek)\\b|河道|溪流|运河|河边")
    private val BG_BANK_RE = Regex("\\b(?:lake|lakeside|pond|boardwalk|riverbank|waterfront)\\b|湖边|栈道|堤岸")
    private val BG_COURTYARD_RE = Regex("\\b(?:courtyard|plaza|town square)\\b|院子|庭院|广场")
    private val BG_CAFE_RE = Regex("\\b(?:tea house|tea shop|cafe|coffee shop|bakery)\\b|咖啡馆|茶馆")
    private val BG_SPECIALTY_SHOP_RE = Regex("\\b(?:laundromat|laundry|tailor|grocery|dairy|butcher|pharmacy|bookshop|bookstore|post office|noodle stall)\\b|洗衣店|裁缝铺|杂货店|肉铺|药店|书店|邮局|面摊")
    private val BG_SHOP_RE = Regex("\\b(?:shop|market|(?:market|food|noodle|street) stall|merchant|textile)\\b|小店|铺子|集市|商铺|商店")
    private val BG_SHOP_STREET_RE = Regex("\\b(?:street|alley|lane|arcade)\\b|商业街|街道")
    private val BG_MEETING_RE = Regex("\\b(?:meeting room|conference|committee|(?:meeting|council|committee|director'?s|planning) office|exhibition hall|gallery|museum|town hall|city hall)\\b|会议室|办公室|委员会|展厅|美术馆|博物馆|市政厅")
    private val BG_BUS_RE = Regex("\\b(?:bus stop|bus shelter|coach|minibus|shuttle bus|city bus)\\b|大巴|公交车|公交站|候车亭")
    private val BG_ALLEY_RE = Regex("\\b(?:alley|alleyway|side street|sidewalk|pavement|doorway|porch|crosswalk|intersection)\\b|巷子|窄巷|小巷|门洞|门廊|人行道|街角")
    private val BG_RAIN_STREET_RE = Regex("\\b(?:downpour|puddle|umbrella|rainy street)\\b|大雨|暴雨|雨巷|雨夜")

    private data class DetectedBackdrop(
        val backdrop: BackdropInfo,
        val strong: Boolean,
    )

    private fun countRuleDistinctHits(rx: Regex, textLower: String): Int {
        if (textLower.isEmpty()) return 0
        val spans = mutableListOf<IntRange>()
        val terms = HashSet<String>()
        for (m in rx.findAll(textLower)) {
            val r = m.range
            if (spans.any { it.first <= r.last && r.first <= it.last }) continue
            val tok = m.value.trim()
            if (tok.isEmpty() || !terms.add(tok)) continue
            spans.add(r)
        }
        return terms.size
    }

    private fun earliestMatchAfter(rx: Regex, textLower: String, anchorStart: Int, anchorEnd: Int): Int {
        if (textLower.isEmpty() || anchorStart < 0) return Int.MAX_VALUE
        for (m in rx.findAll(textLower)) {
            if (m.range.first >= anchorStart) {
                return (m.range.first - anchorEnd).coerceAtLeast(0)
            }
        }
        return Int.MAX_VALUE
    }

    private fun detectContextualBackdrop(en: String, zh: String, book: String = "cet6"): DetectedBackdrop? {
        val narrEn = stripEnQuotes(en).trim()
        val narrZh = stripZhQuotes(zh).trim()
        val narrText = "$narrEn $narrZh".trim()
        if (narrText.isEmpty()) return null

        // 回忆 / 计划时态盾：无条件禁止切背景，不允许抵达动词击穿
        if (isNonPresentNarration(narrEn, narrZh)) {
            return null
        }

        val enLower = narrEn.lowercase()
        val zhLower = narrZh.lowercase()
        val text = narrText.lowercase()
        val isCet6 = book == "cet6" || book == "cet6_full"
        val isHarborBook = isCet6 || book == "ielts"
        val isCampusBook = book == "zk" || book == "gk"

        val enAnchor = ARRIVAL_ANCHOR_RE.find(narrEn)
        val zhAnchor = ARRIVAL_ANCHOR_RE.find(narrZh)
        val hasArrival = enAnchor != null || zhAnchor != null
        val enAStart = enAnchor?.range?.first ?: -1
        val enAEnd = enAnchor?.let { it.range.last + 1 } ?: -1
        val zhAStart = zhAnchor?.range?.first ?: -1
        val zhAEnd = zhAnchor?.let { it.range.last + 1 } ?: -1

        // 规则表顺序：BG_ATELIER_RE 优先于 BG_CLASSROOM_RE（美术教室优先于教室），council office 归入 MEETING
        val rules = buildList<Pair<Regex, () -> BackdropInfo>> {
            if (isCet6) add(BG_DISPATCH_RE to { DISPATCH_OFFICE })
            add(BG_NANBU_RAIN_RE to { RAINY_STATION })
            add(BG_STATION_RE to { if (BG_RAIN_WET_RE.containsMatchIn(text)) RAINY_STATION else STATION })
            if (isHarborBook) add(BG_HARBOR_MIST_RE to { HARBOR_MIST })
            add(BG_HEARING_RE to { MICROPHONES })
            add(BG_CLINIC_RE to { CLINIC })
            add(BG_ARCHIVE_RE to { SHELVES })
            add(BG_ATELIER_RE to { ART_ROOM })
            add(BG_CLASSROOM_RE to { CLASSROOM })
            add(BG_STAGE_RE to { STAGE })
            add(BG_YARD_RE to { SCHOOL_YARD })
            add(BG_CORRIDOR_RE to { SCHOOL_HALL })
            add(BG_STORAGE_RE to { STORAGE })
            add(BG_HOME_KITCHEN_RE to { HOME_KITCHEN })
            add(BG_SHIP_RE to { if (BG_SHIP_IN_RE.containsMatchIn(text)) SHIP else DECK })
            add(BG_COAST_RE to { COAST })
            add(BG_BRIDGE_RE to { BRIDGE })
            add(BG_RIVER_RE to { RIVER })
            add(BG_BANK_RE to { BANK })
            add(BG_COURTYARD_RE to { if (isCampusBook) SCHOOL_YARD else BANK })
            add(BG_CAFE_RE to { CAFE })
            add(BG_SPECIALTY_SHOP_RE to { STOREFRONT })
            add(BG_SHOP_RE to { if (BG_SHOP_STREET_RE.containsMatchIn(text)) SHOPS else STOREFRONT })
            add(BG_MEETING_RE to { MEETING })
            add(BG_BUS_RE to { HIGH_ROAD })
            add(BG_ALLEY_RE to {
                when {
                    BG_RAIN_WET_RE.containsMatchIn(text) -> RAIN_STREET
                    isCet6 -> HIGH_ROAD
                    else -> SIDE_STREET
                }
            })
            add(BG_RAIN_STREET_RE to { RAIN_STREET })
        }

        var matchedBackdrop: BackdropInfo? = null
        var matchedRule: Regex? = null

        // 若命中抵达锚点，优先选择紧跟在抵达动词之后、距锚点最近的地点词
        if (hasArrival) {
            var bestDist = Int.MAX_VALUE
            for ((rx, resolveBg) in rules) {
                val d = minOf(
                    earliestMatchAfter(rx, enLower, enAStart, enAEnd),
                    earliestMatchAfter(rx, zhLower, zhAStart, zhAEnd),
                )
                if (d < bestDist) {
                    bestDist = d
                    matchedRule = rx
                    matchedBackdrop = resolveBg()
                }
            }
        }

        if (matchedBackdrop == null || matchedRule == null) {
            for ((rx, resolveBg) in rules) {
                if (rx.containsMatchIn(text)) {
                    matchedRule = rx
                    matchedBackdrop = resolveBg()
                    break
                }
            }
        }

        val finalBg = matchedBackdrop ?: return null
        val finalRule = matchedRule ?: return null

        // 按单语言独立统计目标场景词数取 max，避免中英互译同一词翻倍破坏 2-Hit 滞回锁
        val distinctHits = maxOf(
            countRuleDistinctHits(finalRule, enLower),
            countRuleDistinctHits(finalRule, zhLower),
        )
        val strong = hasArrival || STRONG_ANCHOR_RE.containsMatchIn(narrText) || distinctHits >= 2
        return DetectedBackdrop(backdrop = finalBg, strong = strong)
    }

    /** 根据当前句子旁白真实提到的现时地点匹配最贴合的场景图，并按词书隔离专属背景。 */
    fun inferContextualBackdrop(en: String, zh: String, book: String = "cet6"): BackdropInfo? =
        detectContextualBackdrop(en, zh, book)?.backdrop

    /**
     * 100% 复刻 `src/core/book-story.ts` 的 `bookScene(story, path)` 逻辑，
     * 保证 6 册词书 × 24 条路线 = 144 条路径全量覆盖全部词目与扩展段。
     */
    fun bookScene(story: BookStory, path: List<Int>): ResolvedScene {
        val base = originalScene(story, path)
        val extra = story.expansion.getOrNull(path.size).orEmpty()
            .mapNotNull { p -> if (p.size >= 2) p[0] to p[1] else null }
        if (extra.isEmpty()) return base
        val boundaries = intArrayOf(1, (base.text.size - 1).coerceAtLeast(0), 0, base.text.size, 0, base.text.size)
        val at = boundaries.getOrElse(path.size) { base.text.size }.coerceIn(0, base.text.size)
        val merged = buildList {
            addAll(base.text.subList(0, at))
            addAll(extra)
            addAll(base.text.subList(at, base.text.size))
        }
        return base.copy(text = merged, commonParaStart = at, commonParaEnd = at + extra.size)
    }

    private fun toPairs(raw: List<List<String>>): List<Pair<String, String>> =
        raw.mapNotNull { p -> if (p.size >= 2) p[0] to p[1] else null }

    private fun originalScene(story: BookStory, path: List<Int>): ResolvedScene {
        val chIdx = path.size
        if (path.isEmpty()) {
            return ResolvedScene(
                titleEn = story.opening.title.getOrElse(0) { "" },
                titleZh = story.opening.title.getOrElse(1) { "" },
                text = toPairs(story.opening.text),
                choices = listOf(story.openingChoice),
                chapterIdx = chIdx,
            )
        }
        if (path.size == 1) {
            return ResolvedScene(
                titleEn = story.briefing.title.getOrElse(0) { "" },
                titleZh = story.briefing.title.getOrElse(1) { "" },
                text = toPairs(story.briefing.text),
                choices = story.missions.map { it.choice },
                chapterIdx = chIdx,
            )
        }
        val mission = story.missions.getOrNull(path[1]) ?: story.missions.first()
        if (path.size == 2) {
            return ResolvedScene(
                titleEn = mission.chapter.title.getOrElse(0) { "" },
                titleZh = mission.chapter.title.getOrElse(1) { "" },
                text = toPairs(mission.chapter.text),
                choices = mission.approaches.map { it.choice },
                chapterIdx = chIdx,
            )
        }
        val approach = mission.approaches.getOrNull(path[2]) ?: mission.approaches.first()
        if (path.size == 3) {
            return ResolvedScene(
                titleEn = story.hearingTitle.getOrElse(0) { "" },
                titleZh = story.hearingTitle.getOrElse(1) { "" },
                text = toPairs(approach.hearing),
                choices = listOf(approach.proceed),
                chapterIdx = chIdx,
            )
        }
        if (path.size == 4) {
            val resOverride = approach.resolution
            val choices = if (resOverride != null) {
                story.resolutions.mapIndexed { idx, c -> if (idx == resOverride.index) resOverride.choice else c }
            } else {
                story.resolutions
            }
            val lead = if (approach.decisionLead.size >= 2) {
                listOf(approach.decisionLead[0] to approach.decisionLead[1])
            } else emptyList()
            return ResolvedScene(
                titleEn = story.decision.title.getOrElse(0) { "" },
                titleZh = story.decision.title.getOrElse(1) { "" },
                text = lead + toPairs(story.decision.text),
                choices = choices,
                chapterIdx = chIdx,
            )
        }
        val resIdx = path[4].coerceIn(0, 2)
        val ending = story.endings.getOrNull(path[1])?.getOrNull(resIdx) ?: story.endings.first().first()
        val aftermath = if (approach.aftermath.size >= 2) {
            listOf(approach.aftermath[0] to approach.aftermath[1])
        } else emptyList()
        val outcomes = toPairs(approach.outcomes.getOrNull(resIdx).orEmpty())
        val baseText = toPairs(ending.text)
        val combined = if (story.aftermathPosition == "after") baseText + aftermath + outcomes else aftermath + baseText + outcomes
        return ResolvedScene(
            titleEn = ending.title.getOrElse(0) { "" },
            titleZh = ending.title.getOrElse(1) { "" },
            text = combined,
            choices = emptyList(),
            chapterIdx = chIdx,
        )
    }

    fun splitEnSentences(text: String): List<String> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return emptyList()
        val parts = trimmed.split(EN_SENTENCE_SPLIT).map { it.trim() }.filter { it.isNotEmpty() }
        return if (parts.isNotEmpty()) parts else listOf(trimmed)
    }

    fun splitZhSentences(text: String): List<String> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return emptyList()
        val parts = trimmed.split(ZH_SENTENCE_SPLIT).map { it.trim() }.filter { it.isNotEmpty() }
        return if (parts.isNotEmpty()) parts else listOf(trimmed)
    }

    private data class AlignStep(val de: Int, val dz: Int, val prior: Double)

    private val ALIGN_STEPS = listOf(
        AlignStep(1, 1, 0.0),
        AlignStep(2, 1, 0.08),
        AlignStep(1, 2, 0.08),
        AlignStep(2, 2, 0.22),
        AlignStep(3, 1, 0.26),
        AlignStep(1, 3, 0.26),
    )

    private fun pairCost(en: String, zh: String, totalEn: Int, totalZh: Int, prior: Double): Double {
        val er = en.length.toDouble() / totalEn.coerceAtLeast(1)
        val zr = zh.length.toDouble() / totalZh.coerceAtLeast(1)
        val diff = er - zr
        var cost = diff * diff * 18.0 + prior
        if (en.contains('?') != zh.contains('？')) cost += 0.32
        if (en.contains('!') != zh.contains('！')) cost += 0.25
        if (QUOTE_RE.containsMatchIn(en) != QUOTE_RE.containsMatchIn(zh)) cost += 0.22
        if (DIGIT_RE.containsMatchIn(en) && !ZH_NUM_RE.containsMatchIn(zh)) cost += 0.18
        return cost
    }

    /**
     * Gale-Church 风格动态规划句对对齐：与 Web 版 `src/core/galgame.ts` 保持一致。
     * 在不改动原文一字的前提下，按字符占比与标点锚点精准配对中英文句子。
     */
    fun alignSentences(enSents: List<String>, zhSents: List<String>): List<Pair<String, String>> {
        val n = enSents.size
        val m = zhSents.size
        if (n == 0 || m == 0) return emptyList()
        if (n == m) return enSents.indices.map { i -> enSents[i] to zhSents[i] }
        if (n == 1 || m == 1) return listOf(enSents.joinToString(" ") to zhSents.joinToString(""))

        val totalEn = enSents.sumOf { it.length }
        val totalZh = zhSents.sumOf { it.length }

        val dp = Array(n + 1) { DoubleArray(m + 1) { Double.POSITIVE_INFINITY } }
        val backDe = Array(n + 1) { IntArray(m + 1) }
        val backDz = Array(n + 1) { IntArray(m + 1) }
        dp[0][0] = 0.0

        for (i in 0..n) {
            for (j in 0..m) {
                val base = dp[i][j]
                if (!base.isFinite()) continue
                for (step in ALIGN_STEPS) {
                    val ni = i + step.de
                    val nj = j + step.dz
                    if (ni > n || nj > m) continue
                    val en = enSents.subList(i, ni).joinToString(" ")
                    val zh = zhSents.subList(j, nj).joinToString("")
                    val next = base + pairCost(en, zh, totalEn, totalZh, step.prior)
                    if (next < dp[ni][nj]) {
                        dp[ni][nj] = next
                        backDe[ni][nj] = step.de
                        backDz[ni][nj] = step.dz
                    }
                }
            }
        }

        if (!dp[n][m].isFinite()) {
            return listOf(enSents.joinToString(" ") to zhSents.joinToString(""))
        }

        val pairs = mutableListOf<Pair<String, String>>()
        var ci = n
        var cj = m
        while (ci > 0 || cj > 0) {
            val de = backDe[ci][cj]
            val dz = backDz[ci][cj]
            if (de == 0 && dz == 0) break
            pairs.add(
                enSents.subList(ci - de, ci).joinToString(" ") to
                    zhSents.subList(cj - dz, cj).joinToString(""),
            )
            ci -= de
            cj -= dz
        }
        pairs.reverse()
        return pairs
    }

    private data class SplitPiece(
        val en: String,
        val zh: String,
        val zhIsParagraph: Boolean,
    )

    private fun splitPassagePieces(enFull: String, zhFull: String): List<SplitPiece> {
        val enTrim = enFull.trim()
        val zhTrim = zhFull.trim()
        if (enTrim.isEmpty()) return emptyList()
        val enSents = splitEnSentences(enTrim)
        val zhSents = splitZhSentences(zhTrim)
        // 仅中英文严格 1 对 1 句级切分时 zhIsParagraph 为 false；分句数不等或回退整段 zh 共享时为 true
        val isExactSentenceSplit = enSents.isNotEmpty() && enSents.size == zhSents.size
        val aligned = alignSentences(enSents, zhSents)
        if (aligned.isEmpty()) {
            return listOf(SplitPiece(enTrim, zhTrim, zhIsParagraph = !isExactSentenceSplit || enSents.size > 1))
        }
        val out = mutableListOf<SplitPiece>()
        var i = 0
        while (i < aligned.size) {
            val cur = aligned[i]
            val next = aligned.getOrNull(i + 1)
            val curZh = if (isExactSentenceSplit) cur.second else ""
            val nextZh = if (isExactSentenceSplit) next?.second.orEmpty() else ""
            val curSpeaker = extractSpeakerName(cur.first, curZh)
            val nextSpeaker = next?.let { extractSpeakerName(it.first, nextZh) }
            val differentSpeakers = curSpeaker != null && nextSpeaker != null && curSpeaker != nextSpeaker
            if (next != null && !differentSpeakers && cur.first.length + next.first.length <= 180 && cur.second.length + next.second.length <= 75) {
                val mergedZh = "${cur.second}${next.second}"
                val isPara = !isExactSentenceSplit || (aligned.size > 1 && mergedZh == zhTrim)
                out.add(SplitPiece("${cur.first} ${next.first}", mergedZh, zhIsParagraph = isPara))
                i += 2
            } else {
                val isPara = !isExactSentenceSplit || (aligned.size > 1 && cur.second == zhTrim)
                out.add(SplitPiece(cur.first, cur.second, zhIsParagraph = isPara))
                i += 1
            }
        }
        return out
    }

    /** 合并相邻的极短对齐拍（英文 <= 180 且中文 <= 75），兼顾阅读流畅与 100% 原文覆盖。 */
    fun splitPassageToBeats(enFull: String, zhFull: String): List<Pair<String, String>> =
        splitPassagePieces(enFull, zhFull).map { it.en to it.zh }

    /**
     * 修复短名误判（如 "An investigation..." 误判为 "An" -> ken）：
     * 1. 优先通过说话动词归属提取（允许已知角色短名如 "An said" / "Bo asked"）；
     * 2. 次优匹配母亲 / 长度 >= 3 的已知角色全名（按长度降序，"An Qing" / "Wen Lu" 优先）；
     * 3. 禁止长度 <= 2 的英文词（如冠词 An）在无说话动词语境下被直接当成角色名。
     */
    fun extractSpeakerName(en: String, zh: String): String? {
        val speechMatch = SPEAKER_AFTER.find(en) ?: SPEAKER_BEFORE.find(en) ?: SPEAKER_INVERTED.find(en)
        val speechCand = speechMatch?.groupValues?.getOrNull(1)?.trim()
        if (speechCand != null) {
            if (SPEAKER_CAST.containsKey(speechCand)) return speechCand
            val firstTok = speechCand.split(' ').first()
            if (firstTok !in SPEAKER_STOP) return speechCand
        }
        if (MOTHER_SPEAKER_RE.containsMatchIn("$en $zh")) {
            return "母亲"
        }
        for ((name, rx) in LONG_SPEAKER_REGEXES) {
            if (rx.containsMatchIn(en)) {
                return name
            }
        }
        return null
    }

    /** 语境任务簿拼写判分（忽略大小写、首尾空格与连字符差异）。 */
    fun journalScore(word: String, input: String): Boolean? {
        val clean = input.trim()
        if (clean.isEmpty()) return null
        val norm = { s: String -> s.trim().lowercase().replace(Regex("[\\s\\-']+"), "") }
        return norm(clean) == norm(word)
    }

    private fun inferMood(en: String, zh: String): String {
        val text = "$en $zh"
        val isSmile = SMILE_RE.containsMatchIn(text)
        val isBlush = BLUSH_RE.containsMatchIn(text)
        return when {
            isSmile && isBlush -> "smile-blush"
            isBlush -> "blush"
            ANGRY_RE.containsMatchIn(text) -> "angry"
            SURPRISE_RE.containsMatchIn(text) -> "surprise"
            isSmile -> "smile"
            SAD_RE.containsMatchIn(text) -> "sad"
            THINK_RE.containsMatchIn(text) -> "think"
            else -> "neutral"
        }
    }

    private data class RawBeatPiece(
        val paragraphIndex: Int,
        val isCommon: Boolean,
        val en: String,
        val zh: String,
        val zhIsParagraph: Boolean = false,
    )

    fun buildBeats(
        scene: ResolvedScene,
        chapterBgs: List<BackdropInfo>,
        book: String = "cet6",
        chapterIdx: Int = scene.chapterIdx,
    ): List<GalBeat> {
        val rawPieces = mutableListOf<RawBeatPiece>()
        scene.text.forEachIndexed { pIdx, (en, zh) ->
            val isCommon = scene.commonParaEnd > scene.commonParaStart &&
                pIdx >= scene.commonParaStart && pIdx < scene.commonParaEnd
            for (sp in splitPassagePieces(en, zh)) {
                rawPieces.add(RawBeatPiece(pIdx, isCommon, sp.en, sp.zh, zhIsParagraph = sp.zhIsParagraph))
            }
        }
        val beats = ArrayList<GalBeat>(rawPieces.size)
        val safeBgs = chapterBgs.ifEmpty { listOf(RAINY_STATION) }
        val branchOpening = safeBgs.first()
        val commonOpening = commonOpeningBackdrop(book, chapterIdx)
        val total = rawPieces.size.coerceAtLeast(1)

        var currentBg = if (rawPieces.firstOrNull()?.isCommon == true && commonOpening != null) {
            commonOpening
        } else {
            branchOpening
        }
        var prevBg: BackdropInfo? = null
        var lastSwitchBeat = -99
        var lastSwitchPara = -1
        var pendingBg: BackdropInfo? = null
        var pendingHits = 0
        var prevIsCommon = false
        var lastPIdx = -1

        for ((idx, piece) in rawPieces.withIndex()) {
            val pIdx = piece.paragraphIndex
            val en = piece.en
            val zh = piece.zh
            val semanticZh = if (piece.zhIsParagraph) "" else zh
            val isNewParagraph = pIdx != lastPIdx
            val exitedCommon = prevIsCommon && !piece.isCommon

            if (isNewParagraph || exitedCommon) {
                pendingBg = null
                pendingHits = 0
            }

            // 仅基于当前句旁白因果推断场景（三层状态机：引号剥离 + 时态盾 + 强弱滞回 + 防乒乓）
            val detected = detectContextualBackdrop(en, semanticZh, book)
            if (exitedCommon) {
                // 共通→支线跃迁首拍：仅强切换覆盖支线首图，弱命中不得覆盖支线首图
                currentBg = if (detected?.strong == true) detected.backdrop else branchOpening
                prevBg = null
                lastSwitchBeat = idx
                lastSwitchPara = pIdx
                pendingBg = null
                pendingHits = 0
            } else if (detected != null) {
                val candidate = detected.backdrop
                if (candidate == currentBg) {
                    pendingBg = null
                    pendingHits = 0
                } else {
                    val isPingPong = prevBg != null && candidate == prevBg && (idx - lastSwitchBeat) < 6
                    if (detected.strong) {
                        val dwellOk = (idx - lastSwitchBeat) >= 4 || (isNewParagraph && (idx - lastSwitchBeat) >= 2)
                        if (dwellOk) {
                            prevBg = currentBg
                            currentBg = candidate
                            lastSwitchBeat = idx
                            lastSwitchPara = pIdx
                        }
                        // 无论强切换是否通过驻留锁，均清空旧弱切换 pending 状态
                        pendingBg = null
                        pendingHits = 0
                    } else if (isPingPong) {
                        pendingBg = null
                        pendingHits = 0
                    } else {
                        if (pendingBg == candidate) {
                            pendingHits += 1
                        } else {
                            pendingBg = candidate
                            pendingHits = 1
                        }
                        if (pendingHits >= 2) {
                            val dwellOk = (idx - lastSwitchBeat) >= 4 || (pIdx != lastSwitchPara && (idx - lastSwitchBeat) >= 2)
                            if (dwellOk) {
                                prevBg = currentBg
                                currentBg = candidate
                                lastSwitchBeat = idx
                                lastSwitchPara = pIdx
                                pendingBg = null
                                pendingHits = 0
                            }
                        }
                    }
                }
            }

            val classicBg = safeBgs[((idx * safeBgs.size) / total).coerceIn(0, safeBgs.lastIndex)]
            val speakerName = extractSpeakerName(en, semanticZh)
            val isDialogue = en.contains('"') || en.contains('“') || semanticZh.contains('“')
            val speakerLabel = when {
                speakerName != null -> speakerName
                isDialogue -> "对话"
                else -> "旁白"
            }
            beats.add(
                GalBeat(
                    index = idx,
                    speaker = speakerLabel,
                    speakerName = speakerName,
                    en = en,
                    zh = zh,
                    backdropFile = currentBg.file,
                    backdropLabel = currentBg.label,
                    mood = inferMood(en, semanticZh),
                    paragraphIndex = pIdx,
                    classicBackdropFile = classicBg.file,
                    classicBackdropLabel = classicBg.label,
                    isCommon = piece.isCommon,
                    zhIsParagraph = piece.zhIsParagraph,
                ),
            )
            lastPIdx = pIdx
            prevIsCommon = piece.isCommon
        }
        return beats
    }

    /** 兼容旧签名的重载（供单元测试调用）。 */
    fun buildBeats(scene: ResolvedScene, backdropCount: Int): List<GalBeat> =
        buildBeats(scene, ALL_BACKDROPS.take(backdropCount.coerceAtLeast(1)))

    fun resolveSpritePath(
        book: String,
        beat: GalBeat,
        catalog: List<SpriteEntry>,
        castMode: String = "auto",
        pinnedOutfit: String = "auto",
    ): String? {
        if (catalog.isEmpty()) return null
        if (castMode == "auto" && beat.speaker == "旁白" && beat.speakerName == null && beat.index == 0) {
            return null
        }
        val byId = catalog.associateBy { it.id }
        val charId = if (castMode != "auto") {
            castMode
        } else {
            beat.speakerName?.let { SPEAKER_CAST[it] } ?: "lena"
        }

        val mood = beat.mood
        if (charId == "lena") {
            val outfit = if (pinnedOutfit == "auto") BOOK_LENA_OUTFITS[book] ?: "jacket-pants" else pinnedOutfit
            val expr = when (mood) {
                "smile-blush" -> "smile-blush"
                "blush", "shy" -> "neutral-blush"
                "smile" -> "smile"
                "angry" -> "pissed"
                else -> "neutral"
            }
            val pose = if (mood == "sad" || mood == "think" || beat.speaker == "旁白") "down" else "up"
            return byId["lena:$outfit:$pose:$expr"]?.file
                ?: catalog.firstOrNull { it.char == "lena" && it.outfit == outfit }?.file
                ?: catalog.first().file
        }

        if (charId == "codel") {
            val expr = when (mood) {
                "smile-blush" -> "smile-blush"
                "blush" -> if (beat.index % 2 == 0) "blush" else "closed-blush"
                "shy" -> "shy"
                "smile" -> "smile"
                "angry" -> "annoyed"
                "sad" -> "worried"
                "think" -> "glance"
                "surprise" -> "flustered"
                else -> "neutral"
            }
            return byId["codel:sweater:arms-crossed:$expr"]?.file
                ?: catalog.firstOrNull { it.char == "codel" }?.file
        }

        if (charId == "mustafa") {
            val key = when (mood) {
                "sad", "angry" -> "mustafa:tee:pocket:weary"
                "think", "neutral" -> "mustafa:tee:chin:think"
                else -> "mustafa:tee:pocket:smile"
            }
            return byId[key]?.file ?: catalog.firstOrNull { it.char == "mustafa" }?.file
        }

        if (charId == "sora") {
            val pair = when (mood) {
                "smile" -> "happy" to "grin"
                "smile-blush" -> "wink" to "grin"
                "blush" -> "gentle" to "quiet"
                "sad" -> "closed" to "tense"
                "angry" -> "serious" to "tense"
                "think" -> "focused" to "quiet"
                "surprise" -> "bright" to "open"
                else -> "calm" to "soft"
            }
            return byId["sora:hoodie:${pair.first}:${pair.second}"]?.file
                ?: catalog.firstOrNull { it.char == "sora" }?.file
        }

        val charEntries = catalog.filter { it.char == charId }
        if (charEntries.isEmpty()) return catalog.first().file
        val wantedExpr = when (mood) {
            "angry" -> "angry"
            "sad" -> "sad"
            "blush", "smile-blush", "shy" -> "blush"
            "smile" -> if (charId == "ken") "neutral" else "smile"
            "think" -> if (charId == "ken") "calm" else "neutral"
            else -> "neutral"
        }
        return charEntries.firstOrNull { it.expr == wantedExpr }?.file ?: charEntries.first().file
    }
}
