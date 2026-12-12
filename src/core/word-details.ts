import { wordAllSenses } from "./messages";
import type { Lookup } from "./types";

export interface WordDetail {
  /** 分词性结构化释义：[词性, 中文释义][] */
  s?: readonly (readonly [string, string])[];
  /** 高频常见搭配与短语：[短语/搭配, 中文释义][] */
  p?: readonly (readonly [string, string])[];
  /** 词形变化（如 "过去式 bore"） */
  x?: readonly string[];
}

export type WordDetails = Record<string, WordDetail>;

export interface StructuredWordInfo {
  /** 分词性释义（至少 1 条时为结构化，无详表时自动从 lookup.json 回退） */
  senses: readonly (readonly [string, string])[];
  /** 高频常见短语与搭配 */
  phrases: readonly (readonly [string, string])[];
  /** 词形变化 */
  forms: readonly string[];
}

/** 按原大小写 -> 全小写 -> 首字母大写顺序解析词典键，避免漏查 2,141 个首字母大写专名/词汇。 */
export function resolveEntryKey<T>(map: Record<string, T> | undefined, word: string): string | undefined {
  if (!map || !word) return undefined;
  if (Object.hasOwn(map, word)) return word;
  const low = word.toLowerCase();
  if (Object.hasOwn(map, low)) return low;
  const cap = low.charAt(0).toUpperCase() + low.slice(1);
  if (Object.hasOwn(map, cap)) return cap;
  return undefined;
}

/** 获取某个单词的结构化释义、常见短语/搭配与词形变化（兼容未加载详表与首字母大写词条）。 */
export function getWordInfo(
  word: string,
  lookup: Record<string, Lookup>,
  details?: WordDetails,
  fallbackZh?: string,
): StructuredWordInfo {
  const detailKey = resolveEntryKey(details, word);
  const detail = detailKey && details ? details[detailKey] : undefined;
  const lookupKey = resolveEntryKey(lookup, word) ?? word.toLowerCase();
  const entry = Object.hasOwn(lookup, lookupKey) ? lookup[lookupKey] : undefined;

  let senses: Array<readonly [string, string]> = [];
  if (detail?.s?.length) {
    senses = detail.s.map(([pos, zh]) => [pos, zh] as const);
  } else {
    const rawSenses = wordAllSenses(lookupKey, lookup, fallbackZh);
    const defaultPos = entry?.pos ? `${entry.pos.replace(/\.$/, "")}.` : "";
    senses = rawSenses.map((zh, idx) => [idx === 0 ? defaultPos : "", zh] as const);
  }

  return {
    senses,
    phrases: detail?.p ?? [],
    forms: detail?.x ?? [],
  };
}

/** 熟词进阶考法提示：当词已有 >=2 个义项或高频短语时，抽一条二义/短语搭配做深度提示。 */
export function pickAdvancedHook(info: StructuredWordInfo): { kind: "phrase" | "sense"; text: string; zh: string } | null {
  if (info.phrases.length > 0) {
    const [en, zh] = info.phrases[0]!;
    return { kind: "phrase", text: en, zh };
  }
  if (info.senses.length >= 2) {
    const [pos, zh] = info.senses[1]!;
    return { kind: "sense", text: pos || "拓展义", zh };
  }
  return null;
}
