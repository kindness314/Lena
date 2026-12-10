import { readFileSync } from "node:fs";
import { describe, expect, it } from "vitest";
import { advanceBook, bookPath, newBookCampaign, rewindBook, sanitizeBookCampaign, type BookCampaign } from "../src/core/book-campaign";
import { bookScene, loadBookStory } from "../src/core/book-story";
import { routeVocabulary, type ChapterPractice } from "../src/core/campaign-journal";
import type { Lookup, Word } from "../src/core/types";
import { addWordbookLookup, BOOK_IDS, bookWords, type Wordbooks } from "../src/core/wordbooks";

const legacy = JSON.parse(readFileSync("public/data/words.json", "utf8")) as Word[];
const wordbooks = JSON.parse(readFileSync("public/data/wordbooks.json", "utf8")) as Wordbooks;
const lookup = JSON.parse(readFileSync("public/data/lookup.json", "utf8")) as Record<string, Lookup>;
const forms = JSON.parse(readFileSync("public/data/forms.json", "utf8")) as Record<string, string>;
addWordbookLookup(wordbooks, lookup, forms);

function signature(chapter: ChapterPractice) {
  return chapter.entries.map(({ word, english }) => [word.id, english]);
}

describe("campaign vocabulary coverage", () => {
  it.each(BOOK_IDS)("covers every active %s word on each terminal route", async book => {
    const story = await loadBookStory(book);
    const words = bookWords(book, legacy, wordbooks);
    const expected = words.map(word => word.id).sort();
    let total = 0;

    function walk(progress: BookCampaign, earlier: readonly ChapterPractice[]): void {
      const path = bookPath(progress, book);
      const route = routeVocabulary(story, path, words, forms, lookup);
      const chapter = route.at(-1)!;
      const prefix = route.slice(0, -1).map(signature);
      expect(prefix).toEqual(earlier.map(signature));
      expect(new Set(chapter.entries.map(entry => entry.word.id)).size).toBe(chapter.entries.length);
      const currentText = bookScene(story, path).text.map(([english]) => english);
      expect(chapter.entries.slice(0, chapter.sceneCount).every(
        entry => entry.english && currentText.some(text => text.includes(entry.english!)),
      )).toBe(true);
      expect(chapter.entries.slice(chapter.sceneCount).every(entry => entry.english === undefined)).toBe(true);

      if (chapter.scene.choices.length) {
        chapter.scene.choices.forEach((_, choice) => walk(advanceBook(progress, book, choice), route));
        return;
      }

      total++;
      expect(route).toHaveLength(6);
      expect([...new Set(route.flatMap(part => part.entries.map(entry => entry.word.id)))].sort()).toEqual(expected);
      const proseWords = new Set(route.flatMap(part => part.entries.slice(0, part.sceneCount).map(entry => entry.word.id)));
      expect(expected.filter(word => !proseWords.has(word)), `${book} route ${path.join("/")}`).toEqual([]);

      const reloaded = sanitizeBookCampaign(JSON.parse(JSON.stringify(progress)));
      expect(routeVocabulary(story, bookPath(reloaded, book), words, forms, lookup).map(signature)).toEqual(route.map(signature));
      const fork = path.slice(0, -1);
      const rewound = rewindBook(reloaded, book, fork);
      expect(bookPath(rewound, book)).toEqual(fork);
      expect(routeVocabulary(story, bookPath(rewound, book), words, forms, lookup).map(signature)).toEqual(route.slice(0, -1).map(signature));
    }

    walk(newBookCampaign(), []);
    expect(total).toBe(24);
  });
});
