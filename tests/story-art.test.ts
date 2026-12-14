import { existsSync, statSync } from "node:fs";
import { describe, expect, it } from "vitest";
import { semanticZhOf, type GalBeat } from "../src/core/galgame";
import {
  ANIME_BACKDROP_MAP,
  animeBackdropFor,
  BUNDLED_WEB_CGS,
  CLIMAX_CG_MIN_GAP,
  commonOpeningBackdrop,
  galArtStyleDisplayName,
  galArtStyleShortLabel,
  inferWebContextualBackdrop,
  MAX_CLIMAX_CG_HOLD_BEATS,
  MAX_CLIMAX_CGS_PER_CHAPTER,
  nextGalArtStyle,
  planWebChapterArt,
  resolveWebAnimeSprite,
  stripNarrationQuotes,
} from "../src/core/story-art";
import { classifyWebSceneWeather } from "../src/core/live2d-stage";

function makeBeat(partial: Partial<GalBeat> & Pick<GalBeat, "index" | "en" | "zh">): GalBeat {
  return {
    paragraphIndex: partial.paragraphIndex ?? partial.index,
    section: 0,
    isCommon: false,
    zhIsParagraph: false,
    speaker: "narration",
    expression: "calm",
    artSlot: 0,
    ...partial,
  };
}

