import type { BookPath } from "./book-campaign";
import type { GalBeat } from "./galgame";
import { inferSpriteMood, type SpriteCharId } from "./sprites";
import type { BookId } from "./wordbooks";

export type GalArtStyle = "anime" | "classic";

export interface WebStoryCg {
  readonly id: string;
  readonly book: "cet6";
  readonly chapterIdx: number;
  readonly missionIdx: number;
  readonly beatHint: number;
  readonly titleZh: string;
  readonly file: string;
  readonly keywords: readonly string[];
  readonly speakers?: readonly string[];
}

export interface WebBackdrop {
  readonly file: string;
  readonly description: string;
}

export const BUNDLED_WEB_CGS: readonly WebStoryCg[] = [
  {
    id: "cg_cet6_01_station_rain",
    book: "cet6",
    chapterIdx: 0,
    missionIdx: -1,
    beatHint: 0,
    titleZh: "冻雨中的黄铜钥匙",
    file: "cg/cg_cet6_01_station_rain.webp",
    keywords: ["nanbu station", "brass key", "ticket", "freezing rain", "coat", "lining", "funeral", "platform", "南埠站", "车站", "黄铜钥匙", "车票", "冻雨", "大衣", "衬里"],
  },
  {
    id: "cg_cet6_02_tide_paper",
    book: "cet6",
    chapterIdx: 0,
    missionIdx: -1,
    beatHint: -1,
    titleZh: "潮纸与一碗白粥",
    file: "cg/cg_cet6_02_tide_paper.webp",
    keywords: ["porridge", "rice porridge", "tide paper", "lead seal", "dispatch desk", "00:43", "00:40", "clearance form", "salt water", "landline", "白粥", "潮纸", "铅封", "调度台", "撤离完成单", "盐水", "铁柜"],
    speakers: ["Su"],
  },
  {
    id: "cg_cet6_03_ferry_crossing",
    book: "cet6",
    chapterIdx: 2,
    missionIdx: 0,
    beatHint: -1,
    titleZh: "船尾旧盐秤与红灯",
    file: "cg/cg_cet6_03_ferry_crossing.webp",
    keywords: ["ferry", "stern", "salt scale", "piling", "red lamp", "gangplank", "crossing", "wharf", "boat", "渡船", "盐秤", "船尾", "护桩", "码头", "渡口", "跳板"],
    speakers: ["Wen Lu", "Qin"],
  },
  {
    id: "cg_cet6_04_gatehouse_lamp",
    book: "cet6",
    chapterIdx: 2,
    missionIdx: 1,
    beatHint: -1,
    titleZh: "发条灯下的三分钟",
    file: "cg/cg_cet6_04_gatehouse_lamp.webp",
    keywords: ["gatehouse", "wind-up lamp", "machine print", "rivet", "work notebook", "gauge", "cable trench", "sluice", "liang song", "闸房", "发条灯", "备用柜", "控制箱", "工作本", "开闸", "梁松"],
    speakers: ["Cen", "Liang Song"],
  },
  {
    id: "cg_cet6_08_school_corridor",
    book: "cet6",
    chapterIdx: 2,
    missionIdx: 2,
    beatHint: -1,
    titleZh: "走廊里晾干的练习簿",
    file: "cg/cg_cet6_08_school_corridor.webp",
    keywords: ["school", "corridor", "classroom", "register", "roll call", "exercise book", "blackboard", "an qing", "学校", "走廊", "教室", "借读", "名册", "点名", "练习簿", "安晴"],
    speakers: ["An Qing"],
  },
  {
    id: "cg_cet6_07_clinic_cup",
    book: "cet6",
    chapterIdx: 2,
    missionIdx: 3,
    beatHint: -1,
    titleZh: "第一只干净的杯子",
    file: "cg/cg_cet6_07_clinic_cup.webp",
    keywords: ["clinic", "dr. luo", "patient", "oxygen", "teacup", "clean cup", "ward", "medicine", "hospital", "observation", "admission", "诊所", "医务室", "罗医生", "病人", "氧气", "茶杯", "留观"],
    speakers: ["Luo"],
  },
  {
    id: "cg_cet6_05_cadastral_hearing",
    book: "cet6",
    chapterIdx: 3,
    missionIdx: -1,
    beatHint: -1,
    titleZh: "面向会场的地籍图",
    file: "cg/cg_cet6_05_cadastral_hearing.webp",
    keywords: ["hearing", "council", "cadastral", "clerk", "meeting minutes", "vote", "representative", "microphone", "manifest", "testimony", "听证", "议事会", "地籍图", "表决", "记录员", "证词"],
  },
  {
    id: "cg_cet6_06_salt_dawn_ending",
    book: "cet6",
    chapterIdx: 5,
    missionIdx: -1,
    beatHint: 0,
    titleZh: "盐线以北的破晓",
    file: "cg/cg_cet6_06_salt_dawn_ending.webp",
    keywords: ["dawn", "sea wall", "bay", "salt pond", "sunlight", "relocation", "new keys", "horizon", "破晓", "海堤", "海湾", "盐池", "霞光", "结局"],
  },
];

