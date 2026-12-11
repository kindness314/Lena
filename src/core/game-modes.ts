import { nextRound, sceneWordSet, type RoundOptions } from "./game";
import type { Sentences, SentenceSource, Word, WordState } from "./types";

export type GameMode = "match" | "spell" | "context" | "sprint";

export interface ContextQuestion {
  before: string;
  answer: string;
  after: string;
  source: SentenceSource;
  translation: string;
}

export function contextQuestion(word: Word, sentences: Sentences): ContextQuestion | undefined {
  const examples = Object.hasOwn(sentences, word.w) ? sentences[word.w] : undefined;
  if (!examples?.length) return;
  const forms = [word.w, ...(word.forms ?? [])]
    .filter((form) => form.trim())
    .sort((a, b) => b.length - a.length)
    .map((form) => form.replace(/[.*+?^${}()|[\]\\]/g, "\\$&"));
  if (!forms.length) return;
  const pattern = new RegExp(`(?<![\\p{L}\\p{N}])(?:${forms.join("|")})(?![\\p{L}\\p{N}])`, "giu");
  for (const [english, translation, source = "tatoeba"] of examples) {
    const matches = english.matchAll(pattern);
    const match = matches.next().value;
    if (!match || !matches.next().done) continue;
    const before = english.slice(0, match.index);
    const after = english.slice(match.index + match[0].length);
    if (!/\p{L}/u.test(before + after)) continue;
    return { before, answer: match[0], after, source, translation };
  }
}

export function nextGameRound(
  mode: GameMode,
  words: Word[],
  sentences: Sentences,
  state: Record<string, WordState>,
  size: number,
  options: RoundOptions = {},
): Word[] {
  const pool = mode === "context" ? words.filter((word) => contextQuestion(word, sentences)) : words;
  const includeSceneWords = options.includeSceneWords || mode === "context" || mode === "sprint" || words.every((word) => sceneWordSet().has(word.w));
  return nextRound(pool, state, size, { ...options, includeSceneWords });
}

export interface RecallScore {
  right: number;
  streak: number;
  best: number;
}

export function scoreRecall(score: RecallScore, correct: boolean): RecallScore {
  const streak = correct ? score.streak + 1 : 0;
  return { right: score.right + Number(correct), streak, best: Math.max(streak, score.best) };
}
