import type { BookId } from "./wordbooks";

export type SpriteCharId = "lena" | "codel" | "mustafa" | "sora" | "ayano" | "manager" | "ken" | "minako";

export type LenaOutfitId =
  | "casual"
  | "dress"
  | "jacket-pants"
  | "jacket-school"
  | "jacket-skirt"
  | "school-uniform";

export type LenaPoseId = "up" | "down";

export type SpriteMood =
  | "neutral"
  | "smile"
  | "blush"
  | "smile-blush"
  | "sad"
  | "angry"
  | "think"
  | "shy"
  | "surprise";

export interface SpriteEntry {
  readonly id: string;
  readonly char: SpriteCharId;
  readonly charLabel: string;
  readonly outfit: string;
  readonly outfitLabel: string;
  readonly pose: string;
  readonly poseLabel: string;
  readonly expr: string;
  readonly exprLabel: string;
  /** 相对于 public/art/story/ 的路径（如 chars/lena/school-uniform_up_smile.webp） */
  readonly file: string;
}

export interface SpritePrefs {
  /** auto = 随词书/说话人自动切换角色；或固定显示某位角色 */
  cast: "auto" | SpriteCharId;
  /** auto = 随词书与场景自动换装；或锁定 Lena 的指定服装 */
  lenaOutfit: "auto" | LenaOutfitId;
  /** auto = 随台词自动抬头/低头读本；或锁定姿态 */
  lenaPose: "auto" | LenaPoseId;
  /** 可选：手动锁定某一张具体立绘（用于衣橱预览，null 表示按剧情情绪自动演绎） */
  pinnedId: string | null;
}

export const DEFAULT_SPRITE_PREFS: SpritePrefs = {
  cast: "auto",
  lenaOutfit: "auto",
  lenaPose: "auto",
  pinnedId: null,
};

export const LENA_OUTFITS: readonly { id: LenaOutfitId; label: string }[] = [
  { id: "school-uniform", label: "水手校服" },
  { id: "jacket-school", label: "夹克·校服裙" },
  { id: "jacket-pants", label: "军绿夹克·长裤" },
  { id: "jacket-skirt", label: "军绿夹克·短裙" },
  { id: "dress", label: "深灰连衣裙" },
  { id: "casual", label: "日常休闲装" },
];

export const CHARACTER_META: Readonly<Record<SpriteCharId, { label: string; role: string }>> = {
  lena: { label: "Lena", role: "伴读主角 · 6套服装 × 双姿态" },
  codel: { label: "Codel", role: "温柔前辈 · 12种表情姿态" },
  sora: { label: "Sora", role: "少年搭档 · 48种眼口表情" },
  mustafa: { label: "Mustafa", role: "青年访客 · 3种动作姿态" },
  ayano: { label: "Ayano", role: "店员前辈 · 5种表情" },
  manager: { label: "Manager", role: "眼镜主管 · 5种表情" },
  ken: { label: "Ken", role: "热心青年 · 5种表情" },
  minako: { label: "Minako", role: "雅致长辈 · 5种表情" },
};

const LENA_POSES: readonly { id: LenaPoseId; label: string }[] = [
  { id: "up", label: "抬头注视" },
  { id: "down", label: "低头读本" },
];

const LENA_EXPRS: readonly { id: string; label: string }[] = [
  { id: "neutral", label: "平静" },
  { id: "neutral-blush", label: "微红" },
  { id: "smile", label: "微笑" },
  { id: "smile-blush", label: "腼腆笑" },
  { id: "pissed", label: "认真皱眉" },
];

const CODEL_EXPRS: readonly { id: string; label: string }[] = [
  { id: "neutral", label: "平静" },
  { id: "smile", label: "柔和微笑" },
  { id: "smile-blush", label: "暖意微红" },
  { id: "blush", label: "脸红" },
  { id: "glance", label: "侧目思考" },
  { id: "closed-calm", label: "闭目沉静" },
  { id: "closed-sigh", label: "闭目轻叹" },
  { id: "closed-blush", label: "闭目羞涩" },
  { id: "worried", label: "担忧" },
  { id: "annoyed", label: "严肃" },
  { id: "flustered", label: "局促" },
  { id: "shy", label: "害羞" },
];

