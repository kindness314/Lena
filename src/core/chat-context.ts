import { annotate } from "./annotate";
import { bookScene } from "./book-story";
import type { BookStory, Passage } from "./book-story-types";
import { alignSentences } from "./galgame";
import type { Lookup, Word } from "./types";

const SENTENCE_BREAK = /(?<!\b(?:Mr|Ms|Mrs|Dr|St)\.)(?<=[.!?][”’"]?)\s+(?=[A-Z“‘"])/u;
const ZH_SENTENCE_BREAK = /(?<=[。！？])(?![”’"」』])|(?<=[。！？][”’"」』])(?!(?:[她他我]|[\u4e00-\u9fa5]{1,3})(?:说|问|答|道|笑|喊|叫|叹|回|接|补|低声|轻声|笑着|点点头|摇摇头)[，。：])/u;

export interface ChatContextExample {
  en: string;
  zh?: string;
}

export interface PackedChatExamples {
  /** 去重后的英文原句列表 */
  s: string[];
  /** 去重后的中文对照列表 */
  z?: string[];
  /** 与 s 等长：每句英文对应的 z 索引（-1 表示无译文） */
  sz?: number[];
  /** 词目 -> s 索引 */
  w: Record<string, number>;
}

function splitZhSentences(paragraph: string): string[] {
  return paragraph
    .split(ZH_SENTENCE_BREAK)
    .map(part => part.trim())
    .filter(Boolean);
}

export function packChatExamples(examples: ReadonlyMap<string, string | ChatContextExample>): PackedChatExamples {
  const s: string[] = [];
  const z: string[] = [];
  const sz: number[] = [];
  const pairIndex = new Map<string, number>();
  const zhIndex = new Map<string, number>();
  const w: Record<string, number> = {};
  let hasZh = false;

  for (const [word, raw] of examples) {
    const en = typeof raw === "string" ? raw : raw.en;
    const zh = typeof raw === "string" ? undefined : raw.zh?.trim() || undefined;
    const key = `${en}\u0000${zh ?? ""}`;
    let idx = pairIndex.get(key);
    if (idx === undefined) {
      idx = s.length;
      s.push(en);
      let zIdx = -1;
      if (zh) {
        hasZh = true;
        zIdx = zhIndex.get(zh) ?? -1;
        if (zIdx < 0) {
          zIdx = z.length;
          z.push(zh);
          zhIndex.set(zh, zIdx);
        }
      }
      sz.push(zIdx);
      pairIndex.set(key, idx);
    }
    w[word] = idx;
  }
  return hasZh ? { s, z, sz, w } : { s, w };
}

export function unpackChatContexts(packed: PackedChatExamples): ReadonlyMap<string, ChatContextExample> {
  const out = new Map<string, ChatContextExample>();
  for (const word in packed.w) {
    if (!Object.hasOwn(packed.w, word)) continue;
    const idx = packed.w[word];
    const en = packed.s[idx];
    if (typeof en !== "string" || !en) continue;
    const zIdx = packed.sz?.[idx];
    const zh = typeof zIdx === "number" && zIdx >= 0 ? packed.z?.[zIdx] : undefined;
    out.set(word, zh ? { en, zh } : { en });
  }
  return out;
}

export function unpackChatExamples(packed: PackedChatExamples): ReadonlyMap<string, string> {
  const out = new Map<string, string>();
  for (const [word, { en }] of unpackChatContexts(packed)) out.set(word, en);
  return out;
}

export function chatStoryBilingualExamples(
  story: BookStory,
  words: readonly Word[],
  forms: Record<string, string>,
  lookup: Record<string, Lookup>,
): ReadonlyMap<string, ChatContextExample> {
  const examples = new Map<string, ChatContextExample>();
  const targets = new Set(words.map(word => word.w));
  const opening = [story.opening.text, story.briefing.text];
  const passages = new Set<Passage>([...opening.flat(), ...story.expansion.flat()]);
  const route = [0, 0, 0, 0, 0];
  for (let depth = 2; depth <= route.length; depth++) {
    for (const passage of bookScene(story, route.slice(0, depth)).text) passages.add(passage);
  }
  for (const [paragraph, zhParagraph] of passages) {
    const enLines = paragraph.split(SENTENCE_BREAK).map(s => s.trim()).filter(Boolean);
    const zhClean = zhParagraph?.trim() ?? "";
    const zhLines = zhClean ? splitZhSentences(zhClean) : [];
    const pairs = zhLines.length
      ? alignSentences(enLines, zhLines)
      : enLines.map(en => ({ en, zh: "" }));
    for (const pair of pairs) {
      const line = pair.en;
      if (!line || line.includes("{{")) continue;
      const zh = pair.zh.trim() || undefined;
      for (const { word, target } of annotate(line, forms, lookup, targets)) {
        if (!word || !target) continue;
        const previous = examples.get(word);
        if (!previous || (previous.en.length > 140 && line.length < previous.en.length)) {
          examples.set(word, zh ? { en: line, zh } : { en: line });
        }
      }
    }
  }
  return examples;
}

export function chatStoryExamples(
  story: BookStory,
  words: readonly Word[],
  forms: Record<string, string>,
  lookup: Record<string, Lookup>,
): ReadonlyMap<string, string> {
  const out = new Map<string, string>();
  for (const [word, { en }] of chatStoryBilingualExamples(story, words, forms, lookup)) out.set(word, en);
  return out;
}