const BG_DISPATCH_RULE: readonly [RegExp, WebBackdrop] = [
  /\b(?:dispatch desk|dispatch room|dispatch cabinet|tide paper|lead seal|rice porridge|00:43|00:40|clearance form)\b|调度室|调度台|潮纸|铅封|白粥|调度铁柜/i,
  { file: "bg_cet6_dispatch_office.webp", description: "南埠站旧调度室" },
];

const BG_HARBOR_MIST_RULE: readonly [RegExp, WebBackdrop] = [
  /\b(?:harbor|harbour|piling|ferry|wharf|pier|gangplank|stern|salt scale|sea fog|harbor mist)\b|渡口|码头|护桩|渡船|船尾|海雾|渔港/i,
  { file: "bg_cet6_harbor_mist.webp", description: "晨雾渔港木桩与灯影" },
];

const BG_RULES: readonly [RegExp, WebBackdrop][] = [
  [/\b(?:nanbu station|freezing rain)\b|南埠站|冻雨/i, { file: "salt-station-rain.webp", description: "昏暗雨色中的南埠站" }],
  [/\b(?:railway|train|platform|ticket window|waiting room|station)\b|车站|站台|铁轨|列车|候车厅|售票窗/i, { file: "station.webp", description: "车站入口广场" }],
  [/\b(?:hearing|council|microphone|broadcast|recording|studio|testif\w*|panel)\b|听证|议会|话筒|广播|录音室/i, { file: "microphone-room.webp", description: "听证与录音长桌" }],
  [/\b(?:clinic|hospital|ward|doctor|nurse|medicine|bandage|oxygen)\b|医务室|诊所|医院|病房|氧气/i, { file: "clinic.webp", description: "医务室" }],
  [/\b(?:archive|library|shelf|shelves|register|ledger|catalog|reading room)\b|档案|图书馆|书架|阅览室|登记簿|账册/i, { file: "archive-shelves.webp", description: "档案阅览室书架" }],
  [/\b(?:classroom|blackboard|chalkboard|textbook|homework|exam|teacher)\b|教室|黑板|课桌|讲台/i, { file: "school-classroom.webp", description: "教室课桌与黑板" }],
  [/\b(?:atelier|art room|canvas|easel|paint|sketch)\b|美术教室|画室|画架/i, { file: "school-atelier.webp", description: "美术教室" }],
  [/\b(?:auditorium|stage|curtain|rehearsal|spotlight|theater|theatre)\b|礼堂|舞台|排练|剧场/i, { file: "auditorium.webp", description: "礼堂空舞台" }],
  [/\b(?:playground|schoolyard|campus|school gate|school bell)\b|操场|校门|校园/i, { file: "school-yard.webp", description: "教学楼前操场" }],
  [/\b(?:corridor|hallway|locker)\b|走廊|楼道/i, { file: "school-hall.webp", description: "校舍走廊" }],
  [/\b(?:storage|warehouse|basement|crate|supply room|equipment|inventory|gatehouse|sluice)\b|库房|仓库|器材室|储藏室|闸房|水闸/i, { file: "storage-room.webp", description: "器材库房与闸房" }],
  [/\b(?:salt pond|coastline|seashore|coast|shore|sea wall|salt marsh|beach|estuary)\b|盐田|盐池|海岸|海堤|沙滩/i, { file: "salt-coast-dusk.webp", description: "晚霞盐滩与海岸" }],
  [/\b(?:bridge|overpass|railing)\b|大桥|桥面|栏杆/i, { file: "bridge.webp", description: "红栏杆桥面" }],
  [/\b(?:river|stream|canal|waterway|creek)\b|河道|溪流|运河|河边/i, { file: "bell-river.webp", description: "树影河道与木桥" }],
  [/\b(?:lake|lakeside|pond|boardwalk|riverbank|waterfront|park)\b|湖边|栈道|公园|堤岸/i, { file: "lake-park.webp", description: "临水木栈道" }],
  [/\b(?:cafe|coffee|bakery|terrace|tea|mug)\b|咖啡馆|咖啡|茶馆/i, { file: "cafe-terrace.webp", description: "咖啡馆露台" }],
  [/\b(?:shop|store|market|stall|counter|merchant|textile)\b|小店|铺子|集市|商铺|商店/i, { file: "shopfront.webp", description: "街边小店" }],
  [/\b(?:meeting|office|committee|sofa|conference|councillor|mayor|lawyer)\b|会议室|办公室|委员会|律师/i, { file: "meeting-room.webp", description: "会议室" }],
  [/\b(?:downpour|puddle|umbrella|rainy street)\b|大雨|暴雨|雨巷|雨夜/i, { file: "rainy-street.webp", description: "大雨街巷" }],
];

