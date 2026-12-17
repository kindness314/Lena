import type { Lookup, Word } from "./types";

/**
 * 解析单词对象：优先命中当前词书，其次回退到全站词典 lookup 合成 Word，
 * 确保跨词书已学词与生词本超纲词在复习与聊天中始终可用、不会静默丢失。
 */
export function resolveWordEntry(
  wordKey: string,
  words: readonly Word[],
  lookup: Record<string, Lookup>,
  wordsIndex?: ReadonlyMap<string, Word>,
): Word | null {
  if (!wordKey) return null;
  if (wordsIndex) {
    const exact = wordsIndex.get(wordKey);
    if (exact) return exact;
  } else {
    const exact = words.find((item) => item.w === wordKey);
    if (exact) return exact;
  }
  const entry = Object.hasOwn(lookup, wordKey)
    ? lookup[wordKey]
    : Object.hasOwn(lookup, wordKey.toLowerCase())
      ? lookup[wordKey.toLowerCase()]
      : undefined;
  if (!entry || !entry.zh) return null;
  return {
    id: wordKey,
    w: wordKey,
    ph: entry.ph || "",
    pos: entry.pos || "",
    zh: entry.zh,
    freq: 99_999,
  };
}

export function buildWordIndex(words: readonly Word[]): Map<string, Word> {
  const map = new Map<string, Word>();
  for (const w of words) {
    if (!map.has(w.w)) map.set(w.w, w);
  }
  return map;
}
