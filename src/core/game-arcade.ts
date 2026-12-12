import { contextQuestion } from "./game-modes";
import { cleanZh } from "./messages";
import { makeRng } from "./random";
import type { Sentences, Word } from "./types";
import { resolveEntryKey, type WordDetails } from "./word-details";

export type WordleMark = "correct" | "present" | "absent";

/**
 * 标准 Wordle 两遍判定算法：
 * 1. 先标记所有位置与字母全对的 green（correct），消耗目标字母计数；
 * 2. 再按剩余目标字母计数标记存在但错位的 yellow（present），其余为 absent。
 */
export function evaluateWordleGuess(guess: string, target: string): WordleMark[] {
  const g = guess.toLowerCase();
  const t = target.toLowerCase();
  const len = t.length;
  const result: WordleMark[] = Array(len).fill("absent");
  const remaining = new Map<string, number>();

  for (let i = 0; i < len; i++) {
    if (g[i] === t[i]) {
      result[i] = "correct";
    } else {
      const ch = t[i]!;
      remaining.set(ch, (remaining.get(ch) ?? 0) + 1);
    }
  }
  for (let i = 0; i < len; i++) {
    if (result[i] === "correct") continue;
    const ch = g[i]!;
    const left = remaining.get(ch) ?? 0;
    if (left > 0) {
      result[i] = "present";
      remaining.set(ch, left - 1);
    }
  }
  return result;
}

/** 从词书中筛选适合 Wordle 猜词破译的纯英文单词（5–7 字母，避开连字符/空格）。 */
export function pickWordleCandidate(words: readonly Word[], exclude: ReadonlySet<string>, seed?: string): Word | undefined {
  const pool = words.filter((w) => /^[a-z]{5,7}$/i.test(w.w) && !exclude.has(w.w));
  const fallback = words.filter((w) => /^[a-z]{4,8}$/i.test(w.w) && !exclude.has(w.w));
  const list = pool.length ? pool : fallback.length ? fallback : words.filter((w) => /^[a-z]{4,8}$/i.test(w.w));
  if (!list.length) return undefined;
  const rng = seed ? makeRng(seed) : Math.random;
  return list[Math.floor(rng() * list.length)];
}

/** 校验 Wordle 输入是否为词典/词形表收录的合法英文词（防 "aaaaaa" 白嫖字母反馈）。 */
export function isValidEnglishGuess(
  guess: string,
  targetWord: string,
  lookup: Record<string, unknown>,
  forms: Record<string, string>,
  words: readonly Word[],
): boolean {
  const low = guess.toLowerCase();
  if (low === targetWord.toLowerCase()) return true;
  if (Object.hasOwn(lookup, low) || Object.hasOwn(forms, low)) return true;
  return words.some((w) => w.w.toLowerCase() === low);
}

/** 将单词拆分为打乱顺序的字母瓷砖（保证当单词含 >=2 种不同字母时不会原样未打乱）。 */
export function scrambleWord(word: string): string[] {
  const chars = word.toLowerCase().split("");
  if (new Set(chars).size <= 1) return chars;
  for (let attempt = 0; attempt < 8; attempt++) {
    const out = chars.slice();
    for (let i = out.length - 1; i > 0; i--) {
      const j = Math.floor(Math.random() * (i + 1));
      [out[i], out[j]] = [out[j]!, out[i]!];
    }
    if (out.join("") !== word.toLowerCase()) return out;
  }
  return chars.reverse();
}

export interface AgentQuestion {
  word: Word;
  kind: "phrase" | "sentence";
  before: string;
  answer: string;
  after: string;
  clueZh: string;
  options: string[];
  correctIndex: number;
}

function escapeRegExp(text: string): string {
  return text.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
}

function posKey(pos: string): string {
  return (pos || "").split(":")[0].replace(/\.$/, "").trim().toLowerCase() || "?";
}

function buildDistractorWords(target: Word, pool: readonly Word[], answerText: string): string[] {
  const ansLow = answerText.toLowerCase();
  const targetPos = posKey(target.pos);
  const samePos = pool.filter((w) => w.w !== target.w && posKey(w.pos) === targetPos && w.w.toLowerCase() !== ansLow && /^[a-zA-Z-]+$/.test(w.w));
  const fallback = pool.filter((w) => w.w !== target.w && w.w.toLowerCase() !== ansLow && /^[a-zA-Z-]+$/.test(w.w));
  const source = samePos.length >= 3 ? samePos : fallback;
  const picks: string[] = [];
  const used = new Set<string>([ansLow]);
  let guard = 0;
  while (picks.length < 3 && guard < 80 && source.length > 0) {
    guard++;
    const cand = source[Math.floor(Math.random() * source.length)]!;
    const low = cand.w.toLowerCase();
    if (used.has(low)) continue;
    used.add(low);
    picks.push(cand.w);
  }
  return picks;
}

