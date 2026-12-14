import type { BookPath } from "./book-campaign";
import { semanticZhOf, type GalBeat } from "./galgame";
import { inferSpriteMood, type SpriteCharId } from "./sprites";
import type { BookId } from "./wordbooks";

export type GalArtStyle = "anime" | "classic" | "live2d";

export function nextGalArtStyle(current: GalArtStyle): GalArtStyle {
  if (current === "classic") return "anime";
  if (current === "anime") return "live2d";
  return "classic";
}

export function galArtStyleShortLabel(style: GalArtStyle): string {
  if (style === "live2d") return "Live2D";
  if (style === "anime") return "二次元";
  return "漫画式";
}

export function galArtStyleDisplayName(style: GalArtStyle): string {
  if (style === "live2d") return "Live2D Pro 版";
  if (style === "anime") return "二次元升级版";
  return "兜底漫画版";
}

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
    beatHint: -1,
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
    beatHint: -1,
    titleZh: "盐线以北的破晓",
    file: "cg/cg_cet6_06_salt_dawn_ending.webp",
    keywords: ["dawn", "sea wall", "bay", "salt pond", "sunlight", "relocation", "new keys", "horizon", "破晓", "海堤", "海湾", "盐池", "霞光", "结局"],
  },
];

// ── 三层 VN 场景状态机：成对引号剥离（支持引语内所有格/缩写撇号 Wen’s / Don't 及复数所有格 students’ 不提前闭合，且不误删旁白撇号）──
const STRIP_EN_QUOTES = /"[^"]*"|“[^”]*”|(?<![A-Za-z0-9])‘(?:[^’]|’(?=[A-Za-z])|(?<=[A-Za-z]s)’(?=\s+[a-z]))*’(?![A-Za-z0-9])|(?<![A-Za-z0-9])'(?:[^']|'(?=[A-Za-z])|(?<=[A-Za-z]s)'(?=\s+[a-z]))*'(?![A-Za-z0-9])/g;
const STRIP_ZH_QUOTES = /“[^”]*”|‘[^’]*’|「[^」]*」|『[^』]*』|"[^"]*"/g;

// 回忆 / 计划时态盾（收紧 used to 排除被动 is/was used to；收紧中文曾排除姓氏；无条件拦截背景与首次 CG/全局场景）
const NON_PRESENT_RE = /\b(?:years? ago|months? ago|weeks? ago|days? ago|long ago|back then|would have|remembered|recalled|memory of|memories of|flashback|had once|once worked|once lived|once stood|tomorrow|next week|next month|next morning|plans? to|planned to|planning to|going to visit|will (?:go to|visit|enter|meet at|head to)|would go to|hoped to|intended to|promised to|supposed to)\b|(?<!\bis\s)(?<!\bare\s)(?<!\bwas\s)(?<!\bwere\s)(?<!\bbe\s)(?<!\bbeen\s)(?<!\bbeing\s)\bused to\b|(?:[一二三四五六七八九十两\d]+年前|七年前|当年|从前|曾经|曾去|曾到|曾在|记得|想起|回忆|明天|明日|次日|打算去|计划去|准备去|要去|将去|改天)/i;

// 现时抵达 / 空间在场强锚点（排除静态介词 inside the 等；用于判定强切换与锚点后最近地点优先）
const ARRIVAL_ANCHOR_RE = /\b(?:stepped into|stepped onto|stepped out onto|walked into|walked onto|walked through|entered|arrived at|arrived in|reached|stood in|stood at|stood on|stood beside|stood outside|sat in|sat at|sat on|sat beside|pushed open|opened the door to|returned to|came into|went into|headed into|crossed into|moved into)\b|走进|步入|踏入|踏上|来到|到达|抵达|推开门|推开|站在|站到|坐在|坐到|坐进|回到|进了|进入|跨进|穿过|停在|守在|身处/i;

// 词书强锚定地点词（收紧 hearing 避免误伤 "Hearing a noise"）
const STRONG_ANCHOR_RE = /\b(?:nanbu station|dispatch desk|dispatch room|dispatch cabinet|gatehouse|(?:public|council|committee|formal|open) hearing|hearing (?:room|hall|chamber)|the hearing|listening booth|broadcast studio|recording studio|train station|railway station)\b|南埠站|调度室|调度台|闸房|听证会|听证|录音室|播音间/i;

