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
export const BOOK_IDS = Object.keys(BOOK_LABELS) as BookId[];
export const DEFAULT_BOOK = "cet6";

// The packed file stores each new dictionary entry once across its five lists.
type Entry = [phonetic: string, partOfSpeech: string, gloss: string, sourceRank: number, forms?: string[]];
export interface Wordbooks {
  source: { url: string; sha256: string; license: string };
  books: Record<Exclude<BookId, typeof DEFAULT_BOOK>, string[]>;
  entries: Record<string, Entry>;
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

export async function loadWordbooks(): Promise<Wordbooks> {
  const res = await fetch(`${import.meta.env.BASE_URL}data/wordbooks.json`);
  if (!res.ok) throw new Error(`加载 wordbooks.json 失败 (${res.status})`);
  return (await res.json()) as Wordbooks;
}

export function wordbookOptions(legacyCount: number, books?: Wordbooks): WordbookOption[] {
  return BOOK_IDS.flatMap((id) => {
    const count = id === DEFAULT_BOOK ? legacyCount : books?.books[id].length;
    return count === undefined ? [] : [{ id, label: BOOK_LABELS[id], count }];
  });
}

export function bookWords(id: BookId, legacy: Word[], books?: Wordbooks): Word[] {
  if (id === DEFAULT_BOOK || !books) return legacy;
  const legacyEntries = new Map(legacy.map((word) => [word.id, word]));
  return books.books[id].map((word, index) => {
    const freq = index + 1;
    const old = legacyEntries.get(word);
    if (old) return { ...old, freq };
    const [ph, pos, zh, sourceRank, forms] = books.entries[word];
    return { id: word, w: word, ph, pos, zh, freq, sourceRank, forms };
  });
}

export function addWordbookLookup(books: Wordbooks, lookup: Record<string, Lookup>, forms: Record<string, string>): void {
  for (const word in books.entries) {
    if (Object.hasOwn(lookup, word)) continue;
    const [ph, pos, zh] = books.entries[word];
    lookup[word] = { ph, pos, zh };
  }
  for (const word in books.entries) {
    for (const form of books.entries[word][4] ?? []) {
      if (!Object.hasOwn(lookup, form) && !Object.hasOwn(forms, form)) forms[form] = word;
    }
  }
}
