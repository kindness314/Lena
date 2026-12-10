import { h } from "../core/dom";
import type { Ctx } from "../app";
import { render as renderRoute } from "../router";
import { localDay } from "../core/random";
import { isVerifiedChatExample } from "../core/messages";
import type { Msg } from "../core/types";
import { dueCount } from "../core/review";
import { addMore, answerCurrent, answerTapAllowed } from "../core/session";
import { highlight } from "./parts";
import { shell, updateReviewBadge } from "./shell";
import "./chat.css";

function portrait(): HTMLImageElement {
  return h("img", { class: "chat-portrait", attrs: { src: `${import.meta.env.BASE_URL}art/story/lena-calm.png`, alt: "", draggable: "false" } });
}

function lenaRow(...children: (Node | string | null)[]): HTMLElement {
  return h("div", { class: "mrow lena" }, h("div", { class: "mini", attrs: { "aria-hidden": "true" } }, portrait()), h("div", { class: "bub" }, ...children));
}

function meRow(text: string): HTMLElement {
  return h("div", { class: "mrow me" },
    h("div", { class: "bub me" }, h("span", { class: "sr-only", text: "你：" }), text),
    h("div", { class: "mini chat-self", text: "你", attrs: { "aria-hidden": "true" } }),
  );
}

function noteRow(...parts: (Node | string)[]): HTMLElement {
  const row = lenaRow(h("span", { class: "sr-only", text: "Lena：" }), ...parts);
  row.classList.add("chat-note");
  return row;
}

function message(ctx: Ctx, msg: Msg, answered: boolean, storyExample?: string): HTMLElement {
  const panel = h("div", { class: "chat-meaning", attrs: { hidden: "" } },
    h("strong", { text: msg.w, attrs: { lang: "en" } }),
    msg.ph ? h("span", { class: "word-ph", text: `/${msg.ph}/` }) : null,
    answered ? h("span", { class: "chat-definition", text: msg.zh }) : null,
  );
  const showWord = (term: string) => msg.ph || answered ? h("button", {
    class: "chat-word-link",
    text: term,
    attrs: { type: "button", "aria-expanded": "false", "aria-label": `查看 ${msg.w} 的词卡`, lang: "en" },
    on: { click: (event) => {
      panel.hidden = !panel.hidden;
      (event.currentTarget as HTMLButtonElement).setAttribute("aria-expanded", String(!panel.hidden));
    } },
  }) : h("strong", { text: term, attrs: { lang: "en" } });
  const example = msg.en || storyExample || "";
  const parts = example ? highlight(ctx, example, msg.w) : [];
  const hasTarget = parts.some((part) => part instanceof HTMLElement);
  const inline = parts.map((part) => part instanceof HTMLElement ? showWord(part.textContent ?? msg.w) : part);
  return lenaRow(
    h("span", { class: "sr-only", text: "Lena：" }),
    h("div", { class: "chat-en", attrs: { lang: "en", tabindex: "-1" } },
      ...(example ? inline : ["What does ", showWord(msg.w), " mean?"]),
      msg.en ? h("p", { class: "chat-question" }, "What does ", hasTarget ? "it" : showWord(msg.w), " mean here?")
        : example ? h("p", { class: "chat-question", attrs: { lang: "zh-CN" } }, "剧情片段 · 回想词书里 ", showWord(msg.w), " 的释义。") : null,
    ),
    panel,
  );
}

function history(ctx: Ctx, msg: Msg, storyExample?: string): HTMLElement[] {
  const verified = !msg.en || isVerifiedChatExample(msg, ctx.sentences);
  const rows: HTMLElement[] = [message(ctx, msg, verified, storyExample)];
  if (msg.picked !== undefined) {
    rows.push(meRow(msg.opts[msg.picked] ?? ""));
    if (!verified) {
      rows.push(noteRow("这道旧题的例句词义未核对，原作答已保留。"));
      return rows;
    }
    const judgment = msg.picked === msg.correct
      ? `对，${msg.exampleZh ? "这里是" : "词书释义是"}「${msg.zh}」。`
      : `${msg.exampleZh ? "这句话里的意思" : "词书释义"}是「${msg.zh}」。`;
    rows.push(noteRow(judgment, ...(msg.exampleZh ? [h("p", { class: "chat-example-translation", text: msg.exampleZh })] : [])));
  }
  return rows;
}