export function isNonPresentNarration(narrEn: string, narrZh: string): boolean {
  const combined = `${narrEn} ${narrZh}`.trim();
  return combined.length > 0 && NON_PRESENT_RE.test(combined);
}

export function stripNarrationQuotes(en: string, zh: string): { en: string; zh: string } {
  return {
    en: en.replace(STRIP_EN_QUOTES, " "),
    zh: zh.replace(STRIP_ZH_QUOTES, " "),
  };
}

// ── 统一底图常量（与 Android GalgameEngine.kt 对齐）──
const BG_DISPATCH_OFFICE: WebBackdrop = { file: "bg_cet6_dispatch_office.webp", description: "南埠站旧调度室" };
const BG_HARBOR_MIST: WebBackdrop = { file: "bg_cet6_harbor_mist.webp", description: "晨雾渔港木桩与灯影" };
const BG_RAINY_STATION: WebBackdrop = { file: "salt-station-rain.webp", description: "昏暗雨色中的南埠站" };
const BG_STATION: WebBackdrop = { file: "station.webp", description: "车站入口广场" };
const BG_MICROPHONES: WebBackdrop = { file: "microphone-room.webp", description: "听证与录音长桌" };
const BG_CLINIC: WebBackdrop = { file: "clinic.webp", description: "医务室" };
const BG_SHELVES: WebBackdrop = { file: "archive-shelves.webp", description: "档案阅览室书架" };
const BG_CLASSROOM: WebBackdrop = { file: "school-classroom.webp", description: "教室课桌与黑板" };
const BG_ART_ROOM: WebBackdrop = { file: "school-atelier.webp", description: "美术教室" };
const BG_STAGE: WebBackdrop = { file: "auditorium.webp", description: "礼堂空舞台" };
const BG_SCHOOL_YARD: WebBackdrop = { file: "school-yard.webp", description: "教学楼前操场" };
const BG_SCHOOL_HALL: WebBackdrop = { file: "school-hall.webp", description: "校舍走廊" };
const BG_STORAGE: WebBackdrop = { file: "storage-room.webp", description: "器材库房与闸房" };
const BG_HOME_KITCHEN: WebBackdrop = { file: "bg_home_kitchen_warm.webp", description: "温馨室内餐桌" };
const BG_SHIP: WebBackdrop = { file: "ship-corridor.webp", description: "船舱走道" };
const BG_DECK: WebBackdrop = { file: "ship-sunset.webp", description: "落日船舷与港口" };
const BG_COAST: WebBackdrop = { file: "salt-coast-dusk.webp", description: "晚霞盐滩与海岸" };
const BG_BRIDGE: WebBackdrop = { file: "bridge.webp", description: "红栏杆桥面" };
const BG_RIVER: WebBackdrop = { file: "bell-river.webp", description: "树影河道与木桥" };
const BG_BANK: WebBackdrop = { file: "lake-park.webp", description: "临水木栈道" };
const BG_CAFE: WebBackdrop = { file: "cafe-terrace.webp", description: "咖啡馆露台" };
const BG_SHOPS: WebBackdrop = { file: "shopping-street.webp", description: "沿街商铺步道" };
const BG_STOREFRONT: WebBackdrop = { file: "shopfront.webp", description: "街边小店" };
const BG_MEETING: WebBackdrop = { file: "meeting-room.webp", description: "会议室" };
const BG_HIGH_ROAD: WebBackdrop = { file: "salt-upper-road.webp", description: "阴天围墙长街" };
const BG_SIDE_STREET: WebBackdrop = { file: "riverside-road.webp", description: "河畔住宅弯道" };
const BG_RAIN_STREET: WebBackdrop = { file: "rainy-street.webp", description: "大雨街巷" };

