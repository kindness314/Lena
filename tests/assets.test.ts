import { existsSync, readFileSync, statSync } from "node:fs";
import { describe, expect, it } from "vitest";
import { articleCoverFile, COVER_GIDS } from "../src/core/covers";
import {
  DEFAULT_SPRITE_PREFS,
  resolveBeatSprite,
  SPRITE_CATALOG,
  spritesForChar,
} from "../src/core/sprites";
import type { Article } from "../src/core/types";

describe("character sprite catalog & wardrobe (100+ combos)", () => {
  it("provides at least 100 unique combinations and every WebP file exists on disk", () => {
    expect(SPRITE_CATALOG.length).toBeGreaterThanOrEqual(100);
    expect(SPRITE_CATALOG.length).toBe(143);

    const ids = new Set<string>();
    const files = new Set<string>();
    for (const entry of SPRITE_CATALOG) {
      expect(ids.has(entry.id)).toBe(false);
      ids.add(entry.id);
      files.add(entry.file);
      const diskPath = `public/art/story/${entry.file}`;
      expect(existsSync(diskPath), `missing sprite: ${diskPath}`).toBe(true);
      expect(statSync(diskPath).size).toBeGreaterThan(500);
    }
    expect(files.size).toBe(SPRITE_CATALOG.length);
    expect(spritesForChar("lena").length).toBe(60);
    expect(spritesForChar("sora").length).toBe(48);
    expect(spritesForChar("codel").length).toBe(12);
  });

  it("casts characters by speaker, adapts Lena wardrobe by wordbook, and honors manual overrides", () => {
    const zkDefault = resolveBeatSprite({
      book: "zk",
      backdropFile: "moon-school.webp",
      en: "The lantern glowed across the yard.",
      zh: "灯笼照亮了操场。",
      beatIdx: 0,
      prefs: DEFAULT_SPRITE_PREFS,
    });
    expect(zkDefault.char).toBe("lena");
    expect(zkDefault.outfit).toBe("school-uniform");

    const rainCoat = resolveBeatSprite({
      book: "cet6",
      backdropFile: "salt-station-rain.webp",
      en: "The cold rain fell along the platform.",
      zh: "冷雨落在站台上。",
      beatIdx: 2,
      prefs: DEFAULT_SPRITE_PREFS,
    });
    expect(rainCoat.char).toBe("lena");
    expect(rainCoat.outfit).toBe("jacket-pants");
    expect(rainCoat.pose).toBe("down");

    const mom = resolveBeatSprite({
      book: "cet6",
      speakerName: "母亲",
      en: "\"Take your coat,\" your mother said gently.",
      zh: "“带上外套，”母亲轻声说。",
      beatIdx: 3,
      prefs: DEFAULT_SPRITE_PREFS,
    });
    expect(mom.char).toBe("minako");

    const bo = resolveBeatSprite({
      book: "zk",
      speakerName: "Bo",
      en: "\"Look up!\" Bo laughed.",
      zh: "“往上看！”博笑着说。",
      beatIdx: 4,
      prefs: DEFAULT_SPRITE_PREFS,
    });
    expect(bo.char).toBe("sora");

    const mel = resolveBeatSprite({
      book: "toefl",
      speakerName: "Mel",
      en: "\"Check the tape again,\" Mel said.",
      zh: "“再核对一遍录音带，”梅尔说。",
      beatIdx: 5,
      prefs: DEFAULT_SPRITE_PREFS,
    });
    expect(mel.char).toBe("manager");

    // 手动锁定具体立绘优先级最高
    const pinned = SPRITE_CATALOG[100]!;
    const resolved = resolveBeatSprite({
      book: "cet6",
      speakerName: "母亲",
      en: "Anything",
      zh: "任意",
      beatIdx: 0,
      prefs: { ...DEFAULT_SPRITE_PREFS, pinnedId: pinned.id },
    });
    expect(resolved.id).toBe(pinned.id);
  });

  it("attributes all sprite creators in public/art/story/CREDITS.md", () => {
    const credits = readFileSync("public/art/story/CREDITS.md", "utf8");
    expect(credits).toContain("LisadiKaprio");
    expect(credits).toContain("Aeihu");
    expect(credits).toContain("YunaRoe");
  });
});

describe("public-domain novel book covers", () => {
  it("verifies every indexed cover WebP exists on disk and maps articles cleanly", () => {
    expect(COVER_GIDS.size).toBeGreaterThanOrEqual(80);
    for (const gid of COVER_GIDS) {
      const diskPath = `public/art/covers/${gid}.webp`;
      expect(existsSync(diskPath), `missing cover: ${diskPath}`).toBe(true);
      expect(statSync(diskPath).size).toBeGreaterThan(500);
    }

    const articles = JSON.parse(readFileSync("public/data/articles-index.json", "utf8")) as Article[];
    const coveredCount = articles.filter((a) => articleCoverFile(a.url) !== null).length;
    expect(coveredCount).toBeGreaterThan(680);

    expect(articleCoverFile("https://www.gutenberg.org/ebooks/11")).toBe("11.webp");
    expect(articleCoverFile("https://www.gutenberg.org/ebooks/451")).toBeNull();
    expect(articleCoverFile(undefined)).toBeNull();

    const credits = readFileSync("public/art/covers/CREDITS.md", "utf8");
    expect(credits).toContain("Project Gutenberg");
    expect(credits).toContain("Wikimedia Commons");
  });
});
