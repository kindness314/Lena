import { h } from "../core/dom";
import type { Ctx } from "../app";
import { coverage } from "../core/game";
import { progressStats } from "../core/progress";
import { localDay } from "../core/random";
import { dueCount, touchVisitDay } from "../core/review";
import type { Goal } from "../core/types";
import { activeBookId, BOOK_LABELS, DEFAULT_BOOK } from "../core/wordbooks";
import { shell } from "./shell";

let lastDeletedGoal: Goal | null = null;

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

function relativeNote(iso: string, now: number): string {
  const diff = +new Date(iso) - now;
  if (Number.isNaN(diff)) return "";
  const days = Math.ceil(diff / 86_400_000);
  if (days > 1) return `还有约 ${days} 天`;
  if (days === 1) return "就在明天";
  if (days === 0) return "就是今天";
  return `已过去 ${Math.abs(days)} 天`;
}

function renderFootprintCard(ctx: Ctx, now: number): HTMLElement {
  const visited = new Set<string>([
    ...(ctx.state.visitDays ?? []),
    ...Object.entries(ctx.state.tasks).filter(([, ok]) => ok).map(([d]) => d),
  ]);
  const today = localDay(now);
  const days: { day: string; label: string; visited: boolean; isToday: boolean }[] = [];
  for (let i = 29; i >= 0; i--) {
    const d = localDay(now - i * 86_400_000);
    days.push({
      day: d,
      label: String(Number(d.slice(8, 10))),
      visited: visited.has(d),
      isToday: d === today,
    });
  }
  const visitedCount = days.filter((d) => d.visited).length;
  return h(
    "section",
    { class: "card stack" },
    h("h2", { text: `近 30 天足迹 · 来过 ${visitedCount} 天` }),
    h("p", { class: "muted", text: "只记录来过的日子，不设断签归零。每一格都是你留下的脚印。" }),
    h(
      "div",
      { class: "footprint-grid", attrs: { role: "img", "aria-label": `最近 30 天内共有 ${visitedCount} 天留下学习足迹` } },
      ...days.map((d) =>
        h("span", {
          class: `footprint-cell${d.visited ? " visited" : ""}${d.isToday ? " today" : ""}`,
          text: d.label,
          attrs: { title: `${d.day}${d.visited ? " · 已来过" : ""}` },
        }),
      ),
    ),
  );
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
  const progressText =
    answered >= quota
      ? `今天已回 ${answered} 条，随时可以停`
      : `今天已回 ${answered} 条 · 轻松目标 ${quota} 条`;
  const marked = st.tasks[day] === true;
  const status = h("p", {
    class: "muted",
    text: marked ? `${progressText} · 今日已标记` : progressText,
    attrs: { role: "status" },
  });
  const footprintSlot = h("div", {}, renderFootprintCard(ctx, now));
  const mark = h("button", {
    class: marked ? "chip" : "chip quiet",
    text: marked ? "已标记今日" : "标记今日",
    attrs: { type: "button", "aria-pressed": String(marked) },
    on: {
      click: () => {
        const next = st.tasks[day] !== true;
        st.tasks[day] = next;
        if (next) touchVisitDay(st, now);
        ctx.save();
        mark.setAttribute("aria-pressed", String(next));
        mark.classList.toggle("quiet", !next);
        mark.textContent = next ? "已标记今日" : "标记今日";
        status.textContent = next ? `${progressText} · 今日已标记` : progressText;
        footprintSlot.replaceChildren(renderFootprintCard(ctx, now));
      },
    },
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
        h("span", {}, h("i", { class: "legend-dot learning", attrs: { "aria-hidden": "true" } }), `学习中 ${prog.learning}`),
        h("span", {}, h("i", { class: "legend-dot familiar", attrs: { "aria-hidden": "true" } }), `熟悉 ${prog.familiar}`),
        h("span", {}, h("i", { class: "legend-dot mastered", attrs: { "aria-hidden": "true" } }), `已掌握 ${prog.mastered}`),
      ),
      activeBook === DEFAULT_BOOK
        ? h("p", {
            class: "muted",
            text: `当前词书：六级（共 ${cov.total} 词 · 剧情池 ${cov.story.learned}/${cov.story.total} · 小游戏 ${cov.game.learned}/${cov.game.total}）`,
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
    footprintSlot,
  );

  const undoBanner = h("div", { class: "row", attrs: { role: "status" } });
  if (lastDeletedGoal) {
    const restoreGoal = lastDeletedGoal;
    undoBanner.append(
      h("span", { class: "muted tiny", text: `已删除「${restoreGoal.name}」` }),
      h("button", {
        class: "chip quiet",
        text: "撤销删除",
        attrs: { type: "button" },
        on: {
          click: () => {
            st.goals.push(restoreGoal);
            lastDeletedGoal = null;
            ctx.save();
            rerender(ctx);
          },
        },
      }),
    );
    body.append(undoBanner);
  }

  const goals = st.goals.slice().sort((a, b) => +new Date(a.date) - +new Date(b.date));
  for (const g of goals) {
    body.append(
      h(
        "section",
        { class: "card goal-card" },
        h(
          "div",
          {},
          h("div", { class: "goal-name", text: g.name }),
          h("div", { class: "muted", text: `${when(g.date)} · ${relativeNote(g.date, now)}` }),
        ),
        h(
          "div",
          { class: "goal-side" },
          h("button", {
            class: "danger-quiet",
            text: "删除",
            attrs: { type: "button", "aria-label": `删除目标 ${g.name}` },
            on: {
              click: () => {
                lastDeletedGoal = g;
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

  const name = h("input", { attrs: { type: "text", placeholder: "例如：四六级笔试、雅思口语", "aria-label": "目标名称" } });
  const date = h("input", { attrs: { type: "datetime-local", "aria-label": "目标日期和时间" } });
  const addNote = h("div", { class: "muted", attrs: { role: "status" } });
  const defaultFutureIso = () => {
    const d = new Date(now + 90 * 86_400_000);
    d.setHours(9, 0, 0, 0);
    return d.toISOString();
  };

  body.append(
    h(
      "section",
      { class: "card stack" },
      h("h2", { text: "加一个提醒日期" }),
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
              lastDeletedGoal = null;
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
          text: `定 90 天后（${BOOK_LABELS[activeBook]}）`,
          attrs: { type: "button" },
          on: {
            click: () => {
              const targetDate = defaultFutureIso();
              const label = `${BOOK_LABELS[activeBook]}目标日`;
              if (st.goals.some((g) => g.name === label)) {
                addNote.textContent = `「${label}」已经在上面了。`;
                return;
              }
              lastDeletedGoal = null;
              st.goals.push({ id: `plan-${now}`, name: label, date: targetDate });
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
  const scrollY = window.scrollY;
  const app = document.getElementById("app");
  if (!app) return;
  app.replaceChildren(renderGoals(ctx));
  window.scrollTo(0, scrollY);
}
