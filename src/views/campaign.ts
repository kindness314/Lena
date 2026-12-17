import type { Ctx } from "../app";
import { annotate, normalizeForm, resolveWord } from "../core/annotate";
import { isCrossTabStale } from "../core/cross-tab";
import {
  advanceBook,
  bookPath,
  CAMPAIGN_STATUS_EVENT,
  endingStats,
  getCorruptCampaignRaw,
  hasBlockedCampaignLoad,
  hasReadChapterCommon,
  markChapterCommonRead,
  readBookCampaign,
  resetCorruptCampaign,
  rewindBook,
  sameBookPath,
  writeBookCampaign,
  type BookCampaign,
  type BookPath,
} from "../core/book-campaign";
import { STORAGE_KEYS } from "../core/storage-keys";
import { bookScene, hasLoadedBookChapters, loadBookChapters } from "../core/book-story";
import type { BookStory } from "../core/book-story-types";
import { h } from "../core/dom";
import {
  buildGalScript,
  GAL_SECTION_SIZE,
  sectionInfo,
  skipReadTarget,
  type GalBeat,
} from "../core/galgame";
import {
  CHARACTER_META,
  DEFAULT_SPRITE_PREFS,
  LENA_OUTFITS,
  resolveBeatSprite,
  SPRITE_CATALOG,
  spriteById,
  spritesForChar,
  type LenaOutfitId,
  type LenaPoseId,
  type SpriteCharId,
  type SpritePrefs,
} from "../core/sprites";
import {
  animeBackdropFor,
  galArtStyleDisplayName,
  galArtStyleShortLabel,
  nextGalArtStyle,
  planWebChapterArt,
  resolveWebAnimeSprite,
  type GalArtStyle,
} from "../core/story-art";
import type { WebLive2dProController } from "../core/live2d-stage";
import { getLoadedLive2dModule, loadLive2dModule } from "../core/live2d-lazy";
import { inferSpriteMood } from "../core/sprites";
import { semanticZhOf } from "../core/galgame";
import { stageOf } from "../core/progress";
import { dueCount } from "../core/review";
import { enqueueWords } from "../core/session";
import { activeBookId, isBookId, type BookId } from "../core/wordbooks";
import { render as renderRoute } from "../router";
import { chapterArt } from "./campaign-art";
import { renderCampaignJournal } from "./campaign-journal";
import { shell } from "./shell";
import { openWordModal } from "./word-modal";
import "./campaign.css";

const ART_BASE = `${import.meta.env.BASE_URL}art/story/`;
const SPRITE_PREF_KEY = STORAGE_KEYS.galSprite;
const ANIME_SPRITE_PREF_KEY = STORAGE_KEYS.galAnimeSprite;
const ANIME_CAST_PREF_KEY = STORAGE_KEYS.galAnimeCast;
const SPRITE_WARDROBE_KEY = STORAGE_KEYS.galWardrobe;
const ART_STYLE_KEY = STORAGE_KEYS.galArtStyle;
const BOX_OPACITY_KEY = STORAGE_KEYS.galBoxOpacity;
const DEFAULT_BOX_OPACITY = 0.56;
const TOTAL_ENDINGS = 12;
const TOTAL_ROUTES = 24;
const LOG_WINDOW = 60;

function readArtStylePref(): GalArtStyle {
  try {
    const raw = localStorage.getItem(ART_STYLE_KEY);
    if (raw === "classic" || raw === "live2d" || raw === "anime") return raw;
    return "anime";
  } catch {
    return "anime";
  }
}

function writeArtStylePref(style: GalArtStyle): void {
  if (isCrossTabStale()) return;
  try {
    localStorage.setItem(ART_STYLE_KEY, style);
  } catch {
    /* ignore */
  }
}

function readBoxOpacityPref(): number {
  try {
    const raw = Number(localStorage.getItem(BOX_OPACITY_KEY));
    if (Number.isFinite(raw) && raw >= 0.15 && raw <= 0.9) return raw;
    return DEFAULT_BOX_OPACITY;
  } catch {
    return DEFAULT_BOX_OPACITY;
  }
}

function writeBoxOpacityPref(alpha: number): void {
  if (isCrossTabStale()) return;
  try {
    localStorage.setItem(BOX_OPACITY_KEY, Math.max(0.15, Math.min(0.9, alpha)).toFixed(2));
  } catch {
    /* ignore */
  }
}

function readAnimeSpritePref(): boolean {
  try {
    return localStorage.getItem(ANIME_SPRITE_PREF_KEY) !== "0";
  } catch {
    return true;
  }
}

function writeAnimeSpritePref(enabled: boolean): void {
  if (isCrossTabStale()) return;
  try {
    localStorage.setItem(ANIME_SPRITE_PREF_KEY, enabled ? "1" : "0");
  } catch {
    /* ignore */
  }
}

function readAnimeCastPref(): "auto" | "lena" {
  try {
    return localStorage.getItem(ANIME_CAST_PREF_KEY) === "lena" ? "lena" : "auto";
  } catch {
    return "auto";
  }
}

function writeAnimeCastPref(cast: "auto" | "lena"): void {
  if (isCrossTabStale()) return;
  try {
    localStorage.setItem(ANIME_CAST_PREF_KEY, cast);
  } catch {
    /* ignore */
  }
}

function readSpritePref(): boolean {
  try {
    return localStorage.getItem(SPRITE_PREF_KEY) !== "0";
  } catch {
    return true;
  }
}

function writeSpritePref(enabled: boolean): void {
  if (isCrossTabStale()) return;
  try {
    localStorage.setItem(SPRITE_PREF_KEY, enabled ? "1" : "0");
  } catch {
    /* ignore */
  }
}

function readWardrobePrefs(): SpritePrefs {
  try {
    const raw = localStorage.getItem(SPRITE_WARDROBE_KEY);
    if (!raw) return { ...DEFAULT_SPRITE_PREFS };
    const parsed = JSON.parse(raw) as Partial<SpritePrefs>;
    const cast = parsed.cast === "auto" || (typeof parsed.cast === "string" && Object.hasOwn(CHARACTER_META, parsed.cast))
      ? parsed.cast
      : "auto";
    const lenaOutfit: "auto" | LenaOutfitId =
      parsed.lenaOutfit === "auto" || (typeof parsed.lenaOutfit === "string" && LENA_OUTFITS.some((o) => o.id === parsed.lenaOutfit))
        ? (parsed.lenaOutfit as "auto" | LenaOutfitId)
        : "auto";
    const lenaPose = parsed.lenaPose === "auto" || parsed.lenaPose === "up" || parsed.lenaPose === "down"
      ? parsed.lenaPose
      : "auto";
    const pinnedId = typeof parsed.pinnedId === "string" && spriteById(parsed.pinnedId) ? parsed.pinnedId : null;
    return { cast, lenaOutfit, lenaPose, pinnedId };
  } catch {
    return { ...DEFAULT_SPRITE_PREFS };
  }
}

function writeWardrobePrefs(prefs: SpritePrefs): void {
  if (isCrossTabStale()) return;
  try {
    localStorage.setItem(SPRITE_WARDROBE_KEY, JSON.stringify(prefs));
  } catch {
    /* ignore */
  }
}

function translation<K extends "span" | "p">(tag: K, text: string): HTMLElementTagNameMap[K] {
  return h(tag, { class: "campaign-translation", text, attrs: { lang: "zh-CN" } });
}

function openDialog(dialog: HTMLDialogElement): void {
  if (typeof dialog.showModal === "function") {
    if (!dialog.open) dialog.showModal();
  } else {
    dialog.setAttribute("open", "");
  }
}

function closeDialog(dialog: HTMLDialogElement): void {
  if (typeof dialog.close === "function") {
    if (dialog.open) dialog.close();
  } else {
    dialog.removeAttribute("open");
  }
}

function speakText(
  text: string,
  onEnd?: () => void,
  onBoundary?: (charIndex: number, charLength: number) => void,
  onStart?: (rate: number) => void,
): () => void {
  if (typeof speechSynthesis === "undefined") return () => {};
  const u = new SpeechSynthesisUtterance(text);
  u.lang = "en-US";
  let settled = false;
  let fallbackTimer: number | undefined;
  const clearTimer = () => {
    if (fallbackTimer !== undefined) {
      window.clearTimeout(fallbackTimer);
      fallbackTimer = undefined;
    }
  };
  const cancel = () => {
    settled = true;
    clearTimer();
    u.onstart = null;
    u.onboundary = null;
    u.onend = null;
    u.onerror = null;
  };
  if (onStart) {
    u.onstart = () => {
      if (settled) return;
      onStart(Number.isFinite(u.rate) && u.rate > 0 ? u.rate : 1);
    };
  }
  if (onBoundary) {
    u.onboundary = (ev) => {
      if (settled) return;
      if (!ev.name || ev.name === "word") {
        onBoundary(ev.charIndex, ev.charLength ?? 0);
      }
    };
  }
  if (onEnd) {
    const finish = () => {
      if (settled) return;
      settled = true;
      clearTimer();
      onEnd();
    };
    const armWatchdog = (ms: number) => {
      clearTimer();
      fallbackTimer = window.setTimeout(() => {
        if (settled) return;
        // 只要浏览器仍在正常朗读且未超过宽松异常上限，就继续等待，不截断正常长句
        if (speechSynthesis.speaking && waitedMs < maxSpeakMs) {
          waitedMs += 4_000;
          armWatchdog(4_000);
          return;
        }
        finish();
      }, ms);
    };
    const estMs = Math.min(24_000, Math.max(4_000, text.length * 95));
    const maxSpeakMs = Math.max(120_000, text.length * 450);
    let waitedMs = estMs;
    armWatchdog(estMs);
    u.onend = finish;
    u.onerror = (ev) => {
      const err = (ev as SpeechSynthesisErrorEvent).error;
      if (err === "canceled" || err === "interrupted") {
        cancel();
        return;
      }
      finish();
    };
  }
  speechSynthesis.cancel();
  speechSynthesis.speak(u);
  return cancel;
}

