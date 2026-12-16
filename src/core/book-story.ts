import type { BookPath } from "./book-campaign";
import type { BookStory, BookStoryCore, Chapter, Passage, StoryChoice } from "./book-story-types";
import type { BookId } from "./wordbooks";

type ExpansionTuple = [Chapter["text"], Chapter["text"], Chapter["text"], Chapter["text"], Chapter["text"], Chapter["text"]];

const coreLoaders = {
  zk: () => import("./book-stories/zk"),
  gk: () => import("./book-stories/gk"),
  cet4: () => import("./book-stories/cet4"),
  cet6: () => import("./book-stories/cet6"),
  cet6_full: () => import("./book-stories/cet6"),
  ielts: () => import("./book-stories/ielts"),
  toefl: () => import("./book-stories/toefl"),
} satisfies Record<BookId, () => Promise<{ default: BookStoryCore }>>;

const storyCache = new Map<BookId, BookStory>();
const loadedDepths = new Map<BookId, Set<number>>();
const corePromises = new Map<BookId, Promise<BookStoryCore>>();
const chapterPromises = new Map<string, Promise<readonly Passage[]>>();

function isPassageList(raw: unknown): raw is readonly Passage[] {
  return (
    Array.isArray(raw) &&
    raw.every(
      (item) =>
        Array.isArray(item) &&
        item.length === 2 &&
        typeof item[0] === "string" &&
        typeof item[1] === "string",
    )
  );
}

async function fetchChapterJson(book: BookId, depth: number): Promise<readonly Passage[]> {
  const rel = `stories/${book}/${depth + 1}.json`;
  const isNodeEnv =
    Boolean((import.meta as { env?: { VITEST?: unknown } }).env?.VITEST) ||
    (typeof window === "undefined" && typeof process !== "undefined" && Boolean(process.versions?.node));
  if (isNodeEnv) {
    const fsSpec = "node:" + "fs";
    const pathSpec = "node:" + "path";
    const [{ readFileSync }, pathMod] = await Promise.all([
      import(/* @vite-ignore */ fsSpec) as Promise<{ readFileSync(p: string, enc: "utf8"): string }>,
      import(/* @vite-ignore */ pathSpec) as Promise<{ join(...p: string[]): string }>,
    ]);
    const raw: unknown = JSON.parse(readFileSync(pathMod.join(process.cwd(), "public", "data", rel), "utf8"));
    if (!isPassageList(raw)) throw new Error(`剧情章节格式异常: ${rel}`);
    return raw;
  }
  const base = (import.meta as { env?: { BASE_URL?: string } }).env?.BASE_URL ?? "/";
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), 12_000);
  try {
    const res = await fetch(`${base}data/${rel}`, { redirect: "error", signal: controller.signal });
    if (!res.ok) throw new Error(`加载剧情章节 ${rel} 失败 (${res.status})`);
    const ct = res.headers?.get?.("content-type")?.toLowerCase() ?? "";
    if (ct && !ct.includes("json") && !ct.includes("octet-stream")) {
      throw new Error(`加载剧情章节 ${rel} 返回了非 JSON 响应`);
    }
    const raw: unknown = await res.json();
    if (!isPassageList(raw)) throw new Error(`剧情章节格式异常: ${rel}`);
    return raw;
  } finally {
    clearTimeout(timer);
  }
}

function loadCore(book: BookId): Promise<BookStoryCore> {
  let pending = corePromises.get(book);
  if (!pending) {
    pending = coreLoaders[book]().then(m => m.default).catch(error => {
      corePromises.delete(book);
      throw error;
    });
    corePromises.set(book, pending);
  }
  return pending;
}

function loadChapterExpansion(book: BookId, depth: number): Promise<readonly Passage[]> {
  if (!Number.isInteger(depth) || depth < 0 || depth >= 6) return Promise.resolve([]);
  const key = `${book}:${depth}`;
  let pending = chapterPromises.get(key);
  if (!pending) {
    pending = fetchChapterJson(book, depth).catch(error => {
      chapterPromises.delete(key);
      throw error;
    });
    chapterPromises.set(key, pending);
  }
  return pending;
}

