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

/** 获取某个单词的结构化释义、常见短语/搭配与词形变化（兼容未加载详表时的回退）。 */
export function getWordInfo(
  word: string,
  lookup: Record<string, Lookup>,
  details?: WordDetails,
  fallbackZh?: string,
): StructuredWordInfo {
  const key = word.toLowerCase();
  const detail = details && Object.hasOwn(details, key) ? details[key] : undefined;
  const entry = Object.hasOwn(lookup, key) ? lookup[key] : undefined;

  let senses: Array<readonly [string, string]> = [];
  if (detail?.s?.length) {
    senses = detail.s.map(([pos, zh]) => [pos, zh] as const);
  } else {
    const rawSenses = wordAllSenses(key, lookup, fallbackZh);
    const defaultPos = entry?.pos ? `${entry.pos.replace(/\.$/, "")}.` : "";
    senses = rawSenses.map((zh, idx) => [idx === 0 ? defaultPos : "", zh] as const);
  }

  return {
    senses,
    phrases: detail?.p ?? [],
    forms: detail?.x ?? [],
  };
}
