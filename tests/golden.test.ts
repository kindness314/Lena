import { readFileSync } from "node:fs";
import path from "node:path";
import { describe, expect, it } from "vitest";
import {
  advanceBook,
  importLegacyCampaign,
  newBookCampaign,
  rewindBook,
  sanitizeBookCampaign,
  type BookCampaign,
} from "../src/core/book-campaign";
import { formatDue } from "../src/core/review";
import { answerBox, isLeech, rateBox, type RecallRating } from "../src/core/srs";
import type { WordState } from "../src/core/types";
import { voiceBase } from "../src/core/voice";
import { parseWorkspaceBackup } from "../src/core/workspace-backup";
import { computeWebEyeRenderWeights } from "../src/core/live2d-stage";
import { comboMultiplier, evaluateWordleGuess } from "../src/core/game-arcade";
import { SHARED_SPEC } from "../src/shared/spec";

function readGolden<T>(name: string): T {
  return JSON.parse(readFileSync(path.join(process.cwd(), "tests", "golden", name), "utf8")) as T;
}

describe("cross-platform golden parity (Web side)", () => {
  it("matches every SRS vector in tests/golden/srs.json", () => {
    const fixture = readGolden<{
      rateCases: Array<{
        label: string;
        input: WordState;
        rating: RecallRating;
        now: number;
        early: boolean;
        softLapse: boolean;
        expected: WordState;
      }>;
      answerCases: Array<{
        label: string;
        input: WordState;
        correct: boolean;
        now: number;
        expected: WordState;
      }>;
      leechCases: Array<{ input: WordState; expected: boolean }>;
      formatDueCases: Array<{ diffMs: number; now: number; expected: string }>;
    }>("srs.json");

    for (const c of fixture.rateCases) {
      expect(rateBox(c.input, c.rating, c.now, { early: c.early, softLapse: c.softLapse }), c.label).toEqual(c.expected);
    }
    for (const c of fixture.answerCases) {
      expect(answerBox(c.input, c.correct, c.now), c.label).toEqual(c.expected);
    }
    for (const c of fixture.leechCases) {
      expect(isLeech(c.input)).toBe(c.expected);
    }
    for (const c of fixture.formatDueCases) {
      expect(formatDue(c.now + c.diffMs, c.now)).toBe(c.expected);
    }
  });

  it("matches campaign progression, legacy v1 migration, and sanitization vectors", () => {
    const fixture = readGolden<{
      advancedAndRewound: { afterAdvance: BookCampaign; afterRewind: BookCampaign };
      legacyMigration: { base: BookCampaign; legacyRaw: unknown; expected: BookCampaign };
      sanitizeDirty: { raw: unknown; expected: BookCampaign };
    }>("campaign.json");

    let camp = newBookCampaign();
    for (const choice of [0, 3, 1, 0, 2]) camp = advanceBook(camp, "cet6", choice);
    camp = advanceBook(camp, "ielts", 0);
    expect(camp).toEqual(fixture.advancedAndRewound.afterAdvance);
    expect(rewindBook(camp, "cet6", [0, 3])).toEqual(fixture.advancedAndRewound.afterRewind);
    expect(importLegacyCampaign(fixture.legacyMigration.base, fixture.legacyMigration.legacyRaw)).toEqual(
      fixture.legacyMigration.expected,
    );
    expect(sanitizeBookCampaign(fixture.sanitizeDirty.raw)).toEqual(fixture.sanitizeDirty.expected);
  });

  it("matches backup round-trip, legacy migration, and invalid payload rejection", () => {
    const fixture = readGolden<{
      roundTrip: {
        raw: string;
        expectedWordsCount: number;
        expectedBook: string;
        expectedQuota: number;
        expectedInboxWords: string[];
        expectedIeltsPath: number[];
        expectedJournalCount: number;
      };
      legacyBackup: {
        raw: string;
        existingCampaign: BookCampaign;
        expectedCet6Path: number[];
        expectedToeflPath: number[];
      };
      invalidPayloads: string[];
    }>("backup.json");

    const parsed = parseWorkspaceBackup(fixture.roundTrip.raw);
    expect(Object.keys(parsed.state.words).length).toBe(fixture.roundTrip.expectedWordsCount);
    expect(parsed.state.settings.book).toBe(fixture.roundTrip.expectedBook);
    expect(parsed.state.settings.quota).toBe(fixture.roundTrip.expectedQuota);
    expect((parsed.state.inbox ?? []).map((i) => i.w)).toEqual(fixture.roundTrip.expectedInboxWords);
    expect(parsed.campaign?.books.ielts?.path ?? []).toEqual(fixture.roundTrip.expectedIeltsPath);
    expect(parsed.campaign?.journal.length ?? 0).toBe(fixture.roundTrip.expectedJournalCount);

    const legacy = parseWorkspaceBackup(fixture.legacyBackup.raw, fixture.legacyBackup.existingCampaign);
    expect(legacy.campaign?.books.cet6?.path ?? []).toEqual(fixture.legacyBackup.expectedCet6Path);
    expect(legacy.campaign?.books.toefl?.path ?? []).toEqual(fixture.legacyBackup.expectedToeflPath);

    for (const bad of fixture.invalidPayloads) {
      expect(() => parseWorkspaceBackup(bad)).toThrow();
    }
  });

  it("matches voice URL normalization and rejection rules", () => {
    const fixture = readGolden<{
      validHttps: Array<{ raw: string; expected: string }>;
      rejectedBoth: string[];
    }>("voice-urls.json");

    for (const { raw, expected } of fixture.validHttps) {
      expect(voiceBase(raw)).toBe(expected);
    }
    for (const bad of fixture.rejectedBoth) {
      expect(() => voiceBase(bad)).toThrow();
    }
  });

  it("matches SharedSpec, Live2D eye weights, Wordle, and combo vectors in parity-extra.json", () => {
    const fixture = readGolden<{
      sharedSpec: typeof SHARED_SPEC;
      eyeSamples: Array<{ blink: number; expected: ReturnType<typeof computeWebEyeRenderWeights> }>;
      wordleCases: Array<{ guess: string; target: string; expected: string[] }>;
      comboCases: Array<{ streak: number; expected: number }>;
    }>("parity-extra.json");

    expect(SHARED_SPEC).toEqual(fixture.sharedSpec);
    for (const s of fixture.eyeSamples) {
      expect(computeWebEyeRenderWeights(s.blink)).toEqual(s.expected);
    }
    for (const w of fixture.wordleCases) {
      expect(evaluateWordleGuess(w.guess, w.target)).toEqual(w.expected);
    }
    for (const c of fixture.comboCases) {
      expect(comboMultiplier(c.streak)).toBe(c.expected);
    }
  });
});