// ── 精致二次元模式专用：25 张经典底图 -> 纯无人物 2D 二次元底图映射（与 Android GalgameEngine.kt 100% 同步）──
export const ANIME_BACKDROP_MAP: Readonly<Record<string, string>> = {
  "moon-school.webp": "anime_bgs/moon-school.webp",
  "school-hall.webp": "anime_bgs/school-hall.webp",
  "school-yard.webp": "anime_bgs/school-yard.webp",
  "school-classroom.webp": "anime_bgs/school-classroom.webp",
  "school-atelier.webp": "anime_bgs/school-atelier.webp",
  "auditorium.webp": "anime_bgs/auditorium.webp",
  "storage-room.webp": "anime_bgs/storage-room.webp",
  "archive-shelves.webp": "anime_bgs/archive-shelves.webp",
  "meeting-room.webp": "anime_bgs/meeting-room.webp",
  "microphone-room.webp": "anime_bgs/microphone-room.webp",
  "clinic.webp": "anime_bgs/clinic.webp",
  "station.webp": "anime_bgs/station.webp",
  "salt-station-rain.webp": "anime_bgs/salt-station-rain.webp",
  "salt-upper-road.webp": "anime_bgs/salt-upper-road.webp",
  "riverside-road.webp": "anime_bgs/riverside-road.webp",
  "shopping-street.webp": "anime_bgs/shopping-street.webp",
  "shopfront.webp": "anime_bgs/shopfront.webp",
  "cafe-terrace.webp": "anime_bgs/cafe-terrace.webp",
  "rainy-street.webp": "anime_bgs/rainy-street.webp",
  "bell-river.webp": "anime_bgs/bell-river.webp",
  "bridge.webp": "anime_bgs/bridge.webp",
  "lake-park.webp": "anime_bgs/lake-park.webp",
  "ship-corridor.webp": "anime_bgs/ship-corridor.webp",
  "ship-sunset.webp": "anime_bgs/ship-sunset.webp",
  "salt-coast-dusk.webp": "anime_bgs/salt-coast-dusk.webp",
};

export function animeBackdropFor(file: string): string {
  return Object.hasOwn(ANIME_BACKDROP_MAP, file) ? ANIME_BACKDROP_MAP[file]! : file;
}

export const MAX_CLIMAX_CGS_PER_CHAPTER = 2;
export const CLIMAX_CG_MIN_GAP = 18;
export const MAX_CLIMAX_CG_HOLD_BEATS = 3;

