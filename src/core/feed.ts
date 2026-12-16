import { normalizeForm, resolveWord } from "./annotate";
import type { Article, Lookup } from "./types";

export interface FeedEntry extends Article {
  kind: "news" | "forum";
  author: string;
  date: string;
  topic: string;
}

export type FeedFilter = "all" | FeedEntry["kind"];

export interface FeedMatch {
  excerpt: string;
  surface: string;
  offset: number;
  paragraphIndex: number;
  paragraphOffset: number;
}

export interface FeedHit {
  entry: FeedEntry;
  match?: FeedMatch;
}

const COOKING_TAGS: Record<string, true> = {
  baking: true, bread: true, cake: true, chocolate: true, coffee: true, cookies: true,
  dough: true, eggs: true, equipment: true, fermentation: true, flavor: true, flour: true,
  "food-safety": true, frying: true, grilling: true, ingredients: true, meat: true, oven: true,
  pasta: true, rice: true, sauce: true, searing: true, sourdough: true, storage: true,
  substitutions: true, vegetables: true, yeast: true,
};
const POLITICS = /\b(?:politic\w*|election\w*|electoral|campaign rall(?:y|ies)|senators?|senate|congress\w*|parliament\w*|government\w*|president\w*|prime ministers?|referendum|ballot\w*|voter\w*|voting|partisan|legislat\w*|democrats?|republicans?|tariffs?|sanctions?|geopolit\w*|trump|biden|white house|executive order|policy|policies|governors?|lawmakers?|censorship|propaganda|civil war|world war|cold war|armed conflicts?|warfare|military|invasion|refugees?|humanitarian crisis|soviet|putin|regime change|homestead act|territorial disputes?|armed forces|annexation|civil rights|indigenous rights|sovereignty|protests?|diplomacy)\b/i;
const EXCLUDED_TAG = /^(?:legal|laws?|regulations|copyright|licensing|politics|shopping|recommendation|equipment-recommendation|(?:(?:food|plant|species)-)?identification|identify-this-bike)$/;
const EXCLUDED_FORUM_BODY = /\b(?:gunpowder|firearms?|rifle\w*|shotgun\w*|homemade explosives?|poisons?|pesticides?|rodenticides?|mains wiring|asbestos|bypass[^.\n]{0,40}safety)\b/i;
const EARTH_EDITORS = [328, 809, 812, 816, 824];
const EXTERNAL_CREDIT = /(?:story|text|article) (?:by|courtesy of) [^.]{0,180}\b(?:university|institute|association|foundation|nonprofit|corporation|laboratory|press office|retired|EarthRISE|Project Science Support)\b/i;
const EXCLUDED_NEWS = /\b(?:satellite puzzler|answers? to (?:the |our )?puzzler|earth matters|copyright(?:ed)?|all rights reserved|used with permission|reprinted|reproduced from|adapted from|guest (?:author|post)|cross.posted|syndicated|written by|external contributor|independently produced)\b/i;
const EARTH_CREDIT = /^(?:NASA Earth Observatory |Astronaut photograph)/;

export function allowsCookingQuestion(
  question: { tags: string[]; score: number; answered: boolean },
  title: string,
  body: string,
): boolean {
  const text = `${title}\n${body}`;
  return question.score > 0 && question.answered && question.tags.some((tag) => Object.hasOwn(COOKING_TAGS, tag)) &&
    !question.tags.some((tag) => EXCLUDED_TAG.test(tag)) && !POLITICS.test(text) && !EXCLUDED_FORUM_BODY.test(text);
}

export function allowsEarthArticle(
  article: { author: number; categories: number[] },
  title: string,
  paragraphs: string[],
): boolean {
  const text = `${title}\n${paragraphs.join(" ")}`;
  return article.categories.includes(2151) && EARTH_EDITORS.includes(article.author) &&
    paragraphs.some((paragraph) => EARTH_CREDIT.test(paragraph)) && !POLITICS.test(text) &&
    !EXTERNAL_CREDIT.test(text) && !EXCLUDED_NEWS.test(text);
}

