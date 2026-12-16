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

  it("builds whole-phrase questions for Phrase Agent and blocks proper-name blanks", () => {
    const details = {
      charge: { p: [["take charge of", "掌管，负责"]] as [string, string][] },
      scale: { p: [["scale back", "按比例缩减"]] as [string, string][] },
      harbor: { p: [["in the harbor", "在港湾里"]] as [string, string][] },
      anchor: { p: [["drop anchor", "抛锚"]] as [string, string][] },
      lantern: { p: [["paper lantern", "纸灯笼"]] as [string, string][] },
    };
    const qInSentence = buildAgentQuestion(
      pool[0]!,
      pool,
      { charge: [["She decided to take charge of the whole team.", "她决定掌管整个团队。", "tatoeba"]] },
      details,
    );
    expect(qInSentence).toBeDefined();
    expect(qInSentence!.kind).toBe("phrase-sentence");
    expect(qInSentence!.before).toBe("She decided to ");
    expect(qInSentence!.answer).toBe("take charge of");
    expect(qInSentence!.after).toBe(" the whole team.");
    expect(qInSentence!.options).toHaveLength(4);
    expect(new Set(qInSentence!.options).size).toBe(4);
    expect(qInSentence!.options[qInSentence!.correctIndex]).toBe("take charge of");

    const qPhraseOnly = buildAgentQuestion(pool[0]!, pool, {}, details);
    expect(qPhraseOnly).toBeDefined();
    expect(qPhraseOnly!.kind).toBe("phrase");
    expect(qPhraseOnly!.answer).toBe("take charge of");
    expect(qPhraseOnly!.options).toHaveLength(4);
    expect(qPhraseOnly!.options[qPhraseOnly!.correctIndex]).toBe("take charge of");

    // 严禁把句中人名 Mark / Bill 当作普通词抠空
    const markWord = makeWord("mark", "标记", "n");
    const qNameBlocked = buildAgentQuestion(
      markWord,
      [markWord, ...pool],
      { mark: [["I asked Mark to bring the report.", "我让马克把报告带来。", "tatoeba"]] },
      {},
    );
    expect(qNameBlocked).toBeUndefined();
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
