import { readdirSync, readFileSync } from "node:fs";
import { describe, expect, it } from "vitest";
import { advanceBook, bookPath, newBookCampaign, rewindBook, sanitizeBookCampaign, type BookCampaign } from "../src/core/book-campaign";
import { bookScene, loadBookStory } from "../src/core/book-story";
import type { Passage } from "../src/core/book-story-types";
import { chapterVocabulary, journalContext, journalEntries, journalExample, journalPage, scoreJournalAnswer, submitJournalAnswer } from "../src/core/campaign-journal";
import type { Word } from "../src/core/types";
import { BOOK_IDS, bookWords, type Wordbooks } from "../src/core/wordbooks";
import { chapterArt } from "../src/views/campaign-art";

const legacy = JSON.parse(readFileSync("public/data/words.json", "utf8")) as Word[];
const wordbooks = JSON.parse(readFileSync("public/data/wordbooks.json", "utf8")) as Wordbooks;
const storyArtFiles = new Set(readdirSync("public/art/story"));

function expectBilingual([english, chinese]: Passage): void {
  expect(english).toMatch(/[a-zA-Z]/);
  expect(english).not.toMatch(/\p{Script=Han}|\{\{/u);
  expect(chinese).toMatch(/\p{Script=Han}/u);
  expect(chinese).not.toContain("{{");
}

describe("bilingual book campaigns", () => {
  it("uses the original inflected sentence from the chapter only for an active word", () => {
    const word: Word = { id: "valve", w: "valve", ph: "", pos: "n.", zh: "阀门", freq: 0 };
    const passage = "They waited. Dr. Luo closed the valves. The old valves stood in line.";
    const forms = { valves: "valve" };
    const lookup = { valve: word, old: { ph: "", pos: "adj.", zh: "旧的" } };
    const matches = chapterVocabulary([[passage, "他们等了一会儿。罗医生关上了阀门。"]], [word], forms, lookup);
    expect([...matches.keys()]).toEqual(["valve"]);
    expect(matches.get("valve")?.english).toBe("Dr. Luo closed the valves.");
  });
  it("offers different stories for all six wordbooks", async () => {
    const stories = await Promise.all(BOOK_IDS.map(loadBookStory));
    stories.forEach(story => expectBilingual(story.title));
    expect(new Set(stories.map(story => story.title[0])).size).toBe(6);
    expect(new Set(stories.map(story => story.opening.text[0]?.[0])).size).toBe(6);
  });

  it("reads new opening scenes between the existing setup and the first conversation", async () => {
    const story = await loadBookStory("zk");
    const rehearsal: Passage = ["Ning checked the lamp before she opened the bag.", "宁宁检查了灯，才拉开书包。"];
    const expanded = { ...story, expansion: [[rehearsal], [], [], [], [], []] as const };
    const opening = bookScene(expanded, []);
    expect(opening.text.slice(0, 3)).toEqual([story.opening.text[0], rehearsal, story.opening.text[1]]);
    expect(opening.choices).toEqual([story.openingChoice]);
  });

  it.each(BOOK_IDS)("walks 24 bilingual paths with 12 distinct endings for %s", async book => {
    const story = await loadBookStory(book);
    const words = bookWords(book, legacy, wordbooks);
    const catalog = journalEntries(words);
    const total = journalPage(catalog, 0).total;
    const ids = Array.from({ length: total }, (_, page) => journalPage(catalog, page).entries).flat().map(word => word.id);
    expect(ids).toEqual(words.map(word => word.id));
    const word = words.at(-1)!;
    const endings = new Set<string>();
    const outcomes = new Set<string>();
    const endingConsequences = new Set<string>();
    const testimony = new Set<string>();
    const decisions = new Set<string>();
    const reframedOptions = new Set<string>();

    function walk(progress: BookCampaign): void {
      const path = bookPath(progress, book);
      expect(path.length).toBeLessThan(6);
      const scene = bookScene(story, path);
      const art = chapterArt(book, path);
      expect(art.scenes.length).toBeGreaterThanOrEqual(2);
      const artFiles = [...(art.cover ? [art.cover] : []), ...art.scenes].map(image => image.file);
      expect(new Set(artFiles).size).toBe(artFiles.length);
      expect(artFiles.every(file => storyArtFiles.has(file))).toBe(true);
      expectBilingual(scene.title);
      expect(scene.text.length).toBeGreaterThan(0);
      scene.text.forEach(expectBilingual);
      if (path.length === 3) testimony.add(scene.text.map(([text]) => text).join("\n"));
      if (path.length === 4) {
        decisions.add(scene.text[story.expansion[4].length]![0]);
        scene.choices.forEach((choice, index) => {
          if (choice.label[0] !== story.resolutions[index]!.label[0]) {
            reframedOptions.add(choice.label[0]);
            const next = advanceBook(progress, book, index);
            expect(bookScene(story, bookPath(next, book)).title).toEqual(story.endings[path[1]!]![index]!.title);
          }
        });
      }
      if (!scene.choices.length) {
        expect(path).toHaveLength(5);
        endings.add(scene.title[0]);
        outcomes.add(scene.text.map(([text]) => text).join("\n"));
        const afterBranch = scene.text.length - story.expansion[5].length;
        scene.text.slice(afterBranch - 2, afterBranch).forEach(([english]) => endingConsequences.add(english));
        const practiced = submitJournalAnswer(progress, word, word.w, undefined, 0)!;
        expect(practiced.correct).toBe(true);
        const restored = sanitizeBookCampaign(JSON.parse(JSON.stringify(practiced.progress)));
        expect(bookScene(story, bookPath(restored, book))).toEqual(scene);
        const rewound = rewindBook(restored, book, path.slice(0, 2));
        expect(bookPath(rewound, book)).toEqual(path.slice(0, 2));
        expect(rewound.journal).toEqual([[word.id, 1, 1]]);
      }
      scene.choices.forEach((choice, index) => {
        expectBilingual(choice.label);
        expectBilingual(choice.consequence);
        const next = advanceBook(progress, book, index);
        expect(next).not.toBe(progress);
        walk(next);
      });
    }

    walk(newBookCampaign());
    expect(testimony.size).toBe(8);
    expect(decisions.size).toBe(8);
    expect(reframedOptions.size).toBeGreaterThan(0);
    expect(endings.size).toBe(12);
    expect(outcomes.size).toBe(24);
    expect(endingConsequences.size).toBe(48);
  });

  it("accepts the spaced spelling of a hyphenated headword without recording an SRS miss", () => {
    const word: Word = { id: "up-to-date", w: "up-to-date", zh: "最新的", ph: "", pos: "adj.", freq: 0 };
    const result = submitJournalAnswer(newBookCampaign(), word, "  UP   TO DATE ", undefined, 0)!;
    expect(result.correct).toBe(true);
    expect(result.wordState.wrong).toBe(0);
    expect(scoreJournalAnswer(word, "up on date")).toBe(false);
  });

  it("offers actual examples when available and only records a submitted answer", () => {
    const word: Word = { id: "ice road", w: "Ice road", forms: ["ice roads"], zh: "冰路", ph: "", pos: "n.", freq: 0 };
    const example: [string, string, "tatoeba"] = ["Ice roads can open in winter.", "冰路冬天可能开放。", "tatoeba"];
    expect(journalExample(word, { "ice road": [example] })).toBe(example);
    expect(journalExample(word, {})).toBeUndefined();
    expect(journalContext("Ice roads can open in winter; an ice road may close in spring.", word, {}, {}))
      .toBe("____ can open in winter; an ____ may close in spring.");
    expect(journalContext("A winter road may close.", word, {}, {})).toBeUndefined();
    expect(scoreJournalAnswer(word, "   ")).toBeUndefined();
    expect(scoreJournalAnswer(word, "  ICE   ROAD ")).toBe(true);
    expect(scoreJournalAnswer(word, "ice roads")).toBe(false);
    const initial = newBookCampaign();
    const previous = { box: 3, due: 0, seen: 2, wrong: 1 };
    expect(submitJournalAnswer(initial, word, " ", previous, 0)).toBeUndefined();
    const failed = submitJournalAnswer(initial, word, "ice roads", previous, 0)!;
    expect(failed.progress.journal).toEqual([[word.id, 1, 0]]);
    expect(failed.wordState).toMatchObject({ box: 1, due: 43_200_000, seen: 2, wrong: 2, lapses: 1 });
    const passed = submitJournalAnswer(failed.progress, word, "Ice road", failed.wordState, 43_200_000)!;
    expect(passed.progress.journal).toEqual([[word.id, 2, 1]]);
    expect(passed.wordState).toMatchObject({ box: 2, due: 43_200_000 + 4 * 86_400_000, seen: 3, wrong: 2 });
    expect(initial.journal).toEqual([]);
  });
});
