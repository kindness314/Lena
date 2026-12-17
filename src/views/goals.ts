import { h } from "../core/dom";
import type { Ctx } from "../app";
import { computeLearningReport, type DueForecastDay, type RetentionBucket } from "../core/analytics";
import { coverage } from "../core/game";
import { progressStats } from "../core/progress";
import { localDay } from "../core/random";
import { dueCount, todayStudyProgress, touchVisitDay } from "../core/review";
import { enqueueWord, removeInbox } from "../core/session";
import { resolveWordEntry } from "../core/word-resolver";
import type { Goal } from "../core/types";
import { activeBookId, BOOK_LABELS, DEFAULT_BOOK } from "../core/wordbooks";
import { shell } from "./shell";

let lastDeletedGoal: Goal | null = null;
let goalIdSeq = 0;
function nextGoalId(): string {
  return `g${Date.now()}_${++goalIdSeq}`;
}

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

const SVG_NS = "http://www.w3.org/2000/svg";

function svgEl<K extends keyof SVGElementTagNameMap>(
  tag: K,
  attrs: Record<string, string | number>,
  text?: string,
): SVGElementTagNameMap[K] {
  const el = document.createElementNS(SVG_NS, tag);
  for (const [k, v] of Object.entries(attrs)) el.setAttribute(k, String(v));
  if (text !== undefined) el.textContent = text;
  return el;
}

function renderRetentionSvg(buckets: readonly RetentionBucket[], target: number): SVGSVGElement {
  const w = 320;
  const hPx = 128;
  const padL = 28;
  const padR = 10;
  const padT = 16;
  const padB = 24;
  const chartW = w - padL - padR;
  const chartH = hPx - padT - padB;
  const svg = svgEl("svg", {
    viewBox: `0 0 ${w} ${hPx}`,
    class: "report-svg",
    role: "img",
    "aria-label": "按复习间隔统计的记忆保持率柱状图",
  });

  // 90% 目标保持率参考虚线
  const targetY = padT + chartH * (1 - target);
  svg.append(
    svgEl("line", {
      x1: padL,
      y1: targetY.toFixed(1),
      x2: w - padR,
      y2: targetY.toFixed(1),
      class: "report-target-line",
    }),
    svgEl("text", { x: 2, y: (targetY + 3).toFixed(1), class: "report-axis" }, `${Math.round(target * 100)}%`),
    svgEl("line", { x1: padL, y1: padT + chartH, x2: w - padR, y2: padT + chartH, class: "report-baseline" }),
  );

  const slotW = chartW / Math.max(1, buckets.length);
  const barW = Math.min(34, slotW * 0.56);
  buckets.forEach((b, idx) => {
    const cx = padL + slotW * idx + slotW / 2;
    const rate = b.rate ?? 0;
    const barH = b.total > 0 ? Math.max(4, chartH * rate) : 2;
    const y = padT + chartH - barH;
    svg.append(
      svgEl("rect", {
        x: (cx - barW / 2).toFixed(1),
        y: y.toFixed(1),
        width: barW.toFixed(1),
        height: barH.toFixed(1),
        rx: 4,
        class: b.total > 0 ? "report-bar" : "report-bar empty",
      }),
      svgEl(
        "text",
        { x: cx.toFixed(1), y: Math.max(11, y - 4).toFixed(1), "text-anchor": "middle", class: "report-val" },
        b.rate === null ? "—" : `${Math.round(b.rate * 100)}%`,
      ),
      svgEl(
        "text",
        { x: cx.toFixed(1), y: hPx - 7, "text-anchor": "middle", class: "report-axis" },
        b.label,
      ),
    );
  });
  return svg;
}

