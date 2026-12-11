import { readFileSync } from "node:fs";
import { describe, expect, it } from "vitest";
import {
  SCENES,
  dayOrdinal,
  defaultSceneForDay,
  sceneById,
  sceneForState,
} from "../src/core/scenes";

describe("scene catalogue", () => {
  it("has twenty-four unique scenes with valid titles and word pools", () => {
    expect(SCENES).toHaveLength(24);
    expect(new Set(SCENES.map((s) => s.id)).size).toBe(24);
    for (const scene of SCENES) {
      expect(scene.title).not.toBe("");
      expect(scene.theme.length).toBeGreaterThanOrEqual(8);
      expect(scene.theme.every((w) => /^[A-Za-z][A-Za-z-]*$/.test(w))).toBe(true);
      expect(sceneById(scene.id)).toBe(scene);
    }
  });

  it("builds every pool from real words, with meaningful coverage", () => {
    const words = JSON.parse(readFileSync("public/data/words.json", "utf8")) as { w: string }[];
    const wordSet = new Set(words.map((w) => w.w));
    const covered = new Set<string>();
    for (const scene of SCENES) {
      expect(scene.theme.length).toBeGreaterThanOrEqual(24);
      expect(new Set(scene.theme).size).toBe(scene.theme.length);
      for (const w of scene.theme) {
        expect(wordSet.has(w)).toBe(true);
        covered.add(w);
      }
    }
    expect(covered.size).toBeGreaterThan(words.length * 0.35);
  });
});

describe("daily scene selection", () => {
  it("rotates deterministically through every scene", () => {
    const first = defaultSceneForDay("2026-10-24");
    expect(defaultSceneForDay("2026-10-24")).toBe(first);
    const days = Array.from({ length: SCENES.length }, (_, i) => {
      const d = new Date(Date.UTC(2026, 9, 24 + i));
      return d.toISOString().slice(0, 10);
    });
    const picked = days.map((d) => defaultSceneForDay(d).id);
    expect(new Set(picked).size).toBe(SCENES.length);
  });

  it("falls back to the first scene for an invalid day", () => {
    expect(dayOrdinal("not-a-day")).toBe(0);
    expect(defaultSceneForDay("not-a-day")).toBe(SCENES[0]);
  });

  it("honours a valid manual scene and ignores an unknown one", () => {
    expect(sceneForState({ storySceneId: "lighthouse" }, "2026-10-24").id).toBe("lighthouse");
    expect(sceneForState({ storySceneId: "no-such-scene" }, "2026-10-24")).toBe(defaultSceneForDay("2026-10-24"));
    expect(sceneForState({ storySceneId: "" }, "2026-10-24")).toBe(defaultSceneForDay("2026-10-24"));
  });

  it("advances to a scene that still has unlearned words", () => {
    const day = "2026-10-24";
    const base = defaultSceneForDay(day);
    const words = Object.fromEntries(
      base.theme.map((word) => [word, { box: 1, due: 0, seen: 1, wrong: 0 }]),
    ) as Record<string, { box: number; due: number; seen: number; wrong: number }>;
    const scene = sceneForState({ storySceneId: "", words }, day);
    expect(scene.id).not.toBe(base.id);
    expect(scene.theme.some((word) => words[word] === undefined)).toBe(true);
  });

  it("keeps the manual scene even when its pool is exhausted", () => {
    const manual = SCENES[0];
    const words = Object.fromEntries(
      manual.theme.map((word) => [word, { box: 1, due: 0, seen: 1, wrong: 0 }]),
    ) as Record<string, { box: number; due: number; seen: number; wrong: number }>;
    expect(sceneForState({ storySceneId: manual.id, words }, "2026-10-24").id).toBe(manual.id);
  });
});
