import { h } from "../core/dom";
import type { Ctx } from "../app";
import { coverage } from "../core/game";
import { progressStats } from "../core/progress";
import { localDay } from "../core/random";
import { dueCount } from "../core/review";
import { activeBookId, BOOK_LABELS, DEFAULT_BOOK } from "../core/wordbooks";
import { shell } from "./shell";

function when(iso: string): string {
  const d = new Date(iso);
  if (Number.isNaN(+d)) return iso;
  return d.toLocaleString("zh-CN", {
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
    hour: "2-digit",
    minute: "2-digit",
    hour12: false,
  });
}

export function renderGoals(ctx: Ctx): HTMLElement {
  const st = ctx.state;
  const now = Date.now();
  const day = localDay(now);
  if (st.chat.day !== day) ctx.regen(day);
  const quota = st.settings.quota;
  let answered = st.chat.idx;
  const activeBook = activeBookId(st);
  for (const [book, saved] of Object.entries(st.bookChats ?? {})) {
    if (book !== activeBook && saved?.chat.day === day) answered += saved.chat.idx;
  }
  const progress = `今天已回 ${answered} 条 · 日目标 ${quota} 条${answered >= quota ? " · 已达目标" : ""}`;
  const marked = st.tasks[day] === true;
  const status = h("p", { class: "muted", text: marked ? `${progress} · 今日已标记` : progress });
  const mark = h("button", {
    class: marked ? "chip" : "chip quiet",
    text: "标记今日",
    attrs: { type: "button", "aria-pressed": String(marked) },
    on: { click: () => {
      const next = st.tasks[day] !== true;
      st.tasks[day] = next;
      ctx.save();
      mark.setAttribute("aria-pressed", String(next));
      mark.classList.toggle("quiet", !next);
      status.textContent = next ? `${progress} · 今日已标记` : progress;
    } },
  });
  const due = dueCount(ctx, now);

  const body = h("div", { class: "page goals-page" });
  body.append(
    h(
      "section",
      { class: "card stack today-card" },
      h("h2", { text: "今日聊天进度" }),
      h(
        "div",
        { class: "meter", attrs: { "aria-hidden": "true" } },
        h("div", { class: "meter-fill", attrs: { style: `width:${Math.min(100, Math.round((answered / quota) * 100))}%` } }),
      ),
      status,
      h(
        "div",
        { class: "row" },
        mark,
        h("a", {
          class: "chip quiet",
          text: due > 0 ? `复习 · ${due} 个到期` : "去复习",
          attrs: { href: "#/review" },
        }),
      ),
    ),
  );

  const cov = coverage(ctx.words, st.words);
  const prog = progressStats(ctx.words, st.words, now);
  const pct = (n: number): number => Math.round((n / Math.max(1, cov.total)) * 100);
  body.append(
    h(
      "section",
      { class: "card stack" },
      h("h2", { text: `学过 ${cov.learned} / ${cov.total} 个词` }),
      h(
        "div",
        {
          class: "meter stages",
          attrs: { role: "img", "aria-label": `学习中 ${prog.learning} 个，熟悉 ${prog.familiar} 个，已掌握 ${prog.mastered} 个` },
        },
        h("div", { class: "meter-fill learning", attrs: { style: `width:${pct(prog.learning)}%` } }),
        h("div", { class: "meter-fill familiar", attrs: { style: `width:${pct(prog.familiar)}%` } }),
        h("div", { class: "meter-fill mastered", attrs: { style: `width:${pct(prog.mastered)}%` } }),
      ),
      h(
        "div",
        { class: "progress-legend muted" },
        h("span", { text: `学习中 ${prog.learning}` }),
        h("span", { text: `熟悉 ${prog.familiar}` }),
        h("span", { text: `已掌握 ${prog.mastered}` }),
      ),
      activeBook === DEFAULT_BOOK
        ? h("p", {
            class: "muted",
            text: `剧情池 ${cov.story.total}（学过 ${cov.story.learned}）· 小游戏 ${cov.game.total}（学过 ${cov.game.learned}）`,
          })
        : h("p", {
            class: "muted",
            text: `当前词书：${BOOK_LABELS[activeBook]}（共 ${cov.total} 词）`,
          }),
      h("p", {
        class: "muted",
        text: `答对 ${prog.correct} / 答错 ${prog.wrong}${
          prog.accuracy === null ? "" : ` · 正确率 ${Math.round(prog.accuracy * 100)}%`
        } · 现在到期 ${prog.due} 个`,
      }),
    ),
  );

  const goals = st.goals.slice().sort((a, b) => +new Date(a.date) - +new Date(b.date));
  body.append(h("div", { class: "section-title" }, h("h3", { text: "重要的日子" }), h("span", { class: "muted", text: `${goals.length} 个` })));
  if (goals.length === 0) {
    body.append(h("p", { class: "card muted", text: "还没有日子。可以在下面加一个。" }));
  }
  for (const g of goals) {
    body.append(
      h(
        "section",
        { class: "card goal-card" },
        h(
          "div",
          {},
          h("div", { class: "goal-name", text: g.name }),
          h("time", { class: "muted", text: when(g.date), attrs: { datetime: g.date } }),
        ),
        h(
          "div",
          { class: "goal-side" },
          h("button", {
            class: "plain tiny danger-quiet",
            text: "删除",
            attrs: { type: "button", "aria-label": `删除 ${g.name}` },
            on: {
              click: () => {
                st.goals = st.goals.filter((x) => x.id !== g.id);
                ctx.save();
                rerender(ctx);
              },
            },
          }),
        ),
      ),
    );
  }

  const name = h("input", { attrs: { type: "text", placeholder: "考试名称", "aria-label": "考试名称" } });
  const date = h("input", { attrs: { type: "datetime-local", "aria-label": "考试时间" } });
  const addNote = h("div", { class: "muted", attrs: { role: "status" } });
  body.append(
    h(
      "section",
      { class: "card stack" },
      h("h3", { text: "加一个日子" }),
      h("p", { class: "muted", text: "将日期留在这里，方便之后查看。" }),
      h("div", { class: "form-grid" }, name, date),
      h(
        "div",
        { class: "row" },
        h("button", {
          class: "chip",
          text: "添加",
          attrs: { type: "button" },
          on: {
            click: () => {
              if (!name.value.trim() || !date.value) {
                addNote.textContent = "名称和日期都填一下。";
                return;
              }
              st.goals.push({
                id: `g${now}`,
                name: name.value.trim(),
                date: new Date(date.value).toISOString(),
              });
              ctx.save();
              rerender(ctx);
            },
          },
        }),
        h("button", {
          class: "chip quiet",
          text: "用六级笔试日期",
          attrs: { type: "button" },
          on: {
            click: () => {
              const date = "2026-12-12T15:00:00+08:00";
              if (st.goals.some((g) => g.name === "六级笔试" && +new Date(g.date) === +new Date(date))) {
                addNote.textContent = "「六级笔试」已经在上面了。";
                return;
              }
              st.goals.push({ id: `cet6-${now}`, name: "六级笔试", date });
              ctx.save();
              rerender(ctx);
            },
          },
        }),
      ),
      addNote,
    ),
    h("p", { class: "muted center tiny", text: "目标不是打卡，是给未来的自己留一张便签。" }),
  );

  return shell({ title: "学习进度", body, tab: "me", localHref: "#/goals", due });
}

function rerender(ctx: Ctx): void {
  const app = document.getElementById("app");
  if (app) app.replaceChildren(renderGoals(ctx));
}