function renderForecastSvg(days: readonly DueForecastDay[]): SVGSVGElement {
  const w = 320;
  const hPx = 98;
  const padL = 8;
  const padR = 8;
  const padT = 16;
  const padB = 22;
  const chartW = w - padL - padR;
  const chartH = hPx - padT - padB;
  const maxCount = Math.max(1, ...days.map((d) => d.count));
  const svg = svgEl("svg", {
    viewBox: `0 0 ${w} ${hPx}`,
    class: "report-svg",
    role: "img",
    "aria-label": "未来 14 天到期复习量预测柱状图",
  });
  svg.append(svgEl("line", { x1: padL, y1: padT + chartH, x2: w - padR, y2: padT + chartH, class: "report-baseline" }));

  const slotW = chartW / Math.max(1, days.length);
  const barW = Math.max(8, slotW * 0.62);
  days.forEach((d, idx) => {
    const cx = padL + slotW * idx + slotW / 2;
    const barH = d.count > 0 ? Math.max(4, (d.count / maxCount) * chartH) : 2;
    const y = padT + chartH - barH;
    svg.append(
      svgEl("rect", {
        x: (cx - barW / 2).toFixed(1),
        y: y.toFixed(1),
        width: barW.toFixed(1),
        height: barH.toFixed(1),
        rx: 3,
        class: d.count > 0 ? (idx === 0 ? "report-bar today" : "report-bar") : "report-bar empty",
      }),
    );
    if (d.count > 0 && (idx === 0 || idx === 1 || d.count === maxCount || idx % 3 === 0)) {
      svg.append(
        svgEl("text", { x: cx.toFixed(1), y: Math.max(11, y - 3).toFixed(1), "text-anchor": "middle", class: "report-val" }, String(d.count)),
      );
    }
    if (idx === 0 || idx === 1 || idx === 6 || idx === 13) {
      svg.append(
        svgEl("text", { x: cx.toFixed(1), y: hPx - 6, "text-anchor": "middle", class: "report-axis" }, d.label),
      );
    }
  });
  return svg;
}

function renderReportCard(ctx: Ctx, now: number): HTMLElement {
  const report = computeLearningReport(ctx.words, ctx.state.words, ctx.state.log, now);
  const forecastTotal = report.forecast14Days.reduce((sum, d) => sum + d.count, 0);
  const retentionLine =
    report.overallRetention === null
      ? `已记录 ${report.totalReviews} 次作答；随着间隔复习展开，这里会自动绘出真实记忆保持曲线（目标参考 90%）。`
      : `真实复习保持率 ${Math.round(report.overallRetention * 100)}%（${report.retentionSamples} 次间隔复查 · 目标参考 ${Math.round(report.targetRetention * 100)}%）`;

  const card = h(
    "section",
    { class: "card stack report-card" },
    h("h2", { text: "学习效果报告" }),
    h("p", { class: "muted", text: retentionLine }),
    h("div", { class: "report-block" }, h("div", { class: "report-label", text: "间隔保持率（本地实时统计）" }), renderRetentionSvg(report.retentionBuckets, report.targetRetention)),
    h(
      "div",
      { class: "report-block" },
      h("div", { class: "report-label", text: `未来 14 天到期量预测（共 ${forecastTotal} 词）` }),
      renderForecastSvg(report.forecast14Days),
    ),
  );

  if (report.leeches.length > 0) {
    card.append(
      h(
        "div",
        { class: "report-block stack" },
        h("div", { class: "report-label", text: `易忘词聚焦（${report.leeches.length} 个词需要多见几次）` }),
        h(
          "ul",
          { class: "report-leech-list" },
          ...report.leeches.slice(0, 8).map((item) =>
            h(
              "li",
              { class: "report-leech-item" },
              h("span", {}, h("strong", { text: item.w, attrs: { lang: "en" } }), h("span", { class: "muted", text: ` · ${item.zh}` })),
              h("span", { class: "muted tiny", text: `对 ${item.seen} / 错 ${item.wrong}` }),
            ),
          ),
        ),
        h("div", { class: "row" }, h("a", { class: "chip quiet", text: "去错词攻坚", attrs: { href: "#/review" } })),
      ),
    );
  }
  return card;
}

