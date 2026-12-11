import type { Ctx } from "../app";
import { h } from "../core/dom";
import { dueCount } from "../core/review";
import { activeBookId } from "../core/wordbooks";
import { shell, updateReviewBadge } from "./shell";

export function renderWordbooks(ctx: Ctx): HTMLElement {
  const active = activeBookId(ctx.state);
  const status = h("p", { class: "muted", attrs: { role: "status" } });
  const options = h(
    "div",
    { class: "card source-card", attrs: { role: "radiogroup", "aria-label": "当前词书" } },
    ...ctx.books.map(({ id, label, count }) => h(
      "label",
      { class: "switch-row source-row", attrs: { style: "min-height: 44px; align-items: center" } },
      h("input", {
        attrs: { type: "radio", name: "active-wordbook", value: id, ...(id === active ? { checked: "" } : {}) },
        on: { change: () => {
          ctx.selectBook(id);
          const due = dueCount(ctx);
          updateReviewBadge(due);
          status.textContent = `已切换到${label}，共 ${count.toLocaleString("zh-CN")} 词${due > 0 ? `，当前 ${due} 个词到期` : ""}。`;
        } },
      }),
      h("strong", { text: label, attrs: { style: "flex: 1" } }),
      h("small", { class: "muted", text: `${count.toLocaleString("zh-CN")} 词` }),
    )),
  );
  const body = h(
    "div",
    { class: "stack" },
    options,
    h("div", { class: "row" },
      h("a", { class: "chip", text: "去聊天", attrs: { href: "#/chat" } }),
      h("a", { class: "chip quiet", text: "去剧情", attrs: { href: "#/story" } }),
    ),
    h("p", { class: "muted", text: "各词书共享已学记录。换回当天用过的词书会接着上次的聊天进度。" }),
    h("p", { class: "muted" },
      "考试分类采用 ECDICT 社区词典的标签。",
      h("a", { class: "plain", text: "来源与选词说明", attrs: { href: `${import.meta.env.BASE_URL}data/wordbooks-sources.md` } }),
    ),
    status,
  );
  return shell({ title: "词书", body, tab: "me", localHref: "#/books", due: dueCount(ctx) });
}
