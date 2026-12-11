import type { Ctx } from "../app";
import { h } from "../core/dom";
import { dueCount } from "../core/review";
import { advanceStory, currentStory, restartStory, storyText } from "../core/story-model";
import { CHAPTERS, ENDINGS, GLOSSARY, type GlossaryWord } from "../core/story-script";
import type { StoryProgress } from "../core/types";
import { shell } from "./shell";
import "./story.css";

const art = `${import.meta.env.BASE_URL}art/story/`;

function button(label: string, onClick: () => void, className = "vn-button"): HTMLButtonElement {
  return h("button", { class: className, text: label, attrs: { type: "button" }, on: { click: onClick } });
}

function renderLine(text: string, note: HTMLElement): (string | HTMLElement)[] {
  let selected: HTMLButtonElement | undefined;
  return storyText(text).map(({ text, word }) => {
    if (!word) return text;
    const term: GlossaryWord = word;
    const trigger = button(text, () => {
      const alreadyOpen = selected === trigger;
      selected?.setAttribute("aria-expanded", "false");
      selected = alreadyOpen ? undefined : trigger;
      note.hidden = alreadyOpen;
      if (alreadyOpen) return;
      trigger.setAttribute("aria-expanded", "true");
      const [definition, usage] = GLOSSARY[term];
      note.replaceChildren(h("strong", { text: term }), ` ${definition}`, h("p", { text: usage }));
    }, "vn-glossary-word");
    trigger.lang = "en";
    trigger.setAttribute("aria-controls", note.id);
    trigger.setAttribute("aria-expanded", "false");
    return trigger;
  });
}

function novel(ctx: Ctx): HTMLElement {
  const root = h("article", { class: "vn", attrs: { "aria-label": "雨夜来信" } });
  const stage = h("div", { class: "vn-scene-art", attrs: { "aria-hidden": "true" } });
  const backdrop = h("img", { class: "vn-bg", attrs: { alt: "", width: "2000", height: "1124" } });
  const sprite = h("img", { class: "vn-sprite", attrs: { alt: "", width: "510", height: "1000" } });
  stage.append(backdrop, sprite);
  const chapter = h("h2", { class: "vn-chapter" });
  const place = h("span", { class: "vn-place" });
  const sceneInfo = h("header", { class: "vn-scene-info" }, chapter, place);
  const content = h("section", { class: "vn-content", attrs: { "aria-labelledby": "vn-speaker" } });
  const footer = h("footer", { class: "vn-footer" }, h("a", {
    text: "素材署名", attrs: { href: `${art}CREDITS.md`, target: "_blank", rel: "noopener" },
  }));
  root.append(sceneInfo, stage, content, footer);

  function commit(progress: StoryProgress): void {
    if (ctx.state.story === progress) return;
    ctx.state.story = progress;
    ctx.save();
    render(true);
  }

  function render(focus: boolean): void {
    const progress = ctx.state.story;
    const { scene, line, expression, choices, ending } = currentStory(progress);
    const [speaker, text] = line;
    const backdropUrl = `${art}${scene.backdrop}.webp`;
    if (backdrop.getAttribute("src") !== backdropUrl) backdrop.src = backdropUrl;
    sprite.hidden = expression === null;
    if (expression) {
      const spriteUrl = `${art}lena-${expression}.webp`;
      if (sprite.getAttribute("src") !== spriteUrl) sprite.src = spriteUrl;
    }
    chapter.textContent = scene.chapter === CHAPTERS.length - 1
      ? CHAPTERS[scene.chapter]
      : `第${"一二三四"[scene.chapter]}章 · ${CHAPTERS[scene.chapter]}`;
    place.textContent = scene.chapter === CHAPTERS.length - 1 && expression === null ? "后来" : scene.location;

    const note = h("aside", { class: "vn-definition", attrs: { id: "vn-definition", hidden: "", "aria-live": "polite" } });
    const prose = h("p", {
      class: speaker === "信纸" ? "vn-prose vn-letter" : "vn-prose",
      attrs: { tabindex: "-1", ...(speaker === "信纸" ? { lang: "en" } : {}) },
    }, ...renderLine(text, note));
    const speakerLabel = h("h3", { class: "vn-speaker", text: speaker, attrs: { id: "vn-speaker" } });
    content.replaceChildren(speakerLabel, prose, note);

    if (choices) {
      const list = h("div", { class: "vn-decision-list", attrs: { role: "group", "aria-label": "决定接下来怎么做" } });
      choices.forEach(({ label }, index) => list.append(button(label, () => commit(advanceStory(progress, index)))));
      content.append(list);
    } else if (ending) {
      const discovered = h("ul", { class: "vn-endings", attrs: { "aria-label": "已读结局" } });
      for (const [id, title] of Object.entries(ENDINGS)) {
        if (progress.endings.some((item) => item === id)) discovered.append(h("li", { text: title }));
      }
      content.append(
        h("h3", { class: "vn-ending", text: `结局 · ${ENDINGS[ending]}` }),
        h("p", { class: "vn-collection", text: `已读结局 ${progress.endings.length} / ${Object.keys(ENDINGS).length}` }),
        discovered,
        button("从第一章重读", () => commit(restartStory(progress))),
      );
    } else {
      content.append(button("继续阅读", () => commit(advanceStory(progress)), "vn-button vn-next"));
    }
    if (focus) prose.focus({ preventScroll: true });
  }

  render(false);
  return root;
}

export function renderStory(ctx: Ctx): HTMLElement {
  return shell({
    title: "雨夜来信",
    action: h("a", { class: "chip vn-chat", text: "去聊天", attrs: { href: "#/chat" } }),
    body: novel(ctx),
    tab: "story",
    due: dueCount(ctx),
  });
}
