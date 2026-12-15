import { describe, expect, it } from "vitest";
import { computeLearningReport } from "../src/core/analytics";
import { defaultState, MAX_REVIEW_LOG, sanitizeStateWithReport } from "../src/core/state";
import type { ReviewLogEntry, Word, WordState } from "../src/core/types";

const DAY_MS = 86_400_000;

const sampleWords: Word[] = [
  { id: "alpha", w: "alpha", ph: "", pos: "n", zh: "甲", freq: 1, forms: [] },
  { id: "beta", w: "beta", ph: "", pos: "n", zh: "乙", freq: 2, forms: [] },
  { id: "gamma", w: "gamma", ph: "", pos: "n", zh: "丙", freq: 3, forms: [] },
  { id: "delta", w: "delta", ph: "", pos: "n", zh: "丁", freq: 4, forms: [] },
];

describe("N1 learning analytics report", () => {
  it("computes retention buckets, 14-day forecast, and sorted leeches accurately", () => {
    const now = new Date("2026-12-15T12:00:00").getTime();
    const wordsState: Record<string, WordState> = {
      // Overdue & leech
      alpha: { box: 0, due: now - 3_600_000, seen: 2, wrong: 4 },
      // Due tomorrow & leech (fewer wrongs)
      beta: { box: 1, due: now + DAY_MS, seen: 1, wrong: 3 },
      // Due in 5 days & mastered
      gamma: { box: 5, due: now + 5 * DAY_MS, seen: 8, wrong: 0 },
      // delta untouched
    };
    const log: ReviewLogEntry[] = [
      ["alpha", now - 10 * DAY_MS, 2, 0],   // first encounter (interval=0, excluded from retention rate)
      ["alpha", now - 9 * DAY_MS, 0, 0.5],  // <1d failed
      ["beta", now - 8 * DAY_MS, 2, 0.8],   // <1d passed
      ["beta", now - 6 * DAY_MS, 2, 2.0],   // 1-3d passed
      ["gamma", now - 2 * DAY_MS, 3, 5.0],  // 4-7d passed
      ["gamma", now - DAY_MS, 1, 10.0],     // 8-15d passed (hard counts as recalled)
      ["gamma", now, 2, 20.0],              // 16d+ passed
    ];

    const report = computeLearningReport(sampleWords, wordsState, log, now);
    expect(report.totalReviews).toBe(7);
    expect(report.retentionSamples).toBe(6);
    expect(report.overallRetention).toBeCloseTo(5 / 6, 5);
    expect(report.retentionBuckets[0]).toMatchObject({ label: "<1天", total: 2, passed: 1, rate: 0.5 });
    expect(report.retentionBuckets[1]).toMatchObject({ label: "1-3天", total: 1, passed: 1, rate: 1 });
    expect(report.retentionBuckets[2]).toMatchObject({ label: "4-7天", total: 1, passed: 1, rate: 1 });
    expect(report.retentionBuckets[3]).toMatchObject({ label: "8-15天", total: 1, passed: 1, rate: 1 });
    expect(report.retentionBuckets[4]).toMatchObject({ label: "16天+", total: 1, passed: 1, rate: 1 });

    expect(report.forecast14Days).toHaveLength(14);
    expect(report.forecast14Days[0]!.count).toBe(1); // alpha overdue -> today bucket
    expect(report.forecast14Days[1]!.count).toBe(1); // beta tomorrow
    expect(report.forecast14Days[5]!.count).toBe(1); // gamma +5d
    expect(report.mastery).toEqual({ total: 4, untouched: 1, learning: 2, familiar: 0, mastered: 1 });
    expect(report.leeches.map((l) => l.w)).toEqual(["alpha", "beta"]);
  });

  it("ring-caps sanitized review logs to MAX_REVIEW_LOG and reports dropped invalid entries", () => {
    const rawLog: unknown[] = [
      ["bad", -1, 2, 1],
      ["bad-rating", 100, 9, 1],
      ...Array.from({ length: MAX_REVIEW_LOG + 12 }, (_, i) => [`w${i}`, 1_000 + i, 2, 1.5]),
    ];
    const { state, dropped } = sanitizeStateWithReport({ ...defaultState(), log: rawLog });
    expect(state.log).toHaveLength(MAX_REVIEW_LOG);
    expect(state.log![0]![0]).toBe("w12"); // keeps newest 5,000
    expect(dropped.log).toBe(14); // 2 invalid + 12 oldest trimmed
  });
});