/** 按需加载骨架 + 指定章节扩张（避免打开第一章就并发拉取全部六章）。 */
export async function loadBookChapters(book: BookId, depths: readonly number[]): Promise<BookStory> {
  const unique = [...new Set(depths.filter(depth => Number.isInteger(depth) && depth >= 0 && depth < 6))];
  const [core, ...parts] = await Promise.all([loadCore(book), ...unique.map(depth => loadChapterExpansion(book, depth))]);
  let story = storyCache.get(book);
  if (!story) {
    story = { ...core, expansion: [[], [], [], [], [], []] as ExpansionTuple };
    storyCache.set(book, story);
  }
  let loaded = loadedDepths.get(book);
  if (!loaded) {
    loaded = new Set<number>();
    loadedDepths.set(book, loaded);
  }
  const expansion = story.expansion as ExpansionTuple;
  unique.forEach((depth, index) => {
    expansion[depth] = parts[index]!;
    loaded.add(depth);
  });
  return story;
}

export function hasLoadedBookChapters(book: BookId, depths: readonly number[]): boolean {
  const loaded = loadedDepths.get(book);
  if (!loaded || !storyCache.has(book)) return false;
  return depths.every(depth => loaded.has(depth));
}

export function cachedBookStory(book: BookId): BookStory | undefined {
  return storyCache.get(book);
}

/** 加载完整六章（供全路线测试与构建脚本使用）。 */
export async function loadBookStory(book: BookId): Promise<BookStory> {
  return loadBookChapters(book, [0, 1, 2, 3, 4, 5]);
}

export type BookScene = Chapter & { choices: readonly StoryChoice[] };

export function expansionRange(story: BookStory, path: BookPath): { start: number; end: number } {
  const scene = originalScene(story, path);
  const extra = story.expansion[path.length];
  if (!extra?.length) return { start: 0, end: 0 };
  const boundaries = [1, scene.text.length - 1, 0, scene.text.length, 0, scene.text.length];
  const at = boundaries[path.length];
  return { start: at, end: at + extra.length };
}

export function bookScene(story: BookStory, path: BookPath): BookScene {
  const scene = originalScene(story, path);
  const extra = story.expansion[path.length];
  if (!extra?.length) return scene;

  // Continue before the next decision, with the opening scene and briefing
  // retaining the paragraphs that introduce and conclude them.
  const { start: at } = expansionRange(story, path);
  return { ...scene, text: [...scene.text.slice(0, at), ...extra, ...scene.text.slice(at)] };
}

function originalScene(story: BookStory, path: BookPath): BookScene {
  if (path.length === 0) return { ...story.opening, choices: [story.openingChoice] };
  if (path.length === 1) return { ...story.briefing, choices: story.missions.map(mission => mission.choice) };
  const mission = story.missions[path[1]!]!;
  if (path.length === 2) return { ...mission.chapter, choices: mission.approaches.map(approach => approach.choice) };
  const approach = mission.approaches[path[2]!]!;
  if (path.length === 3) return { title: story.hearingTitle, text: approach.hearing, choices: [approach.proceed] };
  if (path.length === 4) {
    const resolution = approach.resolution;
    const choices = resolution
      ? story.resolutions.map((choice, index) => index === resolution.index ? resolution.choice : choice)
      : story.resolutions;
    return { ...story.decision, text: [approach.decisionLead, ...story.decision.text], choices };
  }
  const resolution = path[4]! as 0 | 1 | 2;
  const ending = story.endings[path[1]!]![resolution];
  const text = story.aftermathPosition === "after"
    ? [...ending.text, approach.aftermath]
    : [approach.aftermath, ...ending.text];
  return { ...ending, text: [...text, ...approach.outcomes[resolution]], choices: [] };
}
