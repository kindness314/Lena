import type { Ctx } from "../app";
import { h } from "../core/dom";
import { isTouched } from "../core/progress";
import { dueCount } from "../core/review";
import { activeBookId } from "../core/wordbooks";
import { shell, updateReviewBadge } from "./shell";

export function renderWordbooks(ctx: Ctx): HTMLElement {
  const status = h("p", { class: "muted", attrs: { role: "status" } });
  const learnedTotal = Object.values(ctx.state.words).filter(isTouched).length;
  const options = h("div", { class: "card source-card", attrs: { role: "radiogroup", "aria-label": "当前词书" } });
  let switchSeq = 0;

  function paintOptions(): void {
    const active = activeBookId(ctx.state);
    options.replaceChildren(
      ...ctx.books.map(({ id, label, count }) => {
        const checked = id === active;
        const bookLearned = checked
          ? ctx.words.filter((w) => Object.hasOwn(ctx.state.words, w.w) && isTouched(ctx.state.words[w.w])).length
          : null;
        return h(
          "label",
          { class: "switch-row source-row", attrs: { style: "min-height: 48px; align-items: center" } },
          h("input", {
            attrs: { type: "radio", name: "active-wordbook", value: id, ...(checked ? { checked: "" } : {}) },
            on: {
              change: () => {
                const token = ++switchSeq;
                void (async () => {
                  if (ctx.ensureBook) {
                    status.textContent = `正在加载${label}词书…`;
                    try {
                      await ctx.ensureBook(id);
                    } catch {
                      if (token !== switchSeq || !options.isConnected) return;
                      status.textContent = `暂时无法加载${label}词书，请检查网络或先到设置下载离线包。`;
                      paintOptions();
                      return;
                    }
                  }
                  if (token !== switchSeq || !options.isConnected) return;
                  ctx.selectBook(id);
                  const due = dueCount(ctx);
                  updateReviewBadge(due);
                  const hit = ctx.words.filter((w) => Object.hasOwn(ctx.state.words, w.w) && isTouched(ctx.state.words[w.w])).length;
                  status.textContent = `已切换到${label}（共 ${count.toLocaleString("zh-CN")} 词，共享记录已学 ${hit} 词${due > 0 ? `，当前 ${due} 词到期` : ""}）。`;
                  paintOptions();
                })();
              },
            },
          }),
          h(
            "span",
            { attrs: { style: "flex: 1" } },
            h("strong", { text: label }),
            bookLearned !== null
              ? h("small", { class: "muted", text: `当前已学 ${bookLearned} / ${count.toLocaleString("zh-CN")} 词（${Math.round((bookLearned / Math.max(1, count)) * 100)}%）` })
              : h("small", { class: "muted", text: `共 ${count.toLocaleString("zh-CN")} 词` }),
          ),
          h("small", { class: "muted", text: `${count.toLocaleString("zh-CN")} 词` }),
        );
      }),
    );
  }
  paintOptions();
  const body = h(
    "div",
    { class: "stack" },
    options,
    h(
      "div",
      { class: "row" },
      h("a", { class: "chip", text: "去聊天", attrs: { href: "#/chat" } }),
      h("a", { class: "chip quiet", text: "去剧情", attrs: { href: "#/story" } }),
      h("a", { class: "chip quiet", text: "去复习", attrs: { href: "#/review" } }),
    ),
    h("p", { class: "muted", text: `全站累计已接触 ${learnedTotal} 个英文词。各词书共享已学记录，换回当天用过的词书会接着上次的聊天进度。` }),
    h(
      "p",
      { class: "muted" },
      "考试分类采用 ECDICT 社区词典的标签。",
      h("a", {
        class: "plain",
        text: "来源与选词说明",
        attrs: { href: `${import.meta.env.BASE_URL}data/wordbooks-sources.md`, target: "_blank", rel: "noreferrer" },
      }),
    ),
    status,
  );
  return shell({ title: "词书", body, tab: "me", localHref: "#/books", due: dueCount(ctx) });
}
