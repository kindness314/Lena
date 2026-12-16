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
  kind: "phrase-sentence" | "phrase" | "sentence";
  before: string;
  answer: string;
  after: string;
  clueZh: string;
  options: string[];
  correctIndex: number;
}

const VALID_PHRASE_RE = /^[A-Za-z][A-Za-z' -]+[A-Za-z]$/;
const JUNK_PHRASES = new Set(["ha ha", "bye bye", "oh no", "oh my"]);
const AMBIGUOUS_PROPER_NAMES = new Set([
  "may", "mark", "bill", "frank", "grace", "grant", "jack", "rose", "will", "rob", "sue", "pat",
  "art", "dean", "drew", "faith", "hope", "joy", "lily", "max", "miles", "nick", "ray", "reed",
  "rich", "victor", "wade", "warren", "chase", "june", "april", "august", "march", "china",
  "turkey", "polish", "jordan", "ben", "bob", "dan", "don", "tom", "sam", "lee", "guy", "van",
  "dale", "earl", "glen", "gene", "kent", "lane", "neal", "paul", "pete", "ross", "roy", "ward",
  "clay", "cole", "finn", "ford", "gage", "gray", "hart", "kane", "kirk", "kyle", "luke", "mack",
  "nash", "owen", "page", "park", "pierce", "quinn", "sage", "sean", "seth", "shaw", "todd",
  "troy", "west", "iris", "jade", "ruby", "amber", "hazel", "olive", "pearl", "penny", "robin",
  "angel", "carol", "dawn", "eve", "fern", "gail", "holly", "ivy", "jean", "joan", "jill",
  "kate", "kay", "kim", "lois", "lynn", "mary", "meg", "mona", "nina", "nora", "pam", "rita",
  "ruth", "sara", "tina", "vera", "zoe", "miss", "brown", "black", "white", "green", "smith",
  "king", "young", "long", "short", "little", "cook", "baker", "miller", "taylor", "turner",
  "walker", "wright", "hill", "wood", "stone", "brook", "cross", "bell", "hall", "camp", "bush",
  "fox", "wolf", "lamb", "bird", "fish", "bear",
]);
const PERSON_SUBJECT_FOLLOW_RE = /^(?:['’]s\b|\s+(?:said|told|asked|replied|smiled|cried|shouted|laughed|whispered|nodded|answered|knows|knew|wants|wanted|likes|liked|loves|loved|lives|lived|works|worked|went|came|has|had|was|is|can|will|would|could|should|did|didn't|doesn't)\b)/i;

function isValidAgentPhrase(phrase: string, zh: string): boolean {
  const clean = phrase.trim();
  const cleanClue = zh.trim();
  if (clean.length < 5 || clean.length > 42 || cleanClue.length < 2) return false;
  if (!VALID_PHRASE_RE.test(clean)) return false;
  const parts = clean.split(/\s+/);
  if (parts.length < 2 || parts.length > 5) return false;
  return !JUNK_PHRASES.has(clean.toLowerCase());
}

/** 防止把句中人名/专有名词（如 Mark / Bill / Grace / May / Tom）当普通词汇误抠。 */
export function isLikelyProperNameMatch(
  sentence: string,
  matchIndex: number,
  matchedText: string,
  baseTarget: string,
): boolean {
  const baseFirst = baseTarget.trim()[0];
  const matchedFirst = matchedText[0];
  if (!baseFirst || !matchedFirst) return false;
  const baseLower = baseFirst >= "a" && baseFirst <= "z";
  const matchedUpper = matchedFirst >= "A" && matchedFirst <= "Z";
  if (!baseLower || !matchedUpper) return false;
  // 句中非句首首字母大写（且目标词本身为小写）极大概率是人名/地名/专有名词
  if (matchIndex > 0) return true;
  // 句首大写：若命中常见英文人名/国名，或紧接所有格/人称谓语动词则跳过
  const targetLow = baseTarget.trim().toLowerCase();
  if (AMBIGUOUS_PROPER_NAMES.has(targetLow)) return true;
  const after = sentence.slice(matchIndex + matchedText.length);
  return PERSON_SUBJECT_FOLLOW_RE.test(after);
}

function escapeRegExp(text: string): string {
  return text.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
}

function shuffleInPlace<T>(arr: T[]): T[] {
  for (let i = arr.length - 1; i > 0; i--) {
    const j = Math.floor(Math.random() * (i + 1));
    [arr[i], arr[j]] = [arr[j]!, arr[i]!];
  }
  return arr;
}

function buildPhraseDistractors(
  targetWord: Word,
  answerPhrase: string,
  answerZh: string,
  pool: readonly Word[],
  details: WordDetails,
): string[] {
  const ansLow = answerPhrase.trim().toLowerCase();
  const ansWordCount = ansLow.split(/\s+/).length;
  const ansZhNorm = answerZh.trim().toLowerCase();
  const sameLen: string[] = [];
  const otherLen: string[] = [];
  const seen = new Set<string>([ansLow]);
  const seenZh = new Set<string>([ansZhNorm]);

  const consider = (ownerWord: string, phrases: readonly (readonly [string, string])[] | undefined) => {
    if (!phrases?.length || ownerWord.toLowerCase() === targetWord.w.toLowerCase()) return;
    for (const [p, z] of phrases) {
      if (!isValidAgentPhrase(p, z)) continue;
      const clean = p.trim();
      const low = clean.toLowerCase();
      const zLow = z.trim().toLowerCase();
      if (seen.has(low) || seenZh.has(zLow)) continue;
      seen.add(low);
      seenZh.add(zLow);
      if (Math.abs(low.split(/\s+/).length - ansWordCount) <= 1) sameLen.push(clean);
      else otherLen.push(clean);
      break;
    }
  };

  for (const w of shuffleInPlace(pool.slice())) {
    const k = resolveEntryKey(details, w.w);
    consider(w.w, k ? details[k]?.p : undefined);
    if (sameLen.length >= 12) break;
  }
  if (sameLen.length + otherLen.length < 3) {
    for (const key of Object.keys(details)) {
      if (!Object.hasOwn(details, key)) continue;
      consider(key, details[key]?.p);
      if (sameLen.length + otherLen.length >= 12) break;
    }
  }
  const combined = [...shuffleInPlace(sameLen), ...shuffleInPlace(otherLen)];
  return combined.slice(0, 3);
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
 * 为「短语特工」生成一道四选一题目：
 * 1. 优先在真实双语例句中匹配并抠掉**整条多词短语**（`phrase-sentence`），4 个选项均为真实短语；
 * 2. 其次按短语中文释义直接四选一选出**整条英文短语**（`phrase`）；
 * 3. 仅当词汇无多词短语时回退单句例句挖空（`sentence`），且严格过滤人名/专有名词误抠。
 */
export function buildAgentQuestion(
  word: Word,
  pool: readonly Word[],
  sentences: Sentences,
  details: WordDetails,
): AgentQuestion | undefined {
  const detailKey = resolveEntryKey(details, word.w);
  const detail = detailKey ? details[detailKey] : undefined;
  const validPhrases = (detail?.p ?? []).filter(([p, z]) => isValidAgentPhrase(p, z));

  if (validPhrases.length) {
    const sentKey = resolveEntryKey(sentences, word.w);
    const sentList = sentKey ? sentences[sentKey] ?? [] : [];

    // 1. 优先：例句中包含整条短语，整条抠空
    for (const [phrase, zh] of validPhrases) {
      const cleanPhrase = phrase.trim();
      const re = new RegExp(`(?<![A-Za-z'-])${escapeRegExp(cleanPhrase)}(?![A-Za-z'-])`, "gi");
      for (const [en, sentZh] of sentList) {
        const matches = [...en.matchAll(re)];
        if (matches.length !== 1) continue;
        const m = matches[0]!;
        if (m.index === undefined) continue;
        if (isLikelyProperNameMatch(en, m.index, m[0], cleanPhrase)) continue;
        const before = en.slice(0, m.index);
        const after = en.slice(m.index + m[0].length);
        if ((before + after).replace(/[^A-Za-z]/g, "").length < 8) continue;
        const distractors = buildPhraseDistractors(word, m[0], zh, pool, details);
        if (distractors.length < 3) continue;
        const options = shuffleInPlace([m[0], ...distractors]);
        return {
          word,
          kind: "phrase-sentence",
          before,
          answer: m[0],
          after,
          clueZh: sentZh ? `${sentZh}（短语：${zh.trim()}）` : zh.trim(),
          options,
          correctIndex: options.indexOf(m[0]),
        };
      }
    }

    // 2. 其次：按短语中文释义四选一选整条英文短语
    for (const [phrase, zh] of validPhrases) {
      const cleanPhrase = phrase.trim();
      const distractors = buildPhraseDistractors(word, cleanPhrase, zh, pool, details);
      if (distractors.length < 3) continue;
      const options = shuffleInPlace([cleanPhrase, ...distractors]);
      return {
        word,
        kind: "phrase",
        before: "",
        answer: cleanPhrase,
        after: "",
        clueZh: zh.trim(),
        options,
        correctIndex: options.indexOf(cleanPhrase),
      };
    }
  }

  // 3. 回退：真语料双语例句挖空（严格防人名/专有名词与连字符误抠）
  const ctxQ = contextQuestion(word, sentences);
  if (ctxQ) {
    const fullEn = `${ctxQ.before}${ctxQ.answer}${ctxQ.after}`;
    const touchesCompound = ctxQ.before.endsWith("-") || ctxQ.after.startsWith("-") || ctxQ.before.endsWith("'") || ctxQ.after.startsWith("'");
    if (!touchesCompound && !isLikelyProperNameMatch(fullEn, ctxQ.before.length, ctxQ.answer, word.w)) {
      const distractors = buildDistractorWords(word, pool, ctxQ.answer);
      if (distractors.length === 3) {
        const options = shuffleInPlace([ctxQ.answer, ...distractors]);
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
