import type { BookPath } from "./book-campaign";
import { bookScene, expansionRange } from "./book-story";
import type { BookStory, Passage } from "./book-story-types";

export const GAL_SECTION_SIZE = 12;

export type GalExpression = "calm" | "smile" | "down" | null;
export type GalSpeaker = "dialogue" | "narration";

export interface GalBeat {
  index: number;
  paragraphIndex: number;
  section: number;
  isCommon: boolean;
  en: string;
  zh: string;
  /** true 表示译文为整段参考（仅在无法拆分单句时出现） */
  zhIsParagraph: boolean;
  speaker: GalSpeaker;
  /** 提取到的说话人名称（如 Mel / Wen Lu / 母亲），无则空 */
  speakerName?: string;
  expression: GalExpression;
  /** 对应场景图槽位（0 = cover，1..k = scenes） */
  artSlot: number;
}

export function semanticZhOf(beat: Pick<GalBeat, "zh" | "zhIsParagraph">): string {
  return beat.zhIsParagraph ? "" : beat.zh;
}

export interface GalScript {
  beats: readonly GalBeat[];
  totalSections: number;
  commonBeatStart: number;
  commonBeatEnd: number;
}

const EN_SENTENCE = /(?<!\b(?:Mr|Ms|Mrs|Dr|St)\.)(?<=[.!?][”’"]?)\s+(?=[A-Z“‘"])/u;
// 中文切句：句末标点后切分；若紧跟闭合引号，除非后面是简短“她说。/他问，/苏婶说，”说话归属，否则一律切开
const ZH_SENTENCE = /(?<=[。！？])(?![”’"」』])|(?<=[。！？][”’"」』])(?!(?:[她他我]|[\u4e00-\u9fa5]{1,3})(?:说|问|答|道|笑|喊|叫|叹|回|接|补|低声|轻声|笑着|点点头|摇摇头)[，。：])/u;
const QUOTE_RE = /[“”‘’「」"]/;
const SMILE_RE = /\b(?:smil\w*|laugh\w*|warm\w*|glad|relief|relieved|thank\w*|welcome|bright\w*|hope\w*|gentle|kind\w*|cheer\w*|grin\w*|happy|happily)\b/i;
const DOWN_RE = /\b(?:rain\w*|cold|dark\w*|sorry|fear\w*|worri\w*|anxious|afraid|broken|lost|cry\w*|tears?|silent|silence|warn\w*|danger\w*|refus\w*|deni\w*|protest\w*|funeral|storm\w*|fail\w*|tired|weary|sad\w*|trouble\w*|threat\w*)\b/i;

const SPEECH_VERBS = "(?:said|asked|replied|answered|whispered|murmured|called|added|told|laughed|sighed|noted|warned|offered|suggested|promised|explained|read)";
const SPEAKER_BEFORE = new RegExp(`\\b([A-Z][a-z]+(?:\\s+[A-Z][a-z]+)?)\\s+${SPEECH_VERBS}\\b`);
const SPEAKER_AFTER = new RegExp(`(?:[”’"]\\s*,?\\s*)(?:${SPEECH_VERBS}\\s+)?([A-Z][a-z]+(?:\\s+[A-Z][a-z]+)?)\\s+${SPEECH_VERBS}\\b`);
const SPEAKER_STOP = new Set([
  "The", "This", "That", "There", "Here", "When", "While", "After", "Before", "Once",
  "Then", "Nobody", "Someone", "Somebody", "Everyone", "Everybody", "Another", "One",
  "Two", "Three", "He", "She", "They", "We", "You", "It", "Her", "His", "Our", "My",
  "Your", "Its", "Both", "Each", "All", "Some", "Most", "Many", "Few", "Still", "Only",
  "Who", "What", "Which", "Where", "Why", "How",
]);

function splitEnglish(text: string): string[] {
  return text.split(EN_SENTENCE).map(part => part.trim()).filter(Boolean);
}

function splitChinese(text: string): string[] {
  return text.split(ZH_SENTENCE).map(part => part.trim()).filter(Boolean);
}

const ALIGN_STEPS: readonly (readonly [de: number, dz: number, prior: number])[] = [
  [1, 1, 0],
  [2, 1, 0.08],
  [1, 2, 0.08],
  [2, 2, 0.22],
  [3, 1, 0.26],
  [1, 3, 0.26],
];

function pairCost(en: string, zh: string, totalEn: number, totalZh: number, prior: number): number {
  const er = en.length / Math.max(1, totalEn);
  const zr = zh.length / Math.max(1, totalZh);
  let cost = Math.pow(er - zr, 2) * 18 + prior;

  // 标点与数字锚点一致性：有问号/感叹号/引号/数字时优先互相对齐
  const enQ = en.includes("?");
  const zhQ = zh.includes("？");
  if (enQ !== zhQ) cost += 0.32;
  const enE = en.includes("!");
  const zhE = zh.includes("！");
  if (enE !== zhE) cost += 0.25;
  const enQuote = QUOTE_RE.test(en);
  const zhQuote = QUOTE_RE.test(zh);
  if (enQuote !== zhQuote) cost += 0.22;
  const enNum = /\d/.test(en);
  const zhNum = /[\d零一二三四五六七八九十百千]/.test(zh);
  if (enNum && !zhNum) cost += 0.18;
  return cost;
}

/**
 * Gale-Church 风格动态规划句对对齐：
 * 在不改动原文一字的前提下，将一段英文句数组与中文句数组按字符占比与标点锚点精准配对。
 */
export function alignSentences(enSents: readonly string[], zhSents: readonly string[]): Array<{ en: string; zh: string }> {
  const n = enSents.length;
  const m = zhSents.length;
  if (n === 0 || m === 0) return [];
  if (n === m) return enSents.map((en, i) => ({ en, zh: zhSents[i]! }));
  if (n === 1 || m === 1) return [{ en: enSents.join(" "), zh: zhSents.join("") }];

  const totalEn = enSents.reduce((s, t) => s + t.length, 0);
  const totalZh = zhSents.reduce((s, t) => s + t.length, 0);

  const dp: number[][] = Array.from({ length: n + 1 }, () => Array(m + 1).fill(Infinity));
  const back: Array<Array<readonly [number, number] | null>> = Array.from({ length: n + 1 }, () => Array(m + 1).fill(null));
  dp[0]![0] = 0;

  for (let i = 0; i <= n; i++) {
    for (let j = 0; j <= m; j++) {
      const base = dp[i]![j]!;
      if (!Number.isFinite(base)) continue;
      for (const [de, dz, prior] of ALIGN_STEPS) {
        const ni = i + de;
        const nj = j + dz;
        if (ni > n || nj > m) continue;
        const en = enSents.slice(i, ni).join(" ");
        const zh = zhSents.slice(j, nj).join("");
        const next = base + pairCost(en, zh, totalEn, totalZh, prior);
        if (next < dp[ni]![nj]!) {
          dp[ni]![nj] = next;
          back[ni]![nj] = [de, dz];
        }
      }
    }
  }

  if (!Number.isFinite(dp[n]![m]!)) {
    return [{ en: enSents.join(" "), zh: zhSents.join("") }];
  }

  const pairs: Array<{ en: string; zh: string }> = [];
  let ci = n;
  let cj = m;
  while (ci > 0 || cj > 0) {
    const step = back[ci]![cj];
    if (!step) break;
    const [de, dz] = step;
    pairs.push({
      en: enSents.slice(ci - de, ci).join(" "),
      zh: zhSents.slice(cj - dz, cj).join(""),
    });
    ci -= de;
    cj -= dz;
  }
  pairs.reverse();
  return pairs;
}

/**
 * 将一段双语正文拆成 1–N 拍精准对齐的台词，保证：
 * 1. 英文与中文一字不丢（100% 维持全词表覆盖）；
 * 2. 通过动态规划对齐，相邻极短拍按 ≤180 字符自然合并，每拍中英一一对应。
 */
export function splitPassageToBeats(passage: Passage): Array<{ en: string; zh: string; zhIsParagraph: boolean }> {
  const enFull = passage[0].trim();
  const zhFull = passage[1].trim();
  if (!enFull) return [];
  const enSents = splitEnglish(enFull);
  const zhSents = splitChinese(zhFull);
  const aligned = alignSentences(enSents, zhSents);

  if (!aligned.length) return [{ en: enFull, zh: zhFull, zhIsParagraph: false }];

  // 合并相邻的极短对齐单元（总英文 ≤ 180 字符且中文 ≤ 75 字），保持 Galgame 舒适节奏
  const out: Array<{ en: string; zh: string; zhIsParagraph: boolean }> = [];
  let i = 0;
  while (i < aligned.length) {
    const cur = aligned[i]!;
    const next = aligned[i + 1];
    if (next && cur.en.length + next.en.length <= 180 && cur.zh.length + next.zh.length <= 75) {
      out.push({ en: `${cur.en} ${next.en}`, zh: `${cur.zh}${next.zh}`, zhIsParagraph: false });
      i += 2;
    } else {
      out.push({ en: cur.en, zh: cur.zh, zhIsParagraph: false });
      i += 1;
    }
  }
  return out;
}

function inferSpeaker(en: string, semanticZh: string): { speaker: GalSpeaker; speakerName?: string } {
  const isDialogue = QUOTE_RE.test(en) || QUOTE_RE.test(semanticZh);
  if (!isDialogue) return { speaker: "narration" };
  const match = SPEAKER_AFTER.exec(en) ?? SPEAKER_BEFORE.exec(en);
  const candidate = match?.[1]?.trim();
  if (candidate && !SPEAKER_STOP.has(candidate.split(/\s+/)[0]!)) {
    return { speaker: "dialogue", speakerName: candidate };
  }
  if (/\byour mother\b/i.test(en) || /母亲/.test(semanticZh)) return { speaker: "dialogue", speakerName: "母亲" };
  return { speaker: "dialogue" };
}

function inferExpression(en: string, speaker: GalSpeaker, beatIdx: number, isEnding: boolean): GalExpression {
  if (SMILE_RE.test(en)) return "smile";
  if (DOWN_RE.test(en)) return "down";
  if (speaker === "narration" && !isEnding && beatIdx > 0 && beatIdx % 6 === 0) return null;
  return "calm";
}

export function buildGalScript(story: BookStory, path: BookPath, artCount: number): GalScript {
  const scene = bookScene(story, path);
  const { start: commonParaStart, end: commonParaEnd } = expansionRange(story, path);
  const isEnding = scene.choices.length === 0;
  const rawBeats: Array<{ paragraphIndex: number; isCommon: boolean; en: string; zh: string; zhIsParagraph: boolean }> = [];

  for (let pIdx = 0; pIdx < scene.text.length; pIdx++) {
    const isCommon = commonParaEnd > commonParaStart && pIdx >= commonParaStart && pIdx < commonParaEnd;
    for (const piece of splitPassageToBeats(scene.text[pIdx]!)) {
      rawBeats.push({ paragraphIndex: pIdx, isCommon, ...piece });
    }
  }

  const total = Math.max(1, rawBeats.length);
  const slots = Math.max(1, artCount);
  let commonBeatStart = -1;
  let commonBeatEnd = -1;

  const beats: GalBeat[] = rawBeats.map((raw, index) => {
    if (raw.isCommon) {
      if (commonBeatStart < 0) commonBeatStart = index;
      commonBeatEnd = index + 1;
    }
    const { speaker, speakerName } = inferSpeaker(raw.en, semanticZhOf(raw));
    const expression = inferExpression(raw.en, speaker, index, isEnding);
    const artSlot = Math.min(slots - 1, Math.floor((index * slots) / total));
    return {
      index,
      paragraphIndex: raw.paragraphIndex,
      section: Math.floor(index / GAL_SECTION_SIZE),
      isCommon: raw.isCommon,
      en: raw.en,
      zh: raw.zh,
      zhIsParagraph: raw.zhIsParagraph,
      speaker,
      speakerName,
      expression,
      artSlot,
    };
  });

  return {
    beats,
    totalSections: Math.max(1, Math.ceil(beats.length / GAL_SECTION_SIZE)),
    commonBeatStart,
    commonBeatEnd,
  };
}

/**
 * 若当前处于已读共通扩张段内，返回跳过该共通段后的目标拍索引；否则返回 null。
 */
export function skipReadTarget(script: GalScript, currentIndex: number, commonAlreadyRead: boolean): number | null {
  if (!commonAlreadyRead) return null;
  const beat = script.beats[currentIndex];
  if (!beat?.isCommon) return null;
  if (script.commonBeatEnd < 0) return null;
  const target = script.commonBeatEnd < script.beats.length ? script.commonBeatEnd : script.beats.length - 1;
  return target > currentIndex ? target : null;
}

export function sectionInfo(script: GalScript, beatIndex: number): {
  section: number;
  totalSections: number;
  inSection: number;
  sectionLength: number;
  isSectionEnd: boolean;
} {
  const safe = Math.min(Math.max(0, beatIndex), Math.max(0, script.beats.length - 1));
  const section = Math.floor(safe / GAL_SECTION_SIZE);
  const start = section * GAL_SECTION_SIZE;
  const end = Math.min(script.beats.length, start + GAL_SECTION_SIZE);
  const sectionLength = Math.max(1, end - start);
  const inSection = safe - start + 1;
  return {
    section,
    totalSections: script.totalSections,
    inSection,
    sectionLength,
    isSectionEnd: inSection === sectionLength && end < script.beats.length,
  };
}
