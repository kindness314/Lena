import type { Ctx } from "../app";
import { isCrossTabStale } from "../core/cross-tab";
import { h } from "../core/dom";
import { dueCount } from "../core/review";
import { advanceStory, currentStory, restartStory, storyText } from "../core/story-model";
import { CHAPTERS, ENDINGS, GLOSSARY, type GlossaryWord } from "../core/story-script";
import type { StoryProgress } from "../core/types";
import { shell } from "./shell";
import { openWordModal } from "./word-modal";
import {
  animeBackdropFor,
  galArtStyleShortLabel,
  nextGalArtStyle,
  type GalArtStyle,
} from "../core/story-art";
import { STORAGE_KEYS } from "../core/storage-keys";
import type { WebLive2dProController } from "../core/live2d-stage";
import { getLoadedLive2dModule, loadLive2dModule } from "../core/live2d-lazy";
import "./story.css";

const art = `${import.meta.env.BASE_URL}art/story/`;
const ART_STYLE_KEY = STORAGE_KEYS.galArtStyle;

const ANIME_EPILOGUE_BG: Readonly<Record<string, string>> = {
  archive: animeBackdropFor("shopfront.webp"),
  return: "bg_home_kitchen_warm.webp",
  exchange: animeBackdropFor("rainy-street.webp"),
};

const ANIME_LENA_SPRITES = {
  calm: "anime_sprites/lena_winter_neutral.webp",
  smile: "anime_sprites/lena_winter_smile.webp",
  down: "anime_sprites/lena_winter_sad.webp",
  think: "anime_sprites/lena_winter_think.webp",
} as const;

function readLettersArtStyle(): GalArtStyle {
  try {
    const raw = localStorage.getItem(ART_STYLE_KEY);
    if (raw === "classic" || raw === "live2d" || raw === "anime") return raw;
    return "anime";
  } catch {
    return "anime";
  }
}

function writeLettersArtStyle(style: GalArtStyle): void {
  if (isCrossTabStale()) return;
  try {
    localStorage.setItem(ART_STYLE_KEY, style);
  } catch {
    /* ignore */
  }
}

function cancelSpeech(): void {
  if (typeof speechSynthesis !== "undefined") speechSynthesis.cancel();
}

function stripGlossaryBrackets(text: string): string {
  return text.replace(/\[([A-Za-z]+)\]/g, "$1");
}

function button(label: string, onClick: () => void, className = "vn-button"): HTMLButtonElement {
  return h("button", { class: className, text: label, attrs: { type: "button" }, on: { click: onClick } });
}

function renderLine(ctx: Ctx, text: string, note: HTMLElement): (string | HTMLElement)[] {
  let selected: HTMLButtonElement | undefined;
  return storyText(text).map(({ text: chunk, word }) => {
    if (!word) return chunk;
    const term: GlossaryWord = word;
    const trigger = button(chunk, () => {
      const alreadyOpen = selected === trigger;
      selected?.setAttribute("aria-expanded", "false");
      selected = alreadyOpen ? undefined : trigger;
      if (alreadyOpen) {
        note.replaceChildren();
        note.hidden = true;
        return;
      }
      trigger.setAttribute("aria-expanded", "true");
      const [definition, usage] = GLOSSARY[term];
      note.hidden = false;
      note.replaceChildren(
        h("strong", { text: term, attrs: { lang: "en" } }),
        ` ${definition}`,
        h("p", { text: usage }),
        h("button", {
          class: "chip quiet",
          text: "查看详表与加词",
          attrs: { type: "button" },
          on: { click: () => openWordModal(ctx, { word: term, contextEn: stripGlossaryBrackets(text), opener: trigger }) },
        }),
      );
    }, "vn-glossary-word");
    trigger.lang = "en";
    trigger.setAttribute("aria-controls", note.id);
    trigger.setAttribute("aria-expanded", "false");
    return trigger;
  });
}

