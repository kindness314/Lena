import { describe, expect, it } from "vitest";
import { answerBox, INTERVALS, isLeech, rateBox } from "../src/core/srs";

const DAY_MS = 86_400_000;
const HOUR_MS = 3_600_000;

describe("answerBox & rateBox", () => {
  it("promotes a correct answer to the next interval", () => {
    const now = 1_000_000;
    const next = answerBox({ box: 0, due: now, seen: 0, wrong: 0 }, true, now);
    expect(next.box).toBe(1);
    expect(next.due).toBe(now + INTERVALS[1]);
    expect(next.seen).toBe(1);
    expect(next.wrong).toBe(0);
  });

  it("grows mature box 5 stability past 30 days up to 240 days", () => {
    const now = 0;
    const first = answerBox({ box: 5, due: 0, seen: 9, wrong: 0 }, true, now);
    expect(first.box).toBe(5);
    expect(first.due).toBeGreaterThan(now + INTERVALS[5]);
    expect(first.due - now).toBeLessThanOrEqual(240 * DAY_MS);

    let state = first;
    for (let i = 0; i < 6; i++) {
      state = answerBox(state, true, state.due);
    }
    expect(state.box).toBe(5);
    expect(state.s).toBeLessThanOrEqual(240);
  });

  it("unifies miss interval to 12h across binary answerBox and flashcard again while soft-decaying mature boxes", () => {
    const now = 0;
    const low = answerBox({ box: 2, due: 0, seen: 2, wrong: 0 }, false, now);
    expect(low.box).toBe(0);
    expect(low.due).toBe(now + 12 * HOUR_MS);
    expect(low.wrong).toBe(1);

    const mature = answerBox({ box: 4, due: 0, seen: 4, wrong: 1 }, false, now);
    expect(mature.box).toBe(1);
    expect(mature.due).toBe(now + 12 * HOUR_MS);
    expect(mature.wrong).toBe(2);
    expect(mature.seen).toBe(4);
    expect(mature.lapses).toBe(1);

    const flashAgain = rateBox({ box: 4, due: 0, seen: 4, wrong: 1 }, "again", now);
    expect(flashAgain.due).toBe(low.due);
  });

  it("supports softLapse by stepping down one box instead of hard reset", () => {
    const now = 1_000_000;
    const soft = rateBox({ box: 4, due: now, seen: 6, wrong: 0, s: 15, d: 5 }, "again", now, { softLapse: true });
    expect(soft.box).toBe(3);
    expect(soft.due).toBe(now + 12 * HOUR_MS);
    expect(soft.lapses).toBe(1);
  });

  it("supports 4-grade recall ratings (again / hard / good / easy) with strict monotonicity", () => {
    const now = 1_000_000;
    for (let box = 0; box <= 5; box++) {
      const base = { box, due: now, seen: box + 1, wrong: 0 };
      const again = rateBox(base, "again", now);
      const hard = rateBox(base, "hard", now);
      const good = rateBox(base, "good", now);
      const easy = rateBox(base, "easy", now);
      expect(again.due).toBeLessThan(hard.due);
      expect(hard.due).toBeLessThan(good.due);
      expect(good.due).toBeLessThan(easy.due);
    }
  });

  it("prevents early-consolidation farming, does not inflate seen, and raises difficulty on early hard", () => {
    const now = 1_000_000;
    const future = { box: 1, due: now + 2 * DAY_MS, seen: 2, wrong: 3, s: 2, d: 5 };
    const earlyEasy = rateBox(future, "easy", now);
    expect(earlyEasy.box).toBe(1);
    expect(earlyEasy.due).toBeGreaterThan(future.due);
    // 提前巩固不再累加 seen，杜绝反复提前刷高 seen 稀释顽固词错误率
    expect(earlyEasy.seen).toBe(2);
    expect(isLeech(earlyEasy)).toBe(true);
    expect(earlyEasy.d).toBeLessThan(future.d);

    const earlyHard = rateBox(future, "hard", now);
    expect(earlyHard.seen).toBe(2);
    expect(earlyHard.d).toBeGreaterThan(future.d);

    const soonMature = { box: 3, due: now + 2 * HOUR_MS, seen: 5, wrong: 0, s: 7, d: 5 };
    const again = rateBox(soonMature, "again", now);
    const hard = rateBox(soonMature, "hard", now);
    const good = rateBox(soonMature, "good", now);
    const soonEasy = rateBox(soonMature, "easy", now);
    expect(again.due).toBeLessThan(hard.due);
    expect(hard.due).toBeLessThan(good.due);
    expect(good.due).toBeLessThan(soonEasy.due);
  });

  it("identifies leech words accurately", () => {
    expect(isLeech(undefined)).toBe(false);
    expect(isLeech({ box: 0, due: 0, seen: 0, wrong: 2 })).toBe(false);
    expect(isLeech({ box: 0, due: 0, seen: 2, wrong: 3 })).toBe(true);
    expect(isLeech({ box: 2, due: 0, seen: 5, wrong: 3 })).toBe(false);
  });
});