export function inferWebContextualBackdrop(en: string, zh: string, book: BookId = "cet6"): WebBackdrop | null {
  const text = `${en} ${zh}`;
  if ((book === "cet6" || book === "cet6_full") && BG_DISPATCH_RULE[0].test(text)) {
    return BG_DISPATCH_RULE[1];
  }
  const isHarborBook = book === "cet6" || book === "cet6_full" || book === "ielts";
  for (let i = 0; i < BG_RULES.length; i++) {
    if (i === 2 && isHarborBook && BG_HARBOR_MIST_RULE[0].test(text)) {
      return BG_HARBOR_MIST_RULE[1];
    }
    const [rx, bg] = BG_RULES[i]!;
    if (rx.test(text)) return bg;
  }
  return null;
}

const SPEAKER_ANIME_ROLE: Readonly<Record<string, string>> = {
  母亲: "elder_woman",
  妈妈: "elder_woman",
  Grandma: "elder_woman",
  Su: "elder_woman",
  "Auntie Su": "elder_woman",
  Esther: "elder_woman",
  Fang: "elder_woman",
  Ma: "elder_woman",
  Ruth: "gentle_woman",
  Min: "gentle_woman",
  Ada: "gentle_woman",
  Elena: "gentle_woman",
  Qiao: "gentle_woman",
  Yun: "gentle_woman",
  Inez: "gentle_woman",
  Celia: "gentle_woman",
  Rose: "gentle_woman",
  "An Qing": "gentle_woman",
  Lena: "lena",
  Ning: "lena",
  Mei: "young_woman",
  Jia: "young_woman",
  Lian: "young_woman",
  Nia: "young_woman",
  Huan: "young_woman",
  Lan: "young_woman",
  Teresa: "young_woman",
  Mina: "young_woman",
  June: "young_woman",
  Nessa: "young_woman",
  Bo: "youth_boy",
  Ben: "youth_boy",
  Jian: "youth_boy",
  Noah: "youth_boy",
  Jun: "youth_boy",
  Rui: "youth_boy",
  An: "youth_boy",
  Lin: "youth_boy",
  Fan: "youth_boy",
  Ke: "youth_boy",
  Sal: "youth_boy",
  Eli: "youth_boy",
  Omar: "youth_boy",
  Dev: "youth_boy",
  Mel: "senior_man",
  Wen: "senior_man",
  "Wen Lu": "senior_man",
  Cen: "senior_man",
  Qian: "senior_man",
  Qin: "senior_man",
  Liang: "senior_man",
  "Liang Song": "senior_man",
  Ren: "senior_man",
  Du: "senior_man",
  Pavel: "senior_man",
  Abe: "doctor_man",
  Luo: "doctor_man",
  Li: "doctor_man",
  Wei: "doctor_man",
  Jo: "doctor_man",
  Martin: "doctor_man",
};

const CAST_ANIME_ROLE: Readonly<Record<SpriteCharId, string>> = {
  lena: "lena",
  minako: "elder_woman",
  codel: "gentle_woman",
  ayano: "young_woman",
  manager: "senior_man",
  mustafa: "doctor_man",
  sora: "youth_boy",
  ken: "youth_boy",
};

