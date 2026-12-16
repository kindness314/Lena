import type { Lookup, State, Word } from "./types";

export const BOOK_LABELS = {
  zk: "中考",
  gk: "高考",
  cet4: "四级",
  cet6: "六级",
  cet6_full: "全六级",
  ielts: "雅思",
  toefl: "托福",
} as const;

export type BookId = keyof typeof BOOK_LABELS;
export type ExtraBookId = Exclude<BookId, typeof DEFAULT_BOOK>;
export const BOOK_IDS = Object.keys(BOOK_LABELS) as BookId[];
export const DEFAULT_BOOK = "cet6";

// The packed file stores each new dictionary entry once across its six lists.
export type WordbookEntry = [phonetic: string, partOfSpeech: string, gloss: string, sourceRank: number, forms?: string[]];
export interface Wordbooks {
  source: { url: string; sha256: string; license: string };
  books: Partial<Record<ExtraBookId, string[]>>;
  entries: Record<string, WordbookEntry>;
}

export interface WordbookIndex {
  source: { url: string; sha256: string; license: string };
  counts: Record<BookId, number>;
}

export interface SingleWordbook {
  words: string[];
  entries: Record<string, WordbookEntry>;
}

export interface WordbookOption {
  id: BookId;
  label: string;
  count: number;
}

export function isBookId(value: unknown): value is BookId {
  return typeof value === "string" && Object.hasOwn(BOOK_LABELS, value);
}

export function activeBookId(state: State): BookId {
  return state.settings.book ?? DEFAULT_BOOK;
}

export function createPartialWordbooks(source?: Wordbooks["source"]): Wordbooks {
  return {
    source: source ?? { url: "", sha256: "", license: "MIT" },
    books: {},
    entries: {},
  };
}

export function mergeSingleWordbook(target: Wordbooks, id: ExtraBookId, pack: SingleWordbook): void {
  target.books[id] = pack.words;
  for (const word in pack.entries) {
    if (!Object.hasOwn(pack.entries, word)) continue;
    if (!Object.hasOwn(target.entries, word)) target.entries[word] = pack.entries[word]!;
  }
}

const WORDBOOK_TIMEOUT_MS = 12_000;

async function fetchWordbookJson<T>(relPath: string): Promise<T> {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), WORDBOOK_TIMEOUT_MS);
  try {
    const res = await fetch(`${import.meta.env.BASE_URL}data/${relPath}`, {
      redirect: "error",
      signal: controller.signal,
    });
    if (!res.ok) throw new Error(`加载 ${relPath} 失败 (${res.status})`);
    const ct = res.headers?.get?.("content-type")?.toLowerCase() ?? "";
    if (ct && !ct.includes("json") && !ct.includes("octet-stream")) {
      throw new Error(`加载 ${relPath} 返回了非 JSON 响应`);
    }
    return (await res.json()) as T;
  } finally {
    clearTimeout(timer);
  }
}

export async function loadWordbookIndex(): Promise<WordbookIndex> {
  return fetchWordbookJson<WordbookIndex>("wordbooks/index.json");
}

export async function loadSingleWordbook(id: ExtraBookId): Promise<SingleWordbook> {
  if (!isBookId(id) || (id as string) === DEFAULT_BOOK) throw new Error(`未知词书: ${String(id)}`);
  return fetchWordbookJson<SingleWordbook>(`wordbooks/${id}.json`);
}

export async function loadWordbooks(): Promise<Wordbooks> {
  return fetchWordbookJson<Wordbooks>("wordbooks.json");
}

export function wordbookOptions(
  legacyCount: number,
  books?: Wordbooks,
  counts?: Partial<Record<BookId, number>>,
): WordbookOption[] {
  return BOOK_IDS.flatMap((id) => {
    const count =
      id === DEFAULT_BOOK
        ? (counts?.[id] ?? legacyCount)
        : (counts?.[id] ?? books?.books[id]?.length);
    return count === undefined ? [] : [{ id, label: BOOK_LABELS[id], count }];
  });
}

export function bookWords(id: BookId, legacy: Word[], books?: Wordbooks): Word[] {
  if (id === DEFAULT_BOOK || !books) return legacy;
  const list = books.books[id];
  if (!list) return legacy;
  const legacyEntries = new Map(legacy.map((word) => [word.id, word]));
  return list.map((word, index) => {
    const freq = index + 1;
    const old = legacyEntries.get(word);
    if (old) return { ...old, freq };
    const [ph, pos, zh, sourceRank, forms] = books.entries[word]!;
    return { id: word, w: word, ph, pos, zh, freq, sourceRank, forms };
  });
}

export function addWordbookLookup(books: Wordbooks, lookup: Record<string, Lookup>, forms: Record<string, string>): void {
  for (const word in books.entries) {
    if (!Object.hasOwn(books.entries, word)) continue;
    if (Object.hasOwn(lookup, word)) continue;
    const [ph, pos, zh] = books.entries[word]!;
    lookup[word] = { ph, pos, zh };
  }
  for (const word in books.entries) {
    if (!Object.hasOwn(books.entries, word)) continue;
    for (const form of books.entries[word]![4] ?? []) {
      if (!Object.hasOwn(lookup, form) && !Object.hasOwn(forms, form)) forms[form] = word;
    }
  }
}
