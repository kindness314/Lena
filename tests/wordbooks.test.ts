import { createHash } from "node:crypto";
import { readFileSync } from "node:fs";
import { describe, expect, it } from "vitest";
import { makeCtx } from "../src/app";
import { resolveWord } from "../src/core/annotate";
import { makeMsg } from "../src/core/messages";
import { localDay } from "../src/core/random";
import { reviewQueue } from "../src/core/review";
import { addMore, answerCurrent, enqueueWord } from "../src/core/session";
import { defaultState, exportJson, importJson } from "../src/core/state";
import type { Word } from "../src/core/types";
import { activeBookId, createPartialWordbooks, mergeSingleWordbook, type SingleWordbook, type WordbookIndex, type Wordbooks } from "../src/core/wordbooks";

const legacyFile = readFileSync("public/data/words.json");
const legacy = JSON.parse(legacyFile.toString()) as Word[];
const books = JSON.parse(readFileSync("public/data/wordbooks.json", "utf8")) as Wordbooks;
const context = (state = defaultState()) => makeCtx(state, legacy, {}, {}, {}, [], books);

const chapterSizes = [
  ["zk", 1600, "apple"],
  ["gk", 3674, "achievement"],
  ["cet4", 3844, "listener"],
  ["cet6", 2636, "deteriorate"],
  ["cet6_full", 5406, "deteriorate"],
  ["ielts", 5038, "abridge"],
  ["toefl", 6970, "abbreviate"],
] as const;

describe("wordbook content", () => {
  it("keeps the original vocabulary bytes, order, and ids", () => {
    expect(createHash("sha256").update(legacyFile).digest("hex"))
      .toBe("479bed314398ec4d6a9d19088cbe105c76901230bd0f4fd7c212212d462561a2");
    expect(context().words).toBe(legacy);
  });

  it.each(chapterSizes)("includes the full usable %s headword set", (id, count, sample) => {
    const state = defaultState();
    state.settings.book = id;
    const ctx = context(state);
    expect(ctx.words).toHaveLength(count);
    expect(ctx.targets.size).toBe(count);
    expect(ctx.targets.has(sample)).toBe(true);
    expect(ctx.words.every((word) => word.id === word.w && /\p{Script=Han}/u.test(word.zh))).toBe(true);
  });

  it("uses exact tag membership, with shared terms and book-specific terms", () => {
    const ctx = context();
    ctx.selectBook("gk");
    expect(ctx.targets.has("apple")).toBe(true);
    expect(ctx.targets.has("achievement")).toBe(true);
    ctx.selectBook("ielts");
    expect(ctx.targets.has("achievement")).toBe(true);
    expect(ctx.targets.has("abridge")).toBe(true);
    expect(ctx.targets.has("abbreviate")).toBe(false);
    ctx.selectBook("toefl");
    expect(ctx.targets.has("abridge")).toBe(true);
    expect(ctx.targets.has("apple")).toBe(false);
    ctx.selectBook("cet6_full");
    expect(ctx.targets.has("deteriorate")).toBe(true);
    expect(ctx.targets.has("system")).toBe(true);
  });
});

describe("wordbook integration", () => {
  it("restores a v1 CET6 queue and preserves both queues through backup and switching", () => {
    const day = localDay(Date.now());
    const legacyState = defaultState();
    delete legacyState.settings.book;
    const original = makeMsg(legacy.find((word) => word.w === "listener")!, legacy, {}, day);
    legacyState.chat = { day, msgs: [original], idx: 0 };
    const ctx = context(importJson(exportJson(legacyState)));
    expect(activeBookId(ctx.state)).toBe("cet6");
    expect(ctx.state.chat.msgs[0]).toEqual(original);

    ctx.selectBook("ielts");
    expect(ctx.state.chat.msgs).toEqual([]);
    ctx.regen(day);
    const first = ctx.state.chat.msgs[0];
    expect(ctx.targets.has(first.w)).toBe(true);
    answerCurrent(ctx, first.correct, first.id);
    const learned = ctx.state.words[first.w];
    const restored = context(importJson(exportJson(ctx.state)));
    expect(activeBookId(restored.state)).toBe("ielts");
    expect(restored.state.chat.idx).toBe(1);
    restored.selectBook("cet6");
    expect(restored.state.chat).toEqual(legacyState.chat);
    restored.selectBook("ielts");
    expect(restored.state.chat.idx).toBe(1);
    expect(restored.state.words[first.w]).toEqual(learned);
  });

  it("keeps shared SRS active globally across books and supports book-only scope", () => {
    const ctx = context();
    const learned = { box: 2, due: 1, seen: 3, wrong: 0 };
    ctx.state.words.deteriorate = learned;
    ctx.state.words.abbreviate = learned;
    // 默认全局复习池：即使当前在 cet6，其他词书已学到期的 abbreviate 也不会断链
    expect(reviewQueue(ctx, 2).map((msg) => msg.w).sort()).toEqual(["abbreviate", "deteriorate"]);
    // 显式按当前词书筛选时只返回 cet6 内的 deteriorate
    expect(reviewQueue(ctx, 2, 8, "book").map((msg) => msg.w)).toEqual(["deteriorate"]);
    ctx.selectBook("toefl");
    expect(reviewQueue(ctx, 2, 8, "book").map((msg) => msg.w).sort()).toEqual(["abbreviate", "deteriorate"]);
    ctx.selectBook("zk");
    expect(reviewQueue(ctx, 2).map((msg) => msg.w).sort()).toEqual(["abbreviate", "deteriorate"]);
    expect(reviewQueue(ctx, 2, 8, "book")).toEqual([]);
    expect(ctx.state.words.deteriorate).toEqual(learned);
    expect(resolveWord("abbreviating", ctx.forms, ctx.lookup)).toBe("abbreviate");
    expect(ctx.lookup.abbreviate.zh).toContain("缩写");
  });

  it("can add study words outside the legacy theme and refuses words from an inactive book", () => {
    const ctx = context();
    ctx.selectBook("toefl");
    const abbreviate = ctx.words.find((word) => word.w === "abbreviate")!;
    expect(enqueueWord(ctx, abbreviate)).toBe(true);
    expect(addMore(ctx)).toBe(5);
    expect(ctx.state.chat.msgs.every((msg) => ctx.targets.has(msg.w))).toBe(true);
    ctx.selectBook("zk");
    expect(enqueueWord(ctx, abbreviate)).toBe(false);
  });

  it("supports lazy per-book loading via wordbooks/index.json and split book files", () => {
    const index = JSON.parse(readFileSync("public/data/wordbooks/index.json", "utf8")) as WordbookIndex;
    const zkPack = JSON.parse(readFileSync("public/data/wordbooks/zk.json", "utf8")) as SingleWordbook;
    const partial = createPartialWordbooks(index.source);
    const ctx = makeCtx(defaultState(), legacy, {}, {}, {}, [], partial, {}, index.counts);
    expect(ctx.books.map((b) => b.id)).toEqual(["zk", "gk", "cet4", "cet6", "cet6_full", "ielts", "toefl"]);
    expect(ctx.books.find((b) => b.id === "zk")?.count).toBe(1600);
    // Selecting an unloaded book safely no-ops until merged
    ctx.selectBook("zk");
    expect(activeBookId(ctx.state)).toBe("cet6");
    mergeSingleWordbook(partial, "zk", zkPack);
    ctx.selectBook("zk");
    expect(activeBookId(ctx.state)).toBe("zk");
    expect(ctx.words.length).toBe(1600);
  });
});