/**
 * Web 端可组合二次元立绘（Layer 2）：
 * - 事件 CG 演出时返回 null，避免叠人；
 * - 纯环境旁白（无明确说话人）返回 null，让场景氛围自然呼吸；
 * - 其余对话或角色出场按词书 + 角色原型 + 情绪组合对应透明二次元立绘。
 */
export function resolveWebAnimeSprite(
  book: BookId,
  beat: GalBeat,
  hasEventCg: boolean,
  cast: "auto" | SpriteCharId = "auto",
): string | null {
  if (hasEventCg) return null;
  let role: string;
  if (cast !== "auto") {
    role = CAST_ANIME_ROLE[cast] ?? "lena";
  } else if (beat.speakerName && Object.hasOwn(SPEAKER_ANIME_ROLE, beat.speakerName)) {
    role = SPEAKER_ANIME_ROLE[beat.speakerName]!;
  } else if (beat.speakerName) {
    role = "lena";
  } else if (beat.speaker === "dialogue") {
    role = "lena";
  } else {
    return null;
  }

  const mood = inferSpriteMood(beat.en, beat.zh);
  const normBook = book === "cet6_full" ? "cet6" : book;
  switch (role) {
    case "elder_woman":
      return mood === "smile" || mood === "smile-blush" || mood === "blush"
        ? "anime_sprites/elder_woman_warm.webp"
        : "anime_sprites/elder_woman_serious.webp";
    case "gentle_woman":
      return mood === "smile" || mood === "smile-blush"
        ? "anime_sprites/gentle_woman_smile.webp"
        : "anime_sprites/gentle_woman_calm.webp";
    case "young_woman":
      return "anime_sprites/young_woman_bright.webp";
    case "senior_man":
      return "anime_sprites/senior_man_steady.webp";
    case "doctor_man":
      return "anime_sprites/doctor_man_calm.webp";
    case "youth_boy":
      return mood === "angry" || mood === "sad" || mood === "think"
        ? "anime_sprites/youth_boy_serious.webp"
        : "anime_sprites/youth_boy_bright.webp";
    default:
      if (normBook === "zk" || normBook === "gk") {
        return mood === "think" || mood === "sad" || mood === "angry"
          ? "anime_sprites/lena_school_think.webp"
          : "anime_sprites/lena_school_smile.webp";
      }
      if (normBook === "cet4" || normBook === "ielts" || normBook === "toefl") {
        if (mood === "think") return "anime_sprites/lena_winter_think.webp";
        if (mood === "smile" || mood === "smile-blush") return "anime_sprites/lena_school_smile.webp";
        return "anime_sprites/lena_casual_calm.webp";
      }
      if (mood === "smile" || mood === "smile-blush" || mood === "blush") return "anime_sprites/lena_winter_smile.webp";
      if (mood === "sad" || mood === "angry") return "anime_sprites/lena_winter_sad.webp";
      if (mood === "think" || mood === "surprise") return "anime_sprites/lena_winter_think.webp";
      return "anime_sprites/lena_winter_neutral.webp";
  }
}

function escapeRe(s: string): string {
  return s.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
}

function compileKw(kw: string): RegExp | string | null {
  const clean = kw.trim().toLowerCase();
  if (!clean) return null;
  if (/^[\x00-\x7f]+$/.test(clean)) {
    if (!clean.includes(" ") && !clean.includes("-")) {
      if (clean.length < 3) return null;
      if (clean.length >= 4 && clean.endsWith("y") && !"aeiou".includes(clean[clean.length - 2]!)) {
        return new RegExp(`\\b${escapeRe(clean.slice(0, -1))}(?:y|ies|ied|ying)\\b`);
      }
      if (clean.length >= 4 && clean.endsWith("e") && !clean.endsWith("ee")) {
        return new RegExp(`\\b${escapeRe(clean.slice(0, -1))}(?:e|es|ed|ing)\\b`);
      }
      return new RegExp(`\\b${escapeRe(clean)}(?:s|es|ed|ing)?\\b`);
    }
    const parts = clean.split(/[\s-]+/).filter(Boolean);
    const expr = parts.map((p, idx) => (idx === parts.length - 1 ? `${escapeRe(p)}(?:s|es)?` : escapeRe(p))).join("[\\s-]+");
    return new RegExp(`\\b${expr}\\b`);
  }
  return clean.length >= 2 ? clean : null;
}

