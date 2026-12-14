package com.lena.study.core

data class ResolvedScene(
    val titleEn: String,
    val titleZh: String,
    val text: List<Pair<String, String>>,
    val choices: List<StoryChoice>,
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
)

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

    val ALL_BACKDROPS: List<BackdropInfo> = listOf(
        SCHOOL, SCHOOL_HALL, SCHOOL_YARD, CLASSROOM, ART_ROOM, STAGE, STORAGE,
        SHELVES, MEETING, MICROPHONES, CLINIC, STATION, RAINY_STATION, HIGH_ROAD,
        SIDE_STREET, SHOPS, STOREFRONT, CAFE, RAIN_STREET, RIVER, BRIDGE, BANK,
        SHIP, DECK, COAST, HARBOR_MIST, DISPATCH_OFFICE,
    )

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
    private val SPEAKER_AFTER = Regex("(?:[”’\"]\\s*,?\\s*)(?:$SPEECH_VERBS\\s+)?([A-Z][a-z]+(?:\\s+[A-Z][a-z]+)?)\\s+$SPEECH_VERBS\\b")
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
                    listOf(ART_ROOM, STORAGE, STAGE),
                    listOf(SCHOOL_HALL, SCHOOL, STAGE),
                    listOf(STORAGE, ART_ROOM, STAGE),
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
                0 -> listOf(STORAGE, RAIN_STREET, MEETING, SHELVES)
                1 -> listOf(SHELVES, STORAGE, BRIDGE, SHOPS)
                2 -> listOf(
                    listOf(STORAGE, SHELVES, MEETING),
                    listOf(MEETING, SIDE_STREET, CAFE),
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
                    listOf(STATION, MICROPHONES, SIDE_STREET),
                    listOf(MICROPHONES, STOREFRONT, MEETING),
                    listOf(STAGE, MICROPHONES, STORAGE),
                    listOf(CAFE, STOREFRONT, MICROPHONES),
                )[m]
            }
            "ielts" -> when (path.size) {
                0 -> listOf(BANK, SHIP, STATION, CAFE)
                1 -> listOf(SHIP, DECK, MEETING, BANK)
                2 -> listOf(
                    listOf(BANK, BRIDGE, SHIP),
                    listOf(STORAGE, SHIP, BANK),
                    listOf(RIVER, BANK, BRIDGE),
                    listOf(STATION, BANK, SHIP),
                )[m]
                3 -> listOf(MEETING, BANK, MICROPHONES, BRIDGE)
                4 -> listOf(MEETING, BRIDGE, BANK, SHIP)
                else -> listOf(
                    listOf(BANK, BRIDGE, STATION),
                    listOf(STORAGE, SHIP, BANK),
                    listOf(RIVER, BANK, BRIDGE),
                    listOf(SHIP, BANK, STATION),
                )[m]
            }
            "toefl" -> when (path.size) {
                0 -> listOf(SHELVES, MICROPHONES, STORAGE)
                1 -> listOf(MEETING, SHELVES, MICROPHONES)
                2 -> listOf(
                    listOf(MICROPHONES, CAFE, SHELVES),
                    listOf(MICROPHONES, SCHOOL_HALL, MEETING),
                    listOf(BRIDGE, RIVER, SHELVES),
                    listOf(SHELVES, STORAGE, MEETING),
                )[m]
                3 -> listOf(MICROPHONES, MEETING, SHELVES)
                4 -> listOf(MEETING, SHELVES, STORAGE, STAGE)
                else -> listOf(
                    listOf(SHELVES, STAGE, MICROPHONES),
                    listOf(MEETING, STAGE, SHELVES),
                    listOf(SHOPS, MICROPHONES, SHELVES),
                    listOf(STORAGE, SHELVES, MEETING),
                )[m]
            }
            else -> when (path.size) { // cet6 盐线以北
                0 -> listOf(RAINY_STATION, DISPATCH_OFFICE, HIGH_ROAD, COAST)
                1 -> listOf(DISPATCH_OFFICE, STATION, HARBOR_MIST, CLINIC)
                2 -> listOf(
                    listOf(HARBOR_MIST, SHIP, DECK),
                    listOf(BANK, RIVER, STORAGE),
                    listOf(SCHOOL, SCHOOL_HALL, CLASSROOM),
                    listOf(CLINIC, HIGH_ROAD, STATION),
                )[m]
                3 -> listOf(MICROPHONES, DISPATCH_OFFICE, HIGH_ROAD, MEETING)
                4 -> listOf(RAINY_STATION, MEETING, HARBOR_MIST)
                else -> listOf(
                    listOf(HARBOR_MIST, DECK, COAST),
                    listOf(BANK, STORAGE, HIGH_ROAD),
                    listOf(CLASSROOM, SCHOOL_HALL, HIGH_ROAD),
                    listOf(CLINIC, HIGH_ROAD, STATION),
                )[m]
            }
        }
    }

    private val BG_DISPATCH_RE = Regex("\\b(?:dispatch desk|dispatch room|dispatch cabinet|tide paper|lead seal|rice porridge|00:43|00:40|clearance form)\\b|调度室|调度台|潮纸|铅封|白粥|调度铁柜")
    private val BG_HARBOR_MIST_RE = Regex("\\b(?:harbor|harbour|piling|ferry|wharf|pier|gangplank|stern|salt scale|sea fog|harbor mist)\\b|渡口|码头|护桩|渡船|船尾|海雾|渔港")
    private val BG_STATION_RE = Regex("\\b(?:nanbu station|railway|train|platform|ticket window|waiting room|station)\\b|南埠站|车站|站台|铁轨|列车|候车厅|售票窗")
    private val BG_RAIN_WET_RE = Regex("\\b(?:rain|storm|freezing|wet|umbrella|drip)\\b|雨|冻雨|暴雨")
    private val BG_HEARING_RE = Regex("\\b(?:hearing|council|microphone|broadcast|recording|studio|testif\\w*|panel)\\b|听证|议会|话筒|广播|录音室")
    private val BG_CLINIC_RE = Regex("\\b(?:clinic|hospital|ward|doctor|nurse|medicine|bandage|oxygen)\\b|医务室|诊所|医院|病房|氧气")
    private val BG_ARCHIVE_RE = Regex("\\b(?:archive|library|shelf|shelves|register|ledger|catalog|reading room)\\b|档案|图书馆|书架|阅览室|登记簿|账册")
    private val BG_CLASSROOM_RE = Regex("\\b(?:classroom|blackboard|chalkboard|textbook|homework|exam|teacher)\\b|教室|黑板|课桌|讲台")
    private val BG_ATELIER_RE = Regex("\\b(?:atelier|art room|canvas|easel|paint|sketch)\\b|美术教室|画室|画架")
    private val BG_STAGE_RE = Regex("\\b(?:auditorium|stage|curtain|rehearsal|spotlight|theater|theatre)\\b|礼堂|舞台|排练|剧场")
    private val BG_YARD_RE = Regex("\\b(?:playground|schoolyard|campus|school gate|school bell)\\b|操场|校门|校园")
    private val BG_CORRIDOR_RE = Regex("\\b(?:corridor|hallway|locker)\\b|走廊|楼道")
    private val BG_STORAGE_RE = Regex("\\b(?:storage|warehouse|basement|crate|supply room|equipment|inventory|gatehouse|sluice)\\b|库房|仓库|器材室|储藏室|闸房|水闸")
    private val BG_SHIP_RE = Regex("\\b(?:cabin|cargo|deck|port|vessel|sailor|ship)\\b|船舱|港口|船舷")
    private val BG_SHIP_IN_RE = Regex("\\b(?:corridor|cabin|inside|door|hall)\\b|船舱|走道")
    private val BG_COAST_RE = Regex("\\b(?:salt pond|coastline|seashore|coast|shore|sea wall|salt marsh|beach|estuary)\\b|盐田|盐池|海岸|海堤|沙滩")
    private val BG_BRIDGE_RE = Regex("\\b(?:bridge|overpass|railing)\\b|大桥|桥面|栏杆")
    private val BG_RIVER_RE = Regex("\\b(?:river|stream|canal|waterway|creek)\\b|河道|溪流|运河|河边")
    private val BG_BANK_RE = Regex("\\b(?:lake|lakeside|pond|boardwalk|riverbank|waterfront|park)\\b|湖边|栈道|公园|堤岸")
    private val BG_CAFE_RE = Regex("\\b(?:cafe|coffee|bakery|terrace|tea|mug)\\b|咖啡馆|咖啡|茶馆")
    private val BG_SHOP_RE = Regex("\\b(?:shop|store|market|stall|counter|merchant|textile)\\b|小店|铺子|集市|商铺|商店")
    private val BG_SHOP_STREET_RE = Regex("\\b(?:street|alley|lane|arcade)\\b|商业街|街道")
    private val BG_MEETING_RE = Regex("\\b(?:meeting|office|committee|sofa|conference|councillor|mayor|lawyer)\\b|会议室|办公室|委员会|律师")
    private val BG_RAIN_STREET_RE = Regex("\\b(?:downpour|puddle|umbrella|rainy street)\\b|大雨|暴雨|雨巷|雨夜")

    /** 根据当前句子真实提到的地点/意象匹配最贴合的场景图，并按词书隔离专属背景（预编译正则，零重复开销）。 */
    private fun inferContextualBackdrop(en: String, zh: String, book: String = "cet6"): BackdropInfo? {
        val text = "$en $zh".lowercase()
        val isCet6 = book == "cet6" || book == "cet6_full"
        val isHarborBook = isCet6 || book == "ielts"
        return when {
            isCet6 && BG_DISPATCH_RE.containsMatchIn(text) -> DISPATCH_OFFICE
            BG_STATION_RE.containsMatchIn(text) -> if (BG_RAIN_WET_RE.containsMatchIn(text)) RAINY_STATION else STATION
            isHarborBook && BG_HARBOR_MIST_RE.containsMatchIn(text) -> HARBOR_MIST
            BG_HEARING_RE.containsMatchIn(text) -> MICROPHONES
            BG_CLINIC_RE.containsMatchIn(text) -> CLINIC
            BG_ARCHIVE_RE.containsMatchIn(text) -> SHELVES
            BG_CLASSROOM_RE.containsMatchIn(text) -> CLASSROOM
            BG_ATELIER_RE.containsMatchIn(text) -> ART_ROOM
            BG_STAGE_RE.containsMatchIn(text) -> STAGE
            BG_YARD_RE.containsMatchIn(text) -> SCHOOL_YARD
            BG_CORRIDOR_RE.containsMatchIn(text) -> SCHOOL_HALL
            BG_STORAGE_RE.containsMatchIn(text) -> STORAGE
            BG_SHIP_RE.containsMatchIn(text) -> if (BG_SHIP_IN_RE.containsMatchIn(text)) SHIP else DECK
            BG_COAST_RE.containsMatchIn(text) -> COAST
            BG_BRIDGE_RE.containsMatchIn(text) -> BRIDGE
            BG_RIVER_RE.containsMatchIn(text) -> RIVER
            BG_BANK_RE.containsMatchIn(text) -> BANK
            BG_CAFE_RE.containsMatchIn(text) -> CAFE
            BG_SHOP_RE.containsMatchIn(text) -> if (BG_SHOP_STREET_RE.containsMatchIn(text)) SHOPS else STOREFRONT
            BG_MEETING_RE.containsMatchIn(text) -> MEETING
            BG_RAIN_STREET_RE.containsMatchIn(text) -> RAIN_STREET
            else -> null
        }
    }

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
        return base.copy(text = merged)
    }

    private fun toPairs(raw: List<List<String>>): List<Pair<String, String>> =
        raw.mapNotNull { p -> if (p.size >= 2) p[0] to p[1] else null }

    private fun originalScene(story: BookStory, path: List<Int>): ResolvedScene {
        if (path.isEmpty()) {
            return ResolvedScene(
                titleEn = story.opening.title.getOrElse(0) { "" },
                titleZh = story.opening.title.getOrElse(1) { "" },
                text = toPairs(story.opening.text),
                choices = listOf(story.openingChoice),
            )
        }
        if (path.size == 1) {
            return ResolvedScene(
                titleEn = story.briefing.title.getOrElse(0) { "" },
                titleZh = story.briefing.title.getOrElse(1) { "" },
                text = toPairs(story.briefing.text),
                choices = story.missions.map { it.choice },
            )
        }
        val mission = story.missions.getOrNull(path[1]) ?: story.missions.first()
        if (path.size == 2) {
            return ResolvedScene(
                titleEn = mission.chapter.title.getOrElse(0) { "" },
                titleZh = mission.chapter.title.getOrElse(1) { "" },
                text = toPairs(mission.chapter.text),
                choices = mission.approaches.map { it.choice },
            )
        }
        val approach = mission.approaches.getOrNull(path[2]) ?: mission.approaches.first()
        if (path.size == 3) {
            return ResolvedScene(
                titleEn = story.hearingTitle.getOrElse(0) { "" },
                titleZh = story.hearingTitle.getOrElse(1) { "" },
                text = toPairs(approach.hearing),
                choices = listOf(approach.proceed),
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

    /** 合并相邻的极短对齐拍（英文 <= 180 且中文 <= 75），兼顾阅读流畅与 100% 原文覆盖。 */
    fun splitPassageToBeats(enFull: String, zhFull: String): List<Pair<String, String>> {
        val enTrim = enFull.trim()
        val zhTrim = zhFull.trim()
        if (enTrim.isEmpty()) return emptyList()
        val aligned = alignSentences(splitEnSentences(enTrim), splitZhSentences(zhTrim))
        if (aligned.isEmpty()) return listOf(enTrim to zhTrim)
        val out = mutableListOf<Pair<String, String>>()
        var i = 0
        while (i < aligned.size) {
            val cur = aligned[i]
            val next = aligned.getOrNull(i + 1)
            val curSpeaker = extractSpeakerName(cur.first, cur.second)
            val nextSpeaker = next?.let { extractSpeakerName(it.first, it.second) }
            val differentSpeakers = curSpeaker != null && nextSpeaker != null && curSpeaker != nextSpeaker
            if (next != null && !differentSpeakers && cur.first.length + next.first.length <= 180 && cur.second.length + next.second.length <= 75) {
                out.add("${cur.first} ${next.first}" to "${cur.second}${next.second}")
                i += 2
            } else {
                out.add(cur)
                i += 1
            }
        }
        return out
    }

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

    fun buildBeats(scene: ResolvedScene, chapterBgs: List<BackdropInfo>, book: String = "cet6"): List<GalBeat> {
        val rawPieces = mutableListOf<Triple<Int, String, String>>()
        scene.text.forEachIndexed { pIdx, (en, zh) ->
            for ((beatEn, beatZh) in splitPassageToBeats(en, zh)) {
                rawPieces.add(Triple(pIdx, beatEn, beatZh))
            }
        }
        val beats = ArrayList<GalBeat>(rawPieces.size)
        val safeBgs = chapterBgs.ifEmpty { listOf(RAINY_STATION) }
        val total = rawPieces.size.coerceAtLeast(1)
        var currentBg = safeBgs.first()
        var lastSwitchBeat = -99
        var lastPIdx = -1

        for ((idx, triple) in rawPieces.withIndex()) {
            val (pIdx, en, zh) = triple
            val isNewParagraph = pIdx != lastPIdx
            lastPIdx = pIdx
            // 仅基于当前句因果推断场景，绝不提前偷看同段后续未读句子造成剧透
            val sentBg = inferContextualBackdrop(en, zh, book)
            if (sentBg != null && sentBg != currentBg) {
                if (beats.isEmpty() || isNewParagraph || idx - lastSwitchBeat >= 2) {
                    currentBg = sentBg
                    lastSwitchBeat = idx
                }
            }
            val classicBg = safeBgs[((idx * safeBgs.size) / total).coerceIn(0, safeBgs.lastIndex)]
            val speakerName = extractSpeakerName(en, zh)
            val isDialogue = en.contains('"') || en.contains('“') || zh.contains('“')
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
                    mood = inferMood(en, zh),
                    paragraphIndex = pIdx,
                    classicBackdropFile = classicBg.file,
                    classicBackdropLabel = classicBg.label,
                ),
            )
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