const comparisonStages = [{ depth: 1, label: "任务" }, { depth: 2, label: "行动方式" }, { depth: 4, label: "最终决定" }];

function choiceAt(story: BookStory, path: BookPath, depth: number) {
  return bookScene(story, path.slice(0, depth)).choices[path[depth]];
}

function routeComparison(story: BookStory, path: BookPath, completed: readonly BookPath[]): HTMLDetailsElement {
  const others = completed.filter(saved => !sameBookPath(saved, path)).reverse();
  const body = h("div", { class: "campaign-comparison-body" });
  if (!others.length) {
    body.append(h("p", { class: "campaign-meta", text: "回档换一个选择，再读完一条路线，就能在这里对照。" }));
  } else {
    const selector = h("select", { attrs: { "aria-label": "选择一条已读路线" } }, ...others.map((saved, index) => h("option", {
      text: comparisonStages.map(({ depth }) => choiceAt(story, saved, depth).label[1]).join(" / "),
      attrs: { value: String(index) },
    })));
    const columns = h("div", { class: "campaign-comparison-columns" });
    const changed = h("p", { class: "campaign-meta", attrs: { role: "status" } });
    function paint(): void {
      const other = others[Number(selector.value)];
      const differences = comparisonStages.filter(({ depth }) => choiceAt(story, path, depth).label[0] !== choiceAt(story, other, depth).label[0]);
      changed.textContent = `不同的选择 · ${differences.map(({ label }) => label).join("、")}`;
      columns.replaceChildren(...[path, other].map((route, index) => {
        const outcome = story.missions[route[1]].approaches[route[2]].outcomes[route[4]];
        return h("section", { class: "campaign-comparison-route" },
          h("h3", { text: index ? "对照路线" : "当前路线" }),
          h("dl", {}, ...differences.flatMap(({ depth, label }) => {
            const choice = choiceAt(story, route, depth);
            return [h("dt", { text: label }), h("dd", {}, h("span", { text: choice.label[0], attrs: { lang: "en" } }), translation("span", choice.label[1]))];
          })),
          h("p", { class: "campaign-meta", text: "结局片段" }),
          ...outcome.map(([en, zh]) => h("div", {}, h("p", { text: en, attrs: { lang: "en" } }), translation("p", zh))),
        );
      }));
    }
    selector.addEventListener("change", paint);
    body.append(selector, changed, columns);
    paint();
  }
  return h("details", { class: "campaign-comparison" }, h("summary", { text: "路线对照" }), body);
}