describe("Web semantic story art & composable anime stage", () => {
  it("matches contextual backdrops by location keywords and isolates cet6 dispatch room", () => {
    expect(inferWebContextualBackdrop("Su broke the lead seal beside the dispatch desk.", "苏婶拆开调度台旁铅封。", "cet6")?.file)
      .toBe("bg_cet6_dispatch_office.webp");
    expect(inferWebContextualBackdrop("They will dispatch a message from campus.", "他们从校园发出通知。", "toefl")?.file)
      .not.toBe("bg_cet6_dispatch_office.webp");
    expect(inferWebContextualBackdrop("Freezing rain fell on Nanbu Station.", "冻雨落在南埠站。", "cet6")?.file)
      .toBe("salt-station-rain.webp");
    expect(inferWebContextualBackdrop("Wen Lu checked the red lamp on the ferry piling.", "闻芦查看渡口护桩红灯。", "cet6")?.file)
      .toBe("bg_cet6_harbor_mist.webp");
    expect(inferWebContextualBackdrop("The ferry waited beside the foggy harbor pier.", "渡轮停靠雾中码头。", "ielts")?.file)
      .toBe("bg_cet6_harbor_mist.webp");
    expect(inferWebContextualBackdrop("They read the stern notice near the pier.", "他们在桥墩旁读着严厉的通知。", "toefl")?.file)
      .not.toBe("bg_cet6_harbor_mist.webp");
  });

  it("prevents mid-paragraph forward spoilers while preserving post-trigger continuity", () => {
    const samePara: GalBeat[] = [
      makeBeat({ index: 0, paragraphIndex: 0, en: "She paused outside the quiet hall.", zh: "她在寂静的门外停下。" }),
      makeBeat({ index: 1, paragraphIndex: 0, en: "Nobody answered at first.", zh: "起初没人应声。" }),
      makeBeat({ index: 2, paragraphIndex: 0, en: "Dr. Luo handed her a clean cup beside the oxygen cylinder.", zh: "罗医生在氧气瓶旁递来干净茶杯。", speaker: "dialogue", speakerName: "Luo" }),
      makeBeat({ index: 3, paragraphIndex: 0, en: "\"Drink slowly,\" he added.", zh: "“慢慢喝，”他又说。", speaker: "dialogue", speakerName: "Luo" }),
    ];
    const plan = planWebChapterArt("cet6", [0, 3], samePara, { file: "clinic.webp", description: "医务室" });
    expect(plan[0]?.cg).toBeNull();
    expect(plan[1]?.cg).toBeNull();
    expect(plan[2]?.cg?.id).toBe("cg_cet6_07_clinic_cup");
    expect(plan[3]?.cg?.id).toBe("cg_cet6_07_clinic_cup");
  });

  it("cancels Beat-0 baked opening CG, isolates climax Event CGs by chapter/mission, and caps at 2 per chapter", () => {
    const beats: GalBeat[] = [
      makeBeat({ index: 0, paragraphIndex: 0, en: "Freezing rain found every loose seam in Nanbu Station.", zh: "冻雨钻进南埠站屋顶。" }),
      makeBeat({ index: 1, paragraphIndex: 1, en: "A solitary pigeon peered over the broken pane.", zh: "一只鸽子从破窗探头。" }),
      makeBeat({ index: 2, paragraphIndex: 2, en: "Dr. Luo prepared an oxygen cylinder beside a clean cup in the clinic ward.", zh: "罗医生在诊所留观室核对氧气瓶和干净茶杯。", speaker: "dialogue", speakerName: "Luo" }),
      makeBeat({ index: 3, paragraphIndex: 3, en: "Su broke the lead seal on the dispatch desk and unfolded the tide paper timed 00:43 beside the porridge bowl.", zh: "苏婶拆开调度台铅封，在白粥旁摊开 00:43 的潮纸。", speaker: "dialogue", speakerName: "Su" }),
    ];
    const planCh0 = planWebChapterArt("cet6", [], beats, { file: "salt-station-rain.webp", description: "南埠站" });
    expect(planCh0[0]?.cg).toBeNull(); // Beat 0 取消开篇旧整图，以纯无人物二次元底图开场
    expect(planCh0[1]?.cg).toBeNull(); // 无事件 CG 命中，回落至上下文场景+透明立绘
    expect(planCh0[2]?.cg).toBeNull(); // 第 1 章严禁串图第 3 章诊所 CG
    expect(planCh0[3]?.cg?.id).toBe("cg_cet6_02_tide_paper"); // 高潮强命中触发全幅事件 CG

    const planCh2Clinic = planWebChapterArt("cet6", [0, 3], beats, { file: "clinic.webp", description: "医务室" });
    expect(planCh2Clinic[0]?.cg).toBeNull();
    expect(planCh2Clinic[2]?.cg?.id).toBe("cg_cet6_07_clinic_cup");

    // 确认每章高潮事件 CG 上限与防刷屏约束：
    // 1) 单一中英对译词（ticket + 车票）不得因双语重复计数被误判为 2 次命中
    const bilingualSingleClue: GalBeat[] = [
      makeBeat({ index: 0, paragraphIndex: 0, en: "Quiet morning arrived.", zh: "安静的清晨到来。" }),
      makeBeat({ index: 1, paragraphIndex: 1, en: "She checked the ticket carefully.", zh: "她仔细检查了车票。" }),
      makeBeat({ index: 2, paragraphIndex: 2, en: "She folded the ticket away.", zh: "她收好了车票。" }),
    ];
    const singlePlan = planWebChapterArt("cet6", [], bilingualSingleClue, { file: "salt-station-rain.webp", description: "南埠站" });
    expect(singlePlan[1]?.cg).toBeNull();
    expect(singlePlan[2]?.cg).toBeNull();

    // 2) 长段落持续拍数上限 MAX_CLIMAX_CG_HOLD_BEATS = 3，避免长期遮挡 Layer 2 立绘
    const longClimaxPara: GalBeat[] = [
      makeBeat({ index: 0, paragraphIndex: 0, en: "Outside the rain fell.", zh: "外面下着雨。" }),
      makeBeat({ index: 1, paragraphIndex: 0, en: "She reached the counter.", zh: "她走到台前。" }),
      makeBeat({ index: 2, paragraphIndex: 0, en: "Su broke the lead seal on the dispatch desk beside the tide paper.", zh: "苏婶拆开调度台铅封摊开潮纸。", speaker: "dialogue", speakerName: "Su" }),
      makeBeat({ index: 3, paragraphIndex: 0, en: "Line two in the same paragraph.", zh: "同段第二句。" }),
      makeBeat({ index: 4, paragraphIndex: 0, en: "Line three in the same paragraph.", zh: "同段第三句。" }),
      makeBeat({ index: 5, paragraphIndex: 0, en: "Line four must return to pure anime backdrop.", zh: "同段第四句必须回归纯背景加立绘。" }),
    ];
    const holdPlan = planWebChapterArt("cet6", [], longClimaxPara, { file: "salt-station-rain.webp", description: "南埠站" });
    expect(holdPlan[2]?.cg?.id).toBe("cg_cet6_02_tide_paper");
    expect(holdPlan[3]?.cg?.id).toBe("cg_cet6_02_tide_paper");
    expect(holdPlan[4]?.cg?.id).toBe("cg_cet6_02_tide_paper");
    expect(holdPlan[5]?.cg).toBeNull();

    // 3) 固定最小间隔 CLIMAX_CG_MIN_GAP = 18：相距 17 拍拦截，相距 18 拍放行
    const gapBeats: GalBeat[] = Array.from({ length: 25 }, (_, i) =>
      makeBeat({ index: i, paragraphIndex: i, en: `Neutral step ${i}.`, zh: `平静过场 ${i}。` }),
    );
    gapBeats[2] = makeBeat({ index: 2, paragraphIndex: 2, en: "Freezing rain soaked her coat lining and the brass key on Nanbu Station platform.", zh: "冻雨浸湿南埠站站台上她大衣衬里的黄铜钥匙。" });
    gapBeats[19] = makeBeat({ index: 19, paragraphIndex: 19, en: "Su broke the lead seal on the dispatch desk and unfolded the tide paper.", zh: "苏婶拆开调度台铅封摊开潮纸。", speaker: "dialogue", speakerName: "Su" }); // 19 - 2 = 17 < 18 -> 拦截
    gapBeats[20] = makeBeat({ index: 20, paragraphIndex: 20, en: "Su broke the lead seal on the dispatch desk and unfolded the tide paper.", zh: "苏婶拆开调度台铅封摊开潮纸。", speaker: "dialogue", speakerName: "Su" }); // 20 - 2 = 18 >= 18 -> 放行
    const gapPlan = planWebChapterArt("cet6", [], gapBeats, { file: "salt-station-rain.webp", description: "南埠站" });
    expect(gapPlan[2]?.cg?.id).toBe("cg_cet6_01_station_rain");
    expect(gapPlan[19]?.cg).toBeNull();
    expect(gapPlan[20]?.cg?.id).toBe("cg_cet6_02_tide_paper");

    expect(MAX_CLIMAX_CGS_PER_CHAPTER).toBe(2);
    expect(CLIMAX_CG_MIN_GAP).toBe(18);
    expect(MAX_CLIMAX_CG_HOLD_BEATS).toBe(3);
    expect(animeBackdropFor("salt-station-rain.webp")).toBe("anime_bgs/salt-station-rain.webp");
    expect(animeBackdropFor("bg_cet6_dispatch_office.webp")).toBe("bg_cet6_dispatch_office.webp");

    // 4) 三档画风循环与 Live2D Pro 场景天气分类（与 Android 端 100% 同步）
    expect(nextGalArtStyle("classic")).toBe("anime");
    expect(nextGalArtStyle("anime")).toBe("live2d");
    expect(nextGalArtStyle("live2d")).toBe("classic");
    expect(galArtStyleShortLabel("live2d")).toBe("Live2D");
    expect(galArtStyleDisplayName("live2d")).toBe("Live2D Pro 版");
    expect(classifyWebSceneWeather("anime_bgs/salt-station-rain.webp")).toBe("rain");
    expect(classifyWebSceneWeather("bg_cet6_harbor_mist.webp")).toBe("mist");
    expect(classifyWebSceneWeather("anime_bgs/school-classroom.webp")).toBe("dust");
    expect(classifyWebSceneWeather("anime_bgs/salt-coast-dusk.webp")).toBe("dusk");
  });

  it("composes transparent anime standees over scenes (Lena on narration) and hides them on Event CGs", () => {
    const narration = makeBeat({ index: 0, en: "Rain fell steadily over the empty platform.", zh: "雨落在空荡的站台上。", speaker: "narration" });
    const suLine = makeBeat({ index: 1, en: "\"Feed you first,\" Su smiled warmly.", zh: "“先让你吃饱，”苏婶温和笑道。", speaker: "dialogue", speakerName: "Su" });
    const wenLuLine = makeBeat({ index: 2, en: "\"Hold the rope,\" Wen Lu said.", zh: "“拉住缆绳，”闻芦说。", speaker: "dialogue", speakerName: "Wen Lu" });

    expect(resolveWebAnimeSprite("cet6", suLine, true)).toBeNull();
    expect(resolveWebAnimeSprite("cet6", narration, false)).toBe("anime_sprites/lena_winter_sad.webp");
    expect(resolveWebAnimeSprite("cet6", suLine, false)).toBe("anime_sprites/elder_woman_warm.webp");
    expect(resolveWebAnimeSprite("cet6", wenLuLine, false)).toBe("anime_sprites/senior_man_steady.webp");
    expect(resolveWebAnimeSprite("zk", makeBeat({ index: 3, en: "\"I remember,\" Ning said.", zh: "“我记得，”宁说。", speaker: "dialogue", speakerName: "Ning" }), false))
      .toBe("anime_sprites/lena_school_smile.webp");
  });

  it("verifies all bundled Event CGs, pure anime backdrops, and transparent anime standees exist on disk", () => {
    for (const cg of BUNDLED_WEB_CGS) {
      const p = `public/art/story/${cg.file}`;
      expect(existsSync(p), `missing CG: ${p}`).toBe(true);
      expect(statSync(p).size).toBeGreaterThan(4096);
    }
    for (const [classicFile, animeFile] of Object.entries(ANIME_BACKDROP_MAP)) {
      expect(animeBackdropFor(classicFile)).toBe(animeFile);
      const p = `public/art/story/${animeFile}`;
      expect(existsSync(p), `missing pure anime backdrop: ${p}`).toBe(true);
      expect(statSync(p).size).toBeGreaterThan(8192);
    }
    const sprites = [
      "lena_winter_neutral.webp",
      "lena_winter_smile.webp",
      "lena_winter_think.webp",
      "lena_winter_sad.webp",
      "lena_school_smile.webp",
      "lena_school_think.webp",
      "lena_casual_calm.webp",
      "elder_woman_warm.webp",
      "elder_woman_serious.webp",
      "gentle_woman_calm.webp",
      "gentle_woman_smile.webp",
      "young_woman_bright.webp",
      "senior_man_steady.webp",
      "doctor_man_calm.webp",
      "youth_boy_bright.webp",
      "youth_boy_serious.webp",
    ];
    for (const f of sprites) {
      const p = `public/art/story/anime_sprites/${f}`;
      expect(existsSync(p), `missing anime standee: ${p}`).toBe(true);
      expect(statSync(p).size).toBeGreaterThan(4096);
    }
  });

  it("enforces quote stripping without breaking apostrophes and non-present tense shield", () => {
    // 1) 剥离双引号/中文引号及含所有格/缩写撇号的单引号引语（Wen’s / Don't 不提前闭合，旁白撇号保留）
    const stripped = stripNarrationQuotes(
      "\"Tomorrow we'll visit the clinic and call a lawyer,\" she said near Wen's bicycle, though he didn't move.",
      "“明天去诊所顺便找律师，”她在闻芦的自行车旁说道。",
    );
    expect(stripped.en).toContain("Wen's");
    expect(stripped.en).toContain("didn't");
    expect(stripped.en).not.toContain("clinic");
    expect(stripped.zh).not.toContain("诊所");

    expect(inferWebContextualBackdrop("‘Don't go to Wen’s train station.’ he muttered.", "‘别去闻芦的火车站。’他嘀咕道。", "cet6")).toBeNull();
    expect(inferWebContextualBackdrop("‘The students’ train station is closed.’", "‘学生们的火车站关门了。’", "cet6")).toBeNull();
    expect(inferWebContextualBackdrop("'Don’t enter the clinic.' she warned.", "“别进诊所。”她警告道。", "cet6")).toBeNull();
    expect(inferWebContextualBackdrop("\"We should go to the clinic tomorrow,\" she said.", "“明天去诊所吧，”她说。", "cet6")).toBeNull();
    expect(inferWebContextualBackdrop("\"Meet me at the cafe,\" he whispered.", "“去咖啡馆见，”他低声道。", "cet4")).toBeNull();

    // 2) 回忆/计划时态盾：无条件禁止切背景，抵达动词不可击穿
    expect(inferWebContextualBackdrop("Seven years ago, he entered the clinic.", "七年前，他走进了诊所。", "cet6")).toBeNull();
    expect(inferWebContextualBackdrop("Tomorrow he will enter the hospital.", "明天他将进入医院。", "cet6")).toBeNull();
    expect(inferWebContextualBackdrop("Tomorrow she planned to visit the archive library.", "明天她打算去档案馆图书馆。", "toefl")).toBeNull();

    // 被动 "is used to" 与中文姓氏 "曾" 不被误伤
    expect(inferWebContextualBackdrop("The basement is used to store spare crates in the warehouse.", "地下室用来在仓库里堆放备用箱。", "gk")?.file)
      .toBe("storage-room.webp");
    expect(inferWebContextualBackdrop("Old Zeng walked into the clinic.", "曾先生走进了诊所。", "cet6")?.file)
      .toBe("clinic.webp");

    // 3) 抵达锚点优先选紧跟在抵达动词后面的地点词
    expect(inferWebContextualBackdrop("He entered the kitchen after leaving the train station.", "他离开火车站后走进了厨房。", "cet6")?.file)
      .toBe("bg_home_kitchen_warm.webp");
  });

  it("applies 2-hit hysteresis, paragraph reset, and anti-ping-pong in VN scene state machine", () => {
    const defaultBg = { file: "salt-upper-road.webp", description: "长街" };
    const beats: GalBeat[] = [
      // Beat 0: 单拍弱词 (cafe) -> 记录 pendingBg，不切
      makeBeat({ index: 0, paragraphIndex: 0, en: "A quiet cafe glowed across the corner.", zh: "街角一家咖啡馆亮着灯。" }),
      // Beat 1: 同段第 2 拍弱词 (cafe) -> 达成 2-Hit，切到 cafe
      makeBeat({ index: 1, paragraphIndex: 0, en: "The cafe sign swung gently.", zh: "咖啡馆招牌轻轻摇晃。" }),
      // Beat 2: 跨段单拍弱词 (bridge) -> 仅 1 Hit，不切
      makeBeat({ index: 2, paragraphIndex: 1, en: "The bridge was visible in the haze.", zh: "薄雾里看得见那座大桥。" }),
      // Beat 3: 再跨段 -> 跨段清空 pending，单拍弱词 (bridge) 仍不切
      makeBeat({ index: 3, paragraphIndex: 2, en: "Lights blinked above the bridge.", zh: "大桥上方灯光闪烁。" }),
      // Beat 4: 强切换（抵达锚点 + 地点词）切到 bridge（距 idx=1 为 3 拍，isNewPara=true 且 >=2）
      makeBeat({ index: 4, paragraphIndex: 3, en: "She stepped onto the bridge in silence.", zh: "她沉默地踏上桥面。" }),
      // Beat 5: 防乒乓：刚在 idx=4 从 cafe 切到 bridge，6 拍内同段连续 2 拍弱词 cafe 不得切回 prevBg
      makeBeat({ index: 5, paragraphIndex: 4, en: "A cafe sign flickered far behind.", zh: "远处咖啡馆招牌闪烁。" }),
      makeBeat({ index: 6, paragraphIndex: 4, en: "Another cafe awning flapped softly.", zh: "另一家咖啡馆遮阳棚轻摆。" }),
      // Beat 7: 强切换（抵达锚点 + cafe）可打破防乒乓切回 cafe（isNewPara=true 且 7 - 4 = 3 >= 2）
      makeBeat({ index: 7, paragraphIndex: 5, en: "She walked into the cafe to warm her hands.", zh: "她走进咖啡馆暖手。" }),
    ];
    const plan = planWebChapterArt("cet6", [0], beats, defaultBg);
    expect(plan[0]?.backdrop.file).toBe("salt-upper-road.webp");
    expect(plan[1]?.backdrop.file).toBe("cafe-terrace.webp");
    expect(plan[2]?.backdrop.file).toBe("cafe-terrace.webp");
    expect(plan[3]?.backdrop.file).toBe("cafe-terrace.webp");
    expect(plan[4]?.backdrop.file).toBe("bridge.webp");
    expect(plan[5]?.backdrop.file).toBe("bridge.webp");
    expect(plan[6]?.backdrop.file).toBe("bridge.webp");
    expect(plan[7]?.backdrop.file).toBe("cafe-terrace.webp");
  });

  it("isolates zhIsParagraph via semanticZhOf across backdrop, mood sprite, and CG pipelines", () => {
    const paraZh = "罗医生在诊所留观室笑着递来一只干净的茶杯和氧气瓶。";
    const beat = makeBeat({
      index: 0,
      paragraphIndex: 0,
      en: "She waited quietly outside.",
      zh: paraZh,
      zhIsParagraph: true,
      speaker: "dialogue",
      speakerName: "Su",
    });
    expect(semanticZhOf(beat)).toBe("");

    // 整段译文包含诊所/氧气/茶杯/笑，但英文无任何触发词 -> 背景、CG、立绘情绪均不被整段中文污染
    const plan = planWebChapterArt("cet6", [0, 3], [beat], { file: "salt-upper-road.webp", description: "长街" });
    expect(plan[0]?.backdrop.file).toBe("salt-upper-road.webp");
    expect(plan[0]?.cg).toBeNull();
    expect(resolveWebAnimeSprite("cet6", beat, false)).toBe("anime_sprites/elder_woman_serious.webp");
  });

  it("isolates isCommon branches, uses commonOpeningBackdrop, resets on transition, and downweights quote-only CG triggers", () => {
    expect(commonOpeningBackdrop("cet6", 2)?.file).toBe("salt-upper-road.webp");
    expect(commonOpeningBackdrop("cet4", 2)?.file).toBe("rainy-street.webp");
    expect(commonOpeningBackdrop("ielts", 4)?.file).toBe("bg_cet6_harbor_mist.webp");

    const beats: GalBeat[] = [
      // Beat 0: Ch3 共通段起手，虽出现诊所支线词，必须硬隔离支线 CG 且使用共通起手图 HIGH_ROAD
      makeBeat({
        index: 0,
        paragraphIndex: 0,
        isCommon: true,
        en: "Dr. Luo checked the oxygen cylinder and clean teacup in the clinic.",
        zh: "罗医生核对诊所里的氧气瓶和干净茶杯。",
        speaker: "dialogue",
        speakerName: "Luo",
      }),
      // Beat 1: 跃迁至支线正文首拍（含弱词 cafe，但非强切换），不得覆盖支线首图 clinic.webp；且纯台词 1 词不触发 CG
      makeBeat({
        index: 1,
        paragraphIndex: 1,
        isCommon: false,
        en: "A small cafe glowed down the lane. \"Check the clinic later,\" he murmured.",
        zh: "巷尾一家小咖啡馆亮着灯。“待会儿看看诊所，”他低声道。",
        speaker: "dialogue",
        speakerName: "Luo",
      }),
      // Beat 2: 计划时态盾拦截首次事件 CG（Tomorrow we will visit the clinic）
      makeBeat({
        index: 2,
        paragraphIndex: 2,
        isCommon: false,
        en: "Tomorrow we will visit the clinic ward to check Dr. Luo's oxygen cylinder and clean cup.",
        zh: "明天我们将去诊所留观室核对罗医生的氧气瓶和干净茶杯。",
        speaker: "narration",
      }),
      // Beat 3: 支线正文现时旁白真实命中 -> 正常触发诊所事件 CG
      makeBeat({
        index: 3,
        paragraphIndex: 3,
        isCommon: false,
        en: "Dr. Luo handed her a clean cup beside the oxygen cylinder in the clinic ward.",
        zh: "罗医生在诊所留观室的氧气瓶旁递来一只干净茶杯。",
        speaker: "dialogue",
        speakerName: "Luo",
      }),
    ];
    const plan = planWebChapterArt("cet6", [0, 3], beats, { file: "clinic.webp", description: "医务室" });
    expect(plan[0]?.cg).toBeNull(); // 共通段严禁触发支线 CG
    expect(plan[1]?.backdrop.file).toBe("clinic.webp"); // 共通→支线跃迁弱词不得覆盖支线首图
    expect(plan[1]?.cg).toBeNull(); // 仅引语内 1 词不首次触发 CG
    expect(plan[2]?.cg).toBeNull(); // 回忆/计划时态禁止首次触发事件 CG
    expect(plan[3]?.cg?.id).toBe("cg_cet6_07_clinic_cup");
  });

  it("clears pending weak backdrop when a strong candidate is rejected by dwell lock", () => {
    const defaultBg = { file: "salt-upper-road.webp", description: "长街" };
    const beats: GalBeat[] = [
      // idx=0: 强切换切到 bridge（lastSwitch = 0）
      makeBeat({ index: 0, paragraphIndex: 0, en: "She stepped onto the bridge.", zh: "她踏上桥面。" }),
      // idx=1: 同段第 1 次弱词 cafe -> pendingBg=cafe, pendingHits=1
      makeBeat({ index: 1, paragraphIndex: 0, en: "A quiet cafe stood nearby.", zh: "附近有家安静的咖啡馆。" }),
      // idx=2: 同段强候选 kitchen，但 2 - 0 < 4 被驻留锁拒绝 -> 必须清空 pendingBg
      makeBeat({ index: 2, paragraphIndex: 0, en: "He walked into the kitchen.", zh: "他走进厨房。" }),
      // idx=3: 同段再出现 1 次弱词 cafe，若未清空则会变 2-Hit；即使到 idx=4 跨出 4 拍也仅是重新计第 1 次
      makeBeat({ index: 3, paragraphIndex: 0, en: "A lantern hung outside the cafe.", zh: "咖啡馆外挂着灯笼。" }),
      makeBeat({ index: 4, paragraphIndex: 0, en: "Music drifted past the door.", zh: "门外飘过乐声。" }),
    ];
    const plan = planWebChapterArt("cet6", [0], beats, defaultBg);
    expect(plan[0]?.backdrop.file).toBe("bridge.webp");
    expect(plan[2]?.backdrop.file).toBe("bridge.webp");
    expect(plan[3]?.backdrop.file).toBe("bridge.webp");
    expect(plan[4]?.backdrop.file).toBe("bridge.webp");
  });

  it("denoises ambiguous backdrop keywords and covers newly added high-frequency locations", () => {
    // 歧义词去噪
    expect(inferWebContextualBackdrop("The radio station aired an evening announcement.", "广播电台播报了晚间通知。", "cet4")).toBeNull();
    expect(inferWebContextualBackdrop("Students mounted the display panel on the wall.", "学生们把展板挂到墙上。", "gk")).toBeNull();
    expect(inferWebContextualBackdrop("A nurse and a doctor talked calmly outside.", "一位护士和一位医生在外面平静交谈。", "ielts")).toBeNull();
    expect(inferWebContextualBackdrop("She held a warm mug of tea near the port railing.", "她端着热茶杯站在栏杆旁。", "cet6")).toBeNull();
    expect(inferWebContextualBackdrop("The teacher reviewed the exam and sketched a note.", "老师批改完试卷并随手画了草图。", "zk")).toBeNull();
    expect(inferWebContextualBackdrop("Hearing a noise, she stopped.", "听到响动，她停了下来。", "cet6")).toBeNull();
    // council office 归入 MEETING；美术教室优先于教室
    expect(inferWebContextualBackdrop("She waited outside the council office.", "她在议会办公室外等候。", "cet6")?.file)
      .toBe("meeting-room.webp");
    expect(inferWebContextualBackdrop("Sunlight warmed the quiet room.", "阳光照进安静的美术教室。", "zk")?.file)
      .toBe("school-atelier.webp");

    // 新增高频地点补齐
    expect(inferWebContextualBackdrop("Steaming bowls sat on the kitchen breakfast table.", "热气腾腾的碗摆在厨房早餐桌上。", "cet6")?.file)
      .toBe("bg_home_kitchen_warm.webp");
    expect(inferWebContextualBackdrop("He greased the axle inside the repair shop garage.", "他在修车铺车库里给车轴上油。", "gk")?.file)
      .toBe("storage-room.webp");
    expect(inferWebContextualBackdrop("Commuters waited under the bus shelter at the bus stop.", "乘客们在公交站候车亭下等车。", "cet4")?.file)
      .toBe("salt-upper-road.webp");
    expect(inferWebContextualBackdrop("Steam rose from the corner laundromat beside the bookstore.", "街角洗衣店和书店旁升起水汽。", "cet4")?.file)
      .toBe("shopfront.webp");
    expect(inferWebContextualBackdrop("She checked the levels inside the listening booth.", "她在试听间里检查音量。", "cet4")?.file)
      .toBe("microphone-room.webp");
    expect(inferWebContextualBackdrop("Visitors gathered inside the exhibition hall.", "参观者聚集在展厅里。", "gk")?.file)
      .toBe("meeting-room.webp");
    expect(inferWebContextualBackdrop("Leaves drifted across the quiet courtyard.", "落叶飘过安静的庭院。", "zk")?.file)
      .toBe("school-yard.webp");
    expect(inferWebContextualBackdrop("Lanterns lit the town square courtyard.", "灯笼照亮了广场庭院。", "cet6")?.file)
      .toBe("lake-park.webp");
  });

  it("enforces exact CSS selector block for ui-hidden climax card and standee bottom fade", async () => {
    const { readFileSync } = await import("node:fs");
    const css = readFileSync("src/views/campaign.css", "utf8");
    expect(css).toMatch(/\.gal-canvas\.is-ui-hidden\s+\.gal-climax-card\s*\{[^}]*pointer-events:\s*none\s*!important;/);
    expect(css).toMatch(/\.gal-sprite\s*\{[^}]*mask-image:\s*linear-gradient\(to bottom/);
    expect(css).toMatch(/@media\s*\(max-height:\s*540px\)\s*\{[^}]*\.gal-sprite/);
    expect(css).toMatch(/\.gal-live2d-cubism\s*\{[^}]*border:\s*0;/);
  });

  it("supports 3-tier art styles and Live2D Pro scene weather classification + sandboxed Cubism host", async () => {
    const {
      nextGalArtStyle,
      galArtStyleShortLabel,
      galArtStyleDisplayName,
    } = await import("../src/core/story-art");
    const { classifyWebSceneWeather } = await import("../src/core/live2d-stage");

    // 3 档画风循环与标签
    expect(nextGalArtStyle("classic")).toBe("anime");
    expect(nextGalArtStyle("anime")).toBe("live2d");
    expect(nextGalArtStyle("live2d")).toBe("classic");
    expect(galArtStyleShortLabel("classic")).toBe("漫画式");
    expect(galArtStyleShortLabel("anime")).toBe("二次元");
    expect(galArtStyleShortLabel("live2d")).toBe("Live2D");
    expect(galArtStyleDisplayName("live2d")).toContain("Live2D Pro");

    // 场景天气粒子分类
    expect(classifyWebSceneWeather("salt-station-rain.webp")).toBe("rain");
    expect(classifyWebSceneWeather("bg_letters_entry_night.webp")).toBe("rain");
    expect(classifyWebSceneWeather("bg_cet6_harbor_mist.webp")).toBe("mist");
    expect(classifyWebSceneWeather("salt-coast-dusk.webp")).toBe("dusk");
    expect(classifyWebSceneWeather("school-classroom.webp")).toBe("dust");
    expect(classifyWebSceneWeather("")).toBe("none");
  });

  it("verifies bundled multi-layer Live2D rig packs, 6-layer contract, neck-pivot transform, spring physics, and real speech lip-sync", async () => {
    const { readFileSync } = await import("node:fs");
    const {
      BUNDLED_LIVE2D_RIG_IDS,
      bundledLive2dRigIdForSprite,
      resolveLive2dRigBaseUrl,
      computeTransformedNeckPivot,
      Live2dSpring1D,
      WebSpeechLipSyncDriver,
      estimateWebWordOpenness,
      WebLive2dMotionEngine,
      clampWebEllipticalGaze,
      computeWebEyeRenderWeights,
      DEFAULT_MOTION_PROFILE,
    } = await import("../src/core/live2d-stage");

    // 1) 全 16 角色白名单映射与 BASE_URL 兼容路径解析
    expect(bundledLive2dRigIdForSprite("/lena-cet6/art/story/anime_sprites/lena_winter_neutral.webp?v=1")).toBe("lena_winter_neutral");
    expect(bundledLive2dRigIdForSprite("art/story/anime_sprites/lena_winter_think.webp")).toBe("lena_winter_think");
    expect(bundledLive2dRigIdForSprite("art/story/anime_sprites/elder_woman_warm.webp")).toBe("elder_woman_warm");
    expect(bundledLive2dRigIdForSprite("art/story/anime_sprites/doctor_man_calm.webp")).toBe("doctor_man_calm");
    expect(bundledLive2dRigIdForSprite("art/story/anime_sprites/unknown_npc.webp")).toBeNull();
    expect(bundledLive2dRigIdForSprite(null)).toBeNull();
    expect(resolveLive2dRigBaseUrl("/lena-cet6/art/story/anime_sprites/lena_winter_smile.webp", "lena_winter_smile"))
      .toBe("/lena-cet6/art/story/live2d_rigs/lena_winter_smile/");
    expect(resolveLive2dRigBaseUrl("art/story/anime_sprites/lena_winter_sad.webp", "lena_winter_sad"))
      .toBe("art/story/live2d_rigs/lena_winter_sad/");

    // 2) 全 16 套 v2 2.5D 多层骨骼立绘包完整性契约（6 必需层 + 可选 hair_back / eyes_gaze 9×9 质检层 + blush + motionProfile）
    expect(BUNDLED_LIVE2D_RIG_IDS.size).toBe(16);
    const requiredPatches = ["eyes_half", "eyes_closed", "mouth_mid", "mouth_open"] as const;
    let gazeEnabledCount = 0;
    let hairBackCount = 0;
    for (const id of BUNDLED_LIVE2D_RIG_IDS) {
      const dir = `public/art/story/live2d_rigs/${id}`;
      const rigPath = `${dir}/rig.json`;
      expect(existsSync(rigPath), `missing rig.json: ${rigPath}`).toBe(true);
      const rig = JSON.parse(readFileSync(rigPath, "utf8")) as {
        version?: number;
        id: string;
        canvas: [number, number];
        neckPivot: [number, number];
        body: { file: string; box: [number, number, number, number] };
        head: { file: string; box: [number, number, number, number] };
        hair_back?: { file: string; box: [number, number, number, number] };
        eyes_gaze?: {
          sclera: { file: string; box: [number, number, number, number] };
          iris: { file: string; box: [number, number, number, number] };
          frame: { file: string; box: [number, number, number, number] };
          maxShiftPx: [number, number];
          maxLeak?: number;
        };
        blush?: { left: [number, number]; right: [number, number]; radius: [number, number]; maxAlpha: number };
        motionProfile?: { gestureAmplitude: number; idleIntervalMs: [number, number] };
        patches: Record<string, { file: string; box: [number, number, number, number] }>;
      };
      expect(rig.version).toBe(2);
      expect(rig.id).toBe(id);
      expect(rig.canvas).toEqual([760, 1250]);
      expect(rig.neckPivot[0]).toBeGreaterThan(0.2);
      expect(rig.neckPivot[0]).toBeLessThan(0.8);
      expect(rig.neckPivot[1]).toBeGreaterThan(0.15);
      expect(rig.neckPivot[1]).toBeLessThan(0.7);
      expect(rig.blush).toBeDefined();
      expect(rig.motionProfile).toBeDefined();
      for (const pk of requiredPatches) {
        expect(rig.patches[pk], `missing required patch ${pk} in ${id}`).toBeDefined();
      }
      const layers = [rig.body, rig.head, ...requiredPatches.map((k) => rig.patches[k]!)];
      if (rig.hair_back) {
        hairBackCount++;
        layers.push(rig.hair_back);
      }
      if (rig.eyes_gaze) {
        gazeEnabledCount++;
        expect(rig.eyes_gaze.maxShiftPx[0]).toBeGreaterThan(0.5);
        expect(rig.eyes_gaze.maxShiftPx[1]).toBeGreaterThan(0.5);
        // 强制要求 maxLeak 字段存在且处于 [0, 0.055]，绝不允许缺失字段绕过 9×9 质检
        expect(typeof rig.eyes_gaze.maxLeak, `missing maxLeak in ${id}`).toBe("number");
        expect(Number.isFinite(rig.eyes_gaze.maxLeak)).toBe(true);
        expect(rig.eyes_gaze.maxLeak!).toBeGreaterThanOrEqual(0);
        expect(rig.eyes_gaze.maxLeak!).toBeLessThanOrEqual(0.055);
        layers.push(rig.eyes_gaze.sclera, rig.eyes_gaze.iris, rig.eyes_gaze.frame);
      }
      for (const layer of layers) {
        const fp = `${dir}/${layer.file}`;
        expect(existsSync(fp), `missing rig layer: ${fp}`).toBe(true);
        expect(statSync(fp).size).toBeGreaterThan(256);
        const [x, y, w, h] = layer.box;
        expect(x).toBeGreaterThanOrEqual(0);
        expect(y).toBeGreaterThanOrEqual(0);
        expect(x + w).toBeLessThanOrEqual(rig.canvas[0] + 2);
        expect(y + h).toBeLessThanOrEqual(rig.canvas[1] + 2);
        // 核验 WebP 二进制头实际宽高与 rig.json box[2..3] 100% 匹配（严格拒绝未知 chunk）
        const buf = readFileSync(fp);
        expect(buf.toString("ascii", 0, 4)).toBe("RIFF");
        expect(buf.toString("ascii", 8, 12)).toBe("WEBP");
        const chunk = buf.toString("ascii", 12, 16);
        expect(["VP8X", "VP8 ", "VP8L"]).toContain(chunk);
        const actualW = chunk === "VP8X" ? 1 + (buf[24]! | (buf[25]! << 8) | (buf[26]! << 16))
          : chunk === "VP8 " ? (buf.readUInt16LE(26) & 0x3fff)
          : 1 + (buf.readUInt32LE(21) & 0x3fff);
        const actualH = chunk === "VP8X" ? 1 + (buf[27]! | (buf[28]! << 8) | (buf[29]! << 16))
          : chunk === "VP8 " ? (buf.readUInt16LE(28) & 0x3fff)
          : 1 + ((buf.readUInt32LE(21) >> 14) & 0x3fff);
        expect([actualW, actualH], `WebP size mismatch for ${fp}`).toEqual([w, h]);
      }
      // 确认眼部与口型差分包围盒 0px 严格不重叠，杜绝五官差分互相覆盖
      for (const ek of ["eyes_half", "eyes_closed"] as const) {
        for (const mk of ["mouth_mid", "mouth_open"] as const) {
          const eb = rig.patches[ek]!.box;
          const mb = rig.patches[mk]!.box;
          expect(eb[1] + eb[3]).toBeLessThanOrEqual(mb[1]);
        }
      }
    }
    expect(gazeEnabledCount).toBeGreaterThanOrEqual(10);
    expect(hairBackCount).toBeGreaterThanOrEqual(8);

    // 2b) 确定性 2.5D 动作编排引擎（beatKey 去重、防刷屏冷却、摸头优先级抢占、眼先于头、椭圆眼球限幅）
    const clampedDiag = clampWebEllipticalGaze(1.0, 1.0, 4.0, 2.0);
    expect((clampedDiag.dx / 4.0) ** 2 + (clampedDiag.dy / 2.0) ** 2).toBeLessThanOrEqual(1.0001);
    expect(clampedDiag.dx).toBeGreaterThan(2.5);
    expect(clampedDiag.dy).toBeGreaterThan(1.2);

    const eng = new WebLive2dMotionEngine(2026);
    expect(eng.onBeat("ch1:0", "smile", "Hello!")).toBe(true);
    expect(eng.onBeat("ch1:0", "smile", "Hello!")).toBe(false); // beatKey 去重
    expect(eng.onBeat("ch1:1", "angry", "Stop!")).toBe(false); // 680ms 情绪冷却阻断
    // 摸头（优先级 80）可抢占情绪动作（优先级 60）并产生自然害羞腮红
    expect(eng.triggerTouch(true, 0.5)).toBe(true);
    expect(eng.triggerTouch(false, -0.5)).toBe(false); // 520ms 点触冷却阻断
    let maxBlush = 0;
    let maxBlink = 0;
    for (let i = 0; i < 45; i++) {
      const p = eng.step(1 / 60, "neutral", 0, 0, 0, false);
      maxBlush = Math.max(maxBlush, p.blush);
      maxBlink = Math.max(maxBlink, p.blink);
    }
    expect(maxBlush).toBeGreaterThan(0.5);
    expect(maxBlink).toBeGreaterThan(0.5);
    // 眼先于头（Eyes Lead Head）：施加横向视差后 120ms 内 gazeX 归一化响应进度显著领先 headYaw
    const leadEng = new WebLive2dMotionEngine(42);
    for (let i = 0; i < 7; i++) leadEng.step(1 / 60, "neutral", 1.0, 0, 0, false);
    const pLead = leadEng.step(1 / 60, "neutral", 1.0, 0, 0, false);
    expect(pLead.gazeX).toBeGreaterThan(pLead.headYaw);

    // 严格互斥替换语义：任意 blink ∈ [0, 1] 下眼球三明治与眨眼眼睑 0.00% 交集，消除双瞳重影
    for (let i = 0; i <= 100; i++) {
      const w = computeWebEyeRenderWeights(i / 100);
      if (w.drawGaze) {
        expect(w.eyesHalfAlpha).toBe(0);
        expect(w.eyesClosedAlpha).toBe(0);
      } else {
        expect(w.gazeRecenterScale).toBe(0);
      }
    }

    // 切换角色复位契约（A->B->C 快速切角色）：彻底清零旧角色弹簧位置/速度与情绪冷却，使新角色首拍动作立即生效
    const swEng = new WebLive2dMotionEngine(99);
    expect(swEng.onBeat("ch1:0", "angry", "Wait!")).toBe(true);
    for (let i = 0; i < 15; i++) swEng.step(1 / 60, "angry", 0.9, 0.5, 0.8, true);
    swEng.resetForCharacter(DEFAULT_MOTION_PROFILE);
    const afterReset = swEng.step(0, "neutral", 0, 0, 0, false);
    expect(afterReset.headYaw).toBe(0);
    expect(afterReset.headRollDeg).toBe(0);
    expect(afterReset.gazeX).toBe(0);
    expect(afterReset.blush).toBe(0);
    expect(swEng.onBeat("ch1:1", "smile", "Hello!")).toBe(true);
    expect(swEng.onBeat("ch1:1", "smile", "Hello!")).toBe(false); // 同角色同 beat 仍去重

    // 3) 身体完整旋转+缩放变换后的颈轴世界坐标精确一致性校验（杜绝头身水平/垂直错位）
    const pivot0 = computeTransformedNeckPivot(380, 380, 380, 1250, 1.0, 1.0, 0);
    expect(pivot0.x).toBeCloseTo(380, 5);
    expect(pivot0.y).toBeCloseTo(380, 5);
    const swayRad = (0.836 * Math.PI) / 180;
    const pivotRot = computeTransformedNeckPivot(380, 380, 380, 1250, 1.008, 1.0072, swayRad);
    // 颈部在锚点上方 870px，顺时针旋转 0.836° 后颈轴应向右偏移约 +12.78px
    expect(pivotRot.x - 380).toBeGreaterThan(12.0);
    expect(pivotRot.x - 380).toBeLessThan(13.5);
    expect(pivotRot.y).toBeLessThan(380);

    // 4) 二阶弹簧阻尼物理收敛与极端 dt 稳定性
    const spring = new Live2dSpring1D(72, 9.5);
    spring.impulse(20);
    for (let i = 0; i < 180; i++) {
      spring.step(4.0, 1 / 60);
    }
    expect(Math.abs(spring.value - 4.0)).toBeLessThan(0.05);
    expect(Number.isFinite(spring.step(4.0, 10))).toBe(true);

    // 5) 真实 TTS 词边界、稀疏中断续播与中英文标点闭口校验
    expect(estimateWebWordOpenness("harbor")).toBeGreaterThan(estimateWebWordOpenness("sleep"));
    expect(estimateWebWordOpenness("...")).toBe(0);
    const tlSlow = WebSpeechLipSyncDriver.buildTimeline("Hello, harbor.", 1.0);
    const tlFast = WebSpeechLipSyncDriver.buildTimeline("Hello, harbor.", 1.5);
    expect(tlSlow.length).toBe(2);
    expect(tlFast[1]!.endSec).toBeLessThan(tlSlow[1]!.endSec * 0.72);
    const pauseMid = (tlSlow[0]!.endSec + tlSlow[1]!.startSec) * 0.5;
    expect(WebSpeechLipSyncDriver.sampleTimeline(tlSlow, pauseMid)).toBe(0);
    // 中文标点同样产生停顿区间
    const tlZh = WebSpeechLipSyncDriver.buildTimeline("你好，海港。", 1.0);
    expect(tlZh.length).toBe(2);
    expect(tlZh[1]!.startSec - tlZh[0]!.endSec).toBeGreaterThan(0.15);

    // 无效/标点边界被拒；单次边界后若后续边界消失，超时后无缝从重锚位置恢复时间轴续播而不永久闭口
    const driver = new WebSpeechLipSyncDriver();
    driver.begin("Open harbor door slowly.", 1.0, 10.0);
    expect(driver.notifyBoundary(23, 1, 10.02)).toBe(false); // 标点 "." 拒绝
    expect(driver.notifyBoundary(0, 4, 10.05)).toBe(true); // "Open"
    let firstPeak = 0;
    for (let i = 0; i < 12; i++) firstPeak = Math.max(firstPeak, driver.sample(10.05 + i * 0.02, 0.02));
    expect(firstPeak).toBeGreaterThan(0.45);
    // 模拟后续不再发送 onboundary 事件：在后续词区间内必须无缝恢复开口
    let resumedPeak = 0;
    for (let i = 0; i < 60; i++) {
      resumedPeak = Math.max(resumedPeak, driver.sample(10.45 + i * 0.02, 0.02));
    }
    expect(resumedPeak).toBeGreaterThan(0.35);
    // 高语速短句（"Go now.", rate=2.0）仅首词触发边界，与单词对照组（"Go."）对比证明第二词 "now" 产生真实二次开口峰值
    const fastShort = new WebSpeechLipSyncDriver();
    const singleCtrl = new WebSpeechLipSyncDriver();
    fastShort.begin("Go now.", 2.0, 50.0);
    singleCtrl.begin("Go.", 2.0, 50.0);
    expect(fastShort.notifyBoundary(0, 2, 50.0)).toBe(true);
    expect(singleCtrl.notifyBoundary(0, 2, 50.0)).toBe(true);
    for (let i = 0; i < 6; i++) {
      fastShort.sample(50.0 + i * 0.02, 0.02);
      singleCtrl.sample(50.0 + i * 0.02, 0.02);
    }
    let maxLeadOverControl = 0;
    for (let t = 50.13; t <= 50.23; t += 0.015) {
      const twoWord = fastShort.sample(t, 0.015);
      const oneWord = singleCtrl.sample(t, 0.015);
      maxLeadOverControl = Math.max(maxLeadOverControl, twoWord - oneWord);
    }
    expect(maxLeadOverControl).toBeGreaterThan(0.25);

    driver.end();
    for (let i = 0; i < 40; i++) driver.sample(12.0 + i * 0.02, 0.02);
    expect(driver.sample(13.0, 0.02)).toBe(0);
  });
});