// ── 全面去噪后的地点规则 + 补齐高频遗漏地点（双端 100% 同步）──
const BG_DISPATCH_RE = /\b(?:dispatch desk|dispatch room|dispatch cabinet|tide paper|lead seal|rice porridge|00:43|00:40|clearance form)\b|调度室|调度台|潮纸|铅封|白粥|调度铁柜/gi;
const BG_NANBU_RAIN_RE = /\b(?:nanbu station|freezing rain)\b|南埠站|冻雨/gi;
const BG_STATION_RE = /\b(?:(?:train|railway|nanbu|central|underground) station|(?:train|station|railway) platform|railway|train|ticket window|waiting room)\b|南埠站|火车站|车站|站台|铁轨|列车|候车厅|售票窗/gi;
const BG_RAIN_WET_RE = /\b(?:rain|storm|freezing|wet|umbrella|drip|downpour)\b|雨|冻雨|暴雨/i;
const BG_HARBOR_MIST_RE = /\b(?:harbor|harbour|piling|ferry|wharf|pier|gangplank|stern|salt scale|sea fog|harbor mist)\b|渡口|码头|护桩|渡船|船尾|海雾|渔港/gi;
const BG_HEARING_RE = /\b(?:(?:public|council|committee|formal|open) hearing|hearing (?:room|hall|chamber)|the hearing|council (?:chamber|hall|hearing)|microphone|broadcast (?:studio|booth|room)|recording (?:studio|room|booth)|listening (?:room|booth)|sound booth|radio (?:studio|booth|room)|testif\w*)\b|听证|议会大厅|话筒|广播室|广播站|播音间|试听间|试听台|录音室/gi;
const BG_CLINIC_RE = /\b(?:clinic|hospital|ward|medicine|bandage|oxygen|infirmary)\b|医务室|诊所|医院|病房|氧气/gi;
const BG_ARCHIVE_RE = /\b(?:archive|library|shelf|shelves|ledger|(?:library|card|archive) catalog|reading room|bookshelf|bookshelves)\b|档案|图书馆|书架|阅览室|账册/gi;
const BG_ATELIER_RE = /\b(?:atelier|art room|art studio|canvas|easel)\b|美术教室|画室|画架/gi;
const BG_CLASSROOM_RE = /\b(?:classroom|blackboard|chalkboard|lecture hall|homeroom)\b|教室|黑板|课桌|讲台/gi;
const BG_STAGE_RE = /\b(?:on stage|auditorium stage|backstage|stage curtain|auditorium|rehearsal|spotlight|theater|theatre)\b|舞台|礼堂|剧场/gi;
const BG_YARD_RE = /\b(?:playground|schoolyard|campus|school gate|school bell)\b|操场|校门|校园/gi;
const BG_CORRIDOR_RE = /\b(?:corridor|hallway|locker)\b|走廊|楼道/gi;
const BG_STORAGE_RE = /\b(?:storage|warehouse|basement|crate|supply room|gatehouse|sluice|garage|repair shop|auto shop|workshop|factory|textile mill|foundry)\b|库房|仓库|器材室|储藏室|闸房|水闸|修车铺|车库|修理间|工坊|工厂|车间|磨坊/gi;
const BG_HOME_KITCHEN_RE = /\b(?:kitchen|stove|breakfast table|dining table|bedroom|living room|apartment|dormitory)\b|厨房|灶台|餐桌|早餐桌|卧室|客厅|公寓|宿舍/gi;
const BG_SHIP_RE = /\b(?:cabin|cargo|deck|vessel|sailor|ship)\b|船舱|港口|船舷/gi;
const BG_SHIP_IN_RE = /\b(?:corridor|cabin|inside|door|hall)\b|船舱|走道/i;
const BG_COAST_RE = /\b(?:salt pond|coastline|seashore|coast|shore|sea wall|salt marsh|beach|estuary)\b|盐田|盐池|海岸|海堤|沙滩/gi;
const BG_BRIDGE_RE = /\b(?:bridge|overpass|footbridge)\b|大桥|桥面|天桥/gi;
const BG_RIVER_RE = /\b(?:river|canal|waterway|creek)\b|河道|溪流|运河|河边/gi;
const BG_BANK_RE = /\b(?:lake|lakeside|pond|boardwalk|riverbank|waterfront)\b|湖边|栈道|堤岸/gi;
const BG_COURTYARD_RE = /\b(?:courtyard|plaza|town square)\b|院子|庭院|广场/gi;
const BG_CAFE_RE = /\b(?:tea house|tea shop|cafe|coffee shop|bakery)\b|咖啡馆|茶馆/gi;
const BG_SPECIALTY_SHOP_RE = /\b(?:laundromat|laundry|tailor|grocery|dairy|butcher|pharmacy|bookshop|bookstore|post office|noodle stall)\b|洗衣店|裁缝铺|杂货店|肉铺|药店|书店|邮局|面摊/gi;
const BG_SHOP_RE = /\b(?:shop|market|(?:market|food|noodle|street) stall|merchant|textile)\b|小店|铺子|集市|商铺|商店/gi;
const BG_SHOP_STREET_RE = /\b(?:street|alley|lane|arcade)\b|商业街|街道/i;
const BG_MEETING_RE = /\b(?:meeting room|conference|committee|(?:meeting|council|committee|director'?s|planning) office|exhibition hall|gallery|museum|town hall|city hall)\b|会议室|办公室|委员会|展厅|美术馆|博物馆|市政厅/gi;
const BG_BUS_RE = /\b(?:bus stop|bus shelter|coach|minibus|shuttle bus|city bus)\b|大巴|公交车|公交站|候车亭/gi;
const BG_ALLEY_RE = /\b(?:alley|alleyway|side street|sidewalk|pavement|doorway|porch|crosswalk|intersection)\b|巷子|窄巷|小巷|门洞|门廊|人行道|街角/gi;
const BG_RAIN_STREET_RE = /\b(?:downpour|puddle|umbrella|rainy street)\b|大雨|暴雨|雨巷|雨夜/gi;

function testGlobal(rx: RegExp, text: string): boolean {
  rx.lastIndex = 0;
  return rx.test(text);
}

function collectRuleDistinctHits(rx: RegExp, text: string): number {
  if (!text) return 0;
  const spans: Array<[number, number]> = [];
  const terms = new Set<string>();
  rx.lastIndex = 0;
  for (const m of text.matchAll(rx)) {
    const start = m.index ?? -1;
    if (start < 0) continue;
    const end = start + m[0].length;
    if (spans.some(([s, e]) => s < end && start < e)) continue;
    const tok = m[0].trim().toLowerCase();
    if (!tok || terms.has(tok)) continue;
    spans.push([start, end]);
    terms.add(tok);
  }
  return terms.size;
}

function earliestMatchAfter(rx: RegExp, text: string, anchorStart: number, anchorEnd: number): number {
  if (!text || anchorStart < 0) return Number.POSITIVE_INFINITY;
  rx.lastIndex = 0;
  for (const m of text.matchAll(rx)) {
    const start = m.index ?? -1;
    if (start >= anchorStart) {
      return Math.max(0, start - anchorEnd);
    }
  }
  return Number.POSITIVE_INFINITY;
}

interface DetectedBackdrop {
  readonly backdrop: WebBackdrop;
  readonly strong: boolean;
}

function detectWebContextualBackdrop(en: string, zh: string, book: BookId = "cet6"): DetectedBackdrop | null {
  const stripped = stripNarrationQuotes(en, zh);
  const narrEn = stripped.en.trim();
  const narrZh = stripped.zh.trim();
  const narrText = `${narrEn} ${narrZh}`.trim();
  if (!narrText) return null;

  // 回忆 / 计划时态盾：无条件禁止切背景，不允许抵达动词击穿
  if (isNonPresentNarration(narrEn, narrZh)) {
    return null;
  }

  const isCet6 = book === "cet6" || book === "cet6_full";
  const isHarborBook = isCet6 || book === "ielts";
  const isCampusBook = book === "zk" || book === "gk";

  const enAnchor = ARRIVAL_ANCHOR_RE.exec(narrEn);
  const zhAnchor = ARRIVAL_ANCHOR_RE.exec(narrZh);
  const hasArrival = enAnchor !== null || zhAnchor !== null;
  const enAStart = enAnchor?.index ?? -1;
  const enAEnd = enAnchor ? enAnchor.index + enAnchor[0].length : -1;
  const zhAStart = zhAnchor?.index ?? -1;
  const zhAEnd = zhAnchor ? zhAnchor.index + zhAnchor[0].length : -1;

  // 规则表顺序：BG_ATELIER_RE 优先于 BG_CLASSROOM_RE（美术教室优先于教室），council office 归入 MEETING
  const rules: Array<readonly [RegExp, () => WebBackdrop]> = [];
  if (isCet6) rules.push([BG_DISPATCH_RE, () => BG_DISPATCH_OFFICE]);
  rules.push([BG_NANBU_RAIN_RE, () => BG_RAINY_STATION]);
  rules.push([BG_STATION_RE, () => (BG_RAIN_WET_RE.test(narrText) ? BG_RAINY_STATION : BG_STATION)]);
  if (isHarborBook) rules.push([BG_HARBOR_MIST_RE, () => BG_HARBOR_MIST]);
  rules.push([BG_HEARING_RE, () => BG_MICROPHONES]);
  rules.push([BG_CLINIC_RE, () => BG_CLINIC]);
  rules.push([BG_ARCHIVE_RE, () => BG_SHELVES]);
  rules.push([BG_ATELIER_RE, () => BG_ART_ROOM]);
  rules.push([BG_CLASSROOM_RE, () => BG_CLASSROOM]);
  rules.push([BG_STAGE_RE, () => BG_STAGE]);
  rules.push([BG_YARD_RE, () => BG_SCHOOL_YARD]);
  rules.push([BG_CORRIDOR_RE, () => BG_SCHOOL_HALL]);
  rules.push([BG_STORAGE_RE, () => BG_STORAGE]);
  rules.push([BG_HOME_KITCHEN_RE, () => BG_HOME_KITCHEN]);
  rules.push([BG_SHIP_RE, () => (BG_SHIP_IN_RE.test(narrText) ? BG_SHIP : BG_DECK)]);
  rules.push([BG_COAST_RE, () => BG_COAST]);
  rules.push([BG_BRIDGE_RE, () => BG_BRIDGE]);
  rules.push([BG_RIVER_RE, () => BG_RIVER]);
  rules.push([BG_BANK_RE, () => BG_BANK]);
  rules.push([BG_COURTYARD_RE, () => (isCampusBook ? BG_SCHOOL_YARD : BG_BANK)]);
  rules.push([BG_CAFE_RE, () => BG_CAFE]);
  rules.push([BG_SPECIALTY_SHOP_RE, () => BG_STOREFRONT]);
  rules.push([BG_SHOP_RE, () => (BG_SHOP_STREET_RE.test(narrText) ? BG_SHOPS : BG_STOREFRONT)]);
  rules.push([BG_MEETING_RE, () => BG_MEETING]);
  rules.push([BG_BUS_RE, () => BG_HIGH_ROAD]);
  rules.push([BG_ALLEY_RE, () => (BG_RAIN_WET_RE.test(narrText) ? BG_RAIN_STREET : (isCet6 ? BG_HIGH_ROAD : BG_SIDE_STREET))]);
  rules.push([BG_RAIN_STREET_RE, () => BG_RAIN_STREET]);

  let backdrop: WebBackdrop | null = null;
  let matchedRule: RegExp | null = null;

  // 若命中抵达锚点，优先选择紧跟在抵达动词之后、距锚点最近的地点词（避免 "entered the kitchen after leaving the train station" 误选车站）
  if (hasArrival) {
    let bestDist = Number.POSITIVE_INFINITY;
    for (const [rx, resolveBg] of rules) {
      const d = Math.min(
        earliestMatchAfter(rx, narrEn, enAStart, enAEnd),
        earliestMatchAfter(rx, narrZh, zhAStart, zhAEnd),
      );
      if (d < bestDist) {
        bestDist = d;
        matchedRule = rx;
        backdrop = resolveBg();
      }
    }
  }

  if (!backdrop || !matchedRule) {
    for (const [rx, resolveBg] of rules) {
      if (testGlobal(rx, narrText)) {
        matchedRule = rx;
        backdrop = resolveBg();
        break;
      }
    }
  }

  if (!backdrop || !matchedRule) return null;

  // 按单语言独立统计目标场景词数取 max，避免中英互译同一词翻倍破坏 2-Hit 滞回锁
  const distinctHits = Math.max(
    collectRuleDistinctHits(matchedRule, narrEn),
    collectRuleDistinctHits(matchedRule, narrZh),
  );
  const strong = hasArrival || STRONG_ANCHOR_RE.test(narrText) || distinctHits >= 2;
  return { backdrop, strong };
}

export function inferWebContextualBackdrop(en: string, zh: string, book: BookId = "cet6"): WebBackdrop | null {
  return detectWebContextualBackdrop(en, zh, book)?.backdrop ?? null;
}

/** 共通扩张段（Ch3 / Ch5）独立起手场景底图，避免共通段起手借用支线室内图（双端 100% 一致）。 */
export function commonOpeningBackdrop(book: BookId, chapterIdx: number): WebBackdrop | null {
  const normBook = book === "cet6_full" ? "cet6" : book;
  if (chapterIdx === 2) {
    switch (normBook) {
      case "cet6": return BG_HIGH_ROAD;
      case "zk": return BG_STAGE;
      case "gk": return BG_STORAGE;
      case "cet4": return BG_RAIN_STREET;
      case "ielts": return BG_BANK;
      case "toefl": return BG_SHELVES;
    }
  }
  if (chapterIdx === 4) {
    switch (normBook) {
      case "cet6": return BG_RAINY_STATION;
      case "zk": return BG_STAGE;
      case "gk": return BG_STORAGE;
      case "cet4": return BG_MICROPHONES;
      case "ielts": return BG_HARBOR_MIST;
      case "toefl": return BG_MEETING;
    }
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
 * - 高潮全幅事件 CG 演出时返回 null，绝不叠人；
 * - 明确登场角色按原型切换对应透明立绘，主角视角旁白默认由 Lena 伴读立绘出场（情绪仅读 semanticZh）。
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
  } else {
    role = "lena";
  }

  const mood = inferSpriteMood(beat.en, semanticZhOf(beat));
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

interface CompiledKeywords {
  readonly ascii: readonly RegExp[];
  readonly cjk: readonly string[];
}

function compileKeywordBuckets(keywords: readonly string[]): CompiledKeywords {
  const ascii: RegExp[] = [];
  const cjk: string[] = [];
  const seen = new Set<string>();
  for (const kw of keywords) {
    const clean = kw.trim().toLowerCase();
    if (!clean || seen.has(clean)) continue;
    seen.add(clean);
    const compiled = compileKw(clean);
    if (!compiled) continue;
    if (typeof compiled === "string") cjk.push(compiled);
    else ascii.push(compiled);
  }
  return { ascii, cjk };
}

function countNonOverlappingAscii(regexes: readonly RegExp[], textLower: string): number {
  if (!textLower || !regexes.length) return 0;
  const spans: Array<[number, number]> = [];
  for (const rx of regexes) {
    const m = rx.exec(textLower);
    if (!m || m.index === undefined) continue;
    const start = m.index;
    const end = start + m[0].length;
    if (!spans.some(([s, e]) => s < end && start < e)) {
      spans.push([start, end]);
    }
  }
  return spans.length;
}

function countNonOverlappingCjk(keywords: readonly string[], textLower: string): number {
  if (!textLower || !keywords.length) return 0;
  const spans: Array<[number, number]> = [];
  for (const sub of keywords) {
    const start = textLower.indexOf(sub);
    if (start < 0) continue;
    const end = start + sub.length;
    if (!spans.some(([s, e]) => s < end && start < e)) {
      spans.push([start, end]);
    }
  }
  return spans.length;
}

function countMaxLanguageHits(compiled: CompiledKeywords, textLower: string): number {
  if (!textLower) return 0;
  return Math.max(
    countNonOverlappingAscii(compiled.ascii, textLower),
    countNonOverlappingCjk(compiled.cjk, textLower),
  );
}

export interface PlannedWebBeatArt {
  readonly backdrop: WebBackdrop;
  readonly cg: WebStoryCg | null;
}

/**
 * 为整章每一拍规划三层 VN 场景状态机底图与事件 CG：
 * - 全管线仅使用 semanticZh（zhIsParagraph 为真时隔离整段译文防串场）；
 * - 引号剥离 + 回忆/计划时态盾 + 强/弱 2-Hit 滞回锁 + 防乒乓；
 * - 共通段独立起手图、支线 CG 硬隔离与共通→支线跃迁强制重置；
 * - 事件 CG 引语降权与严格同章因果向后窗口。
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
          compiled: compileKeywordBuckets(cg.keywords),
          speakersLower: new Set((cg.speakers ?? []).map((s) => s.toLowerCase())),
        }))
    : [];

  const minClimaxBeat = beats.length >= 6 ? 2 : 1;
  const commonOpening = commonOpeningBackdrop(book, chapterIdx);
  const out: PlannedWebBeatArt[] = [];

  let currentBg: WebBackdrop = beats[0]!.isCommon && commonOpening ? commonOpening : defaultBackdrop;
  let prevBg: WebBackdrop | null = null;
  let lastSwitch = -99;
  let lastSwitchPara = -1;
  let pendingBg: WebBackdrop | null = null;
  let pendingHits = 0;
  let prevIsCommon = false;

  const triggeredCgIds = new Set<string>();
  let lastNewCgBeat = -999;
  let currentCgItem: (typeof chapterCgs)[number] | null = null;
  let currentHoldBeats = 0;
  let lastPara = -1;
  let seenParaLower = "";

  for (let i = 0; i < beats.length; i++) {
    const b = beats[i]!;
    const semZh = semanticZhOf(b);
    const exitedCommon = prevIsCommon && !b.isCommon;
    const samePara = b.paragraphIndex === lastPara && !exitedCommon;
    const isNewPara = !samePara;

    if (isNewPara || exitedCommon) {
      seenParaLower = "";
      pendingBg = null;
      pendingHits = 0;
      currentCgItem = null;
      currentHoldBeats = 0;
    }

    const detected = detectWebContextualBackdrop(b.en, semZh, book);
    if (exitedCommon) {
      // 共通段→支线正文跃迁：仅强切换覆盖支线首图，弱命中一律切回支线首图并清空 CG 残留
      currentBg = detected?.strong ? detected.backdrop : defaultBackdrop;
      prevBg = null;
      lastSwitch = i;
      lastSwitchPara = b.paragraphIndex;
      pendingBg = null;
      pendingHits = 0;
      currentCgItem = null;
      currentHoldBeats = 0;
    } else if (detected) {
      const candidate = detected.backdrop;
      if (candidate.file === currentBg.file) {
        pendingBg = null;
        pendingHits = 0;
      } else {
        const isPingPong = prevBg !== null && candidate.file === prevBg.file && (i - lastSwitch) < 6;
        if (detected.strong) {
          const dwellOk = (i - lastSwitch) >= 4 || (isNewPara && (i - lastSwitch) >= 2);
          if (dwellOk) {
            prevBg = currentBg;
            currentBg = candidate;
            lastSwitch = i;
            lastSwitchPara = b.paragraphIndex;
          }
          // 无论强切换是否通过驻留锁，均清空旧弱切换 pending 状态
          pendingBg = null;
          pendingHits = 0;
        } else if (isPingPong) {
          // 防乒乓：6 拍内切回 prevBg 必须满足强切换条件
          pendingBg = null;
          pendingHits = 0;
        } else {
          // 弱切换 2-Hit Hysteresis：同段累计 2 拍命中同一候选才切换
          if (pendingBg && pendingBg.file === candidate.file) {
            pendingHits += 1;
          } else {
            pendingBg = candidate;
            pendingHits = 1;
          }
          if (pendingHits >= 2) {
            const dwellOk = (i - lastSwitch) >= 4 || (b.paragraphIndex !== lastSwitchPara && (i - lastSwitch) >= 2);
            if (dwellOk) {
              prevBg = currentBg;
              currentBg = candidate;
              lastSwitch = i;
              lastSwitchPara = b.paragraphIndex;
              pendingBg = null;
              pendingHits = 0;
            }
          }
        }
      }
    }

    const stripped = stripNarrationQuotes(b.en, semZh);
    const nonPresent = isNonPresentNarration(stripped.en, stripped.zh);
    const narrLower = `${stripped.en} ${stripped.zh}`.toLowerCase();
    const bLower = `${b.en} ${semZh}`.toLowerCase();
    seenParaLower = seenParaLower ? `${seenParaLower} ${bLower}` : bLower;
    const spkLower = b.speakerName?.trim().toLowerCase() ?? "";

    let chosenItem: (typeof chapterCgs)[number] | null = null;
    if (samePara && currentCgItem) {
      if (!nonPresent && currentHoldBeats < MAX_CLIMAX_CG_HOLD_BEATS && countMaxLanguageHits(currentCgItem.compiled, seenParaLower) > 0) {
        chosenItem = currentCgItem;
        currentHoldBeats += 1;
      } else {
        currentCgItem = null;
        currentHoldBeats = 0;
      }
    } else if (
      i >= minClimaxBeat &&
      !nonPresent &&
      triggeredCgIds.size < MAX_CLIMAX_CGS_PER_CHAPTER &&
      (lastNewCgBeat < 0 || i - lastNewCgBeat >= CLIMAX_CG_MIN_GAP)
    ) {
      let bestItem: (typeof chapterCgs)[number] | null = null;
      let bestScore = -1;
      for (const item of chapterCgs) {
        if (triggeredCgIds.has(item.cg.id)) continue;
        if (b.isCommon && item.cg.missionIdx !== -1) continue;
        // 单语言独立统计非重叠命中取 max，防止中英互译同一个词（如 ticket + 车票）翻倍误触高潮 CG
        const narrHits = countMaxLanguageHits(item.compiled, narrLower);
        const fullHits = countMaxLanguageHits(item.compiled, bLower);
        const speakerOk = Boolean(spkLower && item.speakersLower.has(spkLower));
        const strongClimax = narrHits >= 2 || (narrHits >= 1 && speakerOk && fullHits >= 2);
        if (!strongClimax) continue;

        let sc = item.cg.missionIdx !== -1 && item.cg.missionIdx === missionIdx ? 24 : 12;
        sc += Math.min(64, narrHits * 16);
        sc += Math.min(18, Math.max(0, fullHits - narrHits) * 6);
        if (speakerOk) sc += 12;
        if (sc > bestScore) {
          bestScore = sc;
          bestItem = item;
        }
      }
      if (bestItem) {
        chosenItem = bestItem;
        currentHoldBeats = 1;
        triggeredCgIds.add(bestItem.cg.id);
        lastNewCgBeat = i;
      }
    }

    currentCgItem = chosenItem;
    lastPara = b.paragraphIndex;
    prevIsCommon = b.isCommon;
    out.push({ backdrop: currentBg, cg: chosenItem?.cg ?? null });
  }
  return out;
}
