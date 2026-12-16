import { fetchJson } from "../app";
import type { Article } from "./types";

export interface ArticleSummary extends Omit<Article, "paragraphs" | "paragraphsZh"> {
  catFile: string;
  hasTranslation?: boolean;
  paragraphs?: string[];
  paragraphsZh?: string[];
}

export const ARTICLE_CAT_FILES = [
  "fairytale",
  "scifi",
  "literature",
  "growth",
  "adventure",
  "society",
  "thought",
  "history",
  "detective",
  "science",
] as const;

const ARTICLE_CAT_SET = new Set<string>(ARTICLE_CAT_FILES);

let indexCache: ArticleSummary[] | undefined;
let indexPromise: Promise<ArticleSummary[]> | undefined;
const catCache = new Map<string, Article[]>();
const catPending = new Map<string, Promise<Article[]>>();
const articleMap = new Map<string, Article>();

export function cachedArticleIndex(): ArticleSummary[] | undefined {
  return indexCache;
}

export function cachedArticle(id: string): Article | undefined {
  return articleMap.get(id);
}

export function loadArticleIndex(): Promise<ArticleSummary[]> {
  if (indexCache) return Promise.resolve(indexCache);
  indexPromise ??= fetchJson<ArticleSummary[]>("articles-index.json")
    .then((list) => {
      indexCache = list;
      return list;
    })
    .finally(() => {
      indexPromise = undefined;
    });
  return indexPromise;
}

export function loadArticleCategory(catFile: string): Promise<Article[]> {
  if (!ARTICLE_CAT_SET.has(catFile)) {
    return Promise.reject(new Error(`未知的文章分类分包: ${catFile}`));
  }
  const hit = catCache.get(catFile);
  if (hit) return Promise.resolve(hit);
  let pending = catPending.get(catFile);
  if (!pending) {
    pending = fetchJson<Article[]>(`articles/${catFile}.json`)
      .then((list) => {
        catCache.set(catFile, list);
        for (const item of list) articleMap.set(item.id, item);
        return list;
      })
      .finally(() => {
        catPending.delete(catFile);
      });
    catPending.set(catFile, pending);
  }
  return pending;
}

export async function loadArticleById(id: string): Promise<Article | undefined> {
  const direct = articleMap.get(id);
  if (direct) return direct;
  const index = await loadArticleIndex();
  const meta = index.find((item) => item.id === id);
  if (!meta) return undefined;
  await loadArticleCategory(meta.catFile);
  return articleMap.get(id);
}