const MUSTAFA_VARIANTS: readonly { pose: string; poseLabel: string; expr: string; exprLabel: string }[] = [
  { pose: "pocket", poseLabel: "插兜站立", expr: "smile", exprLabel: "轻松微笑" },
  { pose: "pocket", poseLabel: "插兜站立", expr: "weary", exprLabel: "疲惫低落" },
  { pose: "chin", poseLabel: "托腮思索", expr: "think", exprLabel: "沉思" },
];

const SORA_EYES: readonly { id: string; label: string }[] = [
  { id: "closed", label: "闭目" },
  { id: "bright", label: "亮眼" },
  { id: "serious", label: "严肃" },
  { id: "happy", label: "笑眼" },
  { id: "gentle", label: "温和" },
  { id: "calm", label: "从容" },
  { id: "focused", label: "专注" },
  { id: "wink", label: "眨眼" },
];

const SORA_MOUTHS: readonly { id: string; label: string }[] = [
  { id: "tense", label: "抿唇" },
  { id: "open", label: "惊讶开口" },
  { id: "neutral", label: "平淡" },
  { id: "grin", label: "展颜" },
  { id: "quiet", label: "轻声" },
  { id: "soft", label: "浅笑" },
];

const KYUU_SPECS: readonly {
  char: Extract<SpriteCharId, "ayano" | "manager" | "ken" | "minako">;
  outfit: string;
  outfitLabel: string;
  pose: string;
  poseLabel: string;
  exprs: readonly { id: string; label: string }[];
}[] = [
  {
    char: "ayano",
    outfit: "apron",
    outfitLabel: "粉衬衫围裙",
    pose: "clasped",
    poseLabel: "双手交叠",
    exprs: [
      { id: "neutral", label: "温和" },
      { id: "smile", label: "会心笑" },
      { id: "blush", label: "害羞" },
      { id: "sad", label: "失落" },
      { id: "angry", label: "不悦" },
    ],
  },
  {
    char: "manager",
    outfit: "shirt",
    outfitLabel: "衬衫眼镜",
    pose: "glasses",
    poseLabel: "侧身倾听",
    exprs: [
      { id: "neutral", label: "冷静" },
      { id: "smile", label: "赞许" },
      { id: "blush", label: "意外微红" },
      { id: "sad", label: "沉重" },
      { id: "angry", label: "严厉" },
    ],
  },
  {
    char: "ken",
    outfit: "apron-tee",
    outfitLabel: "绿T围裙",
    pose: "casual",
    poseLabel: "自然站姿",
    exprs: [
      { id: "neutral", label: "爽朗" },
      { id: "calm", label: "淡定" },
      { id: "blush", label: "不好意思" },
      { id: "sad", label: "沮丧" },
      { id: "angry", label: "焦急" },
    ],
  },
  {
    char: "minako",
    outfit: "kimono",
    outfitLabel: "雅致和服",
    pose: "serene",
    poseLabel: "端庄伫立",
    exprs: [
      { id: "neutral", label: "从容" },
      { id: "smile", label: "温婉笑" },
      { id: "blush", label: "羞赧" },
      { id: "sad", label: "忧郁" },
      { id: "angry", label: "凛然" },
    ],
  },
];

