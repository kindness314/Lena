import { describe, expect, it, vi } from "vitest";
import {
  advanceBook,
  bookPath,
  importLegacyCampaign,
  hasBlockedCampaignLoad,
  newBookCampaign,
  readBookCampaign,
  resetBookCampaignMemoryForTest,
  resetCorruptCampaign,
  rewindBook,
  sanitizeBookCampaign,
  writeBookCampaign,
  type BookCampaign,
} from "../src/core/book-campaign";
import { STORAGE_KEYS } from "../src/core/storage-keys";

import { hasLoadedBookChapters, loadBookChapters } from "../src/core/book-story";

describe("chapter-level story loading", () => {
  it("loads only the requested chapter expansion before other chapters are needed", async () => {
    const story = await loadBookChapters("zk", [0]);
    expect(hasLoadedBookChapters("zk", [0])).toBe(true);
    expect(story.expansion[0].length).toBeGreaterThan(0);
    await loadBookChapters("zk", [1]);
    expect(hasLoadedBookChapters("zk", [0, 1])).toBe(true);
    expect(story.expansion[1].length).toBeGreaterThan(0);
  });
});

describe("book campaign saves", () => {
  it("returns to a prior fork while preserving journal progress and other books", () => {
    let save: BookCampaign = { ...newBookCampaign(), journal: [["perch", 2, 1]] };
    for (const choice of [0, 3, 1, 0, 2]) save = advanceBook(save, "cet6", choice);
    save = advanceBook(save, "toefl", 0);
    save = rewindBook(save, "cet6", [0, 3]);
    expect(bookPath(save, "cet6")).toEqual([0, 3]);
    expect(bookPath(save, "toefl")).toEqual([0]);
    expect(save.journal).toEqual([["perch", 2, 1]]);
    save = advanceBook(save, "cet6", 0);
    expect(bookPath(save, "cet6")).toEqual([0, 3, 0]);
    expect(bookPath(rewindBook(save, "cet6", [0, 3, 1, 0]), "cet6")).toEqual([0, 3, 1, 0]);
    expect(rewindBook(save, "cet6", [0, 2, 0, 0])).toBe(save);
  });

  it("keeps distinct completed routes through rewind, replay and reload", () => {
    let save = newBookCampaign();
    const finish = (choices: number[]) => {
      for (const choice of choices) save = advanceBook(save, "cet6", choice);
    };
    finish([0, 0, 0, 0, 1]);
    save = rewindBook(save, "cet6", [0, 0]);
    finish([1, 0, 1]);
    save = rewindBook(save, "cet6", [0, 0, 1, 0]);
    finish([1]);
    const restored = sanitizeBookCampaign(JSON.parse(JSON.stringify(save)));
    expect(restored.books.cet6?.completed).toEqual([[0, 0, 0, 0, 1], [0, 0, 1, 0, 1]]);
    expect(bookPath(restored, "cet6")).toEqual([0, 0, 1, 0, 1]);
  });

  it("recognizes a saved ending and drops malformed or unfinished comparison routes", () => {
    const restored = sanitizeBookCampaign({ version: 2, books: { zk: {
      path: [0, 0, 1, 0, 1], forks: [], completed: [[0, 0], [0, 2, 0, 0, 0, 1], [0, 1, 0, 0, 0], [0, 1, 0, 0, 0]],
    } } });
    expect(restored.books.zk?.completed).toEqual([[0, 1, 0, 0, 0], [0, 0, 1, 0, 1]]);
  });

  it("migrates a completed version 1 route into the corresponding CET6 choices", () => {
    const save = importLegacyCampaign(advanceBook(newBookCampaign(), "ielts", 0), {
      version: 1, choices: ["unseal", "clinic", "protect", "testify", "retreat"], journal: [["perch", 1, 1]],
    });
    expect(bookPath(save, "cet6")).toEqual([0, 3, 1, 0, 2]);
    expect(bookPath(save, "ielts")).toEqual([0]);
    expect(bookPath(rewindBook(save, "cet6", [0, 3]), "cet6")).toEqual([0, 3]);
    expect(save.journal).toEqual([["perch", 1, 1]]);
  });

  it("repairs invalid paths and only restores valid checkpoints from a backup", () => {
    const save = sanitizeBookCampaign({
      version: 2, translation: false, journal: [["perch", 1, 1], ["bad", 2, 3]],
      books: { zk: { path: [0, 99, 0], forks: [[0, 8], [0, 1], [0, 1], [0, 2, 0]] } },
    });
    expect(bookPath(save, "zk")).toEqual([0]);
    expect(save.books.zk?.forks).toEqual([[0, 1]]);
    expect(save.translation).toBe(false);
    expect(save.journal).toEqual([["perch", 1, 1]]);
  });

  it("blocks writes on unsupported future campaign version and keeps lock if reset fails", () => {
    const store = new Map<string, string>();
    const fakeStorage = {
      get length() { return store.size; },
      key: (i: number) => [...store.keys()][i] ?? null,
      getItem: (k: string) => store.get(k) ?? null,
      setItem: (k: string, v: string) => { store.set(k, v); },
      removeItem: (k: string) => { store.delete(k); },
      clear: () => { store.clear(); },
    };
    const prevStorage = (globalThis as { localStorage?: unknown }).localStorage;
    (globalThis as { localStorage?: unknown }).localStorage = fakeStorage;
    try {
      resetBookCampaignMemoryForTest();
      const futureRaw = JSON.stringify({ version: 3, books: { cet6: { path: [0, 1] } } });
      fakeStorage.setItem(STORAGE_KEYS.campaign, futureRaw);

      readBookCampaign();
      expect(hasBlockedCampaignLoad()).toBe(true);
      expect(writeBookCampaign(newBookCampaign())).toBe(false);
      expect(fakeStorage.getItem(STORAGE_KEYS.campaign)).toBe(futureRaw);

      const spy = vi.spyOn(fakeStorage, "setItem").mockImplementation(() => {
        throw new Error("QuotaExceededError");
      });
      expect(resetCorruptCampaign()).toBe(false);
      expect(hasBlockedCampaignLoad()).toBe(true);
      spy.mockRestore();

      expect(resetCorruptCampaign()).toBe(true);
      expect(hasBlockedCampaignLoad()).toBe(false);
    } finally {
      resetBookCampaignMemoryForTest();
      if (prevStorage === undefined) delete (globalThis as { localStorage?: unknown }).localStorage;
      else (globalThis as { localStorage?: unknown }).localStorage = prevStorage;
    }
  });
});
