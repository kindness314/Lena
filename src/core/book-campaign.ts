import { BOOK_IDS, type BookId } from "./wordbooks";

export type JournalResult = [wordId: string, attempts: number, correct: number];
export type BookPath = readonly number[];
interface BookProgress {
  path: BookPath;
  forks: readonly BookPath[];
  completed?: readonly BookPath[];
  /** 已读完共通扩张段的章节索引（0..5），用于二周目「跳过已读」 */
  readChapters?: readonly number[];
}
export interface BookCampaign {
  version: 2;
  books: Partial<Record<BookId, BookProgress>>;
  translation: boolean;
  journal: readonly JournalResult[];
}

const storageKey = "lena.campaign";
const emptyPath: BookPath = [];
const choiceCounts = [1, 4, 2, 1, 3];
const legacyChoices = [["unseal"], ["ferry", "gate", "school", "clinic"], ["publish", "protect"], ["testify"], ["commons", "charter", "retreat"]];
let unsaved: BookCampaign | undefined;

export function newBookCampaign(): BookCampaign {
  return { version: 2, books: {}, translation: true, journal: [] };
}

export function bookPath(save: BookCampaign, book: BookId): BookPath {
  return save.books[book]?.path ?? emptyPath;
}

export function sameBookPath(first: BookPath, second: BookPath): boolean {
  return first.length === second.length && first.every((choice, index) => choice === second[index]);
}

function isChoice(depth: number, value: unknown): value is number {
  const count = choiceCounts[depth];
  return count !== undefined && typeof value === "number" && Number.isInteger(value) && value >= 0 && value < count;
}

function isFork(path: BookPath): boolean {
  return (choiceCounts[path.length] ?? 0) > 1;
}

function withBook(save: BookCampaign, book: BookId, progress: BookProgress): BookCampaign {
  return { ...save, books: { ...save.books, [book]: progress } };
}

function rememberEnding(progress: BookProgress): BookProgress {
  if (progress.path.length !== choiceCounts.length || progress.completed?.some(path => sameBookPath(path, progress.path))) return progress;
  return { ...progress, completed: [...(progress.completed ?? []), progress.path] };
}

export function hasReadChapterCommon(save: BookCampaign, book: BookId, depth: number): boolean {
  return Boolean(save.books[book]?.readChapters?.includes(depth));
}

export function markChapterCommonRead(save: BookCampaign, book: BookId, depth: number): BookCampaign {
  if (!Number.isInteger(depth) || depth < 0 || depth > choiceCounts.length) return save;
  const current = save.books[book] ?? { path: emptyPath, forks: [] };
  if (current.readChapters?.includes(depth)) return save;
  const readChapters = [...(current.readChapters ?? []), depth].sort((a, b) => a - b);
  return withBook(save, book, { ...current, readChapters });
}

export function endingStats(save: BookCampaign, book: BookId): { routes: number; endings: number } {
  const completed = save.books[book]?.completed ?? [];
  const uniqueEndings = new Set(completed.map(route => `${route[1]}:${route[4]}`));
  return { routes: completed.length, endings: uniqueEndings.size };
}

export function advanceBook(save: BookCampaign, book: BookId, choice: number): BookCampaign {
  const path = bookPath(save, book);
  if (!isChoice(path.length, choice)) return save;
  const forks = save.books[book]?.forks ?? [];
  return withBook(save, book, rememberEnding({
    ...save.books[book],
    path: [...path, choice],
    forks: isFork(path) && !forks.some(fork => sameBookPath(fork, path)) ? [...forks, path] : forks,
  }));
}

export function rewindBook(save: BookCampaign, book: BookId, path: BookPath): BookCampaign {
  const progress = save.books[book];
  if (!progress || sameBookPath(path, progress.path)) return save;
  if (!path.length) return withBook(save, book, { ...progress, path: emptyPath });
  const checkpoint = progress.forks.find(fork => sameBookPath(fork, path));
  return checkpoint ? withBook(save, book, { ...progress, path: checkpoint }) : save;
}

function readPath(value: unknown): BookPath {
  if (!Array.isArray(value)) return emptyPath;
  const path: number[] = [];
  for (const index of value) {
    if (!isChoice(path.length, index)) break;
    path.push(index);
  }
  return path;
}