function buildCatalog(): readonly SpriteEntry[] {
  const list: SpriteEntry[] = [];

  // 1. Lena: 6 outfits × 2 poses × 5 expressions = 60
  for (const outfit of LENA_OUTFITS) {
    for (const pose of LENA_POSES) {
      for (const expr of LENA_EXPRS) {
        const id = `lena:${outfit.id}:${pose.id}:${expr.id}`;
        list.push({
          id,
          char: "lena",
          charLabel: CHARACTER_META.lena.label,
          outfit: outfit.id,
          outfitLabel: outfit.label,
          pose: pose.id,
          poseLabel: pose.label,
          expr: expr.id,
          exprLabel: expr.label,
          file: `chars/lena/${outfit.id}_${pose.id}_${expr.id}.webp`,
        });
      }
    }
  }

  // 2. Codel: 12 expressions
  for (const expr of CODEL_EXPRS) {
    list.push({
      id: `codel:sweater:arms-crossed:${expr.id}`,
      char: "codel",
      charLabel: CHARACTER_META.codel.label,
      outfit: "sweater",
      outfitLabel: "高领毛衣短裙",
      pose: "arms-crossed",
      poseLabel: "抱臂轻立",
      expr: expr.id,
      exprLabel: expr.label,
      file: `chars/codel/sweater_${expr.id}.webp`,
    });
  }

  // 3. Mustafa: 3 clothed poses/expressions
  for (const v of MUSTAFA_VARIANTS) {
    list.push({
      id: `mustafa:tee:${v.pose}:${v.expr}`,
      char: "mustafa",
      charLabel: CHARACTER_META.mustafa.label,
      outfit: "tee",
      outfitLabel: "砖红休闲T恤",
      pose: v.pose,
      poseLabel: v.poseLabel,
      expr: v.expr,
      exprLabel: v.exprLabel,
      file: `chars/mustafa/tee_${v.pose}_${v.expr}.webp`,
    });
  }

  // 4. Sora: 8 eye poses × 6 mouths = 48
  for (const eye of SORA_EYES) {
    for (const mouth of SORA_MOUTHS) {
      list.push({
        id: `sora:hoodie:${eye.id}:${mouth.id}`,
        char: "sora",
        charLabel: CHARACTER_META.sora.label,
        outfit: "hoodie",
        outfitLabel: "白连帽短袖外套",
        pose: eye.id,
        poseLabel: `${eye.label}眼神`,
        expr: mouth.id,
        exprLabel: mouth.label,
        file: `chars/sora/hoodie_${eye.id}_${mouth.id}.webp`,
      });
    }
  }

  // 5. Kyuu / YunaRoe 4 modern characters × 5 = 20
  for (const spec of KYUU_SPECS) {
    for (const expr of spec.exprs) {
      list.push({
        id: `${spec.char}:${spec.outfit}:${spec.pose}:${expr.id}`,
        char: spec.char,
        charLabel: CHARACTER_META[spec.char].label,
        outfit: spec.outfit,
        outfitLabel: spec.outfitLabel,
        pose: spec.pose,
        poseLabel: spec.poseLabel,
        expr: expr.id,
        exprLabel: expr.label,
        file: `chars/${spec.char}/${spec.outfit}_${expr.id}.webp`,
      });
    }
  }

  return list;
}

/** 全站立绘目录（8 位角色、143 种动作/服装/表情组合）。 */
export const SPRITE_CATALOG: readonly SpriteEntry[] = buildCatalog();

const CATALOG_BY_ID = new Map<string, SpriteEntry>(SPRITE_CATALOG.map((item) => [item.id, item]));

export function spriteById(id: string | null | undefined): SpriteEntry | undefined {
  return id ? CATALOG_BY_ID.get(id) : undefined;
}

export function spritesForChar(char: SpriteCharId): readonly SpriteEntry[] {
  return SPRITE_CATALOG.filter((item) => item.char === char);
}

/** 各词书章节的默认伴读服装，并随室内/户外场景自然换装。 */
function defaultLenaOutfit(book: BookId, backdropFile?: string): LenaOutfitId {
  const bg = backdropFile ?? "";
  if (/rain|coast|ship|deck|station/.test(bg)) return book === "zk" ? "jacket-school" : "jacket-pants";
  if (/auditorium|microphone|meeting/.test(bg)) return book === "cet6" || book === "cet6_full" ? "jacket-skirt" : "dress";
  if (/cafe|shop|street/.test(bg)) return book === "zk" ? "jacket-school" : "casual";
  switch (book) {
    case "zk": return "school-uniform";
    case "gk": return "jacket-school";
    case "cet4": return "jacket-skirt";
    case "cet6":
    case "cet6_full":
      return "jacket-pants";
    case "ielts": return "dress";
    case "toefl": return "casual";
  }
}

/** 将 6 本词书剧情中真实登场的说话人映射到统一日系画风的对应角色。 */
const SPEAKER_CAST: Readonly<Record<string, SpriteCharId>> = {
  // 母亲 / 长辈女性
  "母亲": "minako",
  Grandma: "minako",
  Su: "minako",
  Esther: "minako",
  Ruth: "codel",
  // 同龄/前辈女性
  Lena: "lena",
  Mei: "ayano",
  Ning: "lena",
  Jia: "ayano",
  Min: "codel",
  Lian: "ayano",
  Ada: "codel",
  Elena: "codel",
  Nia: "ayano",
  Qiao: "codel",
  Huan: "ayano",
  // 少年 / 年轻男生
  Bo: "sora",
  Ben: "ken",
  Jian: "sora",
  Noah: "sora",
  Jun: "sora",
  Rui: "sora",
  An: "ken",
  Lin: "sora",
  // 成年男性 / 编辑 / 主管
  Mel: "manager",
  Wen: "manager",
  "Wen Lu": "manager",
  Abe: "mustafa",
  Cen: "manager",
  Luo: "mustafa",
  Qian: "manager",
  Li: "mustafa",
  "An Qing": "manager",
  Qin: "manager",
  Fan: "ken",
};

