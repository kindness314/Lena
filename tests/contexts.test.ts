// @vitest-environment happy-dom
import { afterEach, beforeEach, describe, expect, it } from "vitest";
import { newBookCampaign } from "../src/core/book-campaign";
import {
  buildClozeFromContext,
  contextHref,
  getWordContexts,
  MAX_CONTEXT_WORDS,
  MAX_CONTEXTS_PER_WORD,
  sanitizeWordContexts,
  saveWordContext,
  scoreClozeAnswer,
} from "../src/core/contexts";
import { resetCrossTabGuardForTest } from "../src/core/cross-tab";
import { defaultState } from "../src/core/state";
import { exportWorkspaceBackup, parseWorkspaceBackup } from "../src/core/workspace-backup";

describe("N2 reading-to-memory word contexts and cloze", () => {
  beforeEach(() => {
    localStorage.clear();
    resetCrossTabGuardForTest();
  });

  afterEach(() => {
    localStorage.clear();
  });

  it("saves reading contexts with deduplication, newest-first order, and per-word cap", () => {
    for (let i = 1; i <= 5; i++) {
      expect(
        saveWordContext("deteriorate", {
          sentence: `Sample sentence ${i} where conditions deteriorate rapidly.`,
          surface: "deteriorate",
          sourceType: "read",
          sourceId: `art-${i}`,
          sourceTitle: `Book ${i}`,
          addedAt: i * 1000,
        }),
      ).toBe(true);
    }
    const list = getWordContexts("deteriorate");
    expect(list).toHaveLength(MAX_CONTEXTS_PER_WORD);
    expect(list[0]!.sourceId).toBe("art-5");
    expect(list[2]!.sourceId).toBe("art-3");

    // Re-saving an existing sentence moves it to top without duplicating
    saveWordContext("deteriorate", {
      sentence: "Sample sentence 3 where conditions deteriorate rapidly.",
      surface: "deteriorate",
      sourceType: "feed",
      sourceId: "nasa-1",
      addedAt: 9999,
    });
    const deduped = getWordContexts("deteriorate");
    expect(deduped).toHaveLength(MAX_CONTEXTS_PER_WORD);
    expect(deduped[0]!.sourceId).toBe("nasa-1");
  });

  it("builds cloze prompts from inflected surface forms and scores both surface and lemma", () => {
    const cloze = buildClozeFromContext("The bridge deteriorated over the winter.", "deteriorate", "deteriorated");
    expect(cloze).not.toBeNull();
    expect(cloze!.masked).toBe("The bridge ____ over the winter.");
    expect(cloze!.answer).toBe("deteriorated");
    expect(cloze!.hint).toContain("d");
    expect(cloze!.hint).toContain("12");

    expect(scoreClozeAnswer("Deteriorated", cloze!.answer, "deteriorate")).toBe(true);
    expect(scoreClozeAnswer("deteriorate", cloze!.answer, "deteriorate")).toBe(true);
    expect(scoreClozeAnswer("different", cloze!.answer, "deteriorate")).toBe(false);
    expect(scoreClozeAnswer("  ", cloze!.answer, "deteriorate")).toBe(false);
  });

  it("computes source return links and round-trips contexts in workspace backups", () => {
    expect(contextHref({ sentence: "Hello world.", sourceType: "read", sourceId: "11", addedAt: 1 })).toBe("#/read/11");
    expect(contextHref({ sentence: "Hello world.", sourceType: "feed", sourceId: "nasa-1", addedAt: 1 })).toBe("#/feed/nasa-1");

    saveWordContext("perch", {
      sentence: "A gull perched on the harbor rail.",
      surface: "perched",
      sourceType: "read",
      sourceId: "11",
      sourceTitle: "Alice",
      addedAt: 1234,
    });
    const raw = exportWorkspaceBackup(defaultState(), newBookCampaign());
    const parsed = parseWorkspaceBackup(raw);
    expect(parsed.contexts?.perch).toHaveLength(1);
    expect(parsed.contexts?.perch?.[0]?.sourceId).toBe("11");
  });

  it("evicts oldest words past MAX_CONTEXT_WORDS and avoids spoilers / bad boundaries", () => {
    const raw: Record<string, unknown> = {};
    for (let i = 0; i < MAX_CONTEXT_WORDS + 5; i++) {
      raw[`word${i}`] = [{ sentence: `Sentence for word${i} here.`, sourceType: "read", sourceId: "1", addedAt: i + 1 }];
    }
    const { map, dropped } = sanitizeWordContexts(raw);
    expect(Object.keys(map)).toHaveLength(MAX_CONTEXT_WORDS);
    expect(dropped).toBe(5);
    expect(map[`word${MAX_CONTEXT_WORDS + 4}`]).toBeDefined();
    expect(map.word0).toBeUndefined();

    // Multi-occurrence sentences skip cloze to avoid spoiling the answer
    expect(buildClozeFromContext("To deteriorate slowly is still to deteriorate.", "deteriorate")).toBeNull();
    // Hyphenated compounds & contractions must not be sliced mid-token
    expect(buildClozeFromContext("She is a well-known author.", "well")).toBeNull();
    expect(buildClozeFromContext("We can't leave now.", "can")).toBeNull();
    // Unsafe/reserved sourceIds fall back safely
    expect(contextHref({ sentence: "Hi.", sourceType: "read", sourceId: "import", addedAt: 1 })).toBe("#/read");
    expect(contextHref({ sentence: "Hi.", sourceType: "feed", sourceId: "a/b?x=1", addedAt: 1 })).toBe("#/feed");
  });
});
