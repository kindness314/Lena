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

const VALID_PHRASE_RE = /^[a-z][a-z' -]+[a-z]$/;
const JUNK_PHRASES = new Set([
  "ha ha", "bye bye", "oh no", "oh my", "bye now", "not a", "not an", "not the",
  "not absolutely", "he is", "he has", "she is", "she has", "it is", "there is",
  "there are", "this is", "that is", "very well", "very good", "very fast",
  "very much", "so many", "so much", "too bad", "how many", "how much", "how long",
  "how old", "how far", "allow me", "follow me", "excuse me", "pardon me",
  "good morning", "good night", "good evening", "thank you", "no more", "no less",
  "any more", "mean to",
]);
const WEAK_PHRASE_RE = /^(?:(?:he|she|it|we|they|you|there|this|that)\s+(?:is|are|was|were|has|have|had|can|will|do|does|did)|(?:very|too|so|how)\s+(?:well|good|bad|fast|slow|much|many|long|big|small|old|new|far)|not\s+(?:a|an|the|very|so|too))$/i;
const PLACEHOLDER_PHRASE_RE = /\b(?:sb|sth|oneself|one's|somebody|something)\b/i;
const STOPWORD_ONLY_SET = new Set([
  "a", "an", "the", "is", "are", "was", "were", "be", "am", "he", "she", "it",
  "we", "they", "you", "i", "me", "him", "her", "us", "them", "this", "that",
  "these", "those", "there", "here", "not", "no", "yes", "very", "so", "too",
  "how", "what", "who", "which", "when", "where", "why", "my", "your", "his",
  "its", "our", "their", "of", "to", "in", "on", "at", "for", "by", "with",
]);
const DIRTY_CLUE_RE = /[\r\n=]|[A-Za-z]{3}|(?:的变形|interj\.|abbr\.)/i;
const HONORIFIC_BEFORE_RE = /\b(?:Mr|Mrs|Ms|Dr|Prof|Sir|Lord|Lady|King|Queen|Prince|Princess|Captain|Capt|Uncle|Aunt|Saint|St|Mount|Mt|President|Mayor|General|Col|Colonel|Rev)\.?$/i;
const SENTENCE_START_RE = /(?:^|[.!?]["'”’)]?\s+|^\s*["'“‘(]\s*)$/;
const TRAILING_PREP_RE = /\s+(?:in|on|at|to|for|with|of|from|by|into|onto|over|about|after|against|between|through|under|up|down|off|out)$/i;
const LEADING_PREP_RE = /^(?:in|on|at|by|for|with|as|from|under|over|into|onto|after|before|between|through|without|within|out|up|down|off)\s+/i;
const TRAILING_DET_RE = /\s+(?:a|an|the)$/i;
const NOUN_MODIFIER_BEFORE_RE = /\b(?:a|an|the|this|that|these|those|my|your|his|her|its|our|their|some|any|no|each|every|another|other|much|many|most|more|less|few|several|what|which|whose|important|major|main|key|big|small|good|bad|best|worst|great|new|old|high|low|long|short|strong|weak|deep|real|true|special|certain|different|same|first|last|next|only|own|whole|entire|single|total|full|primary|central|critical|crucial|essential|significant|beautiful|pretty|ugly|familiar|strange|friendly|pale|red|sad|happy)\s+$/i;
const PARENT_PHRASE_PREFIX_RE = /\b(?:in|on|at|by|for|with|into|onto|go|went|gone|come|came|have a|had a|has a|take a|took a|make a|made a|give a|gave a|get a|got a)\s+$/i;
const NEXT_PREP_RE = /^\s+(?:with|to|of|for|from)\b/i;
const PARTICLE_PREP_RE = /^(?:down|up|out|off|back|away|over)\s+(?:on|in|at|to|of|for|with|from|into|by)$/i;
const LINKING_VERB_BEFORE_RE = /\b(?:be|is|am|are|was|were|been|being|get|got|gets|seem|seems|seemed|feel|feels|felt|stay|stays|stayed)\s+(?:so\s+|very\s+|too\s+|really\s+)?$/i;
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
const PERSON_SUBJECT_FOLLOW_RE = /^(?:['’]s\b|\s+(?:said|told|asked|replied|smiled|cried|shouted|laughed|whispered|nodded|answered|smiled|frowned|sighed|grinned|stared|glanced|married|divorced)\b)/i;

function normalizeForLeakCheck(text: string): string {
  return text.toLowerCase().replace(/[’‘`]/g, "'").replace(/\s+/g, " ").trim();
}

export function clueLeaksAnswer(clue: string, answer: string): boolean {
  const normAns = normalizeForLeakCheck(answer);
  const normClue = normalizeForLeakCheck(clue);
  if (!normAns || !normClue) return false;
  // 不把单引号算作词内字符，确保 'lorry' / ‘get the sack’ 等引号包裹形式也能检出
  const re = new RegExp(`(?<![a-z0-9-])${escapeRegExp(normAns)}(?![a-z0-9-])`, "i");
  return re.test(normClue);
}

export function isValidAgentPhrase(phrase: string, zh: string): boolean {
  const clean = phrase.trim();
  const cleanClue = zh.trim();
  if (clean.length < 5 || clean.length > 42 || cleanClue.length < 2) return false;
  if (!VALID_PHRASE_RE.test(clean)) return false;
  if (PLACEHOLDER_PHRASE_RE.test(clean)) return false;
  const parts = clean.split(/\s+/);
  if (parts.length < 2 || parts.length > 5) return false;
  const low = clean.toLowerCase();
  if (JUNK_PHRASES.has(low) || WEAK_PHRASE_RE.test(low) || TRAILING_DET_RE.test(low)) return false;
  if (parts.every((t) => STOPWORD_ONLY_SET.has(t))) return false;
  const zhCount = (cleanClue.match(/[\u4e00-\u9fff]/g) ?? []).length;
  if (zhCount < 2) return false;
  if (DIRTY_CLUE_RE.test(cleanClue) || /^[，,；;：:。]/.test(cleanClue)) return false;
  return true;
}

export function hasValidAgentPhrases(word: Word, details: WordDetails): boolean {
  const key = resolveEntryKey(details, word.w);
  return Boolean(key && details[key]?.p?.some(([p, z]) => isValidAgentPhrase(p, z)));
}

function capitalizeFirst(text: string): string {
  if (!text) return text;
  return text[0]!.toUpperCase() + text.slice(1);
}

function isSentenceStartBlank(before: string): boolean {
  return before === "" || SENTENCE_START_RE.test(before);
}

function isAwkwardPhraseCut(before: string, after: string, cleanPhrase: string): boolean {
  const parts = cleanPhrase.split(/\s+/);
  const endsWithPrep = TRAILING_PREP_RE.test(cleanPhrase);
  const startsWithPrep = LEADING_PREP_RE.test(cleanPhrase);

  // 1. 防止把「冠词/形容词 + 名词 + 介词」错切为动词短语（如 the most important [factor in] / A [face with] / have a [look at]）
  if (parts.length === 2 && endsWithPrep && NOUN_MODIFIER_BEFORE_RE.test(before)) {
    return true;
  }
  // 2. 防止从更长的固定搭配中间截断半截（如 in [accord with]、have a [look at]）
  if (!startsWithPrep && endsWithPrep && PARENT_PHRASE_PREFIX_RE.test(before)) {
    return true;
  }
  // 3. 防止「介词开头短语」漏掉紧跟其后的核心介词（如 [as a result] of、[in comparison] with、[in charge] of）
  if (startsWithPrep && !endsWithPrep && parts.length <= 4 && NEXT_PREP_RE.test(after)) {
    return true;
  }
  // 4. 防止把「及物动词+宾语+副词+介词」（put a toy [down on] the table）错当系表习语（be down on 瞧不起）
  if (parts.length === 2 && PARTICLE_PREP_RE.test(cleanPhrase) && !LINKING_VERB_BEFORE_RE.test(before)) {
    return true;
  }
  return false;
}

/** 防止把句中人名/称谓/专有名词/缩写（如 Mark / Bill / Mr. Smith / White House / American / OK）当普通词汇误抠。 */
export function isLikelyProperNameMatch(
  sentence: string,
  matchIndex: number,
  matchedText: string,
  baseTarget: string,
): boolean {
  const baseTrim = baseTarget.trim();
  const baseFirst = baseTrim[0];
  const matchedFirst = matchedText[0];
  if (!baseFirst || !matchedFirst) return false;
  // 目标词本身首字母大写或全大写（专有名词/国籍/星期/缩写）不入句空题
  if (baseFirst >= "A" && baseFirst <= "Z") return true;
  if (/^[A-Z]{2,}$/.test(matchedText)) return true;
  // 无论是否在句首，多词短语内部含非 "I" 的大写词（如 White House / in March / New Year）一律拦截
  if (matchedText.split(/\s+/).slice(1).some((t) => /^[A-Z]/.test(t) && t !== "I" && !/^I'/.test(t))) {
    return true;
  }

  const before = sentence.slice(0, matchIndex);
  const after = sentence.slice(matchIndex + matchedText.length);
  const beforeTrim = before.trimEnd();
  if (HONORIFIC_BEFORE_RE.test(beforeTrim)) return true;

  const matchedUpper = matchedFirst >= "A" && matchedFirst <= "Z";
  if (!matchedUpper) return false;
  // 句中非句首首字母大写（包括引号内首字母大写且前非句末）极大概率是人名/地名/专有名词
  if (!isSentenceStartBlank(before)) return true;
  // 句首紧接另一个首字母大写词（如 Mark Twain / White House），排除紧接代词 I
  if (/^\s+[A-Z][a-z]+/.test(after) && !/^\s+I(?:'|\b)/.test(after)) return true;
  // 句首大写：若命中常见英文人名/国名，或紧接人称对话/所有格谓语则跳过
  const targetLow = baseTrim.toLowerCase();
  if (AMBIGUOUS_PROPER_NAMES.has(targetLow)) return true;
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

  // 随机采样最多 160 个词池样本，避免在 7000 词库上整表洗牌（O(1) 常数开销）
  const poolLen = pool.length;
  if (poolLen <= 160) {
    for (const w of shuffleInPlace(pool.slice())) {
      const k = resolveEntryKey(details, w.w);
      consider(w.w, k ? details[k]?.p : undefined);
      if (sameLen.length >= 12) break;
    }
  } else {
    const visited = new Set<number>();
    for (let step = 0; step < 160 && sameLen.length < 12; step++) {
      const idx = Math.floor(Math.random() * poolLen);
      if (visited.has(idx)) continue;
      visited.add(idx);
      const w = pool[idx]!;
      const k = resolveEntryKey(details, w.w);
      consider(w.w, k ? details[k]?.p : undefined);
    }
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
  const validCand = (w: Word) =>
    w.w !== target.w &&
    w.w.toLowerCase() !== ansLow &&
    /^[a-z][a-z-]+$/.test(w.w);
  const samePos = pool.filter((w) => validCand(w) && posKey(w.pos) === targetPos);
  const fallback = pool.filter(validCand);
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
 * 1. 优先在真实双语例句中按最长短语优先匹配并抠掉**整条多词短语**（`phrase-sentence`），拦截跨词性/半截误切并同步句首大小写；
 * 2. 其次按短语中文释义直接四选一选出**整条英文短语**（`phrase`）；
 * 3. 仅当词汇无多词短语时回退单句例句挖空（`sentence`），仅匹配原形词且同步大小写，彻底消除变位/大小写泄题与人名误抠。
 */
export function buildAgentQuestion(
  word: Word,
  pool: readonly Word[],
  sentences: Sentences,
  details: WordDetails,
): AgentQuestion | undefined {
  const detailKey = resolveEntryKey(details, word.w);
  const detail = detailKey ? details[detailKey] : undefined;
  const validPhrases = (detail?.p ?? [])
    .filter(([p, z]) => isValidAgentPhrase(p, z))
    .slice()
    .sort((a, b) => {
      const wcDiff = b[0].trim().split(/\s+/).length - a[0].trim().split(/\s+/).length;
      return wcDiff !== 0 ? wcDiff : b[0].trim().length - a[0].trim().length;
    });

  if (validPhrases.length) {
    const sentKey = resolveEntryKey(sentences, word.w);
    const sentList = sentKey ? sentences[sentKey] ?? [] : [];

    // 1. 优先：例句中包含整条短语，按最长搭配优先整条抠空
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
        if (isAwkwardPhraseCut(before, after, cleanPhrase)) continue;
        const safeSentZh = sentZh && !clueLeaksAnswer(sentZh, cleanPhrase) ? sentZh : "";
        const finalClueZh = safeSentZh ? `${safeSentZh}（短语：${zh.trim()}）` : zh.trim();
        if (clueLeaksAnswer(finalClueZh, cleanPhrase)) continue;
        const rawDistractors = buildPhraseDistractors(word, cleanPhrase, zh, pool, details);
        if (rawDistractors.length < 3) continue;
        const atStart = isSentenceStartBlank(before);
        const answerDisplay = atStart ? capitalizeFirst(cleanPhrase) : cleanPhrase;
        const distractors = atStart ? rawDistractors.map(capitalizeFirst) : rawDistractors;
        const options = shuffleInPlace([answerDisplay, ...distractors]);
        return {
          word,
          kind: "phrase-sentence",
          before,
          answer: answerDisplay,
          after,
          clueZh: finalClueZh,
          options,
          correctIndex: options.indexOf(answerDisplay),
        };
      }
    }

    // 2. 其次：按短语中文释义四选一选整条英文短语
    for (const [phrase, zh] of validPhrases) {
      const cleanPhrase = phrase.trim();
      const cleanClue = zh.trim();
      if (clueLeaksAnswer(cleanClue, cleanPhrase)) continue;
      const distractors = buildPhraseDistractors(word, cleanPhrase, zh, pool, details);
      if (distractors.length < 3) continue;
      const options = shuffleInPlace([cleanPhrase, ...distractors]);
      return {
        word,
        kind: "phrase",
        before: "",
        answer: cleanPhrase,
        after: "",
        clueZh: cleanClue,
        options,
        correctIndex: options.indexOf(cleanPhrase),
      };
    }
  }

  // 3. 回退：真语料双语例句挖空（仅匹配原形词 + 大小写同步 + 严禁中文线索泄题与人名/专名/短词）
  const baseWord = word.w.trim();
  if (/^[a-z][a-z-]{2,}$/.test(baseWord)) {
    const sentKey = resolveEntryKey(sentences, baseWord);
    const sentList = sentKey ? sentences[sentKey] ?? [] : [];
    const wordRe = new RegExp(`(?<![A-Za-z'-])${escapeRegExp(baseWord)}(?![A-Za-z'-])`, "gi");
    for (const [en, sentZh] of sentList) {
      const matches = [...en.matchAll(wordRe)];
      if (matches.length !== 1) continue;
      const m = matches[0]!;
      if (m.index === undefined) continue;
      if (isLikelyProperNameMatch(en, m.index, m[0], baseWord)) continue;
      const before = en.slice(0, m.index);
      const after = en.slice(m.index + m[0].length);
      if ((before + after).replace(/[^A-Za-z]/g, "").length < 8) continue;
      const finalClueZh = sentZh || cleanZh(word.zh);
      if (clueLeaksAnswer(finalClueZh, baseWord)) continue;
      const rawDistractors = buildDistractorWords(word, pool, baseWord);
      if (rawDistractors.length < 3) continue;
      const atStart = isSentenceStartBlank(before);
      const answerDisplay = atStart ? capitalizeFirst(baseWord) : baseWord;
      const distractors = atStart ? rawDistractors.map(capitalizeFirst) : rawDistractors;
      const options = shuffleInPlace([answerDisplay, ...distractors]);
      return {
        word,
        kind: "sentence",
        before,
        answer: answerDisplay,
        after,
        clueZh: finalClueZh,
        options,
        correctIndex: options.indexOf(answerDisplay),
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