function novel(ctx: Ctx): HTMLElement {
  const root = h("article", { class: "vn", attrs: { "aria-label": "雨夜来信" } });
  let artStyle: GalArtStyle = readLettersArtStyle();
  const stage = h("div", { class: "vn-scene-art", attrs: { "aria-hidden": "true" } });
  const backdrop = h("img", { class: "vn-bg", attrs: { alt: "", width: "2000", height: "1124" } });
  const sprite = h("img", { class: "vn-sprite", attrs: { alt: "" } });
  stage.append(backdrop, sprite);
  let lettersLive2d: WebLive2dProController | null = null;
  let live2dLoading: Promise<WebLive2dProController | null> | null = null;
  let disposed = false;
  let autoPlay = false;
  let autoTimer: number | undefined;
  let mouthTimer: number | undefined;
  const historyLog: Array<{ speaker: string; text: string }> = [];
  const stopAuto = () => {
    autoPlay = false;
    if (autoTimer !== undefined) {
      window.clearTimeout(autoTimer);
      autoTimer = undefined;
    }
    autoBtn.textContent = "自动";
    autoBtn.setAttribute("aria-pressed", "false");
  };
  const stopMouthPulse = () => {
    if (mouthTimer !== undefined) {
      window.clearTimeout(mouthTimer);
      mouthTimer = undefined;
    }
  };
  const ensureLettersLive2d = (): Promise<WebLive2dProController | null> => {
    if (lettersLive2d) return Promise.resolve(lettersLive2d);
    if (disposed) return Promise.resolve(null);
    live2dLoading ??= loadLive2dModule()
      .then((mod) => {
        if (disposed) return null;
        const ctrl = new mod.WebLive2dProController(backdrop);
        backdrop.after(ctrl.weatherCanvas);
        sprite.after(ctrl.meshCanvas, ctrl.cubismFrame);
        lettersLive2d = ctrl;
        return ctrl;
      })
      .catch(() => null)
      .finally(() => {
        live2dLoading = null;
      });
    return live2dLoading;
  };
  root.addEventListener("pointermove", (e) => {
    if (artStyle !== "live2d" || !lettersLive2d) return;
    const rect = stage.getBoundingClientRect();
    if (rect.width <= 0 || rect.height <= 0) return;
    lettersLive2d.setPointer(((e.clientX - rect.left) / rect.width) * 2 - 1, ((e.clientY - rect.top) / rect.height) * 2 - 1);
  });
  root.addEventListener("pointerdown", () => {
    if (artStyle === "live2d" && lettersLive2d) lettersLive2d.triggerTap();
  });
  const chapter = h("h2", { class: "vn-chapter" });
  const place = h("span", { class: "vn-place" });
  const styleBtn = h("button", {
    class: "chip quiet vn-style-btn",
    text: galArtStyleShortLabel(artStyle),
    attrs: {
      type: "button",
      "aria-pressed": String(artStyle !== "classic"),
      "aria-label": "切换漫画式、二次元与 Live2D Pro 画风",
    },
    on: {
      click: () => {
        artStyle = nextGalArtStyle(artStyle);
        writeLettersArtStyle(artStyle);
        styleBtn.textContent = galArtStyleShortLabel(artStyle);
        styleBtn.setAttribute("aria-pressed", String(artStyle !== "classic"));
        render(false);
      },
    },
  });
  const autoBtn = h("button", {
    class: "chip quiet vn-style-btn",
    text: "自动",
    attrs: { type: "button", "aria-pressed": "false" },
    on: {
      click: () => {
        if (autoPlay) {
          stopAuto();
        } else {
          autoPlay = true;
          autoBtn.textContent = "停止自动";
          autoBtn.setAttribute("aria-pressed", "true");
          if (nextAction) {
            autoTimer = window.setTimeout(() => {
              if (!disposed && autoPlay && nextAction) nextAction();
            }, 2600);
          } else {
            stopAuto();
          }
        }
      },
    },
  });
  const logDlg = h("dialog", { class: "sheet", attrs: { "aria-label": "对话回看记录" } }) as HTMLDialogElement;
  const logBody = h("div", { class: "stack" });
  logDlg.append(
    h("div", { class: "row", attrs: { style: "justify-content:space-between;align-items:center" } },
      h("h3", { text: "对话记录", attrs: { style: "margin:0" } }),
      button("关闭", () => logDlg.close(), "chip quiet"),
    ),
    logBody,
  );
  const logBtn = h("button", {
    class: "chip quiet vn-style-btn",
    text: "回看",
    attrs: { type: "button" },
    on: {
      click: () => {
        stopAuto();
        logBody.replaceChildren(
          ...(historyLog.length
            ? historyLog.slice(-40).map((entry) =>
                h("div", { class: "vn-log-row" },
                  h("strong", { text: `${entry.speaker}：` }),
                  h("span", { text: entry.text }),
                ),
              )
            : [h("p", { class: "muted", text: "还没有阅读记录。" })]),
        );
        if (typeof logDlg.showModal === "function") logDlg.showModal();
        else logDlg.setAttribute("open", "");
      },
    },
  });
  const moreMenu = h("details", { class: "vn-more-menu" },
    h("summary", { class: "chip quiet vn-style-btn", text: "⋯", attrs: { "aria-label": "更多与素材署名" } }),
    h("div", { class: "vn-more-popover" },
      h("a", { text: "素材署名", attrs: { href: `${art}CREDITS.md`, target: "_blank", rel: "noreferrer" } }),
    ),
  );
  const sceneMeta = h("div", { class: "vn-scene-meta" }, place, styleBtn, autoBtn, logBtn, moreMenu);
  const sceneInfo = h("header", { class: "vn-scene-info" }, chapter, sceneMeta);
  const content = h("section", { class: "vn-content", attrs: { "aria-labelledby": "vn-speaker" } });
  const note = h("aside", { class: "vn-definition", attrs: { id: "vn-definition", hidden: "", "aria-live": "polite" } });
  root.append(sceneInfo, stage, content, logDlg);

  // 移动端点击画面区域任意处直接推进下一句（有抉择或结局时除外）
  stage.addEventListener("click", () => {
    if (nextAction) {
      stopAuto();
      nextAction();
    }
  });

  const ac = new AbortController();
  window.addEventListener("route:before", () => {
    disposed = true;
    stopAuto();
    stopMouthPulse();
    cancelSpeech();
    if (logDlg.open) logDlg.close();
    lettersLive2d?.destroy();
    lettersLive2d = null;
    ac.abort();
  }, { once: true });
  let nextAction: (() => void) | null = null;
  let prevAction: (() => void) | null = null;

  window.addEventListener("keydown", (e) => {
    if (e.ctrlKey || e.metaKey || e.altKey || document.querySelector("dialog[open]")) return;
    const tag = (e.target as HTMLElement | null)?.tagName;
    if (tag === "INPUT" || tag === "TEXTAREA" || tag === "BUTTON" || tag === "A") return;
    if ((e.key === "ArrowRight" || e.key === " ") && nextAction) { e.preventDefault(); nextAction(); }
    else if (e.key === "ArrowLeft" && prevAction) { e.preventDefault(); prevAction(); }
  }, { signal: ac.signal });

  function commit(progress: StoryProgress): void {
    if (ctx.state.story === progress) return;
    cancelSpeech();
    ctx.state.story = progress;
    ctx.save();
    render(true);
  }

  function render(focus: boolean): void {
    const progress = ctx.state.story;
    const { scene, line, expression, choices, lockedChoices, ending } = currentStory(progress);
    const [speaker, text] = line;
    const plainText = stripGlossaryBrackets(text);
    const lastLog = historyLog[historyLog.length - 1];
    if (!lastLog || lastLog.speaker !== speaker || lastLog.text !== plainText) {
      historyLog.push({ speaker, text: plainText });
      if (historyLog.length > 120) historyLog.shift();
    }
    const isEpilogueLater = scene.chapter === CHAPTERS.length - 1 && expression === null;
    const isAnime = artStyle !== "classic";
    const isLive2d = artStyle === "live2d";
    stage.dataset.style = artStyle;
    const bgFile = isAnime
      ? (isEpilogueLater
          ? (ANIME_EPILOGUE_BG[scene.ending ?? progress.scene] ?? (scene.backdrop === "day" ? "bg_letters_entry_day.webp" : "bg_letters_entry_night.webp"))
          : (scene.backdrop === "day" ? "bg_letters_entry_day.webp" : "bg_letters_entry_night.webp"))
      : `${scene.backdrop}.webp`;
    const backdropUrl = `${art}${bgFile}`;
    if (backdrop.getAttribute("src") !== backdropUrl) backdrop.src = backdropUrl;
    sprite.classList.toggle("is-anime", isAnime);
    const classicExpr = expression === "think" ? "calm" : expression;
    const spriteUrl = expression
      ? `${art}${isAnime ? ANIME_LENA_SPRITES[expression] : `lena-${classicExpr}.webp`}`
      : null;
    sprite.hidden = expression === null || isLive2d;
    if (spriteUrl && sprite.getAttribute("src") !== spriteUrl) {
      sprite.src = spriteUrl;
    }
    stopMouthPulse();
    if (isLive2d) {
      if (lettersLive2d) {
        const mod = getLoadedLive2dModule();
        const isLenaLine = speaker === "Lena" && expression !== null;
        lettersLive2d.updateState({
          enabled: true,
          spriteSrc: spriteUrl,
          mood: expression === "smile" ? "smile" : expression === "down" ? "sad" : expression === "think" ? "think" : "neutral",
          speaking: isLenaLine,
          weather: mod ? mod.classifyWebSceneWeather(bgFile) : "none",
          useCubismForCurrent: Boolean(expression !== null && lettersLive2d.hasLoadedCubismModel()),
        });
        if (isLenaLine) {
          const pulseMs = Math.min(3200, Math.max(900, plainText.length * 65));
          mouthTimer = window.setTimeout(() => {
            if (!disposed) lettersLive2d?.updateState({ speaking: false });
          }, pulseMs);
        }
      } else {
        void ensureLettersLive2d().then((ctrl) => {
          if (ctrl && !disposed && artStyle === "live2d") render(false);
        });
      }
    } else {
      lettersLive2d?.updateState({
        enabled: false,
        spriteSrc: null,
        mood: "neutral",
        speaking: false,
        weather: "none",
        useCubismForCurrent: false,
      });
    }
    chapter.textContent = scene.chapter === CHAPTERS.length - 1
      ? CHAPTERS[scene.chapter]
      : `第${"一二三四"[scene.chapter]}章 · ${CHAPTERS[scene.chapter]}`;
    place.textContent = isEpilogueLater ? "后来" : scene.location;

    note.hidden = true;
    note.replaceChildren();
    const canSpeak = ctx.state.settings.sound && typeof speechSynthesis !== "undefined";
    const speakLetterBtn = speaker === "信纸" && canSpeak
      ? button("朗读英文信件", () => {
          const u = new SpeechSynthesisUtterance(stripGlossaryBrackets(text));
          u.lang = "en-US";
          u.onstart = () => lettersLive2d?.updateState({ speaking: true });
          u.onend = () => lettersLive2d?.updateState({ speaking: false });
          u.onerror = () => lettersLive2d?.updateState({ speaking: false });
          speechSynthesis.cancel();
          speechSynthesis.speak(u);
        }, "chip quiet")
      : null;

    const prose = h("p", {
      class: speaker === "信纸" ? "vn-prose vn-letter" : "vn-prose",
      attrs: { tabindex: "-1", ...(speaker === "信纸" ? { lang: "en" } : {}) },
    }, ...renderLine(ctx, text, note));
    // 点击正文非词条区域可直接推进下一句，提升手机单手阅读体验
    prose.addEventListener("click", (ev) => {
      const target = ev.target as HTMLElement | null;
      if (target?.closest("button, a")) return;
      if (nextAction) {
        stopAuto();
        nextAction();
      }
    });
    const speakerLabel = h("div", { class: "row" },
      h("h3", { class: "vn-speaker", text: speaker, attrs: { id: "vn-speaker" } }),
      speakLetterBtn,
    );
    // 生词释义紧跟正文下方、位于操作按钮之上，点击生词后立即映入眼帘
    content.replaceChildren(speakerLabel, prose, note);

    nextAction = null;
    prevAction = progress.page > 0 ? () => { stopAuto(); commit({ ...progress, page: progress.page - 1 }); } : null;

    if (choices) {
      stopAuto();
      const list = h("div", { class: "vn-decision-list", attrs: { role: "group", "aria-label": "决定接下来怎么做" } });
      choices.forEach(({ label }, index) => list.append(button(label, () => commit(advanceStory(progress, index)))));
      lockedChoices?.forEach(({ label }) => {
        const lockedBtn = h("button", {
          class: "vn-button vn-locked-choice",
          attrs: { type: "button", disabled: "", "aria-disabled": "true" },
        },
          h("span", { text: label }),
          h("small", { class: "vn-lock-hint", text: "未解锁 · 需先在前两章做出坦诚选择" }),
        );
        list.append(lockedBtn);
      });
      content.append(list);
      if (prevAction) content.append(button("回看上一句", prevAction, "chip quiet"));
    } else if (ending) {
      stopAuto();
      const discovered = h("ul", { class: "vn-endings", attrs: { "aria-label": "已读结局" } });
      for (const [id, title] of Object.entries(ENDINGS)) {
        const seen = progress.endings.some((item) => item === id);
        discovered.append(h("li", { text: seen ? title : "???（未解锁结局）" }));
      }
      const actions = h("div", { class: "row" });
      if (prevAction) actions.append(button("回看上一句", prevAction, "chip quiet"));
      actions.append(button("从第一章重读", () => commit(restartStory(progress))));
      content.append(
        h("h3", { class: "vn-ending", text: `结局 · ${ENDINGS[ending]}` }),
        h("p", { class: "vn-collection", text: `已读结局 ${progress.endings.length} / ${Object.keys(ENDINGS).length}` }),
        discovered,
        actions,
      );
    } else {
      nextAction = () => commit(advanceStory(progress));
      const row = h("div", { class: "row" });
      if (prevAction) row.append(button("上一句", prevAction, "chip quiet"));
      row.append(button("继续阅读", () => { stopAuto(); nextAction?.(); }, "vn-button vn-next"));
      content.append(row);
      if (autoPlay) {
        if (autoTimer !== undefined) window.clearTimeout(autoTimer);
        const delayMs = Math.min(5500, Math.max(2200, plainText.length * 75));
        autoTimer = window.setTimeout(() => {
          if (!disposed && autoPlay && nextAction) nextAction();
        }, delayMs);
      }
    }
    if (focus) prose.focus({ preventScroll: true });
  }

  render(false);
  return root;
}

export function renderStory(ctx: Ctx): HTMLElement {
  return shell({
    title: "雨夜来信",
    body: novel(ctx),
    tab: "story",
    due: dueCount(ctx),
  });
}
