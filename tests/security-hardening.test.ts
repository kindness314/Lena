// @vitest-environment happy-dom
import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { describe, expect, it } from "vitest";
import {
  clearUnsavedBookCampaign,
  newBookCampaign,
  readBookCampaign,
  resetBookCampaignMemoryForTest,
  sanitizeJournal,
  writeBookCampaign,
} from "../src/core/book-campaign";
import { getWordContexts, removeWordContextsBySource, sanitizeWordContexts, writeWordContexts } from "../src/core/contexts";
import {
  initCrossTabGuard,
  isCrossTabStale,
  resetCrossTabGuardForTest,
  verifyAndBumpCrossTabRev,
} from "../src/core/cross-tab";
import { sanitizeImportedArticle, writeImportedArticles } from "../src/core/imports";
import { isSafeDictKey, validateJsonStructureBounds } from "../src/core/json-guard";
import { parseImageHeaderDimensions } from "../src/core/live2d-stage";
import { extractWikisourceParagraphs, parseNumberedTranslationBatch } from "../src/core/novels-online";
import { sanitizeWorkspacePrefs, writeWorkspacePrefs } from "../src/core/prefs";
import { dueCount, dueWords, recordWordOutcome } from "../src/core/review";
import { defaultState, exportJson, importJson, sanitizeState } from "../src/core/state";
import { currentStory } from "../src/core/story-model";
import { STORAGE_KEYS } from "../src/core/storage-keys";
import { safeExternalUrl } from "../src/core/url";
import { createVoiceClient, isVoiceSessionRoute, voiceBase } from "../src/core/voice";
import { exportWorkspaceBackup, parseWorkspaceBackup } from "../src/core/workspace-backup";
import { render, route } from "../src/router";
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

  it("hardens live2d-sandbox.html against standalone same-origin execution and wildcard postMessage", () => {
    const html = readFileSync(resolve(process.cwd(), "public/live2d-sandbox.html"), "utf8");
    expect(html).toContain("window.origin !== 'null' || window.parent === window");
    expect(html).toContain("window.localStorage");
    expect(html).not.toContain("window.parent.postMessage(Object.assign({ type: type }, payload || {}), '*')");
    expect(html).toContain("e.source !== window.parent || e.origin !== expectedOrigin");
  });

  it("handles hostile campaign.version objects without throwing and caps warning length", () => {
    const hostileObj = JSON.stringify({
      ...defaultState(),
      campaign: { version: { toString: null, valueOf: null } },
    });
    const parsedObj = parseWorkspaceBackup(hostileObj);
    expect(parsedObj.campaignMode).toBe("retain");
    expect(parsedObj.warning).toContain("v?");

    const hugeVer = JSON.stringify({
      ...defaultState(),
      campaign: { version: "9".repeat(50_000) },
    });
    const parsedHuge = parseWorkspaceBackup(hugeVer);
    expect(parsedHuge.warning).toBeDefined();
    expect(parsedHuge.warning!.length).toBeLessThan(120);
  });

  it("blocks deeply nested or token-bomb JSON before JSON.parse and rejects prototype keys", () => {
    const deep = "[".repeat(40) + "0" + "]".repeat(40);
    expect(() => validateJsonStructureBounds(deep)).toThrow(/嵌套层级过深/);
    expect(() => parseWorkspaceBackup(deep)).toThrow(/嵌套层级过深/);
    expect(() => importJson(deep)).toThrow(/嵌套层级过深/);

    expect(isSafeDictKey(" __proto__ ")).toBe(false);
    expect(isSafeDictKey(" ".repeat(200) + "a", 80)).toBe(false);
    expect(isSafeDictKey("toString")).toBe(false);
    expect(isSafeDictKey("constructor")).toBe(false);
    expect(isSafeDictKey("valueOf")).toBe(false);
    expect(isSafeDictKey("abandon")).toBe(true);

    const cleaned = sanitizeState({
      ...defaultState(),
      tasks: { "2026-12-16": true, " __proto__ ": true, toString: true, constructor: true },
    });
    expect(cleaned.tasks).toEqual({ "2026-12-16": true });
  });

  it("cascades word context removal on imported article delete and supports excluding private data from backup", () => {
    const now = 1_750_000_000_000;
    writeWordContexts(
      {
        anchor: [
          { sentence: "Private note from own article.", sourceType: "read", sourceId: "own-secret", addedAt: now },
          { sentence: "Public sentence from classic novel.", sourceType: "read", sourceId: "pg-1", addedAt: now - 10 },
        ],
      },
      { force: true },
    );
    const strippedBackup = exportWorkspaceBackup(
      defaultState(),
      newBookCampaign(),
      undefined,
      [{ id: "own-secret", title: "Secret", source: "我的导入", url: "", license: "", paragraphs: ["Private text."], category: "我的导入", level: "自定" }],
      undefined,
      { includePrivateImports: false },
    );
    const parsed = parseWorkspaceBackup(strippedBackup);
    expect(parsed.imports).toBeUndefined();
    expect(parsed.contexts?.anchor?.length).toBe(1);
    expect(parsed.contexts?.anchor?.[0]?.sourceId).toBe("pg-1");

    expect(removeWordContextsBySource("read", "own-secret")).toBe(true);
    expect(getWordContexts("anchor").map((e) => e.sourceId)).toEqual(["pg-1"]);
    localStorage.removeItem(STORAGE_KEYS.wordContexts);
  });

  it("supports skipUnsavedBuffer on writeBookCampaign and detects cross-tab monotonic revision drift", () => {
    resetBookCampaignMemoryForTest();
    resetCrossTabGuardForTest();
    localStorage.removeItem(STORAGE_KEYS.syncRev);
    initCrossTabGuard();
    expect(verifyAndBumpCrossTabRev()).toBe(true);
    // Simulate another tab advancing the monotonic revision key before storage event fires
    localStorage.setItem(STORAGE_KEYS.syncRev, "other-tab:99");
    expect(verifyAndBumpCrossTabRev()).toBe(false);
    expect(isCrossTabStale()).toBe(true);

    const dummy = { ...newBookCampaign(), translation: false };
    expect(writeBookCampaign(dummy, { skipUnsavedBuffer: true })).toBe(false);
    expect(readBookCampaign().translation).toBe(true);
    clearUnsavedBookCampaign();
    resetCrossTabGuardForTest();
    localStorage.removeItem(STORAGE_KEYS.syncRev);
  });

  it("enforces HTTPS-only without credentials on safeExternalUrl and linear slash trim on voiceBase", () => {
    expect(safeExternalUrl("https://example.com/path")).toBe("https://example.com/path");
    expect(safeExternalUrl("http://example.com/path")).toBeNull();
    expect(safeExternalUrl("https://user:pass@example.com/path")).toBeNull();
    expect(safeExternalUrl("https://example.com/\u0007bad")).toBeNull();
    expect(voiceBase("https://api.example.com/v1///")).toBe("https://api.example.com/v1");
    expect(() => voiceBase("https://api.example.com/" + "a".repeat(2100))).toThrow();
    expect(() => voiceBase("https://169.254.169.254/v1")).toThrow();
    expect(() => voiceBase("https://[fe81::1]/v1")).toThrow();
    expect(() => voiceBase("https://api.example.com/v1/.%2e/admin")).toThrow();
    expect(() => voiceBase("https://api.example.com\\v1\\..\\admin")).toThrow();
  });

  it("blocks prototype keys in chat msgs, gameQueue, log, and recordWordOutcome while allowing real word 'prototype' (M-6)", () => {
    expect(isSafeDictKey("prototype", 80)).toBe(true);
    const cleaned = sanitizeState({
      ...defaultState(),
      chat: {
        day: "not-a-date",
        msgs: [
          { id: "bad", w: "__proto__", en: "e", zh: "坏", opts: ["坏", "好"], correct: 0 },
          { id: "ok", w: "prototype", en: "A working prototype.", zh: "原型", opts: ["原型", "船"], correct: 0 },
        ],
        idx: 0,
      },
      gameQueue: ["__proto__", "constructor", "prototype"],
      log: [["__proto__", 1_750_000_000_000, 2, 1], ["prototype", 1_750_000_000_000, 2, 1]],
    });
    expect(cleaned.chat.day).toBe("");
    expect(cleaned.chat.msgs.map((m) => m.w)).toEqual(["prototype"]);
    expect(cleaned.gameQueue).toEqual(["prototype"]);
    expect(cleaned.log?.map((r) => r[0])).toEqual(["prototype"]);

    const st = defaultState();
    let saved = false;
    const fakeCtx = { state: st, save: () => { saved = true; } } as unknown as Ctx;
    recordWordOutcome(fakeCtx, "__proto__", true, 1_750_000_000_000);
    expect(saved).toBe(false);
    expect(Object.getPrototypeOf(st.words)).toBe(Object.prototype);
    expect(Object.keys(st.words)).toEqual([]);

    recordWordOutcome(fakeCtx, "prototype", true, 1_750_000_000_000);
    expect(saved).toBe(true);
    expect(st.words.prototype?.seen).toBe(1);

    // story-model currentStory guards unknown/prototype scene keys
    expect(currentStory({ scene: "__proto__" as unknown as "opening", page: 0, decisions: [], endings: [] }).scene).toBeDefined();
  });

  it("enforces cross-tab revision checks across campaign, imports, contexts, and prefs writers (M-7)", () => {
    resetBookCampaignMemoryForTest();
    resetCrossTabGuardForTest();
    localStorage.removeItem(STORAGE_KEYS.syncRev);
    initCrossTabGuard();
    expect(writeWorkspacePrefs({ reviewStyle: "quiz" })).toBe(true);
    // Simulate another tab bumping syncRev before storage event fires
    localStorage.setItem(STORAGE_KEYS.syncRev, "other-tab:777");
    expect(writeImportedArticles([])).toBe(false);
    expect(isCrossTabStale()).toBe(true);
    expect(writeWordContexts({})).toBe(false);
    expect(writeWorkspacePrefs({ reviewStyle: "flashcard" })).toBe(false);
    resetCrossTabGuardForTest();
    localStorage.removeItem(STORAGE_KEYS.syncRev);
  });

  it("splits hash query before path segments in router without double-decoding HPP (L-4)", () => {
    const app = document.createElement("div");
    app.id = "app";
    document.body.replaceChildren(app);
    let capturedReadParam: string | undefined = "unset";
    let capturedFeedParam: string | undefined = "unset";
    route("read", (p) => {
      capturedReadParam = p;
      return document.createElement("div");
    });
    route("feed", (p) => {
      capturedFeedParam = p;
      return document.createElement("div");
    });
    location.hash = "#/read?x=/import";
    render();
    expect(capturedReadParam).toBeUndefined();

    location.hash = "#/feed/all?q=a%26b=1";
    render();
    expect(capturedFeedParam).toBe("all?q=a%26b=1");
    const qs = new URLSearchParams(capturedFeedParam!.split("?", 2)[1]);
    expect(qs.get("q")).toBe("a&b=1");
    expect(qs.get("b")).toBeNull();
  });

  it("parses PNG/JPEG/WebP header dimensions before decode and hardens live2d-sandbox.html (M-1, L-5)", () => {
    // Minimal PNG IHDR header for 8192x8192 bomb
    const png = new Uint8Array(24);
    png.set([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a, 0, 0, 0, 13, 0x49, 0x48, 0x44, 0x52]);
    const dv = new DataView(png.buffer);
    dv.setUint32(16, 8192, false);
    dv.setUint32(20, 8192, false);
    expect(parseImageHeaderDimensions(png.buffer)).toEqual({ width: 8192, height: 8192 });

    const html = readFileSync(resolve(process.cwd(), "public/live2d-sandbox.html"), "utf8");
    expect(html).toContain("nativePortPost");
    expect(html).toContain("MAX_DRAWABLES = 2048");
    expect(html).toContain("MAX_FRAME_MASK_DRAWS = 512");
    expect(html).toContain("AudioContext");
  });

  it("extracts safe Wikisource paragraphs and parses numbered BYOK translation batches", () => {
    const html = `<div class="ws-noexport">Header junk</div><script>alert(1)</script><p>123</p><p>It is a truth universally acknowledged, that a single man in possession of a good fortune, must be in want of a wife.</p><p>"Yes."</p>`;
    const paras = extractWikisourceParagraphs(html);
    expect(paras).toHaveLength(2);
    expect(paras[0]).toContain("truth universally acknowledged");
    expect(paras[0]).not.toContain("alert");
    expect(paras[1]).toBe(`"Yes."`);

    expect(parseNumberedTranslationBatch("[[[0]]] 第一段译文。\n\n[[[1]]] 第二段译文。", 2)).toEqual([
      "第一段译文。",
      "第二段译文。",
    ]);
    expect(parseNumberedTranslationBatch("[[[0]]] 只有一段", 2)).toBeNull();
  });
});
