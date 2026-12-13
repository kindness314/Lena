import { readdirSync, readFileSync } from "node:fs";
import { describe, expect, it } from "vitest";

interface Word {
  id: string;
  w: string;
  ph: string;
  pos: string;
  zh: string;
  freq: number;
  tier: "foundation" | "core" | "advanced";
  forms: string[];
}

interface Article {
  id: string;
  title: string;
  chapter?: string;
  author: string;
  source: string;
  url: string;
  license: string;
  paragraphs: string[];
  category: string;
  level: string;
  wordCount: number;
  targetWords: number;
  keyWords: string[];
  paragraphsZh?: string[];
  translation?: { provider: string; kind: "machine"; retrieved: string };
  retrieved: string;
}

interface RawSource {
  name: string;
  url: string;
  license: string;
  sha256: string;
  bytes: number;
}

interface ArticleSource {
  id?: string;
  gid: number;
  title: string;
  author: string;
  category: string;
  level: string;
  start: number;
  end: number;
  license: string;
  sourceUrl: string;
  textUrl: string;
  sha256: string;
  bytes: number;
}

interface ChapterSource extends Omit<ArticleSource, "title" | "start" | "end"> {
  id: string;
  bookTitle: string;
  chapter: string;
  headingLine: number;
  startLine: number;
  endLine: number;
}

const read = <T>(path: string): T =>
  JSON.parse(readFileSync(new URL(path, import.meta.url), "utf8")) as T;

const words = read<Word[]>("../public/data/words.json");
const sentences = read<Record<string, [string, string, string?][]>>("../public/data/sentences.json");
const forms = read<Record<string, string>>("../public/data/forms.json");
const articlesIndex = read<Array<Article & { catFile: string }>>("../public/data/articles-index.json");
const articles = readdirSync(new URL("../public/data/articles/", import.meta.url))
  .filter((f) => f.endsWith(".json"))
  .sort()
  .flatMap((f) => read<Article[]>(`../public/data/articles/${f}`));
const lookup = read<Record<string, { zh: string }>>("../public/data/lookup.json");
const raw = read<RawSource[]>("../scripts/sources/raw.json");
const articleSources = read<ArticleSource[]>("../scripts/sources/articles.json");
const chapterSources = read<ChapterSource[]>("../scripts/sources/articles-extension.json");
const legacyIds = new Set(articleSources.map((a) => a.id ?? String(a.gid)));
const sha = /^[a-f0-9]{64}$/;

describe("word data", () => {
  it("ships 636 CET4 foundation + 1500 core + 500 advanced words", () => {
    expect(words).toHaveLength(2636);
    expect(words.filter((w) => w.tier === "foundation")).toHaveLength(636);
    expect(words.filter((w) => w.tier === "core")).toHaveLength(1500);
    expect(words.filter((w) => w.tier === "advanced")).toHaveLength(500);
    expect(new Set(words.map((w) => w.id)).size).toBe(2636);
    expect(new Set(words.map((w) => w.w)).size).toBe(2636);
    expect(new Set(words.map((w) => w.freq)).size).toBe(2636);
  });

  it("has usable glosses and a contiguous frequency order", () => {
    for (const w of words) {
      expect(w.id).toBe(w.w);
      expect(w.zh).toMatch(/[\u4e00-\u9fa5]/);
      expect(w.pos).not.toBe("");
      expect(w.forms).toBeInstanceOf(Array);
      expect(Number.isInteger(w.freq) && w.freq > 0).toBe(true);
    }
    const freqs = words.map((w) => w.freq).sort((a, b) => a - b);
    expect(freqs[0]).toBe(1);
    expect(freqs.at(-1)).toBe(2636);
    for (let i = 0; i < freqs.length; i++) expect(freqs[i]).toBe(i + 1);
  });
});

describe("reading lookup", () => {
  it("keeps common inflected senses and article-only words", () => {
    expect(articlesIndex).toHaveLength(articles.length);
    expect(lookup.saw.zh).toContain("see");
    expect(lookup.bore.zh).toContain("bear");
    expect(lookup.queer.zh).toContain("奇怪");
    expect(lookup.tumbrils.zh).toContain("倾卸");
  });
});