export function renderChat(ctx: Ctx, storyExamples: ReadonlyMap<string, string>): HTMLElement {
  const st = ctx.state;
  const day = localDay(Date.now());
  if (st.chat.day !== day) ctx.regen(day);

  const msgs = st.chat.msgs;
  const idx = st.chat.idx;
  const flow = h("div", { class: "flow" });

  const msgsWrap = h("div", { class: "msgs", attrs: { role: "log", "aria-label": "与 Lena 的消息" } });
  msgsWrap.append(h("time", { class: "chat-date", text: "今天", attrs: { datetime: day } }));

  for (let i = 0; i < idx && i < msgs.length; i++) {
    for (const row of history(ctx, msgs[i], storyExamples.get(msgs[i].w))) msgsWrap.append(row);
  }
  let current = idx < msgs.length ? message(ctx, msgs[idx], false, storyExamples.get(msgs[idx].w)) : null;
  if (current) msgsWrap.append(current);
  flow.append(msgsWrap);

  const opts = h("div", { class: "opts chat-composer", attrs: { role: "group", "aria-label": "快捷回复" } });
  function refreshDay(): boolean {
    if (st.chat.day === localDay(Date.now())) return false;
    renderRoute();
    return true;
  }

  function revisitMisses(misses: readonly Msg[]): void {
    let cursor = 0;
    const show = () => {
      const original = misses[cursor];
      if (!original) {
        paintComposer(true);
        return;
      }
      const storyExample = storyExamples.get(original.w);
      const prompt = message(ctx, original, false, storyExample);
      const label = h("div", { class: "chat-reply-label", text: `再想一次 · ${cursor + 1} / ${misses.length}`, attrs: { tabindex: "-1" } });
      const choices = h("div", { class: "chat-replies" });
      msgsWrap.append(prompt);
      opts.replaceChildren(label, choices);
      original.opts.forEach((_, index) => {
        const pick = (index + cursor + 1) % original.opts.length;
        choices.append(h("button", { class: "choice", attrs: { type: "button" }, on: { click: () => {
          if (refreshDay() || !prompt.isConnected) return;
          prompt.remove();
          msgsWrap.append(...history(ctx, { ...original, picked: pick }, storyExample));
          cursor++;
          const next = h("button", { class: "chip", text: cursor < misses.length ? "下一个错词" : "返回聊天", attrs: { type: "button" }, on: { click: () => {
            if (!refreshDay()) show();
          } } });
          opts.replaceChildren(h("div", { class: "chat-end-actions" }, next));
          next.focus({ preventScroll: true });
          requestAnimationFrame(() => { flow.scrollTop = flow.scrollHeight; });
        } } }, h("span", { class: "choice-text", text: original.opts[pick] })));
      });
      prompt.querySelector<HTMLElement>(".chat-en")?.focus({ preventScroll: true });
      requestAnimationFrame(() => { flow.scrollTop = flow.scrollHeight; });
    };
    show();
  }

  function paintComposer(moveFocus: boolean): void {
    opts.replaceChildren();
    const msg = msgs[st.chat.idx];
    if (msg) {
      const label = h("div", { class: "chat-reply-label", text: `快捷回复 · ${st.chat.idx + 1} / ${msgs.length}` });
      const replies = h("div", { class: "chat-replies" });
      opts.append(label, replies);
      msg.opts.forEach((text, i) => replies.append(h("button", {
        class: "choice", attrs: { type: "button" }, on: { click: () => {
          if (refreshDay() || !answerTapAllowed() || !answerCurrent(ctx, i, msg.id)) return;
          current?.remove();
          msgsWrap.append(...history(ctx, msg, storyExamples.get(msg.w)));
          current = null;
          updateReviewBadge(dueCount(ctx));
          const actions = h("div", { class: "chat-end-actions" });
          const continueButton = h("button", {
            class: "chip", text: st.chat.idx < msgs.length ? "继续聊天" : "结束这组",
            attrs: { type: "button" }, on: { click: () => {
              if (refreshDay()) return;
              const next = msgs[st.chat.idx];
              current = next ? message(ctx, next, false, storyExamples.get(next.w)) : null;
              if (current) msgsWrap.append(current);
              paintComposer(true);
            } },
          });
          actions.append(continueButton);
          opts.replaceChildren(actions);
          continueButton.focus({ preventScroll: true });
          requestAnimationFrame(() => { flow.scrollTop = flow.scrollHeight; });
        } },
      }, h("span", { class: "choice-text", text }))));
      if (moveFocus) current?.querySelector<HTMLElement>(".chat-en")?.focus({ preventScroll: true });
    } else {
      const note = noteRow(msgs.length ? "这一组练完了。" : "这会儿没有待练的词。");
      note.tabIndex = -1;
      msgsWrap.append(note);
      const actions = h("div", { class: "chat-end-actions" });
      opts.append(actions);
      const misses = msgs.slice(0, st.chat.idx).filter(msg => msg.picked !== undefined && msg.picked !== msg.correct
        && (!msg.en || isVerifiedChatExample(msg, ctx.sentences)));
      if (misses.length) actions.append(h("button", {
        class: "chip", text: `再练 ${misses.length} 个错词`, attrs: { type: "button" }, on: { click: () => {
          if (refreshDay()) return;
          note.remove();
          revisitMisses(misses);
        } },
      }));
      if (msgs.length) actions.append(h("button", {
        text: "再练 5 个词", attrs: { type: "button" }, on: { click: () => {
          if (refreshDay() || !answerTapAllowed()) return;
          if (addMore(ctx) === 0) {
            actions.replaceChildren(h("div", { class: "muted end-note", text: "这组词已经练完了。" }),
              h("a", { class: "chip", text: "去玩一轮", attrs: { href: "#/game" } }));
            actions.querySelector("a")?.focus();
            return;
          }
          note.remove();
          const next = msgs[st.chat.idx]!;
          current = message(ctx, next, false, storyExamples.get(next.w));
          msgsWrap.append(current);
          paintComposer(true);
        } },
      }));
      actions.append(h("a", { class: "chip", text: "去小说", attrs: { href: "#/read" } }));
      const due = dueCount(ctx);
      if (due > 0) actions.append(h("a", {
        class: "chip review-link", text: `去复习 · ${due} 个到期`, attrs: { href: "#/review" },
      }));
      if (moveFocus) note.focus({ preventScroll: true });
    }
    requestAnimationFrame(() => { flow.scrollTop = flow.scrollHeight; });
  }
  paintComposer(false);

  const body = h("div", { class: "chat-body" }, flow, opts);

  const root = shell({
    title: "Lena",
    eyebrow: "词汇练习",
    avatar: portrait(),
    body,
    tab: "chat",
    flush: true,
    due: dueCount(ctx),
  });
  root.classList.add("chat-shell");
  return root;
}

