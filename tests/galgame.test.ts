import { readFileSync } from "node:fs";
import { describe, expect, it } from "vitest";
import { annotate } from "../src/core/annotate";
import {
  advanceBook,
  endingStats,
  hasReadChapterCommon,
  markChapterCommonRead,
  newBookCampaign,
  sanitizeBookCampaign,
} from "../src/core/book-campaign";
import { bookScene, loadBookStory } from "../src/core/book-story";
import { buildGalScript, sectionInfo, skipReadTarget, splitPassageToBeats } from "../src/core/galgame";
import type { Lookup, Word } from "../src/core/types";
import { addWordbookLookup, BOOK_IDS, bookWords, type Wordbooks } from "../src/core/wordbooks";

const legacy = JSON.parse(readFileSync("public/data/words.json", "utf8")) as Word[];
const wordbooks = JSON.parse(readFileSync("public/data/wordbooks.json", "utf8")) as Wordbooks;
const lookup = JSON.parse(readFileSync("public/data/lookup.json", "utf8")) as Record<string, Lookup>;
const forms = JSON.parse(readFileSync("public/data/forms.json", "utf8")) as Record<string, string>;
addWordbookLookup(wordbooks, lookup, forms);

describe("galgame script engine", () => {
  it("preserves every English word when splitting bilingual passages into beats", () => {
    const passage = [
      "The rain tapped softly against the station roof. \"Are you ready to go?\" she asked with a warm smile. Nobody answered right away, and the lantern swung in the cold wind.",
      "雨轻轻敲打着车站的屋顶。“你准备好走了吗？”她带着温暖的笑意问。没人立刻回答，灯笼在冷风里摇晃。",
    ] as const;
    const beats = splitPassageToBeats(passage);
    expect(beats.length).toBeGreaterThanOrEqual(2);
    const originalTokens = passage[0].match(/[A-Za-z]+/g);
    const beatTokens = beats.map(b => b.en).join(" ").match(/[A-Za-z]+/g);
    expect(beatTokens).toEqual(originalTokens);
  });

  it("aligns unequal English and Chinese sentence counts accurately without paragraph duplication", () => {
    const passage = [
      "Ning carried the moon to school in her schoolbag. It was round and white, with a long wooden handle that stuck out beside her water bottle. Everybody noticed the handle at once. Nobody guessed what was inside.",
      "宁宁把月亮装在书包里带到了学校，又圆又白，一根长木柄伸在水壶旁边。大家都立刻注意到了木柄，却没人猜出里面是什么。",
    ] as const;
    const beats = splitPassageToBeats(passage);
    expect(beats).toHaveLength(2);
    expect(beats[0]!.en).toContain("schoolbag");
    expect(beats[0]!.en).toContain("water bottle");
    expect(beats[0]!.zh).toBe("宁宁把月亮装在书包里带到了学校，又圆又白，一根长木柄伸在水壶旁边。");
    expect(beats[1]!.en).toContain("Everybody noticed");
    expect(beats[1]!.zh).toBe("大家都立刻注意到了木柄，却没人猜出里面是什么。");
    expect(beats.every(b => !b.zhIsParagraph)).toBe(true);
    expect(beats.map(b => b.en).join(" ").match(/[A-Za-z]+/g)).toEqual(passage[0].match(/[A-Za-z]+/g));
  });

  it.each(BOOK_IDS)("retains 100% active wordbook coverage across Galgame beats on a complete route for %s", async (book) => {
    const story = await loadBookStory(book);
    const words = bookWords(book, legacy, wordbooks);
    const targets = new Set(words.map(w => w.w));
    const seen = new Set<string>();
    const path = [0, 0, 0, 0, 0];

    for (let depth = 0; depth <= 5; depth++) {
      const sub = path.slice(0, depth);
      const script = buildGalScript(story, sub, 4);
      expect(script.beats.length).toBeGreaterThan(0);
      for (const beat of script.beats) {
        for (const token of annotate(beat.en, forms, lookup, targets)) {
          if (token.word && token.target) seen.add(token.word);
        }
      }
      // 确认共通段区间与 bookScene 一致且可计算跳过已读
      if (script.commonBeatEnd > script.commonBeatStart && script.commonBeatStart >= 0) {
        expect(skipReadTarget(script, script.commonBeatStart, false)).toBeNull();
        const target = skipReadTarget(script, script.commonBeatStart, true);
        expect(target).not.toBeNull();
        expect(target!).toBeGreaterThan(script.commonBeatStart);
      }
      const info = sectionInfo(script, 0);
      expect(info.inSection).toBe(1);
      expect(info.totalSections).toBe(script.totalSections);
    }

    const missing = words.filter(w => !seen.has(w.w)).map(w => w.w);
    expect(missing).toEqual([]);
  });

  it("persists chapter common-read flags and computes unique ending counts", () => {
    let save = newBookCampaign();
    expect(hasReadChapterCommon(save, "cet6", 0)).toBe(false);
    save = markChapterCommonRead(save, "cet6", 0);
    save = markChapterCommonRead(save, "cet6", 2);
    expect(hasReadChapterCommon(save, "cet6", 0)).toBe(true);
    expect(hasReadChapterCommon(save, "cet6", 1)).toBe(false);

    // 同一 (mission=0, resolution=1) 下不同 approach 算 2 条路线、1 个结局
    for (const c of [0, 0, 0, 0, 1]) save = advanceBook(save, "cet6", c);
    save = {
      ...save,
      books: {
        ...save.books,
        cet6: {
          ...save.books.cet6!,
          completed: [[0, 0, 0, 0, 1], [0, 0, 1, 0, 1], [0, 1, 0, 0, 2]],
        },
      },
    };
    const restored = sanitizeBookCampaign(JSON.parse(JSON.stringify(save)));
    expect(hasReadChapterCommon(restored, "cet6", 0)).toBe(true);
    expect(hasReadChapterCommon(restored, "cet6", 2)).toBe(true);
    expect(endingStats(restored, "cet6")).toEqual({ routes: 3, endings: 2 });
  });

  it("keeps bookScene passage count intact for journal and coverage verification", async () => {
    const story = await loadBookStory("zk");
    const scene = bookScene(story, []);
    const script = buildGalScript(story, [], 3);
    expect(script.beats.length).toBeGreaterThanOrEqual(scene.text.length);
  });
});
