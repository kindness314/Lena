import { existsSync, statSync } from "node:fs";
import { describe, expect, it } from "vitest";
import type { GalBeat } from "../src/core/galgame";
import { BUNDLED_WEB_CGS, inferWebContextualBackdrop, planWebChapterArt, resolveWebAnimeSprite } from "../src/core/story-art";

function makeBeat(partial: Partial<GalBeat> & Pick<GalBeat, "index" | "en" | "zh">): GalBeat {
  return {
    paragraphIndex: partial.paragraphIndex ?? partial.index,
    section: 0,
    isCommon: false,
    zhIsParagraph: false,
    speaker: "narration",
    expression: "calm",
    artSlot: 0,
    ...partial,
  };
}

describe("Web semantic story art & composable anime stage", () => {
  it("matches contextual backdrops by location keywords", () => {
    expect(inferWebContextualBackdrop("Su broke the lead seal beside the dispatch desk.", "苏婶拆开调度台旁铅封。")?.file)
      .toBe("bg_cet6_dispatch_office.webp");
    expect(inferWebContextualBackdrop("Freezing rain fell on Nanbu Station.", "冻雨落在南埠站。")?.file)
      .toBe("salt-station-rain.webp");
    expect(inferWebContextualBackdrop("Wen Lu checked the red lamp on the ferry piling.", "闻芦查看渡口护桩红灯。")?.file)
      .toBe("bg_cet6_harbor_mist.webp");
  });

  it("isolates Event CGs strictly to their chapter and mission", () => {
    const beats: GalBeat[] = [
      makeBeat({ index: 0, paragraphIndex: 0, en: "Freezing rain found every loose seam in Nanbu Station.", zh: "冻雨钻进南埠站屋顶。" }),
      makeBeat({ index: 1, paragraphIndex: 1, en: "A solitary pigeon peered over the broken pane.", zh: "一只鸽子从破窗探头。" }),
      makeBeat({ index: 2, paragraphIndex: 2, en: "Dr. Luo prepared an oxygen cylinder in the clinic ward.", zh: "罗医生在诊所留观室核对氧气瓶。", speaker: "dialogue", speakerName: "Luo" }),
      makeBeat({ index: 3, paragraphIndex: 3, en: "Su unfolded the tide paper timed 00:43 beside the porridge bowl.", zh: "苏婶在白粥旁摊开 00:43 的潮纸。", speaker: "dialogue", speakerName: "Su" }),
    ];
    const planCh0 = planWebChapterArt("cet6", [], beats, { file: "salt-station-rain.webp", description: "南埠站" });
    expect(planCh0[0]?.cg?.id).toBe("cg_cet6_01_station_rain");
    expect(planCh0[1]?.cg).toBeNull(); // 无事件 CG 命中，回落至上下文场景+透明立绘
    expect(planCh0[2]?.cg).toBeNull(); // 第 1 章严禁串图第 3 章诊所 CG
    expect(planCh0[3]?.cg?.id).toBe("cg_cet6_02_tide_paper");

    const planCh2Clinic = planWebChapterArt("cet6", [0, 3], beats, { file: "clinic.webp", description: "医务室" });
    expect(planCh2Clinic[2]?.cg?.id).toBe("cg_cet6_07_clinic_cup");
  });

  it("composes transparent anime standees over scenes and hides them on Event CGs or pure narration", () => {
    const narration = makeBeat({ index: 0, en: "Rain fell steadily over the empty platform.", zh: "雨落在空荡的站台上。", speaker: "narration" });
    const suLine = makeBeat({ index: 1, en: "\"Feed you first,\" Su smiled warmly.", zh: "“先让你吃饱，”苏婶温和笑道。", speaker: "dialogue", speakerName: "Su" });
    const wenLuLine = makeBeat({ index: 2, en: "\"Hold the rope,\" Wen Lu said.", zh: "“拉住缆绳，”闻芦说。", speaker: "dialogue", speakerName: "Wen Lu" });

    expect(resolveWebAnimeSprite("cet6", suLine, true)).toBeNull();
    expect(resolveWebAnimeSprite("cet6", narration, false)).toBeNull();
    expect(resolveWebAnimeSprite("cet6", suLine, false)).toBe("anime_sprites/elder_woman_warm.webp");
    expect(resolveWebAnimeSprite("cet6", wenLuLine, false)).toBe("anime_sprites/senior_man_steady.webp");
    expect(resolveWebAnimeSprite("zk", makeBeat({ index: 3, en: "\"I remember,\" Ning said.", zh: "“我记得，”宁说。", speaker: "dialogue", speakerName: "Ning" }), false))
      .toBe("anime_sprites/lena_school_smile.webp");
  });

  it("verifies all bundled Event CGs and transparent anime standees exist on disk", () => {
    for (const cg of BUNDLED_WEB_CGS) {
      const p = `public/art/story/${cg.file}`;
      expect(existsSync(p), `missing CG: ${p}`).toBe(true);
      expect(statSync(p).size).toBeGreaterThan(4096);
    }
    const sprites = [
      "lena_winter_neutral.webp",
      "lena_winter_smile.webp",
      "lena_winter_think.webp",
      "lena_winter_sad.webp",
      "lena_school_smile.webp",
      "lena_school_think.webp",
      "lena_casual_calm.webp",
      "elder_woman_warm.webp",
      "elder_woman_serious.webp",
      "gentle_woman_calm.webp",
      "gentle_woman_smile.webp",
      "young_woman_bright.webp",
      "senior_man_steady.webp",
      "doctor_man_calm.webp",
      "youth_boy_bright.webp",
      "youth_boy_serious.webp",
    ];
    for (const f of sprites) {
      const p = `public/art/story/anime_sprites/${f}`;
      expect(existsSync(p), `missing anime standee: ${p}`).toBe(true);
      expect(statSync(p).size).toBeGreaterThan(4096);
    }
  });
});