const ENGLISH_WORD = /\p{L}+(?:['’\-]\p{L}+)*/gu;

interface EntryIndexCache {
  forms: Record<string, string>;
  lookup: Record<string, Lookup>;
  tokens: WeakMap<FeedEntry, Set<string>>;
}

let entryIndexCache: EntryIndexCache | undefined;

function entryTokenSet(
  entry: FeedEntry,
  forms: Record<string, string>,
  lookup: Record<string, Lookup>,
): Set<string> {
  if (!entryIndexCache || entryIndexCache.forms !== forms || entryIndexCache.lookup !== lookup) {
    entryIndexCache = { forms, lookup, tokens: new WeakMap() };
  }
  let set = entryIndexCache.tokens.get(entry);
  if (!set) {
    set = new Set<string>();
    for (const paragraph of entry.paragraphs) {
      for (const token of paragraph.matchAll(ENGLISH_WORD)) {
        const normalized = normalizeForm(token[0]);
        set.add(normalized);
        const formLemma = Object.hasOwn(forms, normalized) ? forms[normalized] : undefined;
        const root = (formLemma ?? resolveWord(token[0], forms, lookup))?.toLowerCase();
        if (root) set.add(root);
      }
    }
    entryIndexCache.tokens.set(entry, set);
  }
  return set;
}

export function searchFeed(
  entries: readonly FeedEntry[],
  input: string,
  filter: FeedFilter,
  forms: Record<string, string>,
  lookup: Record<string, Lookup>,
): FeedHit[] {
  const query = input.trim();
  const singleWord = /^\p{L}+(?:['’\-]\p{L}+)*$/u.test(query);
  const rawQuery = normalizeForm(query);
  const rawLemma = Object.hasOwn(forms, rawQuery) ? forms[rawQuery] : undefined;
  const lemma = singleWord ? (rawLemma ?? resolveWord(query, forms, lookup) ?? rawQuery).toLowerCase() : "";
  const phrase = query && !singleWord ? new RegExp(query.replace(/[.*+?^${}()|[\]\\]/g, "\\$&"), "iu") : undefined;
  const hits: FeedHit[] = [];
  for (const entry of entries) {
    if (filter !== "all" && entry.kind !== filter) continue;
    if (!query) {
      hits.push({ entry });
      continue;
    }
    if (singleWord && !entryTokenSet(entry, forms, lookup).has(lemma)) continue;
    const match = findExcerpt(entry, lemma, phrase, forms, lookup);
    if (match) hits.push({ entry, match });
    else if (phrase?.test(entry.title)) hits.push({ entry });
  }
  return hits;
}

function findExcerpt(
  entry: FeedEntry,
  lemma: string,
  phrase: RegExp | undefined,
  forms: Record<string, string>,
  lookup: Record<string, Lookup>,
): FeedMatch | undefined {
  for (let paragraphIndex = 0; paragraphIndex < entry.paragraphs.length; paragraphIndex++) {
    const paragraph = entry.paragraphs[paragraphIndex];
    let sentenceStart = 0;
    for (const sentence of paragraph.split(/(?<=[.!?][”’"']?)(?=\s+[A-Z0-9"“])/)) {
      const trimmed = sentence.trimStart();
      const excerptStart = sentenceStart + sentence.length - trimmed.length;
      sentenceStart += sentence.length;
      const excerpt = trimmed.trimEnd();
      let match: RegExpMatchArray | undefined = phrase?.exec(excerpt) ?? undefined;
      if (!phrase) {
        for (const token of excerpt.matchAll(ENGLISH_WORD)) {
          const normalized = normalizeForm(token[0]);
          const formLemma = Object.hasOwn(forms, normalized) ? forms[normalized] : undefined;
          const root = (formLemma ?? resolveWord(token[0], forms, lookup))?.toLowerCase();
          if (normalized === lemma || root === lemma) {
            match = token;
            break;
          }
        }
      }
      if (match?.index !== undefined) {
        return {
          excerpt, surface: match[0], offset: match.index, paragraphIndex,
          paragraphOffset: excerptStart + match.index,
        };
      }
    }
  }
  return undefined;
}
