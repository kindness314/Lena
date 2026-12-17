import { describe, expect, it } from "vitest";
import {
  buildDay,
  cleanZh,
  extraWordSenses,
  findSenseMatchedExample,
  makeMsg,
  parseWordSenses,
  refreshPendingChatExamples,
  wordAllSenses,
} from "../src/core/messages";
import { exportJson, importJson, defaultState } from "../src/core/state";
import type { Word, WordState } from "../src/core/types";

const w = (word: string, freq: number, zh = `释义-${word}`, pos = "n"): Word => ({
  id: word,
  w: word,
  ph: "",
  pos,
  zh,
  freq,
});

const words: Word[] = [
  w("alpha", 10),
  w("beta", 20),
  w("gamma", 30),
  w("delta", 40),
  w("epsilon", 50),
];

const sentences = { alpha: [["Alpha is first.", "阿尔法第一。"]] as [string, string][] };

describe("buildDay", () => {
  const base = {
    words,
    sentences,
    quota: 3,
    newCap: 2,
    seed: "2026-10-24",
    themeWords: ["alpha", "beta", "gamma", "delta", "epsilon"],
  };

  it("prefers due reviews over new words", () => {
    const wordsState: Record<string, WordState> = {
      delta: { box: 1, due: 0, seen: 1, wrong: 0 },
      beta: { box: 1, due: 150, seen: 1, wrong: 0 },
    };
    const msgs = buildDay({ ...base, now: 100, wordsState });
    expect(msgs.map((m) => m.w)).toEqual(["delta", "alpha", "gamma"]);
  });

  it("caps new words and keeps the queue at quota", () => {
    const msgs = buildDay({ ...base, now: 0, wordsState: {}, quota: 2, newCap: 1 });
    expect(msgs).toHaveLength(1);
    expect(msgs[0].w).toBe("alpha");
  });

  it("never exceeds quota when reviews pile up", () => {
    const wordsState: Record<string, WordState> = Object.fromEntries(
      words.map((word) => [word.w, { box: 1, due: 0, seen: 1, wrong: 0 }]),
    );
    const msgs = buildDay({ ...base, now: 10, wordsState, quota: 3, newCap: 2 });
    expect(msgs).toHaveLength(3);
  });

  it("is stable for the same day seed", () => {
    const a = buildDay({ ...base, now: 0, wordsState: {} });
    const b = buildDay({ ...base, now: 999, wordsState: {} });
    expect(a).toEqual(b);
  });

  it("fills every fresh slot from the theme pool ahead of freq order", () => {
    const msgs = buildDay({ ...base, now: 0, wordsState: {}, themeWords: ["delta", "epsilon", "alpha"] });
    // newCap=2：pool 前两个词占满新词名额，freq 更高的 alpha/beta/gamma 让位
    expect(msgs.map((m) => m.w)).toEqual(["delta", "epsilon"]);
  });

  it("falls back to full book words once the theme pool is exhausted", () => {
    const msgs = buildDay({ ...base, now: 0, wordsState: {}, themeWords: ["delta"] });
    // delta 优先出列，主题池耗尽后从整本词书补足剩余 newCap 名额
    expect(msgs.map((m) => m.w)).toEqual(["delta", "alpha"]);
    expect(buildDay({ ...base, now: 0, wordsState: {}, themeWords: [] }).map((m) => m.w)).toEqual(["alpha", "beta"]);
  });

  it("ignores theme words that are already learned or unknown and fills from book", () => {
    const wordsState: Record<string, WordState> = {
      gamma: { box: 1, due: 99, seen: 1, wrong: 0 },
    };
    const msgs = buildDay({ ...base, now: 10, wordsState, themeWords: ["gamma", "delta", "no-such-word"] });
    // gamma 已学跳过，未知词忽略；delta 优先，剩余 1 个名额由词书首词 alpha 补齐
    expect(msgs.map((m) => m.w)).toEqual(["delta", "alpha"]);
  });

  it("keeps due reviews ahead of fresh words and prioritizes theme + book fallback", () => {
    const wordsState: Record<string, WordState> = {
      epsilon: { box: 1, due: 5, seen: 1, wrong: 0 },
      delta: { box: 1, due: 8, seen: 1, wrong: 0 },
    };
    const msgs = buildDay({ ...base, now: 10, wordsState, themeWords: ["epsilon", "delta", "alpha"] });
    // quota=3, newCap=2：新词占 2 席（alpha 来自主题池 + beta 来自词书补足），剩余 1 席给最早到期词 epsilon
    expect(msgs.map((m) => m.w)).toEqual(["epsilon", "alpha", "beta"]);
  });

  it("prioritizes persistent inbox words ahead of theme and book order", () => {
    const inboxWord = w("ubiquitous", 999);
    const msgs = buildDay({ ...base, now: 0, wordsState: {}, themeWords: ["delta"], inboxWords: [inboxWord] });
    expect(msgs.map((m) => m.w)).toEqual(["ubiquitous", "delta"]);
  });

  it("reserves the new-word quota so reviews cannot starve it", () => {
    // 8 个池词：3 个到期（alpha/beta/gamma），5 个未学
    const pool: Word[] = [
      w("alpha", 10),
      w("beta", 20),
      w("gamma", 30),
      w("delta", 40),
      w("epsilon", 50),
      w("zeta", 60),
      w("eta", 70),
      w("theta", 80),
    ];
    const wordsState: Record<string, WordState> = {
      alpha: { box: 1, due: 0, seen: 1, wrong: 0 },
      beta: { box: 1, due: 1, seen: 1, wrong: 0 },
      gamma: { box: 1, due: 2, seen: 1, wrong: 0 },
    };
    const msgs = buildDay({
      now: 100,
      words: pool,
      sentences,
      wordsState,
      quota: 5,
      newCap: 3,
      seed: "2026-10-25",
      themeWords: pool.map((x) => x.w),
    });
    // 新词先占 3 个名额，到期词只用剩下的 2 个；第 3 个到期词留给复习页连刷
    expect(msgs.map((m) => m.w)).toEqual(["alpha", "beta", "delta", "epsilon", "zeta"]);
    expect(msgs.filter((m) => wordsState[m.w])).toHaveLength(2);
  });

  it("never exceeds quota when the new-word cap is larger than the quota", () => {
    const msgs = buildDay({ ...base, now: 0, wordsState: {}, quota: 5, newCap: 20 });
    expect(msgs).toHaveLength(5);
    expect(new Set(msgs.map((m) => m.w)).size).toBe(5);
  });

  it("degrades to the bare word when no sentence exists", () => {
    const msg = makeMsg(words[1], words, {}, "seed");
    expect(msg.en).toBe("");
    expect(msg.opts[msg.correct]).toBe("释义-beta");
  });

  it("grades the fish sense of perch in the restaurant example", () => {
    const perch = w("perch", 680, "栖木，高位");
    const english = "Should we order the steamed perch or the beef with oyster sauce?";
    const chinese = "叫个清蒸鲈鱼好呢，还是蚝油牛肉好？";
    const msg = makeMsg(perch, words, { perch: [[english, chinese, "tatoeba"]] }, "seed");
    expect(msg.en).toBe(english);
    expect(msg.opts[msg.correct]).toBe("鲈鱼");
  });

  it("skips an example without a matching sense and uses an attested later sense", () => {
    const bank = w("bank", 250, "银行，堤岸");
    const pairs: [string, string][] = [["Bank the fire.", "把火压住。"], ["We sat on the bank.", "我们坐在堤岸上。"]];
    const msg = makeMsg(bank, words, { bank: pairs }, "seed");
    expect(msg.en).toBe("We sat on the bank.");
    expect(msg.opts[msg.correct]).toBe("堤岸");
    expect(makeMsg(bank, words, { bank: pairs.slice(0, 1) }, "seed").en).toBe("");
  });

  it("does not use the translation of how as the answer for whereby", () => {
    const whereby = w("whereby", 920, "靠什么，如何");
    const msg = makeMsg(whereby, words, { whereby: [[
      "A key issue is how to establish a virtuous circle whereby multi-stakeholder dialogue feeds into and strengthens domestic political processes.",
      "关键问题在于如何建立一个良性循环，使多方利益攸关者对话进入并加强国内政治进程。",
      "unpc",
    ]] }, "seed");
    expect(msg.en).toBe("");
    expect(msg.opts[msg.correct]).toBe("借此，通过这种方式");
  });

  it("grades propose as 求婚 even when the translation also says 打算", () => {
    const propose = w("propose", 900, "计划，打算", "v");
    const english = "I'm going to propose to her.";
    const chinese = "我打算向她求婚。";
    const msg = makeMsg(propose, words, { propose: [[english, chinese, "tatoeba"]] }, "seed");
    expect(msg.en).toBe(english);
    expect(msg.opts[msg.correct]).toBe("求婚");
  });

  it("does not grade a word using a gloss belonging to another part of the sentence", () => {
    const light = w("light", 200, "轻的，明亮的", "adj");
    const msg = makeMsg(light, words, { light: [["A light rain fell over the bright city.", "明亮的城市上空下着小雨。", "tatoeba"]] }, "seed");
    expect(msg.en).toBe("");
    expect(msg.exampleZh).toBeUndefined();
    expect(msg.opts[msg.correct]).toBe("轻的，明亮的");
  });

  it("updates a pending propose question that already has a translation", () => {
    const propose = w("propose", 900, "计划，打算", "v");
    const en = "I'm going to propose to her.";
    const exampleZh = "我打算向她求婚。";
    const old = { id: "saved-propose", w: "propose", en, exampleZh, zh: "打算", opts: ["打算", "提出"], correct: 0 };
    const chat = { day: "2026-10-24", msgs: [old], idx: 0 };
    refreshPendingChatExamples(chat, [propose, ...words], { propose: [[en, exampleZh, "tatoeba"]] });
    const [question] = chat.msgs;
    expect(question.id).toBe(old.id);
    expect(question.opts[question.correct]).toBe("求婚");
  });

  it("repairs only ungraded saved examples and keeps the corrected translation through export", () => {
    const bank = w("bank", 250, "银行，堤岸");
    const state = defaultState();
    const old = { id: "old-bank", w: "bank", en: "We sat on the bank.", zh: "银行", opts: ["银行", "学校"], correct: 0 };
    state.chat.msgs = [{ ...old, id: "graded-bank", picked: 0 }, old];
    state.chat.idx = 1;
    refreshPendingChatExamples(state.chat, [bank, ...words], { bank: [[old.en, "我们坐在堤岸上。"]] });
    const restored = importJson(exportJson(state));
    expect(restored.chat.msgs[0]).toEqual({ ...old, id: "graded-bank", picked: 0 });
    expect(restored.chat.msgs[1]).toMatchObject({ id: "old-bank", zh: "堤岸", exampleZh: "我们坐在堤岸上。" });
    expect(restored.chat.idx).toBe(1);
  });

  it("always includes exactly one correct option", () => {
    const msg = makeMsg(words[2], words, sentences, "seed");
    expect(msg.opts).toHaveLength(4);
    expect(msg.opts.filter((o) => o === "释义-gamma")).toHaveLength(1);
    expect(msg.opts[msg.correct]).toBe("释义-gamma");
  });
});

