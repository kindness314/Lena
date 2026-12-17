// AUTO-GENERATED from src/shared/spec.json by scripts/gen-shared-spec.mjs. DO NOT EDIT DIRECTLY.

export const SHARED_SPEC = {
  quotaMin: 5,
  quotaMax: 30,
  quotaPresets: [5, 8, 12, 16, 20] as readonly number[],
  visitDaysMax: 365,
  inboxMax: 500,
  reviewRetryMax: 2,
  blitzWavePairs: 6,
  blitzTotalSec: 60,
  blitzComboBonusMinStreak: 3,
  blitzComboBonusSec: 1.2,
  blitzClearBonusSec: 5,
  agentQuestionSec: 15,
  wordleGoodMaxAttempts: 4,
  wordleGoodMaxHints: 1,
  readOnlyUnknownDefault: true,
  importParagraphMaxChars: 3000,
  importParagraphTargetChars: 2400,
} as const;
