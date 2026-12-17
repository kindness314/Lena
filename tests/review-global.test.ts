import { describe, expect, it, vi } from "vitest";
import type { Ctx } from "../src/app";
import {
  dueCount,
  dueWords,
  mistakeWords,
  recentWords,
  recordWordOutcome,
  todayStudyProgress,
} from "../src/core/review";
import { enqueueInbox, removeInbox } from "../src/core/session";
import { defaultState } from "../src/core/state";
import type { Word } from "../src/core/types";

const activeWords: Word[] = [
  { id: "alpha", w: "alpha", ph: "ˈælfə", pos: "n", zh: "甲", freq: 1, forms: [] },
  { id: "beta", w: "beta", ph: "ˈbiːtə", pos: "n", zh: "乙", freq: 2, forms: [] },
];

function makeGlobalCtx(): Ctx {
  const state = defaultState();
  state.chat = { day: "2026-12-18", msgs: [], idx: 0 };
  state.words = {
    alpha: { box: 1, due: 1_000, seen: 2, wrong: 0 },
    ephemeral: { box: 2, due: 500, seen: 2, wrong: 2 },
    serendipity: { box: 1, due: 9_000, seen: 1, wrong: 0 },
  };
  return {
    state,
    words: activeWords,
    lookup: {
      alpha: { ph: "ˈælfə", pos: "n", zh: "甲" },
      beta: { ph: "ˈbiːtə", pos: "n", zh: "乙" },
      ephemeral: { ph: "ɪˈfemərəl", pos: "adj", zh: "短暂的" },
      serendipity: { ph: "ˌserənˈdɪpəti", pos: "n", zh: "意外发现珍奇事物的运气" },
    },
    forms: {},
    sentences: {},
    details: {},
    articles: [],
    targets: new Set(activeWords.map((w) => w.id)),
    books: [],
    selectBook: vi.fn(),
    save: vi.fn(),
    regen: vi.fn(),
  };
}

describe("global review pool, persistent inbox & unified today goal", () => {
  it("includes learned words from other books in global due/mistake/recent pools", () => {
    const ctx = makeGlobalCtx();
    expect(dueCount(ctx, 2_000, "all")).toBe(2);
    expect(dueCount(ctx, 2_000, "book")).toBe(1);
    expect(dueWords(ctx.words, ctx.state.words, 2_000, ctx.lookup).map((w) => w.w)).toEqual(["ephemeral", "alpha"]);
    expect(mistakeWords(ctx.words, ctx.state.words, ctx.lookup).map((w) => w.w)).toEqual(["ephemeral"]);
    expect(recentWords(ctx.words, ctx.state.words, 2_000, ctx.lookup).map((w) => w.w)).toEqual(["serendipity"]);
  });

  it("persists inbox words across operations and clears them once answered", () => {
    const ctx = makeGlobalCtx();
    expect(enqueueInbox(ctx, "serendipity", { source: "read", ctxEn: "Pure serendipity." })).toBe(true);
    expect(enqueueInbox(ctx, "serendipity")).toBe(false);
    expect(ctx.state.inbox?.map((i) => i.w)).toEqual(["serendipity"]);

    recordWordOutcome(ctx, "serendipity", "good", Date.parse("2026-12-18T10:00:00"));
    expect(ctx.state.inbox).toBeUndefined();

    expect(enqueueInbox(ctx, "beta", { source: "manual" })).toBe(true);
    expect(removeInbox(ctx, "beta")).toBe(true);
    expect(ctx.state.inbox).toBeUndefined();
  });

  it("counts all study answers (chat + review/game) in todayStudyProgress", () => {
    const ctx = makeGlobalCtx();
    const t = Date.parse("2026-12-18T10:00:00");
    recordWordOutcome(ctx, "alpha", "good", t);
    recordWordOutcome(ctx, "ephemeral", "hard", t + 1000);
    const prog = todayStudyProgress(ctx.state, t + 5000);
    expect(prog.total).toBe(2);
    expect(prog.chat).toBe(0);
    expect(prog.other).toBe(2);
  });
});
