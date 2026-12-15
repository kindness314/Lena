import { existsSync, readFileSync } from "node:fs";
import path from "node:path";
import { afterEach, describe, expect, it, vi } from "vitest";
import { BOOK_IDS } from "../src/core/wordbooks";
import { bookOfflineDataFiles, verifyCachedUrls } from "../src/views/settings";

describe("D3/D4 story JSON artifacts and offline cache verification", () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it("provides all 7 books × 6 chapter JSON files with valid non-empty passage tuples", () => {
    for (const book of BOOK_IDS) {
      const files = bookOfflineDataFiles(book);
      for (let ch = 1; ch <= 6; ch++) {
        const rel = `stories/${book}/${ch}.json`;
        expect(files).toContain(rel);
        const full = path.join(process.cwd(), "public", "data", rel);
        expect(existsSync(full)).toBe(true);
        const passages = JSON.parse(readFileSync(full, "utf8")) as unknown;
        expect(Array.isArray(passages)).toBe(true);
        const list = passages as unknown[];
        expect(list.length).toBeGreaterThan(0);
        for (const pair of list) {
          expect(Array.isArray(pair)).toBe(true);
          const [en, zh] = pair as [unknown, unknown];
          expect(typeof en === "string" && en.trim().length > 0).toBe(true);
          expect(typeof zh === "string" && zh.trim().length > 0).toBe(true);
        }
      }
      if (book !== "cet6") {
        expect(files).toContain(`wordbooks/${book}.json`);
        expect(files).toContain(`sentences/${book}.json`);
      }
    }
  });

  it("verifyCachedUrls returns true only when every required URL exists in CacheStorage", async () => {
    const cached = new Set<string>([
      "https://example.com/data/lookup.json",
      "https://example.com/data/stories/cet6/1.json",
      "https://example.com/data/stories/cet6/2.json",
    ]);
    vi.stubGlobal("caches", {
      match: vi.fn(async (url: string) => (cached.has(url) ? new Response("ok") : undefined)),
    });

    expect(
      await verifyCachedUrls([
        "https://example.com/data/lookup.json",
        "https://example.com/data/stories/cet6/1.json",
        "https://example.com/data/stories/cet6/2.json",
      ]),
    ).toBe(true);

    // Missing even a single chapter must return false (no false positive)
    expect(
      await verifyCachedUrls([
        "https://example.com/data/lookup.json",
        "https://example.com/data/stories/cet6/1.json",
        "https://example.com/data/stories/cet6/6.json",
      ]),
    ).toBe(false);

    // Empty list or missing CacheStorage must return false
    expect(await verifyCachedUrls([])).toBe(false);
    vi.stubGlobal("caches", undefined);
    expect(await verifyCachedUrls(["https://example.com/data/lookup.json"])).toBe(false);
  });
});