function renderGalgame(ctx: Ctx, book: BookId, story: BookStory): HTMLElement {
  const root = h("section", { class: "campaign-novel gal-viewport", attrs: { "aria-label": story.title[1] } });
  let snapshot = readBookCampaign();
  let onlyUnmastered = true;
  let showSprite = readSpritePref();
  let animeShowSprite = readAnimeSpritePref();
  let animeCast: "auto" | "lena" = readAnimeCastPref();
  let artStyle: GalArtStyle = readArtStylePref();
  let boxOpacity: number = readBoxOpacityPref();
  let wardrobe = readWardrobePrefs();
  let autoPlay = false;
  let autoTimer: number | undefined;
  let autoSession = 0;
  let cancelSpeak: (() => void) | null = null;
  let syncAutoUi: (() => void) | null = null;
  let stopSpeechUi: (() => void) | null = null;
  let transitioning = false;

  const events = new AbortController();
  const stopAuto = (): void => {
    autoPlay = false;
    autoSession += 1;
    cancelSpeak?.();
    cancelSpeak = null;
    stopSpeechUi?.();
    window.clearTimeout(autoTimer);
    autoTimer = undefined;
    if (typeof speechSynthesis !== "undefined") speechSynthesis.cancel();
    syncAutoUi?.();
  };

  const status = h("p", { class: "gal-toast", attrs: { role: "status" } });
  const corruptBanner = h("div", { class: "save-warning", attrs: { role: "alert" } });
  const updateCorruptBanner = (): void => {
    const blocked = hasBlockedCampaignLoad();
    corruptBanner.hidden = !blocked;
    if (!blocked) {
      corruptBanner.replaceChildren();
      return;
    }
    const exportRawBtn = h("button", {
      class: "chip quiet",
      text: "导出原始数据",
      attrs: { type: "button" },
      on: {
        click: () => {
          const raw = getCorruptCampaignRaw();
          if (raw === null) return;
          const blob = new Blob([raw], { type: "text/plain;charset=utf-8" });
          const a = document.createElement("a");
          a.href = URL.createObjectURL(blob);
          a.download = `lena-campaign-corrupt-${Date.now()}.txt`;
          document.body.append(a);
          a.click();
          a.remove();
          setTimeout(() => URL.revokeObjectURL(a.href), 1000);
        },
      },
    });
    const resetBtn = h("button", {
      class: "chip quiet",
      text: "重置主线存档",
      attrs: { type: "button" },
      on: {
        click: () => {
          if (!resetCorruptCampaign()) {
            status.textContent = "检测到其他标签页已修改或恢复主线存档，请刷新本页后再操作。";
            return;
          }
          renderRoute();
        },
      },
    });
    corruptBanner.replaceChildren(
      "无法读取原有的主线剧情存档，已暂停自动保存以保留原始数据。你可以先导出原始内容，再重置或到设置导入备份。",
      h("span", { class: "row" }, exportRawBtn, resetBtn),
    );
  };
  updateCorruptBanner();
  window.addEventListener(CAMPAIGN_STATUS_EVENT, updateCorruptBanner, { signal: events.signal });

  const stageSlot = h("div", { class: "gal-stage-root" });
  const logDialog = h("dialog", { class: "campaign-word-card gal-log-dialog", attrs: { "aria-labelledby": "gal-log-title" } });
  const menuDialog = h("dialog", { class: "campaign-word-card gal-menu-dialog", attrs: { "aria-labelledby": "gal-menu-title" } });
  const lookupDialog = h("dialog", { class: "campaign-word-card gal-lookup-dialog", attrs: { "aria-labelledby": "gal-lookup-title" } });

  for (const dlg of [logDialog, menuDialog, lookupDialog]) {
    dlg.addEventListener("click", (e) => {
      if (e.target === dlg) closeDialog(dlg);
    });
  }

  let activeLive2d: WebLive2dProController | null = null;
  let activeStageCleanup: (() => void) | null = null;
  window.addEventListener("route:before", () => {
    stopAuto();
    syncAutoUi = null;
    stopSpeechUi = null;
    activeStageCleanup?.();
    activeStageCleanup = null;
    activeLive2d?.destroy();
    activeLive2d = null;
    for (const dlg of [logDialog, menuDialog, lookupDialog]) closeDialog(dlg);
    events.abort();
  }, { once: true, signal: events.signal });

  function persist(next: BookCampaign): void {
    snapshot = next;
    status.textContent = writeBookCampaign(next) ? "" : "浏览器暂时无法保存剧情。当前进度会保留到页面关闭。";
  }

  function syncTranslation(): void {
    root.dataset.translation = String(snapshot.translation);
  }

  root.append(corruptBanner, stageSlot, status, logDialog, menuDialog, lookupDialog);

  let currentHandler: {
    advance: () => void;
    retreat: () => void;
    repaintLine: () => void;
    syncSprite: () => void;
    openLog: () => void;
    openMenu: () => void;
    openLookup: () => void;
  } | null = null;

  window.addEventListener("keydown", (event) => {
    if (!root.isConnected || logDialog.open || menuDialog.open || lookupDialog.open || document.querySelector("dialog[open]")) return;
    const tag = (event.target as HTMLElement | null)?.tagName;
    if (tag === "INPUT" || tag === "TEXTAREA" || tag === "SELECT" || tag === "BUTTON" || tag === "A") return;
    if (event.key === "ArrowRight" || event.key === " " || event.key === "Enter") {
      event.preventDefault();
      stopAuto();
      currentHandler?.advance();
    } else if (event.key === "ArrowLeft") {
      event.preventDefault();
      stopAuto();
      currentHandler?.retreat();
    }
  }, { signal: events.signal });

  function renderChapter(focusDialogue: boolean): void {
    stopAuto();
    const path = bookPath(snapshot, book);
    const depth = path.length;
    const scene = bookScene(story, path);
    const art = chapterArt(book, path);
    const backdrops = [...(art.cover ? [art.cover] : []), ...art.scenes];
    const script = buildGalScript(story, path, backdrops.length);
    const defaultBg = backdrops[0] ?? { file: "salt-station-rain.webp", description: "剧情场景" };
    const artPlan = planWebChapterArt(book, path, script.beats, defaultBg);
    const readKey = `gal:${book}:${path.join(".")}`;
    const savedBeat = ctx.state.reads[readKey] ?? 0;
    let beatIdx = Math.min(Math.max(0, savedBeat), Math.max(0, script.beats.length - 1));
    let beatSaveTimer: number | undefined;
    let opacitySaveTimer: number | undefined;

    const flushBeatPos = (): void => {
      const hadPending = beatSaveTimer !== undefined;
      if (beatSaveTimer !== undefined) {
        window.clearTimeout(beatSaveTimer);
        beatSaveTimer = undefined;
      }
      if (!hadPending && ctx.state.reads[readKey] === beatIdx) return;
      ctx.state.reads[readKey] = beatIdx;
      ctx.save();
    };

    const saveBeatPos = (): void => {
      if (ctx.state.reads[readKey] === beatIdx) return;
      ctx.state.reads[readKey] = beatIdx;
      if (beatSaveTimer !== undefined) window.clearTimeout(beatSaveTimer);
      beatSaveTimer = window.setTimeout(() => {
        beatSaveTimer = undefined;
        ctx.save();
      }, 800);
    };
    window.addEventListener("pagehide", flushBeatPos, { signal: events.signal });

    const markCommonIfFinished = (): void => {
      if (script.commonBeatEnd > 0 && beatIdx >= script.commonBeatEnd - 1 && !hasReadChapterCommon(snapshot, book, depth)) {
        persist(markChapterCommonRead(readBookCampaign(), book, depth));
      }
    };

    // 背景（含竖幅 CG 柔焦底衬）、Live2D Pro 双核画布（跨章节复用同一控制器，避免反复重建 WebGL/沙盒）
    activeStageCleanup?.();
    let stageDisposed = false;
    activeStageCleanup = () => {
      stageDisposed = true;
      flushBeatPos();
      if (opacitySaveTimer !== undefined) {
        window.clearTimeout(opacitySaveTimer);
        opacitySaveTimer = undefined;
        writeBoxOpacityPref(boxOpacity);
      }
      window.removeEventListener("pagehide", flushBeatPos);
    };
    const progressFill = h("i", { class: "gal-progress-fill" });
    const bgAmbientImg = h("img", { class: "gal-bg-ambient", attrs: { alt: "", decoding: "async", hidden: "" } });
    const bgImg = h("img", { class: "gal-bg", attrs: { alt: "", decoding: "async" } });
    const spriteImg = h("img", { class: "gal-sprite", attrs: { alt: "", decoding: "async" } });
    let live2d: WebLive2dProController | null = activeLive2d;
    if (live2d) {
      live2d.setBgTarget(bgImg);
    }
    let live2dLoading: Promise<WebLive2dProController | null> | null = null;
    const ensureLive2d = (): Promise<WebLive2dProController | null> => {
      if (live2d) {
        if (!live2d.weatherCanvas.isConnected) bgImg.after(live2d.weatherCanvas);
        if (!live2d.meshCanvas.isConnected) spriteImg.after(live2d.meshCanvas, live2d.cubismFrame);
        return Promise.resolve(live2d);
      }
      if (stageDisposed) return Promise.resolve(null);
      live2dLoading ??= loadLive2dModule()
        .then((mod) => {
          if (stageDisposed) return null;
          const ctrl = new mod.WebLive2dProController(bgImg);
          bgImg.after(ctrl.weatherCanvas);
          spriteImg.after(ctrl.meshCanvas, ctrl.cubismFrame);
          live2d = ctrl;
          activeLive2d = ctrl;
          return ctrl;
        })
        .catch(() => null)
        .finally(() => {
          live2dLoading = null;
        });
      return live2dLoading;
    };
    let webSpeaking = false;
    const startWebSpeech = (text: string, rate: number): void => {
      webSpeaking = true;
      live2d?.beginSpeech(text, rate);
    };
    const stopWebSpeech = (): void => {
      webSpeaking = false;
      live2d?.endSpeech();
    };
    stopSpeechUi = () => stopWebSpeech();

    // 悬浮极简顶栏
    const chapterPill = h("button", {
      class: "gal-hud-pill",
      attrs: { type: "button", "aria-label": "打开章节、词书与回档菜单" },
      on: { click: (e) => { e.stopPropagation(); stopAuto(); openMenu(); } },
    });
    const styleBtn = h("button", {
      class: "gal-hud-btn",
      text: galArtStyleShortLabel(artStyle),
      attrs: { type: "button", "aria-pressed": String(artStyle !== "classic"), "aria-label": "切换漫画式、二次元与 Live2D Pro 画风" },
      on: {
        click: (e) => {
          e.stopPropagation();
          artStyle = nextGalArtStyle(artStyle);
          writeArtStylePref(artStyle);
          styleBtn.textContent = galArtStyleShortLabel(artStyle);
          styleBtn.setAttribute("aria-pressed", String(artStyle !== "classic"));
          paintBeat(false);
        },
      },
    });
    const translateBtn = h("button", {
      class: "gal-hud-btn",
      text: "中译",
      attrs: { type: "button", "aria-pressed": String(snapshot.translation) },
      on: {
        click: (e) => {
          e.stopPropagation();
          const current = readBookCampaign();
          persist({ ...current, translation: !current.translation });
          syncTranslation();
          translateBtn.setAttribute("aria-pressed", String(snapshot.translation));
        },
      },
    });
    const vocabBtn = h("button", {
      class: "gal-hud-btn",
      text: onlyUnmastered ? "生词" : "全词",
      attrs: { type: "button", "aria-pressed": String(onlyUnmastered), "aria-label": "切换高亮范围" },
      on: {
        click: (e) => {
          e.stopPropagation();
          onlyUnmastered = !onlyUnmastered;
          vocabBtn.textContent = onlyUnmastered ? "生词" : "全词";
          vocabBtn.setAttribute("aria-pressed", String(onlyUnmastered));
          const beat = script.beats[beatIdx];
          if (beat) paintLine(beat);
        },
      },
    });
    const lookupBtn = h("button", {
      class: "gal-hud-btn",
      text: "查词",
      attrs: { type: "button" },
      on: { click: (e) => { e.stopPropagation(); stopAuto(); openLookup(); } },
    });
    const logBtn = h("button", {
      class: "gal-hud-btn",
      text: "记录",
      attrs: { type: "button" },
      on: { click: (e) => { e.stopPropagation(); stopAuto(); openLog(); } },
    });
    const hideUiBtn = h("button", {
      class: "gal-hud-btn",
      text: "赏图",
      attrs: { type: "button", title: "隐藏界面欣赏立绘与场景（点击画面恢复）" },
      on: {
        click: (e) => {
          e.stopPropagation();
          stopAuto();
          syncAutoBtn();
          setUiHidden(true);
        },
      },
    });

    const topbar = h(
      "header",
      { class: "gal-topbar" },
      chapterPill,
      h("div", { class: "gal-topbar-actions" }, styleBtn, translateBtn, vocabBtn, lookupBtn, logBtn, hideUiBtn),
    );

    // 章节标题浮印（第 0 拍轻展示，推进后自动隐去，不遮挡视野）
    const previous = comparisonStages.some(({ depth: d }) => d === depth - 1) ? choiceAt(story, path, depth - 1) : undefined;
    const titleBanner = h(
      "div",
      { class: "gal-title-banner" },
      h("div", { class: "gal-title-chapter", text: `第 ${depth + 1} 章` }),
      h("h2", { text: scene.title[0], attrs: { lang: "en" } }),
      translation("p", scene.title[1]),
      previous
        ? h("p", { class: "gal-prev-note", text: `上章选择：${previous.label[1]}` })
        : null,
    );

    // 居中抉择 / 结局浮层（读完最后一句后再显式触发，不遮挡末拍正文与朗读）
    const climaxOverlay = h("div", { class: "gal-climax-overlay", attrs: { hidden: "" } });
    const climaxCard = h("div", { class: "gal-climax-card" });
    let showClimaxOverlay = script.beats.length === 0;
    const hideClimaxBtn = h("button", {
      class: "gal-climax-back",
      text: "回看最后一句 / 查生词",
      attrs: { type: "button" },
      on: {
        click: (e) => {
          e.stopPropagation();
          showClimaxOverlay = false;
          paintBeat(false);
        },
      },
    });
    climaxCard.append(hideClimaxBtn);
    if (scene.choices.length) {
      climaxCard.append(
        h("p", { class: "gal-climax-kicker", text: scene.choices.length === 1 ? "故事继续" : "做出你的选择" }),
        h(
          "div",
          { class: "gal-choices" },
          ...scene.choices.map((choice, index) =>
            h(
              "button",
              {
                class: "gal-choice",
                attrs: { type: "button" },
                on: {
                  click: (e) => {
                    e.stopPropagation();
                    stopAuto();
                    void changeChapter(path, current => advanceBook(current, book, index));
                  },
                },
              },
              h("strong", { text: choice.label[0], attrs: { lang: "en" } }),
              translation("span", choice.label[1]),
              h("small", { class: "gal-choice-note", text: choice.consequence[0], attrs: { lang: "en" } }),
              translation("span", choice.consequence[1]),
            ),
          ),
        ),
      );
    } else {
      const stats = endingStats(snapshot, book);
      const rewindBtn = depth || snapshot.books[book]?.forks.length
        ? h("button", {
            class: "chip",
            text: "回档探索其他结局",
            attrs: { type: "button" },
            on: { click: (e) => { e.stopPropagation(); openMenu(); } },
          })
        : null;
      climaxCard.append(
        h("div", { class: "gal-ending-head" },
          h("span", { class: "gal-ending-badge", text: "结局达成" }),
          h("h3", { text: scene.title[0], attrs: { lang: "en" } }),
          translation("p", scene.title[1]),
          h("p", {
            class: "gal-ending-stats",
            text: `已解锁 ${stats.endings} / ${TOTAL_ENDINGS} 个结局 · ${stats.routes} / ${TOTAL_ROUTES} 条路线`,
          }),
        ),
        routeComparison(story, path, snapshot.books[book]?.completed ?? []),
        h("div", { class: "campaign-links gal-ending-actions" },
          rewindBtn,
          h("a", { class: "chip quiet", text: "练本章词汇", attrs: { href: "#/story/journal" } }),
        ),
      );
    }
    climaxOverlay.append(climaxCard);

    // 底部贴底半透明磨砂对话框
    const nameplate = h("div", { class: "gal-nameplate" });
    const commonPill = h("span", { class: "gal-common-pill", text: "共通篇", attrs: { hidden: "" } });
    const counterEl = h("span", { class: "gal-counter" });

    const canSpeak = ctx.state.settings.sound && typeof speechSynthesis !== "undefined";
    const readBtn = canSpeak
      ? h("button", {
          class: "gal-mini-btn",
          text: "朗读",
          attrs: { type: "button", "aria-label": "朗读当前台词" },
          on: {
            click: (e) => {
              e.stopPropagation();
              stopAuto();
              syncAutoBtn();
              const beat = script.beats[beatIdx];
              if (beat) {
                webSpeaking = true;
                cancelSpeak = speakText(
                  beat.en,
                  () => stopWebSpeech(),
                  (ci, cl) => live2d?.notifySpeechBoundary(ci, cl),
                  (rate) => startWebSpeech(beat.en, rate),
                );
              }
            },
          },
        })
      : null;

    const autoBtn = h("button", {
      class: "gal-mini-btn",
      text: "自动",
      attrs: { type: "button", "aria-pressed": "false", "aria-label": "开启或关闭自动推进" },
      on: {
        click: (e) => {
          e.stopPropagation();
          if (autoPlay) {
            stopAuto();
            syncAutoBtn();
            return;
          }
          autoPlay = true;
          syncAutoBtn();
          runAutoStep();
        },
      },
    });

    function syncAutoBtn(): void {
      autoBtn.setAttribute("aria-pressed", String(autoPlay));
      autoBtn.textContent = autoPlay ? "停止" : "自动";
    }
    syncAutoUi = syncAutoBtn;

    function runAutoStep(): void {
      if (!autoPlay || !root.isConnected || showClimaxOverlay) return;
      const beat = script.beats[beatIdx];
      if (!beat) {
        stopAuto();
        syncAutoBtn();
        return;
      }
      const session = autoSession;
      const isFinalBeat = beatIdx >= script.beats.length - 1;
      const scheduleNext = (delayMs: number) => {
        if (session !== autoSession || !autoPlay || !root.isConnected) return;
        window.clearTimeout(autoTimer);
        autoTimer = window.setTimeout(() => {
          if (session !== autoSession || !autoPlay || !root.isConnected) return;
          if (!isFinalBeat) {
            goTo(beatIdx + 1, false);
            runAutoStep();
          } else {
            stopAuto();
            syncAutoBtn();
            showClimaxOverlay = true;
            paintBeat(false);
          }
        }, delayMs);
      };
      if (canSpeak) {
        cancelSpeak?.();
        webSpeaking = true;
        cancelSpeak = speakText(
          beat.en,
          () => {
            stopWebSpeech();
            scheduleNext(650);
          },
          (ci, cl) => live2d?.notifySpeechBoundary(ci, cl),
          (rate) => startWebSpeech(beat.en, rate),
        );
      } else {
        const readMs = Math.min(8000, Math.max(2600, beat.en.length * 42));
        scheduleNext(readMs);
      }
    }

    const enBox = h("p", { class: "gal-en", attrs: { lang: "en", tabindex: "-1" } });
    const zhBox = translation("p", "");
    zhBox.classList.add("gal-zh");
    const zhNote = h("span", { class: "gal-zh-note", text: "整段对照", attrs: { hidden: "" } });

    const prevBtn = h("button", {
      class: "gal-ctrl-btn",
      text: "‹ 上一句",
      attrs: { type: "button" },
      on: {
        click: (e) => {
          e.stopPropagation();
          stopAuto();
          syncAutoBtn();
          retreat();
        },
      },
    });

    const skipBtn = h("button", {
      class: "gal-ctrl-btn gal-ctrl-accent",
      text: "跳过已读",
      attrs: { type: "button", hidden: "" },
      on: {
        click: (e) => {
          e.stopPropagation();
          stopAuto();
          syncAutoBtn();
          const target = skipReadTarget(script, beatIdx, hasReadChapterCommon(snapshot, book, depth));
          if (target !== null) goTo(target, true);
        },
      },
    });

    const jumpBtn = scene.choices.length
      ? h("button", {
          class: "gal-ctrl-btn gal-ctrl-subtle",
          text: "跳至抉择",
          attrs: { type: "button" },
          on: {
            click: (e) => {
              e.stopPropagation();
              stopAuto();
              syncAutoBtn();
              beatIdx = Math.max(0, script.beats.length - 1);
              showClimaxOverlay = true;
              paintBeat(false);
            },
          },
        })
      : null;

    const nextBtn = h("button", {
      class: "gal-ctrl-btn gal-ctrl-primary gal-next-btn",
      text: "下一句 ›",
      attrs: { type: "button" },
      on: {
        click: (e) => {
          e.stopPropagation();
          stopAuto();
          syncAutoBtn();
          advance();
        },
      },
    });

    const dialoguePanel = h(
      "div",
      { class: "gal-panel", attrs: { role: "region", "aria-label": "剧情对话" } },
      h("div", { class: "gal-panel-top" },
        h("div", { class: "gal-panel-identity" }, nameplate, commonPill),
        h("div", { class: "gal-panel-tools" }, readBtn, autoBtn, counterEl),
      ),
      h("div", { class: "gal-lines" }, enBox, h("div", { class: "gal-zh-wrap campaign-translation" }, zhNote, zhBox)),
      h("div", { class: "gal-controls" }, prevBtn, h("div", { class: "gal-controls-mid" }, skipBtn, jumpBtn), nextBtn),
    );
    dialoguePanel.style.setProperty("--gal-panel-alpha", boxOpacity.toFixed(2));

    const canvas = h(
      "div",
      { class: "gal-canvas" },
      h("div", { class: "gal-progress", attrs: { "aria-hidden": "true" } }, progressFill),
      bgAmbientImg,
      bgImg,
      h("div", { class: "gal-scrim", attrs: { "aria-hidden": "true" } }),
      spriteImg,
      topbar,
      titleBanner,
      climaxOverlay,
      dialoguePanel,
    );

    canvas.addEventListener("pointermove", (e) => {
      if (artStyle !== "live2d" || !live2d) return;
      const rect = canvas.getBoundingClientRect();
      if (rect.width <= 0 || rect.height <= 0) return;
      const nx = ((e.clientX - rect.left) / rect.width) * 2 - 1;
      const ny = ((e.clientY - rect.top) / rect.height) * 2 - 1;
      live2d.setPointer(nx, ny);
    });
    canvas.addEventListener("pointerdown", (e) => {
      if (artStyle === "live2d" && live2d) live2d.triggerTap(e.clientX, e.clientY);
    });

    const uiSubtrees = [topbar, titleBanner, climaxOverlay, dialoguePanel];
    function setUiHidden(hidden: boolean): void {
      canvas.classList.toggle("is-ui-hidden", hidden);
      for (const el of uiSubtrees) {
        (el as HTMLElement & { inert?: boolean }).inert = hidden;
        if (hidden) el.setAttribute("inert", "");
        else el.removeAttribute("inert");
      }
    }

    // 点击舞台画面或对话框空白处推进下一句；赏图隐藏态下任意点击（含末拍）立即恢复界面
    canvas.addEventListener("click", (event) => {
      if (canvas.classList.contains("is-ui-hidden")) {
        setUiHidden(false);
        return;
      }
      const target = event.target as Element | null;
      if (!target) return;
      if (target.closest("[data-word], button, a, input, select, details, .gal-climax-card")) return;
      if (beatIdx < script.beats.length - 1 || !showClimaxOverlay) {
        stopAuto();
        syncAutoBtn();
        advance();
      }
    });

    // 容器级事件委托：点词弹词卡
    enBox.addEventListener("click", (event) => {
      const target = event.target instanceof Element ? event.target.closest<HTMLElement>("[data-word]") : null;
      if (!target || !enBox.contains(target)) return;
      event.stopPropagation();
      stopAuto();
      syncAutoBtn();
      const word = target.dataset.word;
      const beat = script.beats[beatIdx];
      if (word) openWord(word, target.textContent ?? word, beat?.en);
    });
    enBox.addEventListener("keydown", (event) => {
      if (event.key !== "Enter" && event.key !== " ") return;
      const target = event.target instanceof Element ? event.target.closest<HTMLElement>(".campaign-word-hit[data-word]") : null;
      if (!target || !enBox.contains(target)) return;
      event.preventDefault();
      event.stopPropagation();
      stopAuto();
      syncAutoBtn();
      const word = target.dataset.word;
      const beat = script.beats[beatIdx];
      if (word) openWord(word, target.textContent ?? word, beat?.en);
    });

    stageSlot.replaceChildren(canvas);
    if (live2d) {
      live2d.prepareForStageReattach();
      bgImg.after(live2d.weatherCanvas);
      spriteImg.after(live2d.meshCanvas, live2d.cubismFrame);
    }

    function openWord(word: string, surface: string, contextSentence?: string): void {
      openWordModal(ctx, { word, surface, contextEn: contextSentence });
    }

    function openLookup(): void {
      const input = h("input", {
        attrs: { type: "search", lang: "en", autocapitalize: "off", spellcheck: "false", placeholder: "输入英文单词", "aria-label": "输入要查询的单词", autofocus: "" },
      });
      const form = h("form", {
        class: "campaign-lookup",
        on: {
          submit: (event) => {
            event.preventDefault();
            const raw = input.value.trim();
            if (!raw) return;
            closeDialog(lookupDialog);
            openWord(resolveWord(raw, ctx.forms, ctx.lookup) ?? normalizeForm(raw), raw, script.beats[beatIdx]?.en);
          },
        },
      }, input, h("button", { class: "chip", text: "查词", attrs: { type: "submit" } }));
      lookupDialog.replaceChildren(
        h("div", { class: "gal-log-head" },
          h("h3", { text: "查词", attrs: { id: "gal-lookup-title" } }),
          h("button", { class: "chip quiet", text: "关闭", attrs: { type: "button" }, on: { click: () => closeDialog(lookupDialog) } }),
        ),
        form,
      );
      openDialog(lookupDialog);
      input.focus();
    }

    function openLog(): void {
      const start = Math.max(0, beatIdx - LOG_WINDOW + 1);
      const slice = script.beats.slice(start, beatIdx + 1);
      const list = h(
        "ol",
        { class: "gal-log-list", attrs: { start: String(start + 1) } },
        ...slice.map((beat) =>
          h(
            "li",
            { class: beat.index === beatIdx ? "gal-log-item current" : "gal-log-item" },
            h("p", { text: beat.en, attrs: { lang: "en" } }),
            translation("p", beat.zh),
            beat.index !== beatIdx
              ? h("button", {
                  class: "plain tiny",
                  text: "跳回这一句",
                  attrs: { type: "button" },
                  on: {
                    click: () => {
                      closeDialog(logDialog);
                      goTo(beat.index, true);
                    },
                  },
                })
              : null,
          ),
        ),
      );
      logDialog.replaceChildren(
        h("div", { class: "gal-log-head" },
          h("h3", { text: `对话记录（第 ${start + 1}–${beatIdx + 1} / ${script.beats.length} 句）`, attrs: { id: "gal-log-title" } }),
          h("button", { class: "chip quiet", text: "关闭", attrs: { type: "button", autofocus: "" }, on: { click: () => closeDialog(logDialog) } }),
        ),
        list,
      );
      openDialog(logDialog);
      requestAnimationFrame(() => { list.scrollTop = list.scrollHeight; });
    }

    function openMenu(): void {
      const info = sectionInfo(script, beatIdx);
      const bookSelect = h("select", { attrs: { "aria-label": "切换全局学习词书" } }, ...ctx.books.map(({ id, label }) =>
        h("option", { text: label, attrs: { value: id, ...(id === book ? { selected: "" } : {}) } })));
      let bookSwitchSeq = 0;
      bookSelect.addEventListener("change", () => {
        if (!isBookId(bookSelect.value)) return;
        const targetBook = bookSelect.value;
        const token = ++bookSwitchSeq;
        closeDialog(menuDialog);
        void (async () => {
          try {
            await ctx.ensureBook?.(targetBook);
          } catch {
            if (token !== bookSwitchSeq || events.signal.aborted || !stageSlot.isConnected) return;
            status.textContent = "当前离线且未缓存该词书，请联网后再切换。";
            return;
          }
          if (token !== bookSwitchSeq || events.signal.aborted || !stageSlot.isConnected) return;
          ctx.selectBook(targetBook);
          renderRoute();
        })();
      });

      const secSelect = h("select", { attrs: { "aria-label": "跳转到本章小节" } },
        ...Array.from({ length: script.totalSections }, (_, s) =>
          h("option", { text: `第 ${s + 1} / ${script.totalSections} 节`, attrs: { value: String(s), ...(s === info.section ? { selected: "" } : {}) } }),
        ));
      secSelect.addEventListener("change", () => {
        const targetSection = Number(secSelect.value);
        if (!Number.isInteger(targetSection)) return;
        closeDialog(menuDialog);
        goTo(targetSection * GAL_SECTION_SIZE, true);
      });

      const isAnime = artStyle !== "classic";
      const isLive2d = artStyle === "live2d";
      const styleSelect = h(
        "select",
        { attrs: { "aria-label": "切换三档画风模式" } },
        h("option", { text: "兜底漫画版（143 立绘）", attrs: { value: "classic", ...(artStyle === "classic" ? { selected: "" } : {}) } }),
        h("option", { text: "二次元升级版（纯二次元底图 + 透明立绘）", attrs: { value: "anime", ...(artStyle === "anime" ? { selected: "" } : {}) } }),
        h("option", { text: "Live2D Pro 版（多层骨骼物理 + .moc3 引擎）", attrs: { value: "live2d", ...(artStyle === "live2d" ? { selected: "" } : {}) } }),
      );
      styleSelect.addEventListener("change", () => {
        const val = styleSelect.value;
        if (val === "classic" || val === "anime" || val === "live2d") {
          artStyle = val;
          writeArtStylePref(artStyle);
          styleBtn.textContent = galArtStyleShortLabel(artStyle);
          styleBtn.setAttribute("aria-pressed", String(artStyle !== "classic"));
          paintBeat(false);
          closeDialog(menuDialog);
        }
      });

      const live2dStatusEl = h("small", {
        class: "muted",
        text: live2d
          ? `核 A（多层骨骼 + 弹簧阻尼物理引擎）：已就绪 · 核 B（官方 Cubism Core）：${live2d.hasCubismCore() ? "已加载" : "未导入"}${live2d.hasLoadedCubismModel() ? ` · 当前 .moc3：${live2d.getCubismModelName()}` : ""}`
          : "正在按需加载 Live2D 引擎…",
      });
      const coreInput = h("input", { attrs: { type: "file", accept: ".js,application/javascript", hidden: "" } }) as HTMLInputElement;
      coreInput.addEventListener("change", async () => {
        const file = coreInput.files?.[0];
        if (!file) return;
        try {
          const ctrl = await ensureLive2d();
          if (stageDisposed || !live2dStatusEl.isConnected) return;
          if (!ctrl) throw new Error("Live2D 引擎未就绪");
          await ctrl.loadCubismCoreFile(file);
          if (stageDisposed || !live2dStatusEl.isConnected) return;
          live2dStatusEl.textContent = "已导入 live2dcubismcore.min.js（请确保来自官方 SDK），现在可导入 .model3.json + .moc3 文件";
        } catch (err) {
          if (stageDisposed || !live2dStatusEl.isConnected) return;
          live2dStatusEl.textContent = `导入失败：${err instanceof Error ? err.message : String(err)}`;
        } finally {
          coreInput.value = "";
        }
      });
      const modelInput = h("input", { attrs: { type: "file", multiple: "", webkitdirectory: "", hidden: "" } }) as HTMLInputElement;
      modelInput.addEventListener("change", async () => {
        if (!modelInput.files?.length) return;
        try {
          const ctrl = await ensureLive2d();
          if (stageDisposed || !live2dStatusEl.isConnected) return;
          if (!ctrl) throw new Error("Live2D 引擎未就绪");
          const name = await ctrl.loadCubismModelFiles(modelInput.files);
          if (stageDisposed || !live2dStatusEl.isConnected) return;
          artStyle = "live2d";
          writeArtStylePref(artStyle);
          styleBtn.textContent = galArtStyleShortLabel(artStyle);
          styleBtn.setAttribute("aria-pressed", "true");
          live2dStatusEl.textContent = `已启用 .moc3 模型：${name}`;
          paintBeat(false);
        } catch (err) {
          if (stageDisposed || !live2dStatusEl.isConnected) return;
          live2dStatusEl.textContent = `模型导入失败：${err instanceof Error ? err.message : String(err)}`;
        } finally {
          modelInput.value = "";
        }
      });
      const currentCubismRole = live2d?.getCubismRole() ?? "lena";
      const roleSelect = h(
        "select",
        { attrs: { "aria-label": "设置 .moc3 绑定角色范围" } },
        h("option", { text: "仅接管 Lena（其他角色用核 A）", attrs: { value: "lena", ...(currentCubismRole === "lena" ? { selected: "" } : {}) } }),
        h("option", { text: "全局角色", attrs: { value: "all", ...(currentCubismRole === "all" ? { selected: "" } : {}) } }),
      );
      roleSelect.addEventListener("change", () => {
        live2d?.setCubismRole(roleSelect.value === "all" ? "all" : "lena");
        paintBeat(false);
      });
      const live2dBox = isLive2d
        ? h("div", { class: "gal-wardrobe stack" },
            h("strong", { text: `Live2D Pro 双核管理（${galArtStyleDisplayName(artStyle)}）` }),
            live2dStatusEl,
            h("div", { class: "row" },
              h("button", { class: "chip quiet", text: "导入 Cubism Core (.js)", attrs: { type: "button" }, on: { click: () => coreInput.click() } }),
              h("button", { class: "chip quiet", text: "导入 .moc3 模型目录", attrs: { type: "button" }, on: { click: () => modelInput.click() } }),
              live2d?.hasLoadedCubismModel()
                ? h("button", { class: "chip quiet", text: "切回内置多层 Live2D", attrs: { type: "button" }, on: { click: () => { live2d?.clearCubismModel(); paintBeat(false); closeDialog(menuDialog); } } })
                : null,
            ),
            live2d?.hasLoadedCubismModel() ? h("label", { class: "field" }, h("span", { text: ".moc3 绑定范围" }), roleSelect) : null,
            coreInput,
            modelInput,
          )
        : null;
      const spriteCheck = h("input", {
        attrs: { type: "checkbox", ...((isAnime ? animeShowSprite : showSprite) ? { checked: "" } : {}) },
        on: {
          change: () => {
            const checked = (spriteCheck as HTMLInputElement).checked;
            if (isAnime) {
              animeShowSprite = checked;
              writeAnimeSpritePref(checked);
            } else {
              showSprite = checked;
              writeSpritePref(checked);
            }
            syncSprite();
          },
        },
      });
      const animeCastSelect = h(
        "select",
        { attrs: { "aria-label": "精致二次元角色出场模式" } },
        h("option", { text: "自动群像（随台词组合透明立绘）", attrs: { value: "auto", ...(animeCast === "auto" ? { selected: "" } : {}) } }),
        h("option", { text: "始终由 Lena 伴读", attrs: { value: "lena", ...(animeCast === "lena" ? { selected: "" } : {}) } }),
      );
      animeCastSelect.addEventListener("change", () => {
        animeCast = animeCastSelect.value === "lena" ? "lena" : "auto";
        writeAnimeCastPref(animeCast);
        syncSprite();
      });

      const currentBeat = script.beats[beatIdx];
      const currentBackdrop = currentBeat ? (backdrops[currentBeat.artSlot] ?? backdrops[0]) : backdrops[0];
      const previewImg = h("img", { class: "gal-wardrobe-thumb", attrs: { alt: "", decoding: "async" } });
      const previewMeta = h("span", { class: "campaign-meta" });

      const castSelect = h(
        "select",
        { attrs: { "aria-label": "切换舞台角色演出模式" } },
        h("option", { text: "自动群像（随台词换人换装）", attrs: { value: "auto", ...(wardrobe.cast === "auto" ? { selected: "" } : {}) } }),
        ...(Object.keys(CHARACTER_META) as SpriteCharId[]).map((cid) =>
          h("option", {
            text: `${CHARACTER_META[cid].label}（${spritesForChar(cid).length} 种）`,
            attrs: { value: cid, ...(wardrobe.cast === cid ? { selected: "" } : {}) },
          }),
        ),
      );

      const outfitSelect = h(
        "select",
        { attrs: { "aria-label": "切换 Lena 服装" } },
        h("option", { text: "随词书与场景自动换装", attrs: { value: "auto", ...(wardrobe.lenaOutfit === "auto" ? { selected: "" } : {}) } }),
        ...LENA_OUTFITS.map((o) =>
          h("option", { text: o.label, attrs: { value: o.id, ...(wardrobe.lenaOutfit === o.id ? { selected: "" } : {}) } }),
        ),
      );

      const poseSelect = h(
        "select",
        { attrs: { "aria-label": "切换 Lena 姿态" } },
        h("option", { text: "随台词自动抬头/低头", attrs: { value: "auto", ...(wardrobe.lenaPose === "auto" ? { selected: "" } : {}) } }),
        h("option", { text: "抬头注视", attrs: { value: "up", ...(wardrobe.lenaPose === "up" ? { selected: "" } : {}) } }),
        h("option", { text: "低头读本", attrs: { value: "down", ...(wardrobe.lenaPose === "down" ? { selected: "" } : {}) } }),
      );

      const comboSelect = h("select", { attrs: { "aria-label": "按组合浏览并锁定立绘" } });
      const rebuildComboOptions = (): void => {
        const pool = wardrobe.cast === "auto" ? SPRITE_CATALOG : spritesForChar(wardrobe.cast);
        comboSelect.replaceChildren(
          h("option", { text: `随台词情绪自动切换（共 ${pool.length} 种）`, attrs: { value: "" } }),
          ...pool.map((item) =>
            h("option", {
              text: `${item.charLabel} · ${item.outfitLabel} · ${item.poseLabel} · ${item.exprLabel}`,
              attrs: { value: item.id, ...(wardrobe.pinnedId === item.id ? { selected: "" } : {}) },
            }),
          ),
        );
      };

      const refreshWardrobePreview = (): void => {
        const entry = resolveBeatSprite({
          book,
          backdropFile: currentBackdrop?.file,
          speakerName: currentBeat?.speakerName,
          en: currentBeat?.en ?? "",
          zh: currentBeat?.zh ?? "",
          beatIdx,
          prefs: wardrobe,
        });
        previewImg.src = `${ART_BASE}${entry.file}`;
        previewMeta.textContent = `当前：${entry.charLabel} · ${entry.outfitLabel} · ${entry.poseLabel} · ${entry.exprLabel}`;
        syncSprite();
      };

      const saveWardrobe = (next: SpritePrefs): void => {
        wardrobe = next;
        writeWardrobePrefs(wardrobe);
        rebuildComboOptions();
        refreshWardrobePreview();
      };

      castSelect.addEventListener("change", () => {
        const val = castSelect.value;
        const nextCast = val === "auto" || Object.hasOwn(CHARACTER_META, val) ? (val as SpritePrefs["cast"]) : "auto";
        saveWardrobe({ ...wardrobe, cast: nextCast, pinnedId: null });
      });
      outfitSelect.addEventListener("change", () => {
        saveWardrobe({ ...wardrobe, lenaOutfit: outfitSelect.value as "auto" | LenaOutfitId, pinnedId: null });
      });
      poseSelect.addEventListener("change", () => {
        saveWardrobe({ ...wardrobe, lenaPose: poseSelect.value as "auto" | LenaPoseId, pinnedId: null });
      });
      comboSelect.addEventListener("change", () => {
        saveWardrobe({ ...wardrobe, pinnedId: comboSelect.value || null });
      });

      const randomBtn = h("button", {
        class: "chip quiet",
        text: "随机换一组",
        attrs: { type: "button" },
        on: {
          click: () => {
            const pool = wardrobe.cast === "auto" ? SPRITE_CATALOG : spritesForChar(wardrobe.cast);
            const pick = pool[Math.floor(Math.random() * pool.length)];
            if (pick) saveWardrobe({ ...wardrobe, pinnedId: pick.id });
          },
        },
      });
      const resetWardrobeBtn = h("button", {
        class: "chip quiet",
        text: "恢复自动",
        attrs: { type: "button" },
        on: {
          click: () => {
            castSelect.value = "auto";
            outfitSelect.value = "auto";
            poseSelect.value = "auto";
            saveWardrobe({ ...DEFAULT_SPRITE_PREFS });
          },
        },
      });

      const outfitRow = h("label", { class: "field" }, h("span", { text: "Lena 服装（6 套）" }), outfitSelect);
      const poseRow = h("label", { class: "field" }, h("span", { text: "Lena 姿态" }), poseSelect);
      const syncLenaOnly = () => {
        const showLena = wardrobe.cast === "auto" || wardrobe.cast === "lena";
        outfitRow.hidden = !showLena;
        poseRow.hidden = !showLena;
      };
      castSelect.addEventListener("change", syncLenaOnly);
      resetWardrobeBtn.addEventListener("click", syncLenaOnly);

      rebuildComboOptions();
      refreshWardrobePreview();
      syncLenaOnly();

      const wardrobeBox = h(
        "details",
        { class: "gal-wardrobe" },
        h("summary", { text: `人物衣橱与动作组合（8 位角色 · ${SPRITE_CATALOG.length} 种）` }),
        h(
          "div",
          { class: "gal-wardrobe-body stack" },
          h("div", { class: "gal-wardrobe-preview" }, previewImg, h("div", { class: "stack" }, previewMeta, h("div", { class: "row" }, randomBtn, resetWardrobeBtn))),
          h("label", { class: "field" }, h("span", { text: "舞台角色" }), castSelect),
          outfitRow,
          poseRow,
          h("label", { class: "field" }, h("span", { text: "直接浏览 / 锁定组合" }), comboSelect),
        ),
      );

      const points = [[], ...(snapshot.books[book]?.forks ?? [])].filter(
        point => !sameBookPath(point, path) || (point.length === 0 && beatIdx > 0),
      );
      const rewindList = points.length
        ? h("div", { class: "stack" },
            h("h4", { class: "gal-menu-sub", text: "回档重选" }),
            h("ul", { class: "campaign-checkpoints" }, ...points.map(point => {
              const ptScene = bookScene(story, point);
              const trail = point.flatMap((choice, at) => at === 1 || at === 2
                ? [bookScene(story, point.slice(0, at)).choices[choice]!.label] : []);
              const label = point.length ? `回到第 ${point.length + 1} 章` : "从第一章重读";
              return h("li", {}, h("button", {
                class: "campaign-choice",
                attrs: { type: "button" },
                on: {
                  click: () => {
                    closeDialog(menuDialog);
                    // 重读或回档到指定章时，重置该章已存拍数，确保从第 1 句开始
                    const targetKey = `gal:${book}:${point.join(".")}`;
                    if (Object.hasOwn(ctx.state.reads, targetKey)) {
                      delete ctx.state.reads[targetKey];
                      ctx.save();
                    }
                    void changeChapter(path, current => rewindBook(current, book, point));
                  },
                },
              },
              h("strong", { text: label }),
              h("small", { class: "campaign-consequence", text: `${ptScene.title[0]} · ${ptScene.title[1]}` }),
              trail.length ? h("small", { class: "campaign-consequence", text: trail.map(([, zh]) => zh).join(" / ") }) : null));
            })),
          )
        : null;

      const collectChapterWordsBtn = h("button", {
        class: "chip quiet",
        text: "收进本章生词（最多 8 个）",
        attrs: { type: "button" },
        on: {
          click: () => {
            const seen = new Set<string>();
            const wordsByKey = new Map(ctx.words.map((w) => [w.w, w]));
            const inChat = new Set(ctx.state.chat.msgs.map((m) => m.w));
            const batch: typeof ctx.words = [];
            for (const b of script.beats) {
              for (const tok of annotate(b.en, ctx.forms, ctx.lookup, ctx.targets)) {
                if (!tok.target || !tok.word || seen.has(tok.word) || inChat.has(tok.word)) continue;
                seen.add(tok.word);
                const srs = Object.hasOwn(ctx.state.words, tok.word) ? ctx.state.words[tok.word] : undefined;
                if (stageOf(srs) === "mastered") continue;
                const wObj = wordsByKey.get(tok.word);
                if (wObj) {
                  batch.push(wObj);
                  if (batch.length >= 8) break;
                }
              }
              if (batch.length >= 8) break;
            }
            const added = enqueueWords(ctx, batch, true);
            collectChapterWordsBtn.textContent = added > 0 ? `已收进 ${added} 个生词到今天聊天` : "本章生词已都在列表或已掌握";
            collectChapterWordsBtn.disabled = true;
          },
        },
      });

      const opacityLabel = h("span", { text: `台词框底色不透明度：${Math.round(boxOpacity * 100)}%` });
      const opacityRange = h("input", {
        attrs: {
          type: "range",
          min: "15",
          max: "90",
          step: "1",
          value: String(Math.round(boxOpacity * 100)),
          "aria-label": "调整台词框底色不透明度",
        },
      }) as HTMLInputElement;
      const applyBoxOpacity = (next: number, immediate = false): void => {
        boxOpacity = Math.max(0.15, Math.min(0.9, next));
        dialoguePanel.style.setProperty("--gal-panel-alpha", boxOpacity.toFixed(2));
        opacityRange.value = String(Math.round(boxOpacity * 100));
        opacityLabel.textContent = `台词框底色不透明度：${Math.round(boxOpacity * 100)}%`;
        if (opacitySaveTimer !== undefined) {
          window.clearTimeout(opacitySaveTimer);
          opacitySaveTimer = undefined;
        }
        if (immediate) {
          writeBoxOpacityPref(boxOpacity);
        } else {
          opacitySaveTimer = window.setTimeout(() => {
            opacitySaveTimer = undefined;
            writeBoxOpacityPref(boxOpacity);
          }, 200);
        }
      };
      opacityRange.addEventListener("input", () => applyBoxOpacity(Number(opacityRange.value) / 100, false));
      opacityRange.addEventListener("change", () => applyBoxOpacity(Number(opacityRange.value) / 100, true));
      const opacityBox = h(
        "div",
        { class: "gal-wardrobe stack" },
        h("label", { class: "field" }, opacityLabel, opacityRange),
        h(
          "div",
          { class: "row" },
          ...[
            ["通透 30%", 0.3],
            ["适中 56%", 0.56],
            ["深底 80%", 0.8],
          ].map(([label, val]) =>
            h("button", {
              class: "chip quiet",
              text: label as string,
              attrs: { type: "button" },
              on: { click: () => applyBoxOpacity(val as number, true) },
            }),
          ),
        ),
      );

      const stats = endingStats(snapshot, book);
      menuDialog.replaceChildren(
        h("div", { class: "gal-log-head" },
          h("h3", { text: `${story.title[1]} · 第 ${depth + 1} 章`, attrs: { id: "gal-menu-title" } }),
          h("button", { class: "chip quiet", text: "关闭", attrs: { type: "button", autofocus: "" }, on: { click: () => closeDialog(menuDialog) } }),
        ),
        h("div", { class: "stack gal-menu-body" },
          h("p", { class: "campaign-meta", text: `本册收集：已解锁 ${stats.endings}/${TOTAL_ENDINGS} 结局 · ${stats.routes}/${TOTAL_ROUTES} 路线` }),
          h("label", { class: "field" }, h("span", { text: "画面风格（三档独立）" }), styleSelect),
          opacityBox,
          h("label", { class: "field" }, h("span", { text: "学习词书" }), bookSelect),
          h("label", { class: "field" }, h("span", { text: "本章小节" }), secSelect),
          live2dBox,
          h("label", { class: "switch-row" }, spriteCheck, h("span", {}, h("strong", { text: isAnime ? "显示透明二次元立绘" : "显示经典漫画立绘" }), h("small", { class: "muted", text: "各档画风偏好相互独立，关闭后呈现纯场景画幅" }))),
          isAnime ? h("label", { class: "field" }, h("span", { text: "二次元角色出场" }), animeCastSelect) : wardrobeBox,
          rewindList,
          h("div", { class: "campaign-links" },
            collectChapterWordsBtn,
            h("a", { class: "plain", text: "美术署名", attrs: { href: `${ART_BASE}CREDITS.md`, target: "_blank", rel: "noreferrer" } }),
          ),
        ),
      );
      openDialog(menuDialog);
    }

    function syncSprite(): void {
      // 切换画风或台词时复位朗读状态由 stopAuto/cancelSpeak 保证同步
      const beat = script.beats[beatIdx];
      const planned = artPlan[beatIdx];
      if (!beat) {
        spriteImg.classList.add("is-hidden");
        return;
      }
      if (artStyle === "anime" || artStyle === "live2d") {
        // 二次元升级版 / Live2D Pro 版：完全使用独立的 animeShowSprite / animeCast，高潮事件 CG 时瞬间隐去立绘
        const hasEventCg = Boolean(planned?.cg);
        const animeFile = animeShowSprite
          ? resolveWebAnimeSprite(book, beat, hasEventCg, animeCast)
          : null;
        const isLive2d = artStyle === "live2d";
        const bgFile = planned?.backdrop.file ?? backdrops[beat.artSlot]?.file ?? backdrops[0]?.file ?? "";
        const live2dMod = getLoadedLive2dModule();
        const weather = isLive2d && !hasEventCg && live2dMod ? live2dMod.classifyWebSceneWeather(bgFile) : "none";
        const spkLower = (beat.speakerName?.trim() ?? "").toLowerCase();
        const cubismMatchesSpeaker =
          Boolean(live2d?.hasLoadedCubismModel()) &&
          (live2d?.getCubismRole() === "all" || animeCast === "lena" || !spkLower || spkLower === "lena" || spkLower === "ning");

        if (isLive2d) {
          spriteImg.classList.add("is-instant-hide", "is-hidden");
          if (live2d) {
            live2d.updateState({
              enabled: true,
              spriteSrc: animeFile ? `${ART_BASE}${animeFile}` : null,
              mood: inferSpriteMood(beat.en, semanticZhOf(beat)),
              speaking: webSpeaking,
              weather,
              useCubismForCurrent: Boolean(animeShowSprite && !hasEventCg && cubismMatchesSpeaker),
              beatKey: `${book}:${path.join("-")}:${beatIdx}`,
              beatText: beat.en,
            });
          } else {
            void ensureLive2d().then((ctrl) => {
              if (ctrl && !stageDisposed && artStyle === "live2d") syncSprite();
            });
          }
          return;
        }
        live2d?.updateState({ enabled: false, spriteSrc: null, weather: "none", useCubismForCurrent: false });
        if (!animeFile) {
          spriteImg.classList.toggle("is-instant-hide", hasEventCg);
          spriteImg.classList.add("is-hidden");
          return;
        }
        const nextSprite = `${ART_BASE}${animeFile}`;
        if (spriteImg.getAttribute("src") !== nextSprite) {
          spriteImg.src = nextSprite;
          spriteImg.dataset.char = "anime";
        }
        spriteImg.classList.remove("is-instant-hide");
        spriteImg.classList.add("is-anime");
        spriteImg.classList.remove("is-hidden");
        return;
      }
      live2d?.updateState({ enabled: false, spriteSrc: null, weather: "none", useCubismForCurrent: false });
      spriteImg.classList.remove("is-anime", "is-instant-hide");
      // 经典漫画式模式：完全使用独立的 showSprite / wardrobe 与原版章节背景序列；自动群像下纯旁白不强行站立绘
      if (
        !showSprite ||
        (!beat.expression && !wardrobe.pinnedId && wardrobe.cast === "auto") ||
        (wardrobe.cast === "auto" && !wardrobe.pinnedId && beat.speaker === "narration" && !beat.speakerName)
      ) {
        spriteImg.classList.add("is-hidden");
        return;
      }
      const backdrop = backdrops[beat.artSlot] ?? backdrops[0];
      const entry = resolveBeatSprite({
        book,
        backdropFile: backdrop?.file,
        speakerName: beat.speakerName,
        en: beat.en,
        zh: beat.zh,
        beatIdx,
        prefs: wardrobe,
      });
      const nextSprite = `${ART_BASE}${entry.file}`;
      if (spriteImg.getAttribute("src") !== nextSprite) {
        spriteImg.src = nextSprite;
        spriteImg.dataset.char = entry.char;
      }
      spriteImg.classList.remove("is-hidden");
    }

    function paintLine(beat: GalBeat): void {
      enBox.replaceChildren(
        ...annotate(beat.en, ctx.forms, ctx.lookup, ctx.targets).map((token) => {
          const word = token.word;
          if (!word) return token.text;
          const isTarget = Boolean(token.target);
          const srs = Object.hasOwn(ctx.state.words, word) ? ctx.state.words[word] : undefined;
          const highlight = isTarget && (!onlyUnmastered || stageOf(srs) !== "mastered");
          return h("span", {
            class: highlight ? "campaign-word-hit" : "campaign-word-lookup",
            text: token.text,
            attrs: highlight
              ? { role: "button", tabindex: "0", "aria-label": `${token.text}，查看释义`, "data-word": word }
              : { "data-word": word },
          });
        }),
      );
      zhBox.textContent = beat.zh;
      zhNote.hidden = !beat.zhIsParagraph;
      // 触发温和淡入过渡
      enBox.classList.remove("is-fresh");
      void enBox.offsetWidth;
      enBox.classList.add("is-fresh");
    }

    let wasShowingCg = false;
    let lastPaintedArtStyle: GalArtStyle = artStyle;
    let stageBgToken = 0;
    let pendingBgGateSrc: string | null = null;
    let clearBgGate: (() => void) | null = null;

    function paintBeat(moveFocus: boolean): void {
      // 切换画风或台词时复位朗读状态由 stopAuto/cancelSpeak 保证同步
      const beat = script.beats[beatIdx];
      if (!beat) return;
      clearBgGate?.();
      clearBgGate = null;
      const info = sectionInfo(script, beatIdx);
      const pct = script.beats.length > 1 ? Math.round((beatIdx / (script.beats.length - 1)) * 100) : 100;
      progressFill.style.width = `${pct}%`;

      const planned = artPlan[beatIdx];
      const useAnimePool = artStyle === "anime" || artStyle === "live2d";
      const activeCg = useAnimePool ? (planned?.cg ?? null) : null;
      const backdrop = useAnimePool
        ? (planned?.backdrop ?? backdrops[beat.artSlot] ?? backdrops[0])
        : (backdrops[beat.artSlot] ?? backdrops[0]);
      const styleChanged = artStyle !== lastPaintedArtStyle;
      const leavingCg = wasShowingCg && !activeCg;
      let bgChanged = false;
      let targetBgSrc: string | null = null;
      if (activeCg) {
        const nextCg = `${ART_BASE}${activeCg.file}`;
        if (bgImg.getAttribute("src") !== nextCg) {
          bgImg.src = nextCg;
          bgImg.alt = activeCg.titleZh;
          bgChanged = true;
        }
        if (bgAmbientImg.getAttribute("src") !== nextCg) {
          bgAmbientImg.src = nextCg;
        }
        bgAmbientImg.hidden = false;
        bgImg.classList.add("is-cg");
        pendingBgGateSrc = null;
      } else if (backdrop) {
        const resolvedFile = useAnimePool ? animeBackdropFor(backdrop.file) : backdrop.file;
        const nextBg = `${ART_BASE}${resolvedFile}`;
        targetBgSrc = nextBg;
        if (bgImg.getAttribute("src") !== nextBg) {
          bgImg.src = nextBg;
          bgImg.alt = backdrop.description;
          bgChanged = true;
        }
        bgAmbientImg.hidden = true;
        bgImg.classList.remove("is-cg");
      }
      wasShowingCg = Boolean(activeCg);
      lastPaintedArtStyle = artStyle;
      stageBgToken += 1;
      const myToken = stageBgToken;
      const bgDecoded = bgImg.complete && bgImg.naturalWidth > 0;
      // 独立维护待解码背景门控：离开 CG 或切换画风进入未加载背景时开启门控，
      // 并在连续切拍仍使用该未加载背景时持续保持门控，直到 load/error 或重新进入 CG 才解除。
      if (!activeCg && targetBgSrc) {
        if ((leavingCg || styleChanged) && bgChanged && !bgDecoded) {
          pendingBgGateSrc = targetBgSrc;
        } else if (pendingBgGateSrc !== null && (pendingBgGateSrc !== targetBgSrc || bgDecoded)) {
          pendingBgGateSrc = bgChanged && !bgDecoded ? targetBgSrc : null;
        }
      } else {
        pendingBgGateSrc = null;
      }
      const needsBgGate = !activeCg && pendingBgGateSrc !== null && pendingBgGateSrc === bgImg.getAttribute("src") && !bgDecoded;
      if (needsBgGate) {
        spriteImg.classList.add("is-instant-hide", "is-hidden");
        const gatedSrc = pendingBgGateSrc;
        const release = () => {
          bgImg.removeEventListener("load", release);
          bgImg.removeEventListener("error", release);
          if (clearBgGate === cleanup) clearBgGate = null;
          if (pendingBgGateSrc === gatedSrc) pendingBgGateSrc = null;
          if (myToken !== stageBgToken || !root.isConnected) return;
          syncSprite();
        };
        const cleanup = () => {
          bgImg.removeEventListener("load", release);
          bgImg.removeEventListener("error", release);
        };
        clearBgGate = cleanup;
        bgImg.addEventListener("load", release, { once: true });
        bgImg.addEventListener("error", release, { once: true });
      } else {
        syncSprite();
      }

      chapterPill.textContent = `第 ${depth + 1} 章 · ${info.section + 1}/${info.totalSections} 节 · ${pct}% ▾`;
      titleBanner.hidden = beatIdx > 0;
      nameplate.textContent = beat.speakerName ?? (beat.speaker === "dialogue" ? "对话" : "旁白");
      nameplate.dataset.kind = beat.speaker;
      commonPill.hidden = !beat.isCommon;
      counterEl.textContent = `${info.inSection}/${info.sectionLength}`;

      const skipTarget = skipReadTarget(script, beatIdx, hasReadChapterCommon(snapshot, book, depth));
      skipBtn.hidden = skipTarget === null;

      paintLine(beat);

      const isLast = beatIdx >= script.beats.length - 1;
      if (!isLast) showClimaxOverlay = false;
      const showClimax = isLast && showClimaxOverlay;
      prevBtn.disabled = beatIdx === 0;
      nextBtn.hidden = showClimax;
      nextBtn.textContent = isLast
        ? (scene.choices.length ? "做出抉择 ›" : "查看结局 ›")
        : info.isSectionEnd ? "下一节 ›" : "下一句 ›";
      if (jumpBtn) jumpBtn.hidden = isLast || skipTarget !== null;
      climaxOverlay.hidden = !showClimax;
      canvas.classList.toggle("is-climax", showClimax);

      markCommonIfFinished();
      saveBeatPos();
      if (moveFocus) enBox.focus({ preventScroll: true });
    }

    function goTo(index: number, moveFocus: boolean): void {
      beatIdx = Math.min(Math.max(0, index), Math.max(0, script.beats.length - 1));
      showClimaxOverlay = false;
      paintBeat(moveFocus);
    }

    function advance(): void {
      if (canvas.classList.contains("is-ui-hidden")) {
        setUiHidden(false);
        return;
      }
      if (beatIdx < script.beats.length - 1) {
        goTo(beatIdx + 1, false);
      } else if (!showClimaxOverlay) {
        showClimaxOverlay = true;
        paintBeat(false);
      }
    }

    function retreat(): void {
      if (beatIdx > 0) goTo(beatIdx - 1, false);
    }

    currentHandler = {
      advance,
      retreat,
      repaintLine: () => {
        // 切换画风或台词时复位朗读状态由 stopAuto/cancelSpeak 保证同步
      const beat = script.beats[beatIdx];
        if (beat) paintLine(beat);
      },
      syncSprite,
      openLog,
      openMenu,
      openLookup,
    };

    syncTranslation();
    paintBeat(focusDialogue);
  }

  async function changeChapter(expected: BookPath, update: (current: BookCampaign) => BookCampaign): Promise<void> {
    if (transitioning) return;
    const current = readBookCampaign();
    snapshot = current;
    const previewNext = sameBookPath(expected, bookPath(current, book)) ? update(current) : current;
    const targetDepth = bookPath(previewNext, book).length;
    if (!hasLoadedBookChapters(book, [targetDepth])) {
      transitioning = true;
      status.textContent = `正在加载第 ${targetDepth + 1} 章…`;
      try {
        await loadBookChapters(book, [targetDepth]);
      } catch {
        transitioning = false;
        status.textContent = "加载本章失败，请检查网络后重试。";
        return;
      }
      transitioning = false;
      status.textContent = "";
      if (events.signal.aborted || !stageSlot.isConnected) return;
    }
    // 加载完成后基于最新存档重算更新，避免覆盖等待期间的中译开关或已读标记变更
    const latest = readBookCampaign();
    snapshot = latest;
    const next = sameBookPath(expected, bookPath(latest, book)) ? update(latest) : latest;
    if (next !== latest) persist(next);
    renderChapter(true);
  }

  renderChapter(false);
  return root;
}

export function renderCampaign(ctx: Ctx, story: BookStory, param?: string): HTMLElement {
  const [view, query = ""] = (param ?? "").split("?", 2);
  const journal = view === "journal";
  const selectedWord = new URLSearchParams(query).get("word") ?? undefined;
  const book = activeBookId(ctx.state);
  return shell({
    title: journal ? "任务簿" : story.title[1],
    action: journal ? h("a", { class: "chip quiet", text: "返回主线", attrs: { href: "#/story" } }) : undefined,
    tab: "story",
    flush: !journal,
    localHref: journal ? "#/story/journal" : undefined,
    due: dueCount(ctx),
    body: journal ? renderCampaignJournal(ctx, story, selectedWord) : renderGalgame(ctx, book, story),
  });
}