const BLUSH_RE = /\b(?:blush\w*|shy\w*|embarrass\w*|awkward\w*|flush\w*|warmth)\b|脸红|羞|不好意思/i;
const ANGRY_RE = /\b(?:angr\w*|furious|protest\w*|refus\w*|deni\w*|argued?|shout\w*|demand\w*|warn\w*|stern\w*|firmly)\b|生气|怒|抗议|反驳|警告/i;
const SURPRISE_RE = /\b(?:surpris\w*|gasp\w*|sudden\w*|shock\w*|stared|blinked)\b|惊|突然|愣/i;
const THINK_RE = /\b(?:read\w*|note\w*|notebook|ledger|letter|page|list|check\w*|record\w*|archive|study|studying|wonder\w*|think\w*|thought|memor\w*|script)\b|翻看|笔记|账本|信纸|核对|记录|思考/i;
const SMILE_RE = /\b(?:smil\w*|laugh\w*|warm\w*|glad|relief|relieved|thank\w*|welcome|bright\w*|hope\w*|gentle|kind\w*|cheer\w*|grin\w*|happy|happily)\b|笑|开心|温暖|感谢|欣慰/i;
const SAD_RE = /\b(?:rain\w*|cold|dark\w*|sorry|fear\w*|worri\w*|anxious|afraid|broken|lost|cry\w*|tears?|silent|silence|danger\w*|funeral|storm\w*|fail\w*|tired|weary|sad\w*|trouble\w*|threat\w*)\b|忧|怕|沉默|担心|疲惫|难过|遗憾/i;

export function inferSpriteMood(en: string, zh: string): SpriteMood {
  const text = `${en} ${zh}`;
  const isSmile = SMILE_RE.test(text);
  const isBlush = BLUSH_RE.test(text);
  if (isSmile && isBlush) return "smile-blush";
  if (isBlush) return "blush";
  if (ANGRY_RE.test(text)) return "angry";
  if (SURPRISE_RE.test(text)) return "surprise";
  if (isSmile) return "smile";
  if (SAD_RE.test(text)) return "sad";
  if (THINK_RE.test(text)) return "think";
  return "neutral";
}

function pickLena(outfit: LenaOutfitId, pose: LenaPoseId, mood: SpriteMood): SpriteEntry {
  const expr =
    mood === "smile-blush" ? "smile-blush" :
    mood === "blush" || mood === "shy" ? "neutral-blush" :
    mood === "smile" ? "smile" :
    mood === "angry" ? "pissed" :
    "neutral";
  const actualPose: LenaPoseId =
    mood === "sad" || mood === "think" ? "down" : pose;
  return CATALOG_BY_ID.get(`lena:${outfit}:${actualPose}:${expr}`) ?? SPRITE_CATALOG[0]!;
}

function pickCodel(mood: SpriteMood, beatIdx: number): SpriteEntry {
  const expr =
    mood === "smile-blush" ? "smile-blush" :
    mood === "blush" ? (beatIdx % 2 === 0 ? "blush" : "closed-blush") :
    mood === "shy" ? (beatIdx % 2 === 0 ? "shy" : "flustered") :
    mood === "smile" ? (beatIdx % 3 === 0 ? "closed-calm" : "smile") :
    mood === "angry" ? "annoyed" :
    mood === "sad" ? (beatIdx % 2 === 0 ? "worried" : "closed-sigh") :
    mood === "think" ? "glance" :
    mood === "surprise" ? "flustered" :
    beatIdx % 4 === 0 ? "closed-calm" : "neutral";
  return CATALOG_BY_ID.get(`codel:sweater:arms-crossed:${expr}`) ?? SPRITE_CATALOG[0]!;
}