function renderFootprintCard(ctx: Ctx, now: number): HTMLElement {
  const visited = new Set<string>([
    ...(ctx.state.visitDays ?? []),
    ...Object.entries(ctx.state.tasks).filter(([, ok]) => ok).map(([d]) => d),
    ...(ctx.state.log ?? []).map((entry) => localDay(entry[1])),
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
  const activeBook = activeBookId(st);
  const studyToday = todayStudyProgress(st, now);
  const answered = studyToday.total;
  const breakdown =
    studyToday.other > 0
      ? `（聊天 ${studyToday.chat} · 复习/游戏 ${studyToday.other}）`
      : "";
  const progressText =
    answered >= quota
      ? `今天已学 ${answered} 词${breakdown}，随时可以停`
      : `今天已学 ${answered} 词${breakdown} · 轻松目标 ${quota} 词`;
  const marked = st.tasks[day] === true || answered > 0;
  const status = h("p", {
    class: "muted",
    text: marked ? `${progressText} · 今日已留下足迹` : progressText,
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
        status.textContent = next ? `${progressText} · 今日已留下足迹` : progressText;
        footprintSlot.replaceChildren(renderFootprintCard(ctx, now));
      },
    },
  });
  const due = dueCount(ctx, now);

  const inboxSlot = h("div");
  const renderInboxCard = () => {
    const items = st.inbox ?? [];
    if (items.length === 0) {
      inboxSlot.replaceChildren();
      return;
    }
    const listEl = h(
      "ul",
      { class: "report-leech-list" },
      ...items.slice(-20).reverse().map((item) => {
        const resolved = resolveWordEntry(item.w, ctx.words, ctx.lookup);
        const row = h(
          "li",
          { class: "report-leech-item" },
          h(
            "span",
            {},
            h("strong", { text: item.w, attrs: { lang: "en" } }),
            resolved?.zh ? h("span", { class: "muted", text: ` · ${resolved.zh.slice(0, 28)}` }) : null,
          ),
          h(
            "span",
            { class: "row" },
            resolved
              ? h("button", {
                  class: "chip quiet",
                  text: "去聊",
                  attrs: { type: "button" },
                  on: {
                    click: () => {
                      enqueueWord(ctx, resolved, true, { source: item.source, ctxEn: item.ctxEn, ctxZh: item.ctxZh });
                      location.hash = "#/chat";
                    },
                  },
                })
              : null,
            h("button", {
              class: "chip quiet",
              text: "移除",
              attrs: { type: "button" },
              on: {
                click: () => {
                  removeInbox(ctx, item.w);
                  renderInboxCard();
                },
              },
            }),
          ),
        );
        return row;
      }),
    );
    inboxSlot.replaceChildren(
      h(
        "section",
        { class: "card stack" },
        h("h2", { text: `我的生词本 · ${items.length} 词` }),
        h("p", { class: "muted tiny", text: "阅读、查词或游戏收集的生词会跨天保留，优先进入每日新词，学过后自动移出。" }),
        listEl,
      ),
    );
  };
  renderInboxCard();

  const body = h("div", { class: "page goals-page" });
  body.append(
    h(
      "section",
      { class: "card stack today-card" },
      h("h2", { text: "今日学习进度" }),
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
    inboxSlot,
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
    renderReportCard(ctx, now),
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

  const name = h("input", { attrs: { type: "text", maxlength: "80", placeholder: "例如：四六级笔试、雅思口语", "aria-label": "目标名称" } });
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
              const cleanName = name.value.trim().slice(0, 80);
              if (!cleanName || !date.value) {
                addNote.textContent = "名称和日期都填一下。";
                return;
              }
              if (st.goals.length >= 200) {
                addNote.textContent = "目标已达 200 个上限，请先删除旧目标。";
                return;
              }
              const parsed = new Date(date.value);
              if (Number.isNaN(parsed.getTime())) {
                addNote.textContent = "日期格式无效，请重新选择。";
                return;
              }
              lastDeletedGoal = null;
              st.goals.push({
                id: nextGoalId(),
                name: cleanName,
                date: parsed.toISOString(),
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
              if (st.goals.length >= 200) {
                addNote.textContent = "目标已达 200 个上限，请先删除旧目标。";
                return;
              }
              const targetDate = defaultFutureIso();
              const label = `${BOOK_LABELS[activeBook]}目标日`;
              if (st.goals.some((g) => g.name === label)) {
                addNote.textContent = `「${label}」已经在上面了。`;
                return;
              }
              lastDeletedGoal = null;
              st.goals.push({ id: nextGoalId(), name: label, date: targetDate });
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