function countHits(compiled: readonly (RegExp | string)[], textLower: string): number {
  let n = 0;
  for (const item of compiled) {
    if (typeof item === "string") {
      if (textLower.includes(item)) n++;
    } else if (item.test(textLower)) {
      n++;
    }
  }
  return n;
}

export interface PlannedWebBeatArt {
  readonly backdrop: WebBackdrop;
  readonly cg: WebStoryCg | null;
}

/**
 * 为整章每一拍规划因果语义场景底图与事件 CG（严格同章隔离 + 向后因果窗口，绝不提前偷看同段未读后文剧透）。
 */
export function planWebChapterArt(
  book: BookId,
  path: BookPath,
  beats: readonly GalBeat[],
  defaultBackdrop: WebBackdrop,
): readonly PlannedWebBeatArt[] {
  if (!beats.length) return [];
  const normBook = book === "cet6_full" ? "cet6" : book;
  const chapterIdx = path.length;
  const missionIdx = path.length >= 2 ? path[1]! : -1;

  const chapterCgs = normBook === "cet6"
    ? BUNDLED_WEB_CGS
        .filter((cg) => cg.chapterIdx === chapterIdx && (cg.missionIdx === -1 || (chapterIdx >= 2 && cg.missionIdx === missionIdx)))
        .map((cg) => ({
          cg,
          compiled: cg.keywords.map(compileKw).filter((x): x is RegExp | string => x !== null),
          speakersLower: new Set((cg.speakers ?? []).map((s) => s.toLowerCase())),
        }))
    : [];

  const beatZeroAllowsHint = chapterIdx === 0 || chapterIdx === 1 || chapterIdx === 3 || chapterIdx === 5;
  const out: PlannedWebBeatArt[] = [];
  let currentBg = defaultBackdrop;
  let currentCg: WebStoryCg | null = null;
  let lastPara = -1;
  let seenParaLower = "";

  for (let i = 0; i < beats.length; i++) {
    const b = beats[i]!;
    const samePara = b.paragraphIndex === lastPara;
    if (!samePara) seenParaLower = "";
    const sentBg = inferWebContextualBackdrop(b.en, b.zh, book);
    if (sentBg) currentBg = sentBg;

    const bLower = `${b.en} ${b.zh}`.toLowerCase();
    seenParaLower = seenParaLower ? `${seenParaLower} ${bLower}` : bLower;
    const spkLower = b.speakerName?.trim().toLowerCase() ?? "";

    let bestCg: WebStoryCg | null = null;
    let bestScore = -1;
    let bestDirect = 0;

    for (const item of chapterCgs) {
      const bh = countHits(item.compiled, bLower);
      const sh = samePara ? countHits(item.compiled, seenParaLower) : bh;
      const isB0 = i === 0 && beatZeroAllowsHint && item.cg.beatHint === 0 && item.cg.missionIdx === -1;
      const continuing = samePara && currentCg !== null && currentCg.id === item.cg.id && sh > 0;
      // 事件 CG 首次触发必须依赖当前句或已读前文延续，绝不偷看同段未读后文
      if (bh === 0 && !continuing && !isB0) continue;
      let sc = 16;
      if (isB0) sc += 48;
      if (bh > 0) sc += Math.min(60, 26 + (bh - 1) * 12);
      if (sh > bh) sc += Math.min(20, 10 + (sh - bh - 1) * 5);
      if (spkLower && item.speakersLower.has(spkLower)) sc += 10;
      if (currentCg && currentCg.id === item.cg.id && samePara) sc += 16;
      if (sc > bestScore) {
        bestScore = sc;
        bestCg = item.cg;
        bestDirect = bh;
      }
    }

    if (bestCg) {
      if (currentCg && samePara && currentCg.id !== bestCg.id && bestDirect < 2) {
        // 同段保持稳定，除非新 CG 句内直接命中 >= 2 个强词
      } else {
        currentCg = bestCg;
      }
    } else if (!samePara) {
      currentCg = null;
    }

    lastPara = b.paragraphIndex;
    out.push({ backdrop: currentBg, cg: currentCg });
  }
  return out;
}