describe("cleanZh", () => {
  it("keeps the first sense and drops the part-of-speech prefix", () => {
    expect(cleanZh("n. 学习；学问\nv. 学习")).toBe("学习");
  });
});

describe("multi-sense helpers", () => {
  it("parses and deduplicates multi-sense definitions and excludes the primary sense in extras", () => {
    expect(parseWordSenses("n. 刻度，衡量；依比例决定，攀登；剥落，生水垢；刻度，衡量")).toEqual([
      "刻度，衡量",
      "依比例决定，攀登",
      "剥落，生水垢",
    ]);
    const lookup = {
      scale: { ph: "skeil", pos: "n", zh: "刻度，衡量；依比例决定，攀登；剥落，生水垢" },
    };
    expect(wordAllSenses("scale", lookup)).toEqual(["刻度，衡量", "依比例决定，攀登", "剥落，生水垢"]);
    expect(extraWordSenses("scale", "刻度，衡量", lookup)).toEqual(["依比例决定，攀登", "剥落，生水垢"]);
  });

  it("picks a corpus example whose Chinese matches a multi-character gloss of the target sense", () => {
    const picked = findSenseMatchedExample("current", "涌流，趋势", {
      current: [
        ["Look at the current list.", "看看当前的名单。"],
        ["The current trend favors clean energy.", "这一趋势有利于清洁能源。"],
      ],
    });
    expect(picked).toEqual({
      en: "The current trend favors clean energy.",
      zh: "这一趋势有利于清洁能源。",
    });
  });
});
