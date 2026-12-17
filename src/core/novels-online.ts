import { validateJsonStructureBounds } from "./json-guard";
import { MAX_IMPORT_CHARS } from "./imports";
import type { VoiceClient } from "./voice";

export interface CuratedOnlineBook {
  id: string;
  titleZh: string;
  titleEn: string;
  authorZh: string;
  authorEn: string;
  category: string;
  gutenbergId: string;
  wikisourceTitle: string;
  authorAliases?: readonly string[];
  aliases?: readonly string[];
}

export interface OnlineNovelHit {
  id: string;
  title: string;
  titleZh: string;
  author: string;
  category: string;
  snippet: string;
  source: string;
  wikisourceRoot: string;
  gutenbergId?: string;
}

export interface OnlineBookChapterEntry {
  index: number;
  title: string;
  pageTitle: string;
  label: string;
}

export interface OnlineBookDirectory {
  chapters: OnlineBookChapterEntry[];
  truncated: boolean;
  note?: string;
}

export interface OnlineZhHint {
  titleEn: string;
  titleZh: string;
  author?: string;
  gutenbergId?: string;
}

const WIKISOURCE_API = "https://en.wikisource.org/w/api.php";
const WIKIDATA_API = "https://www.wikidata.org/w/api.php";
const MAX_SEARCH_BYTES = 1024 * 1024;
const MAX_WIKIDATA_BYTES = 512 * 1024;
const MAX_CHAPTER_BYTES = 2 * 1024 * 1024;
const MAX_TOC_PAGES = 4;
const MAX_TOC_TOTAL_BYTES = 2 * 1024 * 1024;
const CTRL_BIDI_RE = /[\u0000-\u0008\u000B\u000C\u000E-\u001F\u007F\u200E\u200F\u061C\u202A-\u202E\u2066-\u2069]/g;
const CJK_RE = /[\u4e00-\u9fff]/;
const LITERARY_DESC_RE = /\b(?:novel|novella|short story|short stories|fairy tale|fable|fables|epic poem|poetry collection|literary|fiction|novelist|author|writer|poet|playwright|children's book|book by|story by|play by|poem by)\b/i;

export const ONLINE_BOOK_CATEGORIES = ["全部", "文学", "悬疑", "童话", "科幻", "冒险", "成长"] as const;

export const CURATED_ONLINE_BOOKS: readonly CuratedOnlineBook[] = [
  {
    id: "curated_1342",
    titleZh: "傲慢与偏见",
    titleEn: "Pride and Prejudice",
    authorZh: "简·奥斯汀",
    authorEn: "Jane Austen",
    category: "文学",
    gutenbergId: "1342",
    wikisourceTitle: "Pride and Prejudice",
    authorAliases: ["奥斯汀", "简奥斯汀", "austen", "jane austen"],
    aliases: ["达西", "伊丽莎白"],
  },
  {
    id: "curated_1661",
    titleZh: "福尔摩斯探案集",
    titleEn: "The Adventures of Sherlock Holmes",
    authorZh: "阿瑟·柯南·道尔",
    authorEn: "Arthur Conan Doyle",
    category: "悬疑",
    gutenbergId: "1661",
    wikisourceTitle: "The Adventures of Sherlock Holmes",
    authorAliases: ["柯南道尔", "柯南·道尔", "道尔", "conan doyle", "doyle"],
    aliases: ["福尔摩斯", "夏洛克", "侦探", "sherlock", "holmes"],
  },
  {
    id: "curated_2852",
    titleZh: "巴斯克维尔的猎犬",
    titleEn: "The Hound of the Baskervilles",
    authorZh: "阿瑟·柯南·道尔",
    authorEn: "Arthur Conan Doyle",
    category: "悬疑",
    gutenbergId: "2852",
    wikisourceTitle: "The Hound of the Baskervilles",
    authorAliases: ["柯南道尔", "柯南·道尔", "conan doyle"],
    aliases: ["福尔摩斯", "猎犬", "sherlock", "baskervilles"],
  },
  {
    id: "curated_11",
    titleZh: "爱丽丝梦游仙境",
    titleEn: "Alice's Adventures in Wonderland",
    authorZh: "刘易斯·卡罗尔",
    authorEn: "Lewis Carroll",
    category: "童话",
    gutenbergId: "11",
    wikisourceTitle: "Alice's Adventures in Wonderland",
    authorAliases: ["卡罗尔", "carroll", "lewis carroll"],
    aliases: ["爱丽丝", "仙境", "alice", "wonderland"],
  },
  {
    id: "curated_1260",
    titleZh: "简·爱",
    titleEn: "Jane Eyre",
    authorZh: "夏洛蒂·勃朗特",
    authorEn: "Charlotte Brontë",
    category: "文学",
    gutenbergId: "1260",
    wikisourceTitle: "Jane Eyre",
    authorAliases: ["勃朗特", "夏洛蒂勃朗特", "bronte", "charlotte bronte"],
    aliases: ["简爱"],
  },
  {
    id: "curated_768",
    titleZh: "呼啸山庄",
    titleEn: "Wuthering Heights",
    authorZh: "艾米莉·勃朗特",
    authorEn: "Emily Brontë",
    category: "文学",
    gutenbergId: "768",
    wikisourceTitle: "Wuthering Heights",
    authorAliases: ["勃朗特", "艾米莉勃朗特", "emily bronte"],
    aliases: [],
  },
  {
    id: "curated_98",
    titleZh: "双城记",
    titleEn: "A Tale of Two Cities",
    authorZh: "查尔斯·狄更斯",
    authorEn: "Charles Dickens",
    category: "文学",
    gutenbergId: "98",
    wikisourceTitle: "A Tale of Two Cities",
    authorAliases: ["狄更斯", "dickens", "charles dickens"],
    aliases: [],
  },
  {
    id: "curated_1400",
    titleZh: "远大前程",
    titleEn: "Great Expectations",
    authorZh: "查尔斯·狄更斯",
    authorEn: "Charles Dickens",
    category: "成长",
    gutenbergId: "1400",
    wikisourceTitle: "Great Expectations",
    authorAliases: ["狄更斯", "dickens"],
    aliases: ["孤星血泪"],
  },
  {
    id: "curated_730",
    titleZh: "雾都孤儿",
    titleEn: "Oliver Twist",
    authorZh: "查尔斯·狄更斯",
    authorEn: "Charles Dickens",
    category: "成长",
    gutenbergId: "730",
    wikisourceTitle: "Oliver Twist",
    authorAliases: ["狄更斯", "dickens"],
    aliases: ["奥利弗"],
  },
  {
    id: "curated_174",
    titleZh: "道林·格雷的画像",
    titleEn: "The Picture of Dorian Gray",
    authorZh: "奥斯卡·王尔德",
    authorEn: "Oscar Wilde",
    category: "文学",
    gutenbergId: "174",
    wikisourceTitle: "The Picture of Dorian Gray",
    authorAliases: ["王尔德", "wilde", "oscar wilde"],
    aliases: ["道林格雷"],
  },
  {
    id: "curated_64317",
    titleZh: "了不起的盖茨比",
    titleEn: "The Great Gatsby",
    authorZh: "菲茨杰拉德",
    authorEn: "F. Scott Fitzgerald",
    category: "文学",
    gutenbergId: "64317",
    wikisourceTitle: "The Great Gatsby",
    authorAliases: ["菲茨杰拉德", "fitzgerald"],
    aliases: ["盖茨比", "gatsby"],
  },
  {
    id: "curated_863",
    titleZh: "斯泰尔斯庄园奇案",
    titleEn: "The Mysterious Affair at Styles",
    authorZh: "阿加莎·克里斯蒂",
    authorEn: "Agatha Christie",
    category: "悬疑",
    gutenbergId: "863",
    wikisourceTitle: "The Mysterious Affair at Styles",
    authorAliases: ["阿加莎", "克里斯蒂", "阿加莎克里斯蒂", "agatha", "christie", "agatha christie"],
    aliases: ["波洛", "poirot"],
  },
  {
    id: "curated_155",
    titleZh: "月亮宝石",
    titleEn: "The Moonstone",
    authorZh: "威尔基·柯林斯",
    authorEn: "Wilkie Collins",
    category: "悬疑",
    gutenbergId: "155",
    wikisourceTitle: "The Moonstone",
    authorAliases: ["柯林斯", "wilkie collins"],
    aliases: ["侦探", "moonstone"],
  },
  {
    id: "curated_43",
    titleZh: "化身博士",
    titleEn: "Strange Case of Dr Jekyll and Mr Hyde",
    authorZh: "史蒂文森",
    authorEn: "Robert Louis Stevenson",
    category: "悬疑",
    gutenbergId: "43",
    wikisourceTitle: "The Strange Case of Dr. Jekyll and Mr. Hyde",
    authorAliases: ["史蒂文森", "stevenson"],
    aliases: ["杰基尔", "海德", "jekyll", "hyde"],
  },
  {
    id: "curated_84",
    titleZh: "弗兰肯斯坦（科学怪人）",
    titleEn: "Frankenstein",
    authorZh: "玛丽·雪莱",
    authorEn: "Mary Shelley",
    category: "科幻",
    gutenbergId: "84",
    wikisourceTitle: "Frankenstein, or the Modern Prometheus",
    authorAliases: ["雪莱", "玛丽雪莱", "shelley", "mary shelley"],
    aliases: ["科学怪人", "frankenstein"],
  },
  {
    id: "curated_345",
    titleZh: "德古拉",
    titleEn: "Dracula",
    authorZh: "布拉姆·斯托克",
    authorEn: "Bram Stoker",
    category: "悬疑",
    gutenbergId: "345",
    wikisourceTitle: "Dracula",
    authorAliases: ["斯托克", "stoker", "bram stoker"],
    aliases: ["吸血鬼", "dracula"],
  },
  {
    id: "curated_35",
    titleZh: "时间机器",
    titleEn: "The Time Machine",
    authorZh: "威尔斯",
    authorEn: "H. G. Wells",
    category: "科幻",
    gutenbergId: "35",
    wikisourceTitle: "The Time Machine",
    authorAliases: ["威尔斯", "wells", "h. g. wells"],
    aliases: ["科幻"],
  },
  {
    id: "curated_36",
    titleZh: "世界大战",
    titleEn: "The War of the Worlds",
    authorZh: "威尔斯",
    authorEn: "H. G. Wells",
    category: "科幻",
    gutenbergId: "36",
    wikisourceTitle: "The War of the Worlds",
    authorAliases: ["威尔斯", "wells"],
    aliases: ["火星人"],
  },
  {
    id: "curated_164",
    titleZh: "海底两万里",
    titleEn: "Twenty Thousand Leagues Under the Sea",
    authorZh: "儒勒·凡尔纳",
    authorEn: "Jules Verne",
    category: "科幻",
    gutenbergId: "164",
    wikisourceTitle: "Twenty Thousand Leagues Under the Sea",
    authorAliases: ["凡尔纳", "儒勒凡尔纳", "verne", "jules verne"],
    aliases: ["尼摩船长"],
  },
  {
    id: "curated_103",
    titleZh: "八十天环游地球",
    titleEn: "Around the World in Eighty Days",
    authorZh: "儒勒·凡尔纳",
    authorEn: "Jules Verne",
    category: "冒险",
    gutenbergId: "103",
    wikisourceTitle: "Around the World in Eighty Days",
    authorAliases: ["凡尔纳", "verne"],
    aliases: ["环游世界"],
  },
  {
    id: "curated_120",
    titleZh: "金银岛",
    titleEn: "Treasure Island",
    authorZh: "史蒂文森",
    authorEn: "Robert Louis Stevenson",
    category: "冒险",
    gutenbergId: "120",
    wikisourceTitle: "Treasure Island",
    authorAliases: ["史蒂文森", "stevenson"],
    aliases: ["宝岛", "海盗"],
  },
  {
    id: "curated_521",
    titleZh: "鲁滨逊漂流记",
    titleEn: "Robinson Crusoe",
    authorZh: "丹尼尔·笛福",
    authorEn: "Daniel Defoe",
    category: "冒险",
    gutenbergId: "521",
    wikisourceTitle: "The Life and Adventures of Robinson Crusoe",
    authorAliases: ["笛福", "defoe", "daniel defoe"],
    aliases: ["鲁滨逊", "crusoe"],
  },
  {
    id: "curated_1184",
    titleZh: "基督山伯爵",
    titleEn: "The Count of Monte Cristo",
    authorZh: "大仲马",
    authorEn: "Alexandre Dumas",
    category: "冒险",
    gutenbergId: "1184",
    wikisourceTitle: "The Count of Monte Cristo",
    authorAliases: ["大仲马", "dumas", "alexandre dumas"],
    aliases: ["复仇", "monte cristo"],
  },
  {
    id: "curated_215",
    titleZh: "野性的呼唤",
    titleEn: "The Call of the Wild",
    authorZh: "杰克·伦敦",
    authorEn: "Jack London",
    category: "冒险",
    gutenbergId: "215",
    wikisourceTitle: "The Call of the Wild",
    authorAliases: ["杰克伦敦", "杰克·伦敦", "jack london"],
    aliases: [],
  },
  {
    id: "curated_16",
    titleZh: "彼得·潘",
    titleEn: "Peter Pan",
    authorZh: "詹姆斯·巴里",
    authorEn: "J. M. Barrie",
    category: "童话",
    gutenbergId: "16",
    wikisourceTitle: "Peter and Wendy",
    authorAliases: ["巴里", "barrie"],
    aliases: ["小飞侠", "peter pan"],
  },
  {
    id: "curated_55",
    titleZh: "绿野仙踪",
    titleEn: "The Wonderful Wizard of Oz",
    authorZh: "弗兰克·鲍姆",
    authorEn: "L. Frank Baum",
    category: "童话",
    gutenbergId: "55",
    wikisourceTitle: "The Wonderful Wizard of Oz",
    authorAliases: ["鲍姆", "baum"],
    aliases: ["奥兹国", "wizard of oz"],
  },
  {
    id: "curated_2591",
    titleZh: "格林童话",
    titleEn: "Grimms' Fairy Tales",
    authorZh: "格林兄弟",
    authorEn: "Brothers Grimm",
    category: "童话",
    gutenbergId: "2591",
    wikisourceTitle: "Grimm's Household Tales",
    authorAliases: ["格林兄弟", "格林", "grimm"],
    aliases: ["童话"],
  },
  {
    id: "curated_21",
    titleZh: "伊索寓言",
    titleEn: "Aesop's Fables",
    authorZh: "伊索",
    authorEn: "Aesop",
    category: "童话",
    gutenbergId: "21",
    wikisourceTitle: "Aesop's Fables",
    authorAliases: ["伊索", "aesop"],
    aliases: ["寓言"],
  },
  {
    id: "curated_514",
    titleZh: "小妇人",
    titleEn: "Little Women",
    authorZh: "路易莎·奥尔科特",
    authorEn: "Louisa May Alcott",
    category: "成长",
    gutenbergId: "514",
    wikisourceTitle: "Little Women",
    authorAliases: ["奥尔科特", "alcott"],
    aliases: [],
  },
  {
    id: "curated_45",
    titleZh: "绿山墙的安妮",
    titleEn: "Anne of Green Gables",
    authorZh: "露西·蒙哥马利",
    authorEn: "L. M. Montgomery",
    category: "成长",
    gutenbergId: "45",
    wikisourceTitle: "Anne of Green Gables",
    authorAliases: ["蒙哥马利", "montgomery"],
    aliases: ["安妮", "anne"],
  },
  {
    id: "curated_74",
    titleZh: "汤姆·索亚历险记",
    titleEn: "The Adventures of Tom Sawyer",
    authorZh: "马克·吐温",
    authorEn: "Mark Twain",
    category: "成长",
    gutenbergId: "74",
    wikisourceTitle: "The Adventures of Tom Sawyer",
    authorAliases: ["马克吐温", "马克·吐温", "twain", "mark twain"],
    aliases: ["汤姆索亚", "tom sawyer"],
  },
  {
    id: "curated_113",
    titleZh: "秘密花园",
    titleEn: "The Secret Garden",
    authorZh: "伯内特",
    authorEn: "Frances Hodgson Burnett",
    category: "成长",
    gutenbergId: "113",
    wikisourceTitle: "The Secret Garden",
    authorAliases: ["伯内特", "burnett"],
    aliases: ["花园"],
  },
];

function cleanText(raw: string): string {
  return raw.replace(CTRL_BIDI_RE, "").replace(/\s+/g, " ").trim();
}

function normalizeBookKey(raw: string): string {
  return cleanText(raw)
    .toLowerCase()
    .replace(/[’'`]/g, "'")
    .replace(/[^a-z0-9]+/g, " ")
    .trim();
}

function isAbortError(err: unknown, signal?: AbortSignal): boolean {
  if (signal?.aborted) return true;
  return err instanceof DOMException && err.name === "AbortError";
}

function htmlToPlainText(html: string): string {
  if (typeof document === "undefined") {
    return cleanText(html.replace(/<[^>]+>/g, " "));
  }
  const tpl = document.createElement("template");
  tpl.innerHTML = html;
  tpl.content.querySelectorAll("script,style,iframe,object,embed,svg,img").forEach((n) => n.remove());
  return cleanText(tpl.content.textContent ?? "");
}

export function curatedToHit(book: CuratedOnlineBook): OnlineNovelHit {
  return {
    id: book.id,
    title: book.titleEn,
    titleZh: book.titleZh,
    author: `${book.authorZh} · ${book.authorEn}`,
    category: book.category,
    snippet: `${book.category} · 经典英文原著（可展开章节目录按章拉取）`,
    source: "精选公版双语书目",
    wikisourceRoot: book.wikisourceTitle,
    gutenbergId: book.gutenbergId,
  };
}

export function listCuratedOnlineBooks(category = "全部"): OnlineNovelHit[] {
  const list =
    category === "全部" ? CURATED_ONLINE_BOOKS : CURATED_ONLINE_BOOKS.filter((b) => b.category === category);
  return list.map(curatedToHit);
}

/** 按中/英文关键词检索内置精选书目 + 本机已收录名著映射，同时准确区分作者/书名并返回远程英文检索词。 */
export function matchLocalBilingualBooks(
  query: string,
  extraHints: readonly OnlineZhHint[] = [],
): { hits: OnlineNovelHit[]; englishQuery: string } {
  const q = cleanText(query);
  if (!q) return { hits: [], englishQuery: "" };
  const qLow = q.toLowerCase();
  const hits: OnlineNovelHit[] = [];
  const seenKey = new Set<string>();
  let matchedAuthorEn = "";
  let matchedTitleEn = "";

  for (const book of CURATED_ONLINE_BOOKS) {
    const isAuthorMatch =
      book.authorZh.toLowerCase().includes(qLow) ||
      book.authorEn.toLowerCase().includes(qLow) ||
      (book.authorAliases ?? []).some((a) => a.toLowerCase() === qLow || a.toLowerCase().includes(qLow) || (qLow.length >= 2 && qLow.includes(a.toLowerCase())));
    const isTitleOrAliasMatch =
      book.titleZh.toLowerCase().includes(qLow) ||
      book.titleEn.toLowerCase().includes(qLow) ||
      book.category.toLowerCase() === qLow ||
      (book.aliases ?? []).some((a) => a.toLowerCase().includes(qLow) || (qLow.length >= 2 && qLow.includes(a.toLowerCase())));

    if (isAuthorMatch || isTitleOrAliasMatch) {
      seenKey.add(normalizeBookKey(book.titleEn));
      hits.push(curatedToHit(book));
      if (isAuthorMatch && !matchedAuthorEn) matchedAuthorEn = book.authorEn;
      if (isTitleOrAliasMatch && !matchedTitleEn) matchedTitleEn = book.titleEn;
    }
  }

  for (const h of extraHints) {
    const k = normalizeBookKey(h.titleEn);
    if (!k || seenKey.has(k)) continue;
    const authorMatch = Boolean(h.author && h.author.toLowerCase().includes(qLow));
    const titleMatch =
      h.titleZh.toLowerCase().includes(qLow) ||
      h.titleEn.toLowerCase().includes(qLow) ||
      (matchedAuthorEn !== "" && Boolean(h.author && h.author.toLowerCase().includes(matchedAuthorEn.toLowerCase())));
    if (authorMatch || titleMatch) {
      seenKey.add(k);
      hits.push({
        id: h.gutenbergId ? `hint_${h.gutenbergId}` : `hint_${hits.length}`,
        title: h.titleEn,
        titleZh: h.titleZh,
        author: h.author ?? "",
        category: "经典",
        snippet: "公版英文原著（支持展开章节目录）",
        source: "双语名著索引",
        wikisourceRoot: h.titleEn,
        gutenbergId: h.gutenbergId,
      });
      if (!matchedTitleEn && titleMatch && !matchedAuthorEn) matchedTitleEn = h.titleEn;
      if (hits.length >= 20) break;
    }
  }

  let englishQuery = q;
  if (CJK_RE.test(q)) {
    // 优先保留作者英文名（如搜「阿加莎」直接搜 Agatha Christie，避免被改写成单本书名）
    if (matchedAuthorEn) englishQuery = matchedAuthorEn;
    else if (matchedTitleEn) englishQuery = matchedTitleEn;
    else if (hits.length > 0) englishQuery = hits[0]!.title;
  }
  return { hits, englishQuery };
}

function buildZhLookup(extraHints: readonly OnlineZhHint[]): Map<string, string> {
  const map = new Map<string, string>();
  for (const b of CURATED_ONLINE_BOOKS) {
    map.set(normalizeBookKey(b.titleEn), b.titleZh);
    map.set(normalizeBookKey(b.wikisourceTitle), b.titleZh);
  }
  for (const h of extraHints) {
    if (!h.titleZh) continue;
    const k = normalizeBookKey(h.titleEn);
    if (k && !map.has(k)) map.set(k, h.titleZh);
  }
  return map;
}

export function resolveTitleZh(titleEn: string, zhMap: ReadonlyMap<string, string>): string {
  const root = titleEn.split("/")[0] ?? titleEn;
  const norm = normalizeBookKey(root);
  if (!norm) return "";
  const direct = zhMap.get(norm);
  if (direct) return direct;
  const stripped = norm.replace(/^the\s+/, "");
  for (const [k, zh] of zhMap) {
    if (k.replace(/^the\s+/, "") === stripped) return zh;
  }
  return "";
}

export function extractWikisourceParagraphsWithMeta(html: string): { paragraphs: string[]; truncated: boolean } {
  const paragraphs: string[] = [];
  let totalChars = 0;
  let truncated = false;
  const pushPara = (raw: string): void => {
    const text = cleanText(raw);
    if (text.length < 3 || !/[A-Za-z]/.test(text)) return;
    if (/^(?:chapter|page|section)\s+\d+$/i.test(text) || /^\d+$/.test(text)) return;
    const sep = paragraphs.length === 0 ? 0 : 1;
    const remain = MAX_IMPORT_CHARS - totalChars - sep;
    if (remain <= 0) {
      truncated = true;
      return;
    }
    if (text.length > remain) {
      const clipped = text.slice(0, remain).trim();
      if (clipped) paragraphs.push(clipped);
      totalChars = MAX_IMPORT_CHARS;
      truncated = true;
      return;
    }
    paragraphs.push(text);
    totalChars += sep + text.length;
  };

  if (typeof document !== "undefined") {
    const tpl = document.createElement("template");
    tpl.innerHTML = html;
    tpl.content
      .querySelectorAll(
        "script,style,iframe,object,embed,table,svg,img,sup,.ws-noexport,.wst-header,.pagenum,.reference,.mw-editsection,.noprint",
      )
      .forEach((n) => n.remove());
    const pNodes = tpl.content.querySelectorAll("p");
    if (pNodes.length > 0) {
      pNodes.forEach((node) => pushPara(node.textContent ?? ""));
    } else {
      for (const line of (tpl.content.textContent ?? "").split(/\n+/)) pushPara(line);
    }
  } else {
    const stripped = html
      .replace(/<(script|style|table|svg|iframe)[^>]*>[\s\S]*?<\/\1>/gi, " ")
      .replace(/<\/p>/gi, "\n\n")
      .replace(/<[^>]+>/g, " ");
    for (const part of stripped.split(/\n\s*\n/)) pushPara(part);
  }
  return { paragraphs, truncated };
}

export function extractWikisourceParagraphs(html: string): string[] {
  return extractWikisourceParagraphsWithMeta(html).paragraphs;
}

async function fetchBoundedJson(url: string, maxBytes: number, signal?: AbortSignal): Promise<{ data: unknown; byteLength: number }> {
  if (signal?.aborted) throw new DOMException("Aborted", "AbortError");
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), 20_000);
  const onAbort = () => controller.abort();
  signal?.addEventListener("abort", onAbort, { once: true });
  try {
    const res = await fetch(url, {
      method: "GET",
      mode: "cors",
      credentials: "omit",
      redirect: "error",
      cache: "no-store",
      referrerPolicy: "no-referrer",
      signal: controller.signal,
    });
    if (!res.ok) throw new Error(`公版书库请求失败（HTTP ${res.status}）`);
    const ct = res.headers.get("content-type")?.toLowerCase() ?? "";
    if (!ct || !ct.includes("json")) throw new Error("公版书库返回了非 JSON 响应。");
    const declaredHeader = res.headers.get("content-length");
    const declared = declaredHeader !== null ? Number(declaredHeader) : NaN;
    if (Number.isFinite(declared) && declared > maxBytes) throw new Error("公版书库响应体积超出安全上限。");

    let text = "";
    let totalBytes = 0;
    if (res.body && typeof res.body.getReader === "function") {
      const reader = res.body.getReader();
      const decoder = new TextDecoder("utf-8");
      const chunks: string[] = [];
      try {
        while (true) {
          if (signal?.aborted) {
            await reader.cancel().catch(() => undefined);
            throw new DOMException("Aborted", "AbortError");
          }
          const { done, value } = await reader.read();
          if (done) break;
          if (!value) continue;
          totalBytes += value.byteLength;
          if (totalBytes > maxBytes) {
            await reader.cancel().catch(() => undefined);
            throw new Error("公版书库响应体积超出安全上限。");
          }
          chunks.push(decoder.decode(value, { stream: true }));
        }
        chunks.push(decoder.decode());
        text = chunks.join("");
      } finally {
        reader.releaseLock();
      }
    } else if (Number.isFinite(declared) && declared >= 0 && declared <= maxBytes) {
      text = await res.text();
      totalBytes = new TextEncoder().encode(text).byteLength;
      if (totalBytes > maxBytes) throw new Error("公版书库响应体积超出安全上限。");
    } else {
      throw new Error("当前运行环境不支持流式体积校验，已拒绝无长度上限的响应。");
    }
    validateJsonStructureBounds(text);
    return { data: JSON.parse(text), byteLength: totalBytes };
  } finally {
    clearTimeout(timer);
    signal?.removeEventListener("abort", onAbort);
  }
}

function hasCjkRelevance(query: string, candidateZh: string): boolean {
  const q = cleanText(query);
  const c = cleanText(candidateZh);
  if (!q || !c) return false;
  if (c.includes(q) || q.includes(c)) return true;
  const qChars = new Set([...q].filter((ch) => CJK_RE.test(ch)));
  const cChars = new Set([...c].filter((ch) => CJK_RE.test(ch)));
  let overlap = 0;
  for (const ch of cChars) {
    if (qChars.has(ch)) overlap++;
  }
  return overlap >= Math.min(2, qChars.size);
}

/** 通过 Wikidata 公开接口把未收录的中文书名/作者动态解析为英文原名（仅接受文学/书籍/作家实体且要求中文命中匹配）。 */
export async function resolveChineseBookQueryViaWikidata(
  zhQuery: string,
  signal?: AbortSignal,
): Promise<{ enQuery: string; zhLabel: string } | null> {
  const clean = cleanText(zhQuery).slice(0, 60);
  if (!clean || !CJK_RE.test(clean)) return null;
  try {
    const params = new URLSearchParams({
      action: "wbsearchentities",
      search: clean,
      language: "zh",
      uselang: "en",
      limit: "6",
      format: "json",
      origin: "*",
    });
    const { data } = await fetchBoundedJson(`${WIKIDATA_API}?${params.toString()}`, MAX_WIKIDATA_BYTES, signal);
    const parsed = data as {
      search?: Array<{ label?: unknown; description?: unknown; match?: { text?: unknown } }>;
    };
    const items = Array.isArray(parsed?.search) ? parsed.search : [];
    const preferred = items.find((it) => {
      if (typeof it.label !== "string" || !/[A-Za-z]{2}/.test(it.label)) return false;
      if (typeof it.description !== "string" || !LITERARY_DESC_RE.test(it.description)) return false;
      const matchText = typeof it.match?.text === "string" ? cleanText(it.match.text) : "";
      return matchText.length > 0 && hasCjkRelevance(clean, matchText);
    });
    if (!preferred || typeof preferred.label !== "string") return null;
    const enQuery = cleanText(preferred.label).slice(0, 80);
    const zhLabel = typeof preferred.match?.text === "string" ? cleanText(preferred.match.text).slice(0, 40) : clean;
    return enQuery ? { enQuery, zhLabel } : null;
  } catch (err) {
    if (isAbortError(err, signal)) throw err;
    return null;
  }
}

/** 支持中英文混搜公版名著：先匹配中英双语名著索引，中文未命中走 Wikidata 文学实体转译，再检索 Wikisource。 */
export async function searchOnlineNovels(
  query: string,
  signal?: AbortSignal,
  extraHints: readonly OnlineZhHint[] = [],
): Promise<OnlineNovelHit[]> {
  const clean = cleanText(query).slice(0, 80);
  if (!clean) return [];

  const zhMap = buildZhLookup(extraHints);
  const local = matchLocalBilingualBooks(clean, extraHints);
  let remoteQuery = local.englishQuery;
  let wikidataZh = "";

  if (CJK_RE.test(remoteQuery)) {
    const resolved = await resolveChineseBookQueryViaWikidata(remoteQuery, signal);
    if (resolved) {
      remoteQuery = resolved.enQuery;
      wikidataZh = resolved.zhLabel;
      const k = normalizeBookKey(resolved.enQuery);
      if (k && !zhMap.has(k)) zhMap.set(k, resolved.zhLabel);
    }
  }

  const out: OnlineNovelHit[] = [...local.hits];
  const seenRoots = new Set<string>(out.map((h) => normalizeBookKey(h.wikisourceRoot || h.title)));

  if (!CJK_RE.test(remoteQuery)) {
    const params = new URLSearchParams({
      action: "query",
      list: "search",
      srsearch: remoteQuery,
      srnamespace: "0",
      srlimit: "12",
      format: "json",
      origin: "*",
    });
    try {
      const { data } = await fetchBoundedJson(`${WIKISOURCE_API}?${params.toString()}`, MAX_SEARCH_BYTES, signal);
      const parsed = data as {
        error?: { info?: unknown };
        query?: { search?: Array<{ pageid?: unknown; title?: unknown; snippet?: unknown }> };
      };
      if (parsed?.error) throw new Error("Wikisource 检索服务返回错误，请稍后重试。");
      const items = Array.isArray(parsed?.query?.search) ? parsed.query.search : [];
      for (const item of items) {
        if (typeof item.title !== "string" || !item.title.trim()) continue;
        const title = cleanText(item.title).slice(0, 120);
        const root = title.split("/")[0]?.trim() || title;
        const rootKey = normalizeBookKey(root);
        if (seenRoots.has(rootKey)) continue;
        seenRoots.add(rootKey);
        const snippet = typeof item.snippet === "string" ? htmlToPlainText(item.snippet).slice(0, 180) : "";
        const id =
          typeof item.pageid === "number" && Number.isSafeInteger(item.pageid) ? `ws_${item.pageid}` : `ws_${out.length}`;
        const matchedZh =
          resolveTitleZh(root, zhMap) || (normalizeBookKey(root) === normalizeBookKey(remoteQuery) ? wikidataZh : "");
        out.push({
          id,
          title: root,
          titleZh: matchedZh,
          author: "",
          category: "公版书",
          snippet: snippet || "Wikisource 维基文库公版资源",
          source: "Wikisource 维基文库",
          wikisourceRoot: root,
        });
      }
    } catch (err) {
      if (isAbortError(err, signal) || out.length === 0) throw err;
    }
  }
  return out;
}

function romanToInt(raw: string): number | null {
  const s = raw.toUpperCase();
  if (!/^[IVXLCDM]+$/.test(s)) return null;
  const vals: Record<string, number> = { I: 1, V: 5, X: 10, L: 50, C: 100, D: 500, M: 1000 };
  let total = 0;
  for (let i = 0; i < s.length; i++) {
    const cur = vals[s[i]!] ?? 0;
    const next = vals[s[i + 1]!] ?? 0;
    total += cur < next ? -cur : cur;
  }
  return total > 0 ? total : null;
}

export function extractSegmentSortNum(segment: string): number {
  const s = cleanText(segment);
  const numMatch = s.match(/\b(\d{1,4})\b/);
  if (numMatch) return Number(numMatch[1]);
  const romanMatch =
    s.match(/(?:volume|book|part|chapter|act|letter|adventure|story|stave|section)\s+([IVXLCDM]{1,7})\b/i) ??
    s.match(/^([IVXLCDM]{1,7})(?:[.:—–\s-]|$)/);
  if (romanMatch) {
    const r = romanToInt(romanMatch[1]!);
    if (r !== null) return r;
  }
  return 99999;
}

export function extractChapterSortNum(title: string): number {
  const tail = title.includes("/") ? title.slice(title.lastIndexOf("/") + 1) : title;
  return extractSegmentSortNum(tail);
}

/** 多级自然排序（兼容 Volume 1/Chapter 2 < Volume 2/Chapter 1、阿拉伯数字与裸罗马数字 /IX）。 */
export function compareChapterPaths(a: string, b: string, rootPrefix: string): number {
  const relA = a.startsWith(`${rootPrefix}/`) ? a.slice(rootPrefix.length + 1) : a;
  const relB = b.startsWith(`${rootPrefix}/`) ? b.slice(rootPrefix.length + 1) : b;
  const segsA = relA.split("/").map((s) => s.trim());
  const segsB = relB.split("/").map((s) => s.trim());
  const len = Math.max(segsA.length, segsB.length);
  for (let i = 0; i < len; i++) {
    const sa = segsA[i] ?? "";
    const sb = segsB[i] ?? "";
    if (sa === sb) continue;
    const na = extractSegmentSortNum(sa);
    const nb = extractSegmentSortNum(sb);
    if (na !== nb) return na - nb;
    const cmp = sa.localeCompare(sb, "en", { numeric: true, sensitivity: "base" });
    if (cmp !== 0) return cmp;
  }
  return relA.localeCompare(relB, "en");
}

/** 枚举指定 Wikisource 书目的真实章节目录（支持分页续拉、多级自然排序、明确区分 API 错误与单篇全文）。 */
export async function fetchOnlineBookChapters(
  bookRootTitle: string,
  signal?: AbortSignal,
): Promise<OnlineBookDirectory> {
  const cleanRoot = cleanText(bookRootTitle.split("/")[0] ?? bookRootTitle).slice(0, 140);
  if (!cleanRoot) throw new Error("书目标题无效。");

  const collected = new Set<string>();
  let apcontinue: string | undefined;
  let totalBytes = 0;
  let truncated = false;

  for (let page = 0; page < MAX_TOC_PAGES; page++) {
    const params = new URLSearchParams({
      action: "query",
      list: "allpages",
      apprefix: `${cleanRoot}/`,
      apnamespace: "0",
      aplimit: "100",
      format: "json",
      origin: "*",
    });
    if (apcontinue) params.set("apcontinue", apcontinue);
    const remainBytes = Math.min(MAX_SEARCH_BYTES, MAX_TOC_TOTAL_BYTES - totalBytes);
    if (remainBytes <= 1024) {
      truncated = true;
      break;
    }
    const { data, byteLength } = await fetchBoundedJson(`${WIKISOURCE_API}?${params.toString()}`, remainBytes, signal);
    totalBytes += byteLength;
    const parsed = data as {
      error?: { info?: unknown };
      continue?: { apcontinue?: unknown };
      query?: { allpages?: Array<{ title?: unknown }> };
    };
    if (parsed?.error) {
      throw new Error("Wikisource 章节目录接口返回错误，请稍后重试。");
    }
    const pages = Array.isArray(parsed?.query?.allpages) ? parsed.query.allpages : [];
    for (const p of pages) {
      if (typeof p.title !== "string") continue;
      const t = cleanText(p.title);
      if (!t.startsWith(`${cleanRoot}/`)) continue;
      const sub = t.slice(cleanRoot.length + 1).toLowerCase();
      if (sub.length > 0 && !/^(?:index|contents|table of contents|cover|title page|illustrations?)$/.test(sub)) {
        collected.add(t);
      }
    }
    const nextToken = typeof parsed?.continue?.apcontinue === "string" ? parsed.continue.apcontinue : "";
    if (!nextToken) {
      apcontinue = undefined;
      break;
    }
    apcontinue = nextToken;
    if (page === MAX_TOC_PAGES - 1) truncated = true;
  }

  if (collected.size === 0) {
    return {
      chapters: [{ index: 1, title: cleanRoot, pageTitle: cleanRoot, label: "全文阅读" }],
      truncated: false,
    };
  }

  const sorted = [...collected].sort((a, b) => compareChapterPaths(a, b, cleanRoot));
  const chapters = sorted.map((pageTitle, idx) => {
    const sub = pageTitle.slice(cleanRoot.length + 1);
    return {
      index: idx + 1,
      title: sub,
      pageTitle,
      label: `第 ${idx + 1} 章 · ${sub}`,
    };
  });
  return {
    chapters,
    truncated,
    note: truncated ? `本书章节较多，已列出前 ${chapters.length} 节` : undefined,
  };
}

/** 拉取指定 Wikisource 页面的纯英文正文段落（透出是否触达单篇 5 万字上限）。 */
export async function fetchOnlineNovelChapter(
  title: string,
  signal?: AbortSignal,
): Promise<{ title: string; paragraphs: string[]; truncated: boolean }> {
  const cleanTitle = cleanText(title).slice(0, 160);
  if (!cleanTitle) throw new Error("章节标题无效。");
  const params = new URLSearchParams({
    action: "parse",
    page: cleanTitle,
    prop: "text",
    format: "json",
    origin: "*",
  });
  const { data } = await fetchBoundedJson(`${WIKISOURCE_API}?${params.toString()}`, MAX_CHAPTER_BYTES, signal);
  const parsed = data as {
    parse?: { title?: unknown; text?: { "*"?: unknown } };
    error?: { info?: unknown };
  };
  if (parsed?.error) {
    throw new Error("未能读取该章节正文，请尝试其他章节。");
  }
  const html = parsed?.parse?.text?.["*"];
  if (typeof html !== "string" || !html.trim()) {
    throw new Error("未能读取该章节正文，请尝试其他章节。");
  }
  const { paragraphs, truncated } = extractWikisourceParagraphsWithMeta(html);
  if (paragraphs.length === 0) {
    throw new Error("该页面没有足够的英文小说正文段落，建议选择其他具体章节。");
  }
  const resolvedTitle = typeof parsed.parse?.title === "string" ? cleanText(parsed.parse.title).slice(0, 100) : cleanTitle;
  return { title: resolvedTitle, paragraphs, truncated };
}

/** 按句边界无损拆分超长英文段落，避免 AI 翻译静默截断丢字。 */
export function splitParagraphForTranslation(text: string, maxChars = 1500): string[] {
  const clean = cleanText(text);
  if (!clean) return [];
  if (clean.length <= maxChars) return [clean];
  const out: string[] = [];
  let start = 0;
  while (start < clean.length) {
    const remaining = clean.length - start;
    if (remaining <= maxChars) {
      out.push(clean.slice(start).trim());
      break;
    }
    const limit = start + maxChars;
    let cut = -1;
    for (let i = limit; i >= start + Math.floor(maxChars / 2); i--) {
      const ch = clean[i - 1];
      if ((ch === "." || ch === "!" || ch === "?" || ch === ";") && i < clean.length && /\s/.test(clean[i]!)) {
        cut = i;
        break;
      }
    }
    if (cut < 0) {
      const sp = clean.lastIndexOf(" ", limit);
      cut = sp > start + Math.floor(maxChars / 2) ? sp : limit;
    }
    // 避免拆断 UTF-16 代理对（高代理项 0xD800–0xDBFF）
    if (cut > start + 1 && cut < clean.length) {
      const prevCode = clean.charCodeAt(cut - 1);
      if (prevCode >= 0xd800 && prevCode <= 0xdbff) cut--;
    }
    const piece = clean.slice(start, cut).trim();
    if (piece) out.push(piece);
    start = cut;
    while (start < clean.length && /\s/.test(clean[start]!)) start++;
  }
  return out;
}

export function parseNumberedTranslationBatch(reply: string, expected: number): string[] | null {
  const re = /\[\[\s*\[?\s*(\d+)\s*\]?\s*\]\]/g;
  const matches = [...reply.matchAll(re)];
  if (matches.length !== expected) return null;
  const out = new Array<string>(expected);
  for (let i = 0; i < matches.length; i++) {
    const m = matches[i]!;
    const idx = Number(m[1]);
    if (idx !== i || out[idx] !== undefined) return null;
    const start = (m.index ?? 0) + m[0].length;
    const end = matches[i + 1]?.index ?? reply.length;
    const val = cleanText(reply.slice(start, end));
    if (!val) return null;
    out[idx] = val;
  }
  return out;
}

/**
 * 使用用户自配 BYOK 对话接口按需逐段生成自然中文双语对照（超长段自动按句拆块翻译后合并，零静默截断、零内置密钥）。
 */
export async function translateParagraphsWithByok(
  paragraphs: readonly string[],
  client: VoiceClient,
  onProgress?: (done: number, total: number) => void,
  signal?: AbortSignal,
): Promise<string[]> {
  const BATCH_SIZE = 5;
  const MAX_BATCH_CHARS = 4500;
  const total = paragraphs.length;
  const paraParts: string[][] = Array.from({ length: total }, () => []);
  const paraRemaining = new Array<number>(total).fill(0);
  const chunks: Array<{ paraIdx: number; text: string }> = [];

  for (let i = 0; i < total; i++) {
    const pieces = splitParagraphForTranslation(paragraphs[i] ?? "", 1500);
    paraRemaining[i] = pieces.length;
    for (const piece of pieces) {
      chunks.push({ paraIdx: i, text: piece });
    }
  }

  let completedParas = paraRemaining.filter((n) => n === 0).length;
  const sysPrompt =
    "You are a literary English-to-Simplified-Chinese translator. Translate each numbered English paragraph faithfully and naturally into Simplified Chinese. Preserve every marker [[[0]]], [[[1]]], ... exactly in order, with no extra commentary.";

  let cursor = 0;
  while (cursor < chunks.length) {
    if (signal?.aborted) throw new DOMException("Aborted", "AbortError");
    const batch: Array<{ paraIdx: number; text: string }> = [];
    let batchChars = 0;
    while (cursor < chunks.length && batch.length < BATCH_SIZE) {
      const next = chunks[cursor]!;
      if (batch.length > 0 && batchChars + next.text.length > MAX_BATCH_CHARS) break;
      batch.push(next);
      batchChars += next.text.length;
      cursor++;
    }
    const prompt = batch.map((c, idx) => `[[[${idx}]]] ${c.text}`).join("\n\n");
    const reply = await client.chat(
      [
        { role: "system", content: sysPrompt },
        { role: "user", content: prompt },
      ],
      signal,
    );
    const parsed = reply.truncated ? null : parseNumberedTranslationBatch(reply.text, batch.length);
    if (parsed) {
      for (let i = 0; i < parsed.length; i++) {
        const pIdx = batch[i]!.paraIdx;
        paraParts[pIdx]!.push(parsed[i]!);
        if (--paraRemaining[pIdx]! === 0) completedParas++;
      }
    } else {
      for (let i = 0; i < batch.length; i++) {
        if (signal?.aborted) throw new DOMException("Aborted", "AbortError");
        const single = await client.chat(
          [
            { role: "system", content: "Translate the English paragraph into natural Simplified Chinese. Output only the Chinese translation." },
            { role: "user", content: batch[i]!.text },
          ],
          signal,
        );
        if (single.truncated) {
          throw new Error("模型输出达到长度上限，译文被截断，请更换输出上限更高的模型后重试。");
        }
        const pIdx = batch[i]!.paraIdx;
        paraParts[pIdx]!.push(cleanText(single.text));
        if (--paraRemaining[pIdx]! === 0) completedParas++;
      }
    }
    onProgress?.(Math.min(total, completedParas), total);
  }
  return paraParts.map((parts) => {
    const joined = parts.join("");
    if (joined.length > 4000) {
      throw new Error("单段译文超过 4000 字持久化上限，请将超长段落拆分后再翻译。");
    }
    return joined;
  });
}
