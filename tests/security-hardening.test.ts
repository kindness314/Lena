// @vitest-environment happy-dom
import { describe, expect, it } from "vitest";
import { newBookCampaign, sanitizeJournal } from "../src/core/book-campaign";
import { getWordContexts, sanitizeWordContexts, writeWordContexts } from "../src/core/contexts";
import { sanitizeImportedArticle } from "../src/core/imports";
import { sanitizeWorkspacePrefs } from "../src/core/prefs";
import { dueCount, dueWords } from "../src/core/review";
import { defaultState, exportJson, importJson, sanitizeState } from "../src/core/state";
import { STORAGE_KEYS } from "../src/core/storage-keys";
import { createVoiceClient, isVoiceSessionRoute } from "../src/core/voice";
import { exportWorkspaceBackup, parseWorkspaceBackup } from "../src/core/workspace-backup";
import type { Ctx } from "../src/app";

describe("security hardening regressions", () => {
  it("enforces UTF-8 byte budget on workspace backup & state import", () => {
    // 2.5M 个 3 字节中文字符 = 7.5 MB UTF-8（虽然 UTF-16 length 仅 2.5M < 6M）
    const oversizedUtf8 = `"${"汉".repeat(2_200_000)}"`;
    expect(() => parseWorkspaceBackup(oversizedUtf8)).toThrow(/过大/);
    expect(() => importJson(oversizedUtf8)).toThrow(/过大/);
  });

  it("caps unbounded chat messages, options, timestamps, counters, and journal entries", () => {
    const msgs = Array.from({ length: 350 }, (_, i) => ({
      id: `m-${i}`,
      w: "anchor",
      en: "A".repeat(1200),
      zh: "锚".repeat(500),
      opts: Array.from({ length: 20 }, (_, j) => `opt-${j}-${"x".repeat(400)}`),
      correct: 0,
    }));
    const cleaned = sanitizeState({
      v: 1,
      words: {
        anchor: {
          box: 4,
          due: Number.MAX_SAFE_INTEGER,
          seen: Number.MAX_SAFE_INTEGER,
          wrong: Number.MAX_SAFE_INTEGER,
          lapses: Number.MAX_SAFE_INTEGER,
          last: Number.MAX_SAFE_INTEGER,
        },
      },
      chat: { day: "2026-12-16", msgs, idx: 999 },
      storySceneId: "s".repeat(500),
      goals: [{ id: "g".repeat(200), name: "n".repeat(200), date: "2026-12-31" }],
      settings: { quota: 12, newCap: 8, sound: true },
      reads: { a1: Number.MAX_SAFE_INTEGER },
      tasks: {},
    });

    expect(cleaned.chat.msgs.length).toBe(200);
    expect(cleaned.chat.msgs[0]!.opts.length).toBe(8);
    expect(cleaned.chat.msgs[0]!.en.length).toBeLessThanOrEqual(500);
    expect(cleaned.chat.msgs[0]!.zh.length).toBeLessThanOrEqual(300);
    expect(cleaned.chat.idx).toBe(200);
    expect(cleaned.words.anchor!.due).toBeLessThanOrEqual(4_102_444_800_000);
    expect(cleaned.reads.a1).toBeLessThanOrEqual(1_000_000);
    expect(cleaned.words.anchor!.seen).toBeLessThanOrEqual(1_000_000);
    expect(cleaned.words.anchor!.wrong).toBeLessThanOrEqual(1_000_000);
    expect(cleaned.words.anchor!.lapses).toBeLessThanOrEqual(1_000_000);
    expect(cleaned.storySceneId.length).toBeLessThanOrEqual(120);
    expect(cleaned.goals[0]!.name.length).toBeLessThanOrEqual(80);

    const journal = sanitizeJournal([["anchor", 9_999_999, 8_888_888]]);
    expect(journal).toEqual([["anchor", 1_000_000, 1_000_000]]);

    const ctx = sanitizeWordContexts({
      anchor: [{ sentence: "An anchor holds the ship.", sourceType: "read", sourceId: "own-1", addedAt: Number.MAX_SAFE_INTEGER }],
    });
    expect(ctx.map.anchor![0]!.addedAt).toBeLessThanOrEqual(4_102_444_800_000);

    const prefs = sanitizeWorkspacePrefs({ arcadeBest: { sprint: Number.MAX_SAFE_INTEGER } });
    expect(prefs.arcadeBest!.sprint).toBeLessThanOrEqual(1_000_000);
  });

  it("harmonizes own/user_ private import IDs and rejects unsafe ID characters", () => {
    const webArt = sanitizeImportedArticle({ id: "own-123_abc", title: "T", paragraphs: ["Hello world."] }, "own-0");
    expect(webArt?.id).toBe("own-123_abc");

    const androidArt = sanitizeImportedArticle({ id: "user_1710000000_1234", title: "T", paragraphs: ["Hello world."] }, "own-0");
    expect(androidArt?.id).toBe("user_1710000000_1234");

    const badTraversal = sanitizeImportedArticle({ id: "own/../evil", title: "T", paragraphs: ["Hello world."] }, "own-fallback");
    expect(badTraversal?.id).toBe("own-fallback");

    const builtinShadow = sanitizeImportedArticle({ id: "a1", title: "T", paragraphs: ["Hello world."] }, "own-fallback");
    expect(builtinShadow?.id).toBe("own-fallback");
  });

  it("handles query parameters in isVoiceSessionRoute and enforces voice JSON size/content-type caps", async () => {
    expect(isVoiceSessionRoute("#/voice?mode=1")).toBe(true);
    expect(isVoiceSessionRoute("#/chat?tab=daily")).toBe(true);
    expect(isVoiceSessionRoute("#/read?id=a1")).toBe(false);

    const oversizedClient = createVoiceClient(
      { baseUrl: "https://provider.example/v1", chatModel: "m", sttModel: "s", ttsModel: "t", voice: "v" },
      "sk-test",
      async () =>
        new Response("x".repeat(2 * 1024 * 1024 + 64), {
          status: 200,
          headers: { "content-type": "application/json" },
        }),
    );
    await expect(oversizedClient.chat([{ role: "user", content: "hi" }])).rejects.toThrow(/过大/);

    const htmlClient = createVoiceClient(
      { baseUrl: "https://provider.example/v1", chatModel: "m", sttModel: "s", ttsModel: "t", voice: "v" },
      "sk-test",
      async () =>
        new Response("<html>login</html>", {
          status: 200,
          headers: { "content-type": "text/html" },
        }),
    );
    await expect(htmlClient.chat([{ role: "user", content: "hi" }])).rejects.toThrow(/有效的 JSON/);
  });

  it("exports compact backup within 6 MB self-import cap and keeps readerProgress up to 5000", () => {
    const state = defaultState();
    for (let i = 0; i < 15_000; i++) {
      state.words[`word_${i}`] = { box: 3, due: 1_750_000_000_000, seen: 5, wrong: 1, lapses: 0, last: 1_749_000_000_000 };
    }
    state.log = Array.from({ length: 5_000 }, (_, i) => [`word_${i % 1000}`, 1_749_000_000_000 + i, 2, 1.5]);
    const raw = exportWorkspaceBackup(state, newBookCampaign());
    expect(new TextEncoder().encode(raw).byteLength).toBeLessThan(6 * 1024 * 1024);
    expect(raw.includes("\n  ")).toBe(false);
    expect(exportJson(state).includes("\n  ")).toBe(false);
    const parsed = parseWorkspaceBackup(raw);
    expect(Object.keys(parsed.state.words).length).toBe(15_000);

    const progress: Record<string, number> = {};
    for (let i = 0; i < 2_500; i++) progress[`art-${i}`] = i % 101;
    const prefs = sanitizeWorkspacePrefs({ readerProgress: progress });
    expect(Object.keys(prefs.readerProgress ?? {}).length).toBe(2_500);
  });

  it("matches dueWords length with O(N) dueCount and keeps wordContexts cache coherent", () => {
    const now = 1_750_000_000_000;
    const state = defaultState();
    state.words.alpha = { box: 1, due: now - 1000, seen: 2, wrong: 0 };
    state.words.beta = { box: 2, due: now + 60_000, seen: 2, wrong: 0 };
    state.words.gamma = { box: 0, due: now - 1000, seen: 0, wrong: 0 };
    const words = [
      { id: "alpha", w: "alpha", ph: "", pos: "n", zh: "甲", freq: 1 },
      { id: "alpha", w: "alpha", ph: "", pos: "n", zh: "甲", freq: 2 },
      { id: "beta", w: "beta", ph: "", pos: "n", zh: "乙", freq: 3 },
      { id: "gamma", w: "gamma", ph: "", pos: "n", zh: "丙", freq: 4 },
    ];
    const fakeCtx = { words, state } as unknown as Ctx;
    expect(dueCount(fakeCtx, now)).toBe(dueWords(words, state.words, now).length);
    expect(dueCount(fakeCtx, now)).toBe(1);

    writeWordContexts({
      Alpha: [{ sentence: "Alpha test sentence from article.", sourceType: "read", sourceId: "own-1", addedAt: now }],
    }, { force: true });
    expect(getWordContexts("alpha").length).toBe(1);
    localStorage.setItem(
      STORAGE_KEYS.wordContexts,
      JSON.stringify({
        Beta: [{ sentence: "External update reflected immediately.", sourceType: "read", sourceId: "own-2", addedAt: now }],
      }),
    );
    expect(getWordContexts("alpha")).toEqual([]);
    expect(getWordContexts("beta").length).toBe(1);
    localStorage.removeItem(STORAGE_KEYS.wordContexts);
  });

  it("rejects oversized audio speech response by content-length before streaming", async () => {
    let cancelled = false;
    const body = new ReadableStream({
      cancel() {
        cancelled = true;
      },
    });
    const client = createVoiceClient(
      { baseUrl: "https://provider.example/v1", chatModel: "m", sttModel: "s", ttsModel: "t", voice: "v" },
      "sk-test",
      async () =>
        new Response(body, {
          status: 200,
          headers: { "content-type": "audio/mpeg", "content-length": String(9 * 1024 * 1024) },
        }),
    );
    await expect(client.speech("hello")).rejects.toThrow(/过大/);
    expect(cancelled).toBe(true);
  });
});
