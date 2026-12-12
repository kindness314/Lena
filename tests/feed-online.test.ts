// @vitest-environment happy-dom
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

const longProse = Array.from({ length: 120 }, (_x, i) => `harbor${i}`).join(" ");

function jsonResponse(data: unknown, status = 200): Response {
  const bytes = new TextEncoder().encode(JSON.stringify(data));
  const stream = new ReadableStream<Uint8Array>({
    start(controller) {
      controller.enqueue(bytes);
      controller.close();
    },
  });
  return new Response(stream, {
    status,
    headers: { "content-type": "application/json; charset=utf-8" },
  });
}

describe("online feed ingestion & safety", () => {
  beforeEach(() => {
    localStorage.clear();
    vi.resetModules();
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it("recovers gracefully from corrupt localStorage cache", async () => {
    localStorage.setItem("lena.feed.online.v1", "{broken json");
    const mod = await import("../src/core/feed-online");
    expect(mod.onlineFeed()).toEqual({ entries: [], refreshAfter: 0 });
  });

  it("parses valid NASA Earth & Cooking entries while rejecting oversize HTML", async () => {
    const validEarth = {
      id: 42,
      date: "2026-12-01T10:00:00",
      link: "https://science.nasa.gov/earth/earth-observatory/winter-harbor/",
      author: 328,
      categories: [2151],
      title: { rendered: "Winter Harbor Sea Ice" },
      content: {
        rendered: `<p class="wp-block-paragraph">${longProse}</p><p class="wp-block-paragraph">Second paragraph describing satellite observations over the winter coast.</p><p class="wp-block-paragraph">NASA Earth Observatory image by Staff.</p>`,
      },
    };
    const oversizeEarth = {
      ...validEarth,
      id: 99,
      link: "https://science.nasa.gov/earth/earth-observatory/too-big/",
      content: { rendered: `<p class="wp-block-paragraph">${"a".repeat(85_000)}</p>` },
    };
    const validCooking = {
      question_id: 12345,
      title: "Why does sourdough crust blister in steam?",
      body: `<p>${longProse}</p>`,
      link: "https://cooking.stackexchange.com/questions/12345/sourdough-blister",
      tags: ["bread", "baking"],
      score: 4,
      is_answered: true,
      creation_date: Math.floor(Date.now() / 1000) - 3600,
      content_license: "CC BY-SA 4.0",
      owner: { display_name: "Baker" },
    };

    vi.stubGlobal("fetch", vi.fn(async (url: string) => {
      if (url.includes("stackexchange.com")) return jsonResponse({ items: [validCooking] });
      return jsonResponse([validEarth, oversizeEarth]);
    }));

    const mod = await import("../src/core/feed-online");
    const res = await mod.refreshOnlineFeed();
    expect(res.failed).toBe(0);
    const feed = mod.onlineFeed();
    expect(feed.entries.map((e) => e.id).sort()).toEqual(["nasa-eo-42", "se-cooking-12345"]);
    expect(feed.refreshAfter).toBeGreaterThan(Date.now());
  });
});
