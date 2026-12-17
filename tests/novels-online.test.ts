import { afterEach, describe, expect, it, vi } from "vitest";
import { sanitizeImportedArticle } from "../src/core/imports";
import {
  compareChapterPaths,
  extractChapterSortNum,
  extractWikisourceParagraphs,
  fetchOnlineBookChapters,
  listCuratedOnlineBooks,
  matchLocalBilingualBooks,
  parseNumberedTranslationBatch,
  resolveChineseBookQueryViaWikidata,
  searchOnlineNovels,
  splitParagraphForTranslation,
  translateParagraphsWithByok,
} from "../src/core/novels-online";

function jsonResponse(data: unknown, status = 200): Response {
  const bytes = new TextEncoder().encode(JSON.stringify(data));
  return new Response(bytes, {
    status,
    headers: { "content-type": "application/json; charset=utf-8" },
  });
}

describe("bilingual online public-domain novels & chapter directory", () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it("lists curated bilingual classics by category and distinguishes authors vs titles", () => {
    const all = listCuratedOnlineBooks("全部");
    expect(all.length).toBeGreaterThanOrEqual(25);
    expect(all.every((b) => b.titleZh.length >= 2 && b.title.length >= 3)).toBe(true);

    const mystery = listCuratedOnlineBooks("悬疑");
    expect(mystery.length).toBeGreaterThanOrEqual(4);
    expect(mystery.every((b) => b.category === "悬疑")).toBe(true);

    const zhHit = matchLocalBilingualBooks("傲慢与偏见");
    expect(zhHit.hits[0]?.title).toBe("Pride and Prejudice");
    expect(zhHit.hits[0]?.titleZh).toBe("傲慢与偏见");
    expect(zhHit.englishQuery).toBe("Pride and Prejudice");

    // 搜作者名（哪怕精选里只有 1 本）也必须保留作者英文名，不能改写为单本书名
    const agathaHit = matchLocalBilingualBooks("阿加莎");
    expect(agathaHit.englishQuery).toBe("Agatha Christie");

    const dickensHit = matchLocalBilingualBooks("狄更斯");
    expect(dickensHit.hits.length).toBeGreaterThanOrEqual(2);
    expect(dickensHit.englishQuery).toBe("Charles Dickens");

    const hintHit = matchLocalBilingualBooks("白鲸", [
      { titleEn: "Moby-Dick", titleZh: "白鲸", author: "Herman Melville", gutenbergId: "2701" },
    ]);
    expect(hintHit.hits[0]?.title).toBe("Moby-Dick");
    expect(hintHit.hits[0]?.titleZh).toBe("白鲸");
    expect(hintHit.englishQuery).toBe("Moby-Dick");
  });

  it("sorts multi-level Volume/Chapter paths and bare Roman numerals naturally", () => {
    expect(extractChapterSortNum("Pride and Prejudice/Chapter 2")).toBe(2);
    expect(extractChapterSortNum("Pride and Prejudice/Chapter 10")).toBe(10);
    expect(extractChapterSortNum("Jane Eyre/Chapter IV")).toBe(4);
    expect(extractChapterSortNum("Jane Eyre/IX")).toBe(9);

    const paths = [
      "Book/Volume 2/Chapter 1",
      "Book/Volume 1/Chapter 10",
      "Book/Volume 1/Chapter 2",
      "Book/Volume 1/IX",
    ];
    paths.sort((a, b) => compareChapterPaths(a, b, "Book"));
    expect(paths).toEqual([
      "Book/Volume 1/Chapter 2",
      "Book/Volume 1/IX",
      "Book/Volume 1/Chapter 10",
      "Book/Volume 2/Chapter 1",
    ]);
  });

  it("paginates Wikisource directories, rejects API errors, and filters non-literary Wikidata entities", async () => {
    const requestedUrls: string[] = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (url: string) => {
        requestedUrls.push(url);
        if (url.includes("wikidata.org")) {
          if (url.includes(encodeURIComponent("无关地名测试"))) {
            return jsonResponse({
              search: [
                { label: "Some Random City", description: "city in Europe", match: { text: "无关地名测试" } },
                { label: "No Match Field Novel", description: "novel by Author" },
              ],
            });
          }
          return jsonResponse({
            search: [
              { label: "Moby-Dick", description: "1851 novel by Herman Melville", match: { text: "白鲸记" } },
            ],
          });
        }
        if (url.includes("list=allpages")) {
          if (url.includes("BrokenBook")) {
            return jsonResponse({ error: { code: "badtitle", info: "Bad title" } });
          }
          if (!url.includes("apcontinue=")) {
            return jsonResponse({
              continue: { apcontinue: "Pride_and_Prejudice/Chapter_10" },
              query: {
                allpages: [
                  { title: "Pride and Prejudice/Chapter 2" },
                  { title: "Pride and Prejudice/Chapter 1" },
                  { title: "Pride and Prejudice/Contents" },
                ],
              },
            });
          }
          return jsonResponse({
            query: {
              allpages: [{ title: "Pride and Prejudice/Chapter 10" }],
            },
          });
        }
        return jsonResponse({
          query: {
            search: [
              { pageid: 101, title: "Moby-Dick/Chapter 1", snippet: "Call me Ishmael." },
            ],
          },
        });
      }),
    );

    // 1. 分页续拉全部章节并按自然序排列
    const dir = await fetchOnlineBookChapters("Pride and Prejudice");
    expect(dir.truncated).toBe(false);
    expect(dir.chapters.map((c) => c.title)).toEqual(["Chapter 1", "Chapter 2", "Chapter 10"]);

    // 2. HTTP 200 但返回 error 对象时必须抛错，不能伪造“全文阅读”
    await expect(fetchOnlineBookChapters("BrokenBook")).rejects.toThrow(/错误/);

    // 3. Wikidata 拒绝非文学实体
    const rejected = await resolveChineseBookQueryViaWikidata("无关地名测试");
    expect(rejected).toBeNull();

    // 4. Wikidata 转译为 Moby-Dick 并断言实际发出的 srsearch
    const searchHits = await searchOnlineNovels("白鲸记");
    expect(searchHits.some((h) => h.title === "Moby-Dick" && h.titleZh === "白鲸记")).toBe(true);
    expect(requestedUrls.some((u) => u.includes("srsearch=Moby-Dick"))).toBe(true);

    // 5. 预取消信号必须直接抛出 AbortError，绝不吞掉
    const ac = new AbortController();
    ac.abort();
    await expect(searchOnlineNovels("白鲸记", ac.signal)).rejects.toThrow();
  });

  it("preserves short literary dialogue in Wikisource HTML and parses numbered BYOK translations", () => {
    const html =
      "<p>\"Yes.\"</p><p>It is a truth universally acknowledged, that a single man in possession of a good fortune, must be in want of a wife.</p><script>evil()</script><p>123</p>";
    const paras = extractWikisourceParagraphs(html);
    expect(paras).toEqual([
      "\"Yes.\"",
      "It is a truth universally acknowledged, that a single man in possession of a good fortune, must be in want of a wife.",
    ]);

    expect(parseNumberedTranslationBatch("[[[0]]] 第一段译文。\n\n[[[1]]] 第二段译文。", 2)).toEqual([
      "第一段译文。",
      "第二段译文。",
    ]);
  });

  it("splits long paragraphs (>1500 chars) losslessly for BYOK translation and reassembles full tail", async () => {
    const unit = "Sherlock Holmes examined the lantern carefully beside the river harbor. ";
    const longPara = unit.repeat(30) + "FINAL_TAIL_MARKER.";
    expect(longPara.length).toBeGreaterThan(1800);

    const chunks = splitParagraphForTranslation(longPara, 1500);
    expect(chunks.length).toBeGreaterThanOrEqual(2);
    expect(chunks.every((c) => c.length <= 1500)).toBe(true);
    expect(chunks.join(" ")).toContain("FINAL_TAIL_MARKER.");

    const fakeClient = {
      chat: vi.fn(async (messages: Array<{ role: string; content: string }>) => {
        const prompt = messages[1]?.content ?? "";
        const matches = [...prompt.matchAll(/\[\[\[(\d+)\]\]\]\s*([\s\S]*?)(?=\n\n\[\[\[\d+\]\]\]|$)/g)];
        const reply = matches
          .map((m) => `[[[${m[1]}]]] ${m[2]!.includes("FINAL_TAIL_MARKER.") ? "尾部完整译文。" : "前段译文。"}`)
          .join("\n\n");
        return { text: reply };
      }),
    };

    const translated = await translateParagraphsWithByok(
      [longPara, "Short second paragraph."],
      fakeClient as unknown as Parameters<typeof translateParagraphsWithByok>[1],
    );
    expect(translated).toHaveLength(2);
    expect(translated[0]).toContain("前段译文。");
    expect(translated[0]).toContain("尾部完整译文。");
    expect(translated[1]).toBe("前段译文。");

    // P1-08: 3500 字长段译文在持久化清洗后必须完整保留（不再截断到 2000 字）
    const longZh = "译".repeat(3500) + "尾句标记";
    const cleaned = sanitizeImportedArticle(
      { id: "own-zh-long", title: "Long Zh", paragraphs: [longPara], paragraphsZh: [longZh] },
      "own-fallback",
    );
    expect(cleaned?.paragraphsZh?.[0]).toBe(longZh);

    // P1-08: 模型返回 finish_reason=length 截断时必须拒绝静默成功
    const truncatedClient = {
      chat: vi.fn(async () => ({ text: "[[[0]]] 残缺译文", cachedTokens: null, truncated: true })),
    };
    await expect(
      translateParagraphsWithByok(
        ["A sentence."],
        truncatedClient as unknown as Parameters<typeof translateParagraphsWithByok>[1],
      ),
    ).rejects.toThrow(/截断/);

    // P1-08: 正常结束但单段译文达 4001 字时必须显式报错，严禁先 slice(0,4000) 后静默放行
    const overlongClient = {
      chat: vi.fn(async () => ({ text: `[[[0]]] ${"译".repeat(4001)}`, cachedTokens: null })),
    };
    await expect(
      translateParagraphsWithByok(
        ["A sentence."],
        overlongClient as unknown as Parameters<typeof translateParagraphsWithByok>[1],
      ),
    ).rejects.toThrow(/4000/);
  });
});
