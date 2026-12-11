import { annotate, findLemmaMatch } from "./annotate";
import type { BookPath, JournalResult } from "./book-campaign";
import { bookScene, type BookScene } from "./book-story";
import type { BookStory, Passage } from "./book-story-types";
import { normalizeSpelling } from "./game";
import { answerBox } from "./srs";
import type { Lookup, Sentences, Word, WordState } from "./types";

export const JOURNAL_PAGE_SIZE = 20;

export function journalPage(entries: readonly Word[], page: number) {
  const start = page * JOURNAL_PAGE_SIZE;
  return { total: Math.ceil(entries.length / JOURNAL_PAGE_SIZE), entries: entries.slice(start, start + JOURNAL_PAGE_SIZE) };
}

export function journalEntries(words: readonly Word[], query = ""): readonly Word[] {
  const filter = query.trim().toLowerCase();
  if (!filter) return words;
  return words.filter(({ w, zh, forms }) => w.toLowerCase().includes(filter) || zh.includes(filter)
    || forms?.some(form => form.toLowerCase().includes(filter)));
}

type PassageVocabulary = Map<string, { word: Word; english: string }>;
const vocabularyIndexes = new WeakMap<readonly Word[], {
  forms: Record<string, string>;
  lookup: Record<string, Lookup>;
  words: Map<string, Word>;
  targets: Set<string>;
  passages: WeakMap<Passage, PassageVocabulary>;
}>();

export function chapterVocabulary(passages: readonly Passage[], words: readonly Word[], forms: Record<string, string>, lookup: Record<string, Lookup>) {
  let index = vocabularyIndexes.get(words);
  if (!index || index.forms !== forms || index.lookup !== lookup) {
    const byKey = new Map(words.map(word => [word.w, word]));
    index = { forms, lookup, words: byKey, targets: new Set(byKey.keys()), passages: new WeakMap() };
    vocabularyIndexes.set(words, index);
  }

  const hits: PassageVocabulary = new Map();
  for (const passage of passages) {
    let matches = index.passages.get(passage);
    if (!matches) {
      matches = new Map();
      for (const english of passage[0].split(/(?<!\b(?:Mr|Ms|Mrs|Dr)\.)(?<=[.!?][”’"]?)\s+(?=[A-Z“‘"])/u)) {
        for (const token of annotate(english, forms, lookup, index.targets)) {
          if (!token.word || matches.has(token.word)) continue;
          const word = index.words.get(token.word);
          if (word) matches.set(token.word, { word, english });
        }
      }
      index.passages.set(passage, matches);
    }
    for (const [word, match] of matches) if (!hits.has(word)) hits.set(word, match);
  }
  return hits;
}

export interface ChapterPractice {
  scene: BookScene;
  entries: { word: Word; english?: string }[];
  sceneCount: number;
}

const CAMPAIGN_CHAPTERS = 6;

export function routeVocabulary(story: BookStory, path: BookPath, words: readonly Word[], forms: Record<string, string>, lookup: Record<string, Lookup>): ChapterPractice[] {
  const seen = new Set<string>();
  const chapters: ChapterPractice[] = [];
  for (let index = 0; index <= path.length; index++) {
    const scene = bookScene(story, path.slice(0, index));
    const hits = chapterVocabulary(scene.text, words, forms, lookup);
    const entries: ChapterPractice["entries"] = [...hits.values()];
    for (const { word } of entries) seen.add(word.id);

    // Each word has a home chapter in book order. Earlier scenes can cover it
    // first, and upcoming choices never affect assignments already shown.
    for (let home = index; home < words.length; home += CAMPAIGN_CHAPTERS) {
      const word = words[home]!;
      if (!seen.has(word.id)) entries.push({ word });
    }
    chapters.push({ scene, entries, sceneCount: hits.size });
  }
  return chapters;
}

export function journalExample(word: Word, sentences: Sentences) {
  const lower = word.w.toLowerCase();
  const pairs = Object.hasOwn(sentences, lower)
    ? sentences[lower]
    : Object.hasOwn(sentences, word.id)
      ? sentences[word.id]
      : undefined;
  return Array.isArray(pairs) ? pairs.find(([text]) => !!text.trim()) : undefined;
}

export function journalContext(text: string, word: Word, forms: Record<string, string>, lookup: Record<string, Lookup>): string | undefined {
  let context = text;
  for (const term of [word.w, ...(word.forms ?? [])]) {
    if (!term.trim()) continue;
    let hit = findLemmaMatch(context, term, forms, lookup);
    while (hit) {
      context = `${context.slice(0, hit.index)}____${context.slice(hit.index + hit.length)}`;
      hit = findLemmaMatch(context, term, forms, lookup);
    }
  }
  return context === text ? undefined : context;
}

export function scoreJournalAnswer(word: Word, input: string): boolean | undefined {
  const response = normalizeSpelling(input.normalize("NFKC").replace(/[’‘]/g, "'"));
  if (!response) return undefined;
  const expected = normalizeSpelling(word.w.normalize("NFKC").replace(/[’‘]/g, "'"));
  return response === expected;
}

export function recordJournalAttempt<T extends { journal: readonly JournalResult[] }>(progress: T, wordId: string, correct: boolean): T {
  const index = progress.journal.findIndex(([id]) => id === wordId);
  const result: JournalResult = [wordId, 1, Number(correct)];
  const journal = progress.journal.slice();
  if (index < 0) {
    journal.push(result);
  } else {
    const [, attempts, solved] = journal[index]!;
    if (attempts === Number.MAX_SAFE_INTEGER) return progress;
    result[1] += attempts;
    result[2] += solved;
    journal[index] = result;
  }
  return { ...progress, journal };
}

export function submitJournalAnswer<T extends { journal: readonly JournalResult[] }>(progress: T, word: Word, input: string, current: WordState | undefined, now: number) {
  const correct = scoreJournalAnswer(word, input);
  if (correct === undefined) return undefined;
  return {
    correct,
    progress: recordJournalAttempt(progress, word.id, correct),
    wordState: answerBox(current ?? { box: 0, due: now, seen: 0, wrong: 0 }, correct, now),
  };
}
