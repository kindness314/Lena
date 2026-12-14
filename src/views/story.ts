import type { Ctx } from "../app";
import { h } from "../core/dom";
import { dueCount } from "../core/review";
import { advanceStory, currentStory, restartStory, storyText } from "../core/story-model";
import { CHAPTERS, ENDINGS, GLOSSARY, type GlossaryWord } from "../core/story-script";
import type { StoryProgress } from "../core/types";
import { shell } from "./shell";
import { openWordModal } from "./word-modal";
import "./story.css";

const art = `${import.meta.env.BASE_URL}art/story/`;
const ART_STYLE_KEY = "lena.gal.artStyle";
type LettersArtStyle = "anime" | "classic";

const ANIME_EPILOGUE_BG: Readonly<Record<string, string>> = {
  archive: "shopfront.webp",
  return: "bg_home_kitchen_warm.webp",
  exchange: "rainy-street.webp",
};

const ANIME_LENA_SPRITES = {
  calm: "anime_sprites/lena_winter_neutral.webp",
  smile: "anime_sprites/lena_winter_smile.webp",
  down: "anime_sprites/lena_winter_sad.webp",
} as const;

function readLettersArtStyle(): LettersArtStyle {
  try {
    return localStorage.getItem(ART_STYLE_KEY) === "classic" ? "classic" : "anime";
  } catch {
    return "anime";
  }
}

function writeLettersArtStyle(style: LettersArtStyle): void {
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
  let artStyle: LettersArtStyle = readLettersArtStyle();
  const stage = h("div", { class: "vn-scene-art", attrs: { "aria-hidden": "true" } });
  const backdrop = h("img", { class: "vn-bg", attrs: { alt: "", width: "2000", height: "1124" } });
  const sprite = h("img", { class: "vn-sprite", attrs: { alt: "" } });
  stage.append(backdrop, sprite);
  const chapter = h("h2", { class: "vn-chapter" });
  const place = h("span", { class: "vn-place" });
  const styleBtn = h("button", {
    class: "chip quiet vn-style-btn",
    text: artStyle === "anime" ? "二次元" : "漫画式",
    attrs: {
      type: "button",
      "aria-pressed": String(artStyle === "anime"),
      "aria-label": "切换精致二次元与经典漫画式画风",
    },
    on: {
      click: () => {
        artStyle = artStyle === "anime" ? "classic" : "anime";
        writeLettersArtStyle(artStyle);
        styleBtn.textContent = artStyle === "anime" ? "二次元" : "漫画式";
        styleBtn.setAttribute("aria-pressed", String(artStyle === "anime"));
        render(false);
      },
    },
  });
  const sceneMeta = h("div", { class: "vn-scene-meta" }, place, styleBtn);
  const sceneInfo = h("header", { class: "vn-scene-info" }, chapter, sceneMeta);
  const content = h("section", { class: "vn-content", attrs: { "aria-labelledby": "vn-speaker" } });
  const note = h("aside", { class: "vn-definition", attrs: { id: "vn-definition", hidden: "", "aria-live": "polite" } });
  const footer = h("footer", { class: "vn-footer" }, h("a", {
    text: "素材署名", attrs: { href: `${art}CREDITS.md`, target: "_blank", rel: "noreferrer" },
  }));
  root.append(sceneInfo, stage, content, note, footer);

  const ac = new AbortController();
  window.addEventListener("route:before", () => {
    cancelSpeech();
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
    const { scene, line, expression, choices, ending } = currentStory(progress);
    const [speaker, text] = line;
    const isEpilogueLater = scene.chapter === CHAPTERS.length - 1 && expression === null;
    const isAnime = artStyle === "anime";
    stage.dataset.style = artStyle;
    const bgFile = isAnime
      ? (isEpilogueLater
          ? (ANIME_EPILOGUE_BG[scene.ending ?? progress.scene] ?? (scene.backdrop === "day" ? "bg_letters_entry_day.webp" : "bg_letters_entry_night.webp"))
          : (scene.backdrop === "day" ? "bg_letters_entry_day.webp" : "bg_letters_entry_night.webp"))
      : `${scene.backdrop}.webp`;
    const backdropUrl = `${art}${bgFile}`;
    if (backdrop.getAttribute("src") !== backdropUrl) backdrop.src = backdropUrl;
    sprite.classList.toggle("is-anime", isAnime);
    sprite.hidden = expression === null;
    if (expression) {
      const spriteFile = isAnime ? ANIME_LENA_SPRITES[expression] : `lena-${expression}.webp`;
      const spriteUrl = `${art}${spriteFile}`;
      if (sprite.getAttribute("src") !== spriteUrl) sprite.src = spriteUrl;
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
          speechSynthesis.cancel();
          speechSynthesis.speak(u);
        }, "chip quiet")
      : null;

    const prose = h("p", {
      class: speaker === "信纸" ? "vn-prose vn-letter" : "vn-prose",
      attrs: { tabindex: "-1", ...(speaker === "信纸" ? { lang: "en" } : {}) },
    }, ...renderLine(ctx, text, note));
    const speakerLabel = h("div", { class: "row" },
      h("h3", { class: "vn-speaker", text: speaker, attrs: { id: "vn-speaker" } }),
      speakLetterBtn,
    );
    content.replaceChildren(speakerLabel, prose);

    nextAction = null;
    prevAction = progress.page > 0 ? () => commit({ ...progress, page: progress.page - 1 }) : null;

    if (choices) {
      const list = h("div", { class: "vn-decision-list", attrs: { role: "group", "aria-label": "决定接下来怎么做" } });
      choices.forEach(({ label }, index) => list.append(button(label, () => commit(advanceStory(progress, index)))));
      content.append(list);
      if (prevAction) content.append(button("回看上一句", prevAction, "chip quiet"));
    } else if (ending) {
      const discovered = h("ul", { class: "vn-endings", attrs: { "aria-label": "已读结局" } });
      for (const [id, title] of Object.entries(ENDINGS)) {
        if (progress.endings.some((item) => item === id)) discovered.append(h("li", { text: title }));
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
      row.append(button("继续阅读", nextAction, "vn-button vn-next"));
      content.append(row);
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