/**
 * 为「短语特工」生成一道四选一挖空题：
 * 优先使用真实常见短语搭配（如 `take ____ of` 掌管，负责），无短语时使用真语料双语例句挖空。
 */
export function buildAgentQuestion(
  word: Word,
  pool: readonly Word[],
  sentences: Sentences,
  details: WordDetails,
): AgentQuestion | undefined {
  // 1. 优先尝试常见短语/搭配挖空
  const detailKey = resolveEntryKey(details, word.w);
  const detail = detailKey ? details[detailKey] : undefined;
  const phrases = detail?.p ?? [];
  if (phrases.length) {
    const re = new RegExp(`(?<![A-Za-z])${escapeRegExp(word.w)}(?![A-Za-z])`, "i");
    for (const [phrase, zh] of phrases) {
      const m = re.exec(phrase);
      if (!m) continue;
      const before = phrase.slice(0, m.index);
      const after = phrase.slice(m.index + m[0].length);
      if (!/[A-Za-z]/.test(before + after)) continue;
      const distractors = buildDistractorWords(word, pool, m[0]);
      if (distractors.length < 3) continue;
      const options = [m[0], ...distractors];
      for (let i = options.length - 1; i > 0; i--) {
        const j = Math.floor(Math.random() * (i + 1));
        [options[i], options[j]] = [options[j]!, options[i]!];
      }
      return {
        word,
        kind: "phrase",
        before,
        answer: m[0],
        after,
        clueZh: zh,
        options,
        correctIndex: options.indexOf(m[0]),
      };
    }
  }

  // 2. 回退真语料双语例句挖空
  const ctxQ = contextQuestion(word, sentences);
  if (ctxQ) {
    const distractors = buildDistractorWords(word, pool, ctxQ.answer);
    if (distractors.length === 3) {
      const options = [ctxQ.answer, ...distractors];
      for (let i = options.length - 1; i > 0; i--) {
        const j = Math.floor(Math.random() * (i + 1));
        [options[i], options[j]] = [options[j]!, options[i]!];
      }
      return {
        word,
        kind: "sentence",
        before: ctxQ.before,
        answer: ctxQ.answer,
        after: ctxQ.after,
        clueZh: ctxQ.translation || cleanZh(word.zh),
        options,
        correctIndex: options.indexOf(ctxQ.answer),
      };
    }
  }
  return undefined;
}

export interface BlitzPair {
  id: string;
  word: Word;
  en: string;
  zh: string;
  isPhrase: boolean;
}

/** 为「词海连消」生成一轮 6 对卡片（自然混入高频短语搭配，保持短小好读、中文不撞车）。 */
export function buildBlitzPairs(words: readonly Word[], details: WordDetails): BlitzPair[] {
  const pairs: BlitzPair[] = [];
  const usedZh = new Set<string>();
  for (const word of words) {
    const detailKey = resolveEntryKey(details, word.w);
    const detail = detailKey ? details[detailKey] : undefined;
    const phrase = detail?.p?.[0];
    let en = word.w;
    let zh = cleanZh(word.zh);
    let isPhrase = false;
    // 若该词有简短实用短语且不与当前波中文重复，约 40% 概率以短语卡形态登场增加趣味
    if (phrase && phrase[0].length <= 18 && phrase[1].length <= 14 && !usedZh.has(phrase[1]) && (pairs.length % 3 === 1)) {
      en = phrase[0];
      zh = phrase[1];
      isPhrase = true;
    }
    if (usedZh.has(zh)) continue;
    usedZh.add(zh);
    pairs.push({ id: `${word.w}:${pairs.length}`, word, en, zh, isPhrase });
  }
  return pairs;
}

export function agentRank(score: number): string {
  if (score >= 20) return "词海宗师";
  if (score >= 15) return "破译大师";
  if (score >= 10) return "语境猎手";
  if (score >= 5) return "熟练译员";
  return "见习特工";
}

export function comboMultiplier(streak: number): number {
  if (streak >= 10) return 4;
  if (streak >= 6) return 3;
  if (streak >= 3) return 2;
  return 1;
}
