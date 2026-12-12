import { describe, expect, it } from "vitest";
import {
  agentRank,
  buildAgentQuestion,
  buildBlitzPairs,
  comboMultiplier,
  evaluateWordleGuess,
  isValidEnglishGuess,
  pickWordleCandidate,
  scrambleWord,
} from "../src/core/game-arcade";
import type { Word } from "../src/core/types";

const makeWord = (w: string, zh: string, pos = "n"): Word => ({
  id: w,
  w,
  ph: "test",
  pos,
  zh,
  freq: 1,
});

const pool: Word[] = [
  makeWord("charge", "指控，费用", "n"),
  makeWord("scale", "刻度，衡量", "n"),
  makeWord("harbor", "港口", "n"),
  makeWord("anchor", "锚", "n"),
  makeWord("lantern", "灯笼", "n"),
];

describe("arcade word games engine", () => {
  it("evaluates Wordle guesses accurately including duplicate letters", () => {
    // target = "apple", guess = "allee" -> a(correct), l(present), l(absent), e(present? wait e at 4 is green!)
    expect(evaluateWordleGuess("allee", "apple")).toEqual(["correct", "present", "absent", "absent", "correct"]);
    expect(evaluateWordleGuess("scale", "scale")).toEqual(["correct", "correct", "correct", "correct", "correct"]);
    expect(evaluateWordleGuess("zzzzz", "scale")).toEqual(["absent", "absent", "absent", "absent", "absent"]);
  });

  it("picks 5-7 letter Wordle candidates and scrambles letters without keeping original order", () => {
    const picked = pickWordleCandidate(pool, new Set(["charge"]));
    expect(picked).toBeDefined();
    expect(picked!.w).not.toBe("charge");
    expect(picked!.w.length).toBeGreaterThanOrEqual(5);

    const scrambled = scrambleWord("lantern");
    expect(scrambled.slice().sort().join("")).toBe("aelnnrt");
    expect(scrambled.join("")).not.toBe("lantern");
  });

  it("builds phrase-first questions for Phrase Agent with 4 unique options", () => {
    const q = buildAgentQuestion(
      pool[0]!,
      pool,
      {},
      { charge: { p: [["take charge of", "掌管，负责"]] } },
    );
    expect(q).toBeDefined();
    expect(q!.kind).toBe("phrase");
    expect(q!.before).toBe("take ");
    expect(q!.answer).toBe("charge");
    expect(q!.after).toBe(" of");
    expect(q!.options).toHaveLength(4);
    expect(new Set(q!.options).size).toBe(4);
    expect(q!.options[q!.correctIndex]).toBe("charge");
  });

  it("mixes phrases into Word Blitz pairs without colliding Chinese labels", () => {
    const pairs = buildBlitzPairs(pool, {
      scale: { p: [["scale back", "按比例缩减"]] },
    });
    expect(pairs.length).toBe(pool.length);
    expect(pairs.some((p) => p.isPhrase && p.en === "scale back")).toBe(true);
    expect(new Set(pairs.map((p) => p.zh)).size).toBe(pairs.length);
  });

  it("scales combo multipliers and agent ranks monotonically", () => {
    expect(comboMultiplier(1)).toBe(1);
    expect(comboMultiplier(3)).toBe(2);
    expect(comboMultiplier(6)).toBe(3);
    expect(comboMultiplier(10)).toBe(4);
    expect(agentRank(0)).toBe("见习特工");
    expect(agentRank(20)).toBe("词海宗师");
  });

  it("supports deterministic Daily Wordle seeds and validates English guesses against the dictionary", () => {
    const a = pickWordleCandidate(pool, new Set(), "daily:2026-12-12");
    const b = pickWordleCandidate(pool, new Set(), "daily:2026-12-12");
    expect(a?.w).toBeDefined();
    expect(a?.w).toBe(b?.w);

    const lookup = { scale: { ph: "", pos: "n", zh: "刻度" }, harbor: { ph: "", pos: "n", zh: "港口" } };
    const forms = { scaled: "scale" };
    expect(isValidEnglishGuess("scale", "harbor", lookup, forms, pool)).toBe(true);
    expect(isValidEnglishGuess("scaled", "harbor", lookup, forms, pool)).toBe(true);
    expect(isValidEnglishGuess("harbor", "harbor", lookup, forms, pool)).toBe(true);
    expect(isValidEnglishGuess("qqqqq", "scale", lookup, forms, pool)).toBe(false);
  });
});