export function sanitizeJournal(raw: unknown): JournalResult[] {
  if (!Array.isArray(raw)) return [];
  const journal: JournalResult[] = [];
  const ids = new Set<string>();
  for (const row of raw) {
    if (!Array.isArray(row) || row.length !== 3) continue;
    const [id, attempts, correct] = row;
    if (typeof id !== "string" || !id.trim() || ids.has(id)) continue;
    if (!Number.isSafeInteger(attempts) || attempts < 1 || !Number.isSafeInteger(correct) || correct < 0 || correct > attempts) continue;
    ids.add(id);
    journal.push([id, attempts, correct]);
  }
  return journal;
}

export function importLegacyCampaign(current: BookCampaign, raw: unknown): BookCampaign {
  if (!raw || typeof raw !== "object" || !("version" in raw) || raw.version !== 1) return current;
  let migrated = withBook(current, "cet6", { path: emptyPath, forks: [] });
  if ("choices" in raw && Array.isArray(raw.choices)) {
    for (const id of raw.choices) {
      const index = legacyChoices[bookPath(migrated, "cet6").length]?.indexOf(id) ?? -1;
      if (index < 0) break;
      migrated = advanceBook(migrated, "cet6", index);
    }
  }
  return { ...migrated, journal: sanitizeJournal("journal" in raw ? raw.journal : undefined) };
}

export function sanitizeBookCampaign(raw: unknown): BookCampaign {
  const clean = newBookCampaign();
  if (!raw || typeof raw !== "object" || !("version" in raw)) return clean;
  if (raw.version === 1) return importLegacyCampaign(clean, raw);
  if (raw.version !== 2) return clean;
  clean.translation = !("translation" in raw && raw.translation === false);
  clean.journal = sanitizeJournal("journal" in raw ? raw.journal : undefined);
  const books = "books" in raw ? raw.books : undefined;
  if (!books || typeof books !== "object") return clean;
  for (const id of BOOK_IDS) {
    if (!Object.hasOwn(books, id)) continue;
    const data = (books as Record<string, unknown>)[id];
    if (!data || typeof data !== "object") continue;
    const path = readPath("path" in data ? data.path : undefined);
    const forks: BookPath[] = [];
    if ("forks" in data && Array.isArray(data.forks)) {
      for (const rawFork of data.forks) {
        if (!Array.isArray(rawFork)) continue;
        const fork = readPath(rawFork);
        if (fork.length === rawFork.length && isFork(fork) && !forks.some(saved => sameBookPath(saved, fork))) forks.push(fork);
      }
    }
    const completed: BookPath[] = [];
    if ("completed" in data && Array.isArray(data.completed)) {
      for (const rawEnding of data.completed) {
        if (!Array.isArray(rawEnding) || rawEnding.length !== choiceCounts.length) continue;
        const ending = readPath(rawEnding);
        if (ending.length === choiceCounts.length && !completed.some(saved => sameBookPath(saved, ending))) completed.push(ending);
      }
    }
    const readChapters: number[] = [];
    if ("readChapters" in data && Array.isArray(data.readChapters)) {
      for (const rawDepth of data.readChapters) {
        if (typeof rawDepth === "number" && Number.isInteger(rawDepth) && rawDepth >= 0 && rawDepth <= choiceCounts.length && !readChapters.includes(rawDepth)) {
          readChapters.push(rawDepth);
        }
      }
      readChapters.sort((a, b) => a - b);
    }
    clean.books[id] = rememberEnding({
      path,
      forks,
      ...(completed.length ? { completed } : {}),
      ...(readChapters.length ? { readChapters } : {}),
    });
  }
  return clean;
}

export function readBookCampaign(): BookCampaign {
  if (unsaved) return unsaved;
  try {
    const raw = localStorage.getItem(storageKey);
    return raw ? sanitizeBookCampaign(JSON.parse(raw)) : newBookCampaign();
  } catch {
    return newBookCampaign();
  }
}

export function writeBookCampaign(save: BookCampaign): boolean {
  try {
    localStorage.setItem(storageKey, JSON.stringify(save));
    unsaved = undefined;
    return true;
  } catch {
    unsaved = save;
    return false;
  }
}
