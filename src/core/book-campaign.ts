import { isCrossTabStale, verifyAndBumpCrossTabRev } from "./cross-tab";
import { CAMPAIGN_CORRUPT_PREFIX, evictRegenerableCache, STORAGE_KEYS } from "./storage-keys";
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

export const CAMPAIGN_STATUS_EVENT = "lena:campaign-status";
const storageKey = STORAGE_KEYS.campaign;
const emptyPath: BookPath = [];
const choiceCounts = [1, 4, 2, 1, 3];
const legacyChoices = [["unseal"], ["ferry", "gate", "school", "clinic"], ["publish", "protect"], ["testify"], ["commons", "charter", "retreat"]];
let unsaved: BookCampaign | undefined;
let campaignLoadBlocked = false;
let corruptCampaignRaw: string | null = null;

export const hasBlockedCampaignLoad = (): boolean => campaignLoadBlocked;
export const getCorruptCampaignRaw = (): string | null => corruptCampaignRaw;

function emitCampaignStatus(): void {
  if (typeof window !== "undefined") window.dispatchEvent(new Event(CAMPAIGN_STATUS_EVENT));
}

function preserveCorruptCampaign(raw: string): void {
  if (typeof localStorage === "undefined") return;
  try {
    const oldKeys: string[] = [];
    for (let i = 0; i < localStorage.length; i++) {
      const k = localStorage.key(i);
      if (k && k.startsWith(CAMPAIGN_CORRUPT_PREFIX)) oldKeys.push(k);
    }
    for (const k of oldKeys) localStorage.removeItem(k);
    localStorage.setItem(`${CAMPAIGN_CORRUPT_PREFIX}${Date.now()}`, raw);
  } catch {
    /* ignore quota failure when archiving corrupt copy */
  }
}

export interface BookCampaignMemorySnapshot {
  unsaved?: BookCampaign;
  blocked: boolean;
  corruptRaw: string | null;
}

export function snapshotBookCampaignMemory(): BookCampaignMemorySnapshot {
  return {
    unsaved: unsaved ? structuredClone(unsaved) : undefined,
    blocked: campaignLoadBlocked,
    corruptRaw: corruptCampaignRaw,
  };
}

export function restoreBookCampaignMemory(snap: BookCampaignMemorySnapshot): void {
  const prevBlocked = campaignLoadBlocked;
  unsaved = snap.unsaved ? structuredClone(snap.unsaved) : undefined;
  campaignLoadBlocked = snap.blocked;
  corruptCampaignRaw = snap.corruptRaw;
  if (prevBlocked !== campaignLoadBlocked) emitCampaignStatus();
}

export function resetCorruptCampaign(): boolean {
  // 必须明确处于损坏保护态且持有原始损坏串；未损坏的健康存档严禁被重置接口清空
  if (!campaignLoadBlocked || corruptCampaignRaw === null) {
    return false;
  }
  if (isCrossTabStale()) {
    emitCampaignStatus();
    return false;
  }
  try {
    const diskNow = localStorage.getItem(storageKey);
    if (diskNow !== corruptCampaignRaw) {
      emitCampaignStatus();
      return false;
    }
  } catch {
    return false;
  }
  // 确认磁盘仍为同一损坏串后再校验并推进跨标签页修订号，避免拒绝重置时产生多余修订
  if (!verifyAndBumpCrossTabRev()) {
    emitCampaignStatus();
    return false;
  }
  const fresh = newBookCampaign();
  const ok = writeBookCampaign(fresh, { force: true });
  if (!ok) {
    emitCampaignStatus();
    return false;
  }
  if (typeof localStorage !== "undefined") {
    try {
      const oldKeys: string[] = [];
      for (let i = 0; i < localStorage.length; i++) {
        const k = localStorage.key(i);
        if (k && k.startsWith(CAMPAIGN_CORRUPT_PREFIX)) oldKeys.push(k);
      }
      for (const k of oldKeys) localStorage.removeItem(k);
    } catch {
      /* ignore cleanup error */
    }
  }
  campaignLoadBlocked = false;
  corruptCampaignRaw = null;
  unsaved = undefined;
  emitCampaignStatus();
  return true;
}

export function clearUnsavedBookCampaign(): void {
  unsaved = undefined;
}

export function resyncCampaignLoadBlocked(wasBlocked: boolean): void {
  if (campaignLoadBlocked !== wasBlocked) {
    campaignLoadBlocked = wasBlocked;
    emitCampaignStatus();
  }
}

/** 仅供测试重置模块内存状态。 */
export function resetBookCampaignMemoryForTest(): void {
  unsaved = undefined;
  campaignLoadBlocked = false;
  corruptCampaignRaw = null;
}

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

const MAX_JOURNAL_ENTRIES = 30_000;
const MAX_JOURNAL_COUNT = 1_000_000;

export function sanitizeJournal(raw: unknown): JournalResult[] {
  if (!Array.isArray(raw)) return [];
  const journal: JournalResult[] = [];
  const ids = new Set<string>();
  for (const row of raw) {
    if (journal.length >= MAX_JOURNAL_ENTRIES) break;
    if (!Array.isArray(row) || row.length !== 3) continue;
    const [id, attempts, correct] = row;
    if (typeof id !== "string" || !id.trim() || id.length > 80 || ids.has(id)) continue;
    if (!Number.isSafeInteger(attempts) || attempts < 1 || !Number.isSafeInteger(correct) || correct < 0 || correct > attempts) continue;
    const clampedAttempts = Math.min(MAX_JOURNAL_COUNT, attempts);
    const clampedCorrect = Math.min(clampedAttempts, correct);
    ids.add(id);
    journal.push([id, clampedAttempts, clampedCorrect]);
  }
  return journal;
}

