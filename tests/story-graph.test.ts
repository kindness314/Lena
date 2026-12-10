import { expect, it } from "vitest";
import { defaultState, ensureDay, exportJson, importJson } from "../src/core/state";
import { advanceStory, currentStory, freshStory, restartStory } from "../src/core/story-model";
import { ENDINGS, STORY } from "../src/core/story-script";
import type { StoryProgress } from "../src/core/types";

function readToDecision(progress: StoryProgress): StoryProgress {
  for (let page = 0; page < 80; page++) {
    const next = advanceStory(progress);
    if (next === progress) return progress;
    progress = next;
  }
  throw new Error("Story did not stop for a decision or an ending");
}

function play(choices: number[], progress = freshStory()): StoryProgress {
  for (const choice of choices) {
    progress = readToDecision(progress);
    const next = advanceStory(progress, choice);
    expect(next).not.toBe(progress);
    progress = next;
  }
  return readToDecision(progress);
}

it("requires disclosure and consent before Lena offers an exchange", () => {
  expect(currentStory(play([0, 0])).choices?.map(({ label }) => label)).toContain("问她愿不愿意交换新地址");
  for (const choices of [[1, 0], [0, 1], [1, 1]]) {
    expect(currentStory(play(choices)).choices?.map(({ label }) => label)).not.toContain("问她愿不愿意交换新地址");
  }
  expect(currentStory(play([0, 0, 1])).ending).toBe("return");
  expect(currentStory(play([1, 0, 1])).ending).toBe("archive");
  expect(currentStory(play([0, 0, 0])).ending).toBe("exchange");
});

it("traverses every available branch, reaches every scene, and stops at all epilogues", () => {
  const scenes = new Set<string>();
  const endings = new Set<string>();
  function visit(progress: StoryProgress, steps = 0): void {
    if (steps > 80) throw new Error("Cycle in the story graph");
    const current = currentStory(progress);
    scenes.add(progress.scene);
    if (current.ending) {
      endings.add(current.ending);
      expect(advanceStory(progress, 0)).toBe(progress);
      return;
    }
    if (current.choices) {
      expect(advanceStory(progress)).toBe(progress);
      expect(advanceStory(progress, -1)).toBe(progress);
      current.choices.forEach((_, i) => visit(advanceStory(progress, i), steps + 1));
    } else {
      expect(advanceStory(progress, 0)).toBe(progress);
      visit(advanceStory(progress), steps + 1);
    }
  }
  visit(freshStory());
  expect(scenes).toEqual(new Set(Object.keys(STORY)));
  expect(endings).toEqual(new Set(Object.keys(ENDINGS)));
});

it("resumes a pending choice through a backup and chat day rollover", () => {
  const state = defaultState();
  state.story = play([0, 0]);
  const loaded = importJson(exportJson(state));
  ensureDay(loaded, "2026-12-11", () => []);
  expect(loaded.story).toEqual(state.story);
  expect(currentStory(play([0], loaded.story)).ending).toBe("exchange");
});

it("preserves discovered endings across replay and migrates old v1 backups", () => {
  const state = defaultState();
  state.story = play([0, 0, 0]);
  state.story = play([1, 1, 0], restartStory(state.story));
  expect(importJson(exportJson(state)).story.endings).toEqual(["exchange", "return"]);
  const { story: _story, ...legacy } = state;
  expect(importJson(JSON.stringify(legacy)).story).toEqual(freshStory());
});

it("rejects an imported choice that was never available on that route", () => {
  const state = defaultState();
  state.story = play([0, 0, 0]);
  const corrupt = { ...state, story: { ...state.story, decisions: ["sort", "inventory", "exchange"], endings: [] } };
  const restored = importJson(JSON.stringify(corrupt));
  expect(restored.story).toEqual(freshStory());
});
