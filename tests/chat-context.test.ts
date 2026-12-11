import { readFileSync } from "node:fs";
import { describe, expect, it } from "vitest";
import { findLemmaMatch } from "../src/core/annotate";
import { loadBookStory } from "../src/core/book-story";
import { chatStoryBilingualExamples, chatStoryExamples, packChatExamples, unpackChatContexts, unpackChatExamples, type PackedChatExamples } from "../src/core/chat-context";
import { makeMsg } from "../src/core/messages";
import type { Lookup, Sentences, Word } from "../src/core/types";
import { addWordbookLookup, BOOK_IDS, bookWords, type Wordbooks } from "../src/core/wordbooks";

const data = <T,>(name: string): T => JSON.parse(readFileSync(`public/data/${name}.json`, "utf8"));
const legacy = data<Word[]>("words");
const packed = data<Wordbooks>("wordbooks");
const lookup = data<Record<string, Lookup>>("lookup");
const forms = data<Record<string, string>>("forms");
const sentences = data<Sentences>("sentences");
addWordbookLookup(packed, lookup, forms);

describe("chat across wordbooks", () => {
  it.each(BOOK_IDS)("provides a highlightable English example for every %s headword", async book => {
    const words = bookWords(book, legacy, packed);
    const examples = chatStoryExamples(await loadBookStory(book), words, forms, lookup);
    const missing = words.filter(word => !examples.has(word.w)).map(word => word.w);
    expect(missing).toEqual([]);
    const unhighlightable = words.filter(word => !findLemmaMatch(examples.get(word.w)!, word.w, forms, lookup));
    expect(unhighlightable.map(word => word.w)).toEqual([]);
  });

  it.each([
    ["zk", "the", "特指前面提过的事物"],
    ["gk", "have", "有"],
    ["cet4", "government", "政府"],
    ["cet6", "hymn", "圣歌"],
    ["ielts", "say", "说"],
    ["toefl", "can", "能，可以"],
  ] as const)("opens %s with a verified example for %s", (book, term, sense) => {
    const words = bookWords(book, legacy, packed);
    const word = words.find(entry => entry.w === term)!;
    const msg = makeMsg(word, words, sentences, "first-chat");
    expect(msg.en).toMatch(new RegExp(`\\b${term}\\b`, "i"));
    expect(msg.exampleZh).toBeTruthy();
    expect(msg.opts[msg.correct]).toBe(sense);
  });

  it.each(BOOK_IDS)("prebuilds a complete packed bilingual chat-examples index for %s", async book => {
    const words = bookWords(book, legacy, packed);
    const built = JSON.parse(readFileSync(`public/data/chat-examples/${book}.json`, "utf8")) as PackedChatExamples;
    const unpacked = unpackChatExamples(built);
    const contexts = unpackChatContexts(built);
    const live = chatStoryBilingualExamples(await loadBookStory(book), words, forms, lookup);
    expect(packChatExamples(live)).toEqual(built);
    expect(words.filter(word => !unpacked.has(word.w))).toEqual([]);
    expect(words.filter(word => !contexts.get(word.w)?.zh)).toEqual([]);
  });
});
