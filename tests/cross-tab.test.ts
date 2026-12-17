// @vitest-environment happy-dom
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { setImported } from "../src/app";
import {
  getCorruptCampaignRaw,
  hasBlockedCampaignLoad,
  newBookCampaign,
  readBookCampaign,
  resetBookCampaignMemoryForTest,
  resetCorruptCampaign,
  restoreBookCampaignMemory,
  snapshotBookCampaignMemory,
  writeBookCampaign,
} from "../src/core/book-campaign";
import {
  CROSS_TAB_STALE_EVENT,
  initCrossTabGuard,
  isCrossTabStale,
  resetCrossTabGuardForTest,
  verifyAndBumpCrossTabRev,
} from "../src/core/cross-tab";
import { readWorkspacePrefs, writeWorkspacePrefs } from "../src/core/prefs";
import { defaultState } from "../src/core/state";
import { loadState, saveState } from "../src/core/storage";
import { CAMPAIGN_CORRUPT_PREFIX, STORAGE_KEYS } from "../src/core/storage-keys";

describe("Stage B Web data safety", () => {
  beforeEach(() => {
    localStorage.clear();
    resetCrossTabGuardForTest();
    resetBookCampaignMemoryForTest();
    loadState();
    initCrossTabGuard();
  });

  afterEach(() => {
    vi.restoreAllMocks();
    resetCrossTabGuardForTest();
    resetBookCampaignMemoryForTest();
    localStorage.clear();
  });

  it("preserves corrupt campaign save and blocks silent overwrite until reset or forced restore", () => {
    const broken = "{not-valid-campaign-json";
    localStorage.setItem(STORAGE_KEYS.campaign, broken);

    const loaded = readBookCampaign();
    expect(loaded).toEqual(newBookCampaign());
    expect(hasBlockedCampaignLoad()).toBe(true);
    expect(getCorruptCampaignRaw()).toBe(broken);

    const corruptKeys = Object.keys(localStorage).filter((k) => k.startsWith(CAMPAIGN_CORRUPT_PREFIX));
    expect(corruptKeys.length).toBe(1);
    expect(localStorage.getItem(corruptKeys[0]!)).toBe(broken);

    // Normal writes must not clobber the original corrupt save
    const ok = writeBookCampaign({ ...newBookCampaign(), translation: false });
    expect(ok).toBe(false);
    expect(localStorage.getItem(STORAGE_KEYS.campaign)).toBe(broken);

    // Explicit reset clears the block and writes a clean campaign
    expect(resetCorruptCampaign()).toBe(true);
    expect(hasBlockedCampaignLoad()).toBe(false);
    expect(JSON.parse(localStorage.getItem(STORAGE_KEYS.campaign)!)).toEqual(newBookCampaign());
  });

  it("allows forced campaign restore to recover from a corrupt block", () => {
    localStorage.setItem(STORAGE_KEYS.campaign, "{broken");
    readBookCampaign();
    expect(hasBlockedCampaignLoad()).toBe(true);

    const valid = { ...newBookCampaign(), translation: false };
    expect(writeBookCampaign(valid, { force: true })).toBe(true);
    expect(hasBlockedCampaignLoad()).toBe(false);
    expect(JSON.parse(localStorage.getItem(STORAGE_KEYS.campaign)!)).toEqual(valid);
  });

  it("marks tab stale on cross-tab core/user storage event and blocks further writes", () => {
    const initial = defaultState();
    saveState(initial);
    const savedBefore = localStorage.getItem(STORAGE_KEYS.state);

    let fired = 0;
    const onStale = () => { fired++; };
    window.addEventListener(CROSS_TAB_STALE_EVENT, onStale);

    // Non-guarded cache key change must NOT mark tab stale
    window.dispatchEvent(new StorageEvent("storage", { key: STORAGE_KEYS.feedOnline, newValue: "{}" }));
    expect(isCrossTabStale()).toBe(false);
    expect(fired).toBe(0);

    // Core state key change from another tab marks tab stale
    window.dispatchEvent(new StorageEvent("storage", { key: STORAGE_KEYS.state, newValue: "{}" }));
    expect(isCrossTabStale()).toBe(true);
    expect(fired).toBe(1);

    // Writes from this stale tab are rejected without overwriting localStorage
    const mutated = defaultState();
    mutated.words.perch = { box: 2, due: 100, seen: 2, wrong: 0 };
    saveState(mutated);
    expect(localStorage.getItem(STORAGE_KEYS.state)).toBe(savedBefore);

    expect(writeBookCampaign(newBookCampaign())).toBe(false);
    expect(() =>
      setImported({
        id: "own-1",
        title: "Note",
        source: "我的导入",
        url: "",
        license: "",
        paragraphs: ["Hello world."],
        category: "我的导入",
        level: "自定",
        wordCount: 2,
      }),
    ).toThrow(/其他标签页/);

    window.removeEventListener(CROSS_TAB_STALE_EVENT, onStale);
  });

  it("evicts regenerable feed cache and retries state save on quota failure", () => {
    localStorage.setItem(STORAGE_KEYS.feedOnline, JSON.stringify({ entries: [], refreshAfter: 1 }));
    const origSetItem = localStorage.setItem.bind(localStorage);
    let firstStateWrite = true;
    vi.spyOn(localStorage, "setItem").mockImplementation((k: string, v: string) => {
      if (k === STORAGE_KEYS.state && firstStateWrite) {
        firstStateWrite = false;
        throw new DOMException("Quota exceeded", "QuotaExceededError");
      }
      origSetItem(k, v);
    });

    const st = defaultState();
    st.words.evict = { box: 1, due: 123, seen: 1, wrong: 0 };
    saveState(st);

    expect(localStorage.getItem(STORAGE_KEYS.feedOnline)).toBeNull();
    expect(JSON.parse(localStorage.getItem(STORAGE_KEYS.state)!).words.evict).toEqual(st.words.evict);
  });

  it("replaces workspace prefs cleanly by removing omitted keys", () => {
    writeWorkspacePrefs({
      readerLast: "art-old",
      reviewStyle: "quiz",
      galArtStyle: "live2d",
      galBoxOpacity: 0.72,
      wordleDaily: { "2026-12-15": true },
    });
    expect(readWorkspacePrefs().galArtStyle).toBe("live2d");
    expect(readWorkspacePrefs().galBoxOpacity).toBe(0.72);
    expect(readWorkspacePrefs().wordleDaily).toEqual({ "2026-12-15": true });

    // Import a backup with only reviewStyle; omitted pref keys must be cleared
    writeWorkspacePrefs({ reviewStyle: "flashcard" }, { replace: true });
    const after = readWorkspacePrefs();
    expect(after).toEqual({ reviewStyle: "flashcard" });
    expect(localStorage.getItem(STORAGE_KEYS.readerLast)).toBeNull();
    expect(localStorage.getItem(STORAGE_KEYS.galArtStyle)).toBeNull();
    expect(localStorage.getItem(STORAGE_KEYS.wordleDaily)).toBeNull();
  });

  it("rejects exceeding 30 private imports instead of silently evicting old articles while allowing in-place update (J-07)", () => {
    for (let i = 1; i <= 30; i++) {
      setImported({
        id: `own-${i}`,
        title: `Article ${i}`,
        source: "我的导入",
        url: "",
        license: "",
        paragraphs: [`Paragraph for article ${i}.`],
        category: "我的导入",
        level: "自定",
        wordCount: 4,
      });
    }
    // In-place update of existing article succeeds even at limit
    expect(() =>
      setImported({
        id: "own-1",
        title: "Article 1 Updated",
        source: "我的导入",
        url: "",
        license: "",
        paragraphs: ["Updated paragraph."],
        category: "我的导入",
        level: "自定",
        wordCount: 2,
      }),
    ).not.toThrow();
    // 31st distinct article must throw instead of silently evicting own-1
    expect(() =>
      setImported({
        id: "own-31",
        title: "Article 31",
        source: "我的导入",
        url: "",
        license: "",
        paragraphs: ["Overflow article."],
        category: "我的导入",
        level: "自定",
        wordCount: 2,
      }),
    ).toThrow(/上限/);
  });

  it("blocks resetCorruptCampaign when campaign is healthy, stale, or already repaired by another tab (J-09, P1-06)", () => {
    // Healthy campaign must NEVER be wiped by resetCorruptCampaign()
    const healthy = { ...newBookCampaign(), translation: false };
    expect(writeBookCampaign(healthy)).toBe(true);
    expect(hasBlockedCampaignLoad()).toBe(false);
    expect(resetCorruptCampaign()).toBe(false);
    expect(readBookCampaign().translation).toBe(false);

    const broken = "{corrupt-campaign";
    localStorage.setItem(STORAGE_KEYS.campaign, broken);
    readBookCampaign();
    expect(hasBlockedCampaignLoad()).toBe(true);

    // Another tab repairs localStorage before user clicks reset here
    const repaired = JSON.stringify({ ...newBookCampaign(), translation: false });
    localStorage.setItem(STORAGE_KEYS.campaign, repaired);
    expect(resetCorruptCampaign()).toBe(false);
    expect(localStorage.getItem(STORAGE_KEYS.campaign)).toBe(repaired);
  });

  it("snapshots and restores unsaved book campaign memory across failed import rollback (J-10)", () => {
    // Force an unsaved in-memory buffer by rejecting storage write
    const origSetItem = localStorage.setItem.bind(localStorage);
    vi.spyOn(localStorage, "setItem").mockImplementation((k: string, v: string) => {
      if (k === STORAGE_KEYS.campaign) throw new DOMException("Quota exceeded", "QuotaExceededError");
      origSetItem(k, v);
    });
    const unsavedDraft = { ...newBookCampaign(), translation: false };
    expect(writeBookCampaign(unsavedDraft)).toBe(false);
    expect(readBookCampaign().translation).toBe(false);

    const memSnap = snapshotBookCampaignMemory();
    resetBookCampaignMemoryForTest();
    expect(readBookCampaign().translation).toBe(true);

    restoreBookCampaignMemory(memSnap);
    expect(readBookCampaign().translation).toBe(false);
  });

  it("survives disabled localStorage SecurityError in cross-tab guard without crashing boot (J-22)", () => {
    resetCrossTabGuardForTest();
    const desc = Object.getOwnPropertyDescriptor(window, "localStorage");
    Object.defineProperty(window, "localStorage", {
      configurable: true,
      get() {
        throw new DOMException("Storage disabled", "SecurityError");
      },
    });
    try {
      expect(() => initCrossTabGuard()).not.toThrow();
      expect(isCrossTabStale()).toBe(false);
      expect(verifyAndBumpCrossTabRev()).toBe(true);
    } finally {
      if (desc) Object.defineProperty(window, "localStorage", desc);
    }
  });
});