describe("example sentences", () => {
  it("covers most words with at most two pair per word", () => {
    const ids = new Set(words.map((w) => w.w));
    const covered = Object.keys(sentences).filter((w) => ids.has(w));
    expect(covered.length).toBeGreaterThanOrEqual(2200);
    expect(covered.length / words.length).toBeGreaterThan(0.85);
    expect(Object.entries(sentences).every(([w, list]) => ids.has(w) && list.length >= 1 && list.length <= 2)).toBe(true);
  });

  it("stores bilingual, complete sentences with a known source", () => {
    const pairs = Object.values(sentences).flat();
    expect(pairs.length).toBeGreaterThanOrEqual(3104);
    const allowed = new Set(["tatoeba", "unpc", "wikimatrix", "opensubtitles"]);
    for (const [en, zh, source = "tatoeba"] of pairs) {
      expect(en.length).toBeGreaterThanOrEqual(12);
      expect(en).toMatch(/[.!?]["'”’)]?$/);
      expect(zh).toMatch(/[\u4e00-\u9fa5]/);
      expect(allowed.has(source)).toBe(true);
    }
  });
});

describe("reading articles", () => {
  it("keeps the 600 original excerpts and adds at least 100 across ten categories", () => {
    expect(articleSources).toHaveLength(600);
    expect(articles.length).toBeGreaterThanOrEqual(700);
    expect(new Set(articles.map((a) => a.id)).size).toBe(articles.length);
    const categories = new Set(articles.map((a) => a.category));
    expect(categories.size).toBe(10);
    for (const category of ["童话", "成长", "冒险", "侦探", "文学", "科幻", "历史", "思想", "科学", "社会"]) {
      expect(articles.filter((a) => a.category === category).length).toBeGreaterThanOrEqual(2);
    }
  });

  it("attributes every excerpt honestly", () => {
    for (const a of articles) {
      expect(a.title).not.toBe("");
      expect(a.author).not.toBe("");
      expect(a.source).toContain("Project Gutenberg");
      expect(a.url).toMatch(/^https:\/\/www\.gutenberg\.org\/ebooks\/\d+$/);
      expect(a.license).toContain("公有领域");
      expect(a.retrieved).toMatch(/^\d{4}-\d{2}-\d{2}$/);
      expect(a.paragraphs.length).toBeGreaterThanOrEqual(3);
      expect(a.wordCount).toBeGreaterThan(300);
      expect(a.targetWords).toBeGreaterThanOrEqual(7);
      for (const paragraph of a.paragraphs) expect(paragraph.trim()).not.toBe("");
    }
  });

  it("presents the opening of Northanger Abbey as readable continuous prose", () => {
    const opening = articles.find((article) => article.id === "121-1");
    expect(opening?.paragraphs[0]).toMatch(/^No one who had ever seen /);
    expect(opening?.paragraphs.every((paragraph) => paragraph.split(/\s+/).length <= 320)).toBe(true);
  });

  it("marks length-based key words that occur in the excerpt", () => {
    const wordIds = new Set(words.map((w) => w.w));
    const keyTarget = (wordCount: number) => Math.min(18, Math.max(6, Math.round(wordCount / 60)));
    for (const a of articles) {
      expect(a.keyWords).toHaveLength(keyTarget(a.wordCount));
      expect(a.keyWords).toHaveLength(Math.min(keyTarget(a.wordCount), a.targetWords));
      expect(new Set(a.keyWords).size).toBe(a.keyWords.length);
      const present = new Set(
        a.paragraphs.flatMap((paragraph) =>
          (paragraph.match(/[\p{L}]+(?:['’\-][\p{L}]+)*/gu) ?? []).map((raw) => {
            let form = raw.toLowerCase().replace(/’/g, "'");
            if (form.endsWith("'s")) form = form.slice(0, -2);
            return forms[form] ?? form;
          }),
        ),
      );
      for (const key of a.keyWords) {
        expect(wordIds.has(key)).toBe(true);
        expect(key).toMatch(/^[a-z][a-z'-]*$/);
        expect(present.has(key)).toBe(true);
      }
    }
  });

  it("has paragraph-aligned Chinese machine translations", () => {
    for (const a of articles) {
      if (!legacyIds.has(a.id) && !a.paragraphsZh && !a.translation) continue;
      expect(a.paragraphsZh).toHaveLength(a.paragraphs.length);
      for (const paragraph of a.paragraphsZh ?? []) {
        expect(paragraph).toMatch(/[\u4e00-\u9fa5]/);
      }
      expect(a.translation?.kind).toBe("machine");
      expect(["Google Translate", "Microsoft Translator", "Argos Translate"]).toContain(a.translation?.provider);
      expect(a.translation?.retrieved).toMatch(/^\d{4}-\d{2}-\d{2}$/);
    }
  });

  it("matches the article manifest one-to-one", () => {
    expect(articleSources.length + chapterSources.length).toBe(articles.length);
    const byId = new Map<string, ArticleSource | ChapterSource>([
      ...articleSources.map((a) => [a.id ?? String(a.gid), a] as const),
      ...chapterSources.map((a) => [a.id, a] as const),
    ]);
    for (const a of articles) {
      const src = byId.get(a.id)!;
      expect(src).toBeDefined();
      expect(a.title).toBe("chapter" in src ? `${src.bookTitle} · ${src.chapter}` : src.title);
      expect(a.author).toBe(src.author);
      expect(src?.category).toBe(a.category);
      expect(src?.license).toBe(a.license);
      expect(src?.sourceUrl).toBe(a.url);
      expect(src?.textUrl).toMatch(/^https:\/\/www\.gutenberg\.org\/cache\/epub\/\d+\/pg\d+\.txt$/);
      expect(src?.sha256).toMatch(sha);
      expect(src?.bytes).toBeGreaterThan(10_000);
      if ("chapter" in src) {
        expect(a.chapter).toBe(src.chapter);
        expect(src.startLine).toBeGreaterThan(src.headingLine);
        expect(src.endLine).toBeGreaterThan(src.startLine);
      } else {
        expect(src.start).toBeGreaterThanOrEqual(0);
        expect(src.end).toBeGreaterThan(src.start);
      }
    }
  });

  it("uses at least 20 previously unused books and disjoint source ranges", () => {
    const originalBooks = new Set(articleSources.map((source) => source.gid));
    const books = new Map<number, ChapterSource[]>();
    for (const source of chapterSources) {
      expect(originalBooks.has(source.gid)).toBe(false);
      const selections = books.get(source.gid) ?? [];
      selections.push(source);
      books.set(source.gid, selections);
    }
    expect(books.size).toBeGreaterThanOrEqual(20);
    for (const selections of books.values()) {
      selections.sort((a, b) => a.startLine - b.startLine);
      expect(new Set(selections.map((source) => source.chapter)).size).toBe(selections.length);
      for (let i = 1; i < selections.length; i++) {
        expect(selections[i].startLine).toBeGreaterThan(selections[i - 1].endLine);
        expect(selections[i].sha256).toBe(selections[0].sha256);
      }
    }
  });
});

describe("source manifests", () => {
  it("pins the seven raw downloads with HTTPS and SHA256", () => {
    expect(raw).toHaveLength(7);
    for (const item of raw) {
      expect(item.url).toMatch(/^https:\/\//);
      expect(item.sha256).toMatch(sha);
      expect(item.bytes).toBeGreaterThan(0);
      expect(item.license).not.toBe("");
    }
  });
});

describe("supplemental wordbook sentences", () => {
  const wordbooks = read<{ books: Record<string, string[]> }>("../public/data/wordbooks.json");
  const thresholds: [string, number][] = [
    ["zk", 0.95],
    ["gk", 0.95],
    ["cet4", 0.95],
    ["cet6_full", 0.98],
    ["ielts", 0.90],
    ["toefl", 0.80],
  ];

  it.each(thresholds)("provides high-coverage attributed sentences for %s", (book, minRatio) => {
    const extra = read<Record<string, [string, string, string][]>>(`../public/data/sentences/${book}.json`);
    const list = wordbooks.books[book];
    const allowedSources = new Set(["tatoeba", "unpc", "wikimatrix", "story"]);
    let covered = 0;
    for (const w of list) {
      if (Object.hasOwn(sentences, w)) {
        covered++;
        continue;
      }
      if (!Object.hasOwn(extra, w)) continue;
      const pairs = extra[w];
      expect(pairs.length).toBeGreaterThanOrEqual(1);
      expect(pairs.length).toBeLessThanOrEqual(2);
      for (const [en, zh, source] of pairs) {
        expect(en.trim().length).toBeGreaterThanOrEqual(12);
        expect(zh).toMatch(/[\u4e00-\u9fa5]/);
        expect(allowedSources.has(source)).toBe(true);
      }
      covered++;
    }
    expect(covered / list.length).toBeGreaterThanOrEqual(minRatio);
  });
});