export function importLegacyCampaign(current: BookCampaign, raw: unknown): BookCampaign {
  if (!raw || typeof raw !== "object" || Array.isArray(raw) || !Object.hasOwn(raw, "version") || (raw as { version?: unknown }).version !== 1) return current;
  let migrated = withBook(current, "cet6", { path: emptyPath, forks: [] });
  if (Object.hasOwn(raw, "choices") && Array.isArray((raw as { choices?: unknown }).choices)) {
    for (const id of (raw as { choices: unknown[] }).choices) {
      const index = typeof id === "string" ? (legacyChoices[bookPath(migrated, "cet6").length]?.indexOf(id) ?? -1) : -1;
      if (index < 0) break;
      migrated = advanceBook(migrated, "cet6", index);
    }
  }
  return { ...migrated, journal: sanitizeJournal(Object.hasOwn(raw, "journal") ? (raw as { journal?: unknown }).journal : undefined) };
}

export function sanitizeBookCampaign(raw: unknown): BookCampaign {
  const clean = newBookCampaign();
  if (!raw || typeof raw !== "object" || Array.isArray(raw) || !Object.hasOwn(raw, "version")) return clean;
  const rec = raw as Record<string, unknown>;
  if (rec.version === 1) return importLegacyCampaign(clean, rec);
  if (rec.version !== 2) return clean;
  clean.translation = !(Object.hasOwn(rec, "translation") && rec.translation === false);
  clean.journal = sanitizeJournal(Object.hasOwn(rec, "journal") ? rec.journal : undefined);
  const books = Object.hasOwn(rec, "books") ? rec.books : undefined;
  if (!books || typeof books !== "object" || Array.isArray(books)) return clean;
  for (const id of BOOK_IDS) {
    if (!Object.hasOwn(books, id)) continue;
    const data = (books as Record<string, unknown>)[id];
    if (!data || typeof data !== "object" || Array.isArray(data)) continue;
    const d = data as Record<string, unknown>;
    const path = readPath(Object.hasOwn(d, "path") ? d.path : undefined);
    const forks: BookPath[] = [];
    if (Object.hasOwn(d, "forks") && Array.isArray(d.forks)) {
      for (const rawFork of d.forks) {
        if (!Array.isArray(rawFork)) continue;
        const fork = readPath(rawFork);
        if (fork.length === rawFork.length && isFork(fork) && !forks.some(saved => sameBookPath(saved, fork))) forks.push(fork);
      }
    }
    const completed: BookPath[] = [];
    if (Object.hasOwn(d, "completed") && Array.isArray(d.completed)) {
      for (const rawEnding of d.completed) {
        if (!Array.isArray(rawEnding) || rawEnding.length !== choiceCounts.length) continue;
        const ending = readPath(rawEnding);
        if (ending.length === choiceCounts.length && !completed.some(saved => sameBookPath(saved, ending))) completed.push(ending);
      }
    }
    const readChapters: number[] = [];
    if (Object.hasOwn(d, "readChapters") && Array.isArray(d.readChapters)) {
      for (const rawDepth of d.readChapters) {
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
  if (campaignLoadBlocked) return newBookCampaign();
  let raw: string | null = null;
  try {
    raw = localStorage.getItem(storageKey);
    if (raw === null) return newBookCampaign();
    const parsed: unknown = JSON.parse(raw);
    if (
      !parsed ||
      typeof parsed !== "object" ||
      Array.isArray(parsed) ||
      !("version" in parsed) ||
      ((parsed as { version?: unknown }).version !== 1 && (parsed as { version?: unknown }).version !== 2)
    ) {
      throw new Error("invalid or unsupported campaign schema");
    }
    return sanitizeBookCampaign(parsed);
  } catch {
    if (raw !== null) {
      campaignLoadBlocked = true;
      corruptCampaignRaw = raw;
      preserveCorruptCampaign(raw);
      emitCampaignStatus();
    }
    return newBookCampaign();
  }
}

export function writeBookCampaign(save: BookCampaign, opts?: { force?: boolean; skipUnsavedBuffer?: boolean }): boolean {
  if (!opts?.force && (campaignLoadBlocked || isCrossTabStale() || !verifyAndBumpCrossTabRev())) {
    if (!opts?.skipUnsavedBuffer) unsaved = save;
    return false;
  }
  const payload = JSON.stringify(save);
  const persistOnce = (): void => {
    localStorage.setItem(storageKey, payload);
  };
  try {
    persistOnce();
    unsaved = undefined;
    if (opts?.force && campaignLoadBlocked) {
      campaignLoadBlocked = false;
      corruptCampaignRaw = null;
      emitCampaignStatus();
    }
    return true;
  } catch {
    if (evictRegenerableCache()) {
      try {
        persistOnce();
        unsaved = undefined;
        if (opts?.force && campaignLoadBlocked) {
          campaignLoadBlocked = false;
          corruptCampaignRaw = null;
          emitCampaignStatus();
        }
        return true;
      } catch {
        /* fall through */
      }
    }
    if (!opts?.skipUnsavedBuffer) unsaved = save;
    return false;
  }
}
