import { describe, expect, it } from "vitest";
import { exportWorkspaceBackup, parseWorkspaceBackup } from "../src/core/workspace-backup";
import { advanceBook, bookPath, newBookCampaign, rewindBook } from "../src/core/book-campaign";
import { defaultState, exportJson } from "../src/core/state";

describe("learning backup compatibility", () => {
  it("loads older backups without replacing the separate campaign save", () => {
    const state = defaultState();
    state.words.perch = { box: 1, due: 4, seen: 1, wrong: 0 };
    const restored = parseWorkspaceBackup(exportJson(state));
    expect(restored.state.words.perch).toEqual(state.words.perch);
    expect(restored.campaignMode).toBe("retain");
    expect(restored.campaign).toBeUndefined();
  });

  it("round-trips different books, a saved fork, a finished route and a journal word", () => {
    let next = newBookCampaign();
    for (const choice of [0, 2, 1, 0, 0]) next = advanceBook(next, "gk", choice);
    next = advanceBook(next, "cet6", 0);
    const campaign = { ...next, journal: [["perch", 1, 1]] as [string, number, number][] };
    const restored = parseWorkspaceBackup(exportWorkspaceBackup(defaultState(), campaign));
    expect(restored.campaignMode).toBe("replace");
    expect(restored.campaign).toEqual(campaign);
    expect(bookPath(rewindBook(restored.campaign!, "gk", [0]), "gk")).toEqual([0]);
  });

  it("restores a legacy story backup into CET6 and keeps unrelated story routes", () => {
    const current = advanceBook(newBookCampaign(), "toefl", 0);
    const raw = JSON.stringify({ ...defaultState(), campaign: { version: 1, choices: ["unseal", "school"] } });
    const { campaign, campaignMode } = parseWorkspaceBackup(raw, current);
    expect(campaignMode).toBe("legacy");
    expect(bookPath(campaign!, "cet6")).toEqual([0, 2]);
    expect(bookPath(campaign!, "toefl")).toEqual([0]);
  });

  it("retains campaign progress with an explicit warning when the backup has an unknown campaign version", () => {
    const raw = JSON.stringify({ ...defaultState(), campaign: { version: 3, books: {} } });
    const restored = parseWorkspaceBackup(raw);
    expect(restored.campaignMode).toBe("retain");
    expect(restored.campaign).toBeUndefined();
    expect(restored.warning).toContain("3");
  });

  it("round-trips v2.1 workspace prefs and rejects oversized backups", () => {
    const raw = exportWorkspaceBackup(defaultState(), newBookCampaign(), {
      readerPrefs: { size: 2, leading: 1 },
      readerProgress: { "art-1": 68 },
      readerLast: "art-1",
      reviewStyle: "flashcard",
      arcadeBest: { blitz: 42 },
      galSprite: true,
    });
    const restored = parseWorkspaceBackup(raw);
    expect(restored.prefs).toEqual({
      readerPrefs: { size: 2, leading: 1 },
      readerProgress: { "art-1": 68 },
      readerLast: "art-1",
      reviewStyle: "flashcard",
      arcadeBest: { blitz: 42 },
      galSprite: true,
    });
    expect(() => parseWorkspaceBackup("x".repeat(6 * 1024 * 1024 + 10))).toThrow();
  });

  it.each(["{", '{"v":1,"settings":{"quota":5}}'])("rejects invalid backup %s", (raw) => {
    expect(() => parseWorkspaceBackup(raw)).toThrow();
  });
});
