import { mkdirSync, readFileSync, writeFileSync } from "node:fs";
import { loadBookStory } from "../src/core/book-story";
import { chatStoryBilingualExamples, packChatExamples } from "../src/core/chat-context";
import type { Lookup, Word } from "../src/core/types";
import { addWordbookLookup, BOOK_IDS, bookWords, type Wordbooks } from "../src/core/wordbooks";

const read = <T,>(name: string): T => JSON.parse(readFileSync(`public/data/${name}.json`, "utf8")) as T;

const legacy = read<Word[]>("words");
const wordbooks = read<Wordbooks>("wordbooks");
const lookup = read<Record<string, Lookup>>("lookup");
const forms = read<Record<string, string>>("forms");
addWordbookLookup(wordbooks, lookup, forms);

const outDir = "public/data/chat-examples";
mkdirSync(outDir, { recursive: true });

for (const book of BOOK_IDS) {
  const story = await loadBookStory(book);
  const words = bookWords(book, legacy, wordbooks);
  const examples = chatStoryBilingualExamples(story, words, forms, lookup);
  const packed = packChatExamples(examples);
  const raw = JSON.stringify(packed);
  const outPath = `${outDir}/${book}.json`;
  writeFileSync(outPath, raw, "utf8");
  console.log(`${book.padEnd(6)} words=${Object.keys(packed.w).length}/${words.length} en=${packed.s.length} zh=${packed.z?.length ?? 0} bytes=${raw.length}`);
}