function pickMustafa(mood: SpriteMood): SpriteEntry {
  const key =
    mood === "sad" || mood === "angry" ? "mustafa:tee:pocket:weary" :
    mood === "think" || mood === "neutral" ? "mustafa:tee:chin:think" :
    "mustafa:tee:pocket:smile";
  return CATALOG_BY_ID.get(key) ?? SPRITE_CATALOG[0]!;
}

function pickSora(mood: SpriteMood, beatIdx: number): SpriteEntry {
  // 充分利用 8 眼部姿态 × 6 嘴型（48 组合）
  const pools: Record<SpriteMood, readonly [string, string][]> = {
    neutral: [["calm", "soft"], ["gentle", "neutral"], ["bright", "neutral"], ["calm", "quiet"]],
    smile: [["happy", "grin"], ["bright", "grin"], ["gentle", "soft"], ["wink", "grin"]],
    blush: [["gentle", "quiet"], ["closed", "soft"], ["wink", "soft"]],
    "smile-blush": [["happy", "soft"], ["wink", "grin"], ["closed", "grin"]],
    sad: [["closed", "tense"], ["closed", "quiet"], ["gentle", "tense"], ["calm", "tense"]],
    angry: [["serious", "tense"], ["focused", "tense"], ["serious", "open"]],
    think: [["focused", "quiet"], ["focused", "neutral"], ["calm", "neutral"], ["closed", "neutral"]],
    shy: [["closed", "quiet"], ["gentle", "quiet"], ["wink", "quiet"]],
    surprise: [["bright", "open"], ["focused", "open"], ["calm", "open"]],
  };
  const choices = pools[mood];
  const [eye, mouth] = choices[beatIdx % choices.length]!;
  return CATALOG_BY_ID.get(`sora:hoodie:${eye}:${mouth}`) ?? SPRITE_CATALOG[0]!;
}

function pickKyuu(
  char: Extract<SpriteCharId, "ayano" | "manager" | "ken" | "minako">,
  mood: SpriteMood,
): SpriteEntry {
  const spec = KYUU_SPECS.find((s) => s.char === char)!;
  const expr =
    mood === "angry" ? "angry" :
    mood === "sad" ? "sad" :
    mood === "blush" || mood === "smile-blush" || mood === "shy" ? "blush" :
    mood === "smile" ? (char === "ken" ? "neutral" : "smile") :
    char === "ken" && mood === "think" ? "calm" :
    "neutral";
  return CATALOG_BY_ID.get(`${char}:${spec.outfit}:${spec.pose}:${expr}`) ?? SPRITE_CATALOG[0]!;
}

/**
 * 为 Galgame 当前台词解析最佳立绘：
 * - 若用户手动锁定某张立绘（衣橱预览），优先返回该张；
 * - 否则结合词书背景、说话人、台词情绪与用户偏好，自动从 143 种组合中匹配最贴合的立绘。
 */
export function resolveBeatSprite(params: {
  book: BookId;
  backdropFile?: string;
  speakerName?: string;
  en: string;
  zh: string;
  beatIdx: number;
  prefs: SpritePrefs;
}): SpriteEntry {
  const { book, backdropFile, speakerName, en, zh, beatIdx, prefs } = params;
  if (prefs.pinnedId) {
    const pinned = spriteById(prefs.pinnedId);
    if (pinned) return pinned;
  }

  const mood = inferSpriteMood(en, zh);
  const char: SpriteCharId =
    prefs.cast !== "auto"
      ? prefs.cast
      : (speakerName && Object.hasOwn(SPEAKER_CAST, speakerName) ? SPEAKER_CAST[speakerName]! : "lena");

  if (char === "lena") {
    const outfit = prefs.lenaOutfit === "auto" ? defaultLenaOutfit(book, backdropFile) : prefs.lenaOutfit;
    const pose: LenaPoseId =
      prefs.lenaPose !== "auto"
        ? prefs.lenaPose
        : mood === "think" || mood === "sad"
          ? "down"
          : "up";
    return pickLena(outfit, pose, mood);
  }
  if (char === "codel") return pickCodel(mood, beatIdx);
  if (char === "mustafa") return pickMustafa(mood);
  if (char === "sora") return pickSora(mood, beatIdx);
  return pickKyuu(char, mood);
}
