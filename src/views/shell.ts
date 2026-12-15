import { CROSS_TAB_STALE_EVENT, isCrossTabStale } from "../core/cross-tab";
import { h } from "../core/dom";
import { getLocalNavigation, getSection, sections, type Section } from "../core/navigation";
import { hasBlockedStateLoad, hasUnsavedState, STATE_SAVE_STATUS } from "../core/storage";
import { avatarMark } from "./art";
import { backIcon, navIcon } from "./icons";
import "./shell.css";

export type Tab = Section;

const navigationGroups: readonly { label: string; items: readonly Section[] }[] = [
  { label: "学习", items: ["chat", "review", "game"] },
  { label: "阅读", items: ["story", "read"] },
  { label: "个人", items: ["me"] },
];

function syncSaveWarning(notice: HTMLElement): void {
  const stale = isCrossTabStale();
  const blocked = hasBlockedStateLoad();
  const unsaved = hasUnsavedState();
  notice.hidden = !stale && !blocked && !unsaved;
  if (notice.hidden) return;
  if (stale) {
    notice.replaceChildren(
      "学习数据已在其他标签页或窗口更新，当前页面已暂停写入以防覆盖。",
      h("button", {
        class: "chip quiet",
        text: "刷新页面",
        attrs: { type: "button" },
        on: { click: () => location.reload() },
      }),
    );
    return;
  }
  notice.replaceChildren(
    blocked
      ? "无法读取原有的学习存档，已暂停自动保存以保留原有数据。可到设置从有效备份恢复。"
      : "本机存储暂时无法写入。新进度只保留在当前页面，关闭前可到设置导出备份。",
    h("a", { text: "去设置", attrs: { href: "#/settings" } }),
  );
}

if (typeof window !== "undefined") {
  const syncAll = (): void => {
    document.querySelectorAll<HTMLElement>(".save-warning[data-global-warning]").forEach(syncSaveWarning);
  };
  window.addEventListener(STATE_SAVE_STATUS, syncAll);
  window.addEventListener(CROSS_TAB_STALE_EVENT, syncAll);
}

function reviewBadge(link: HTMLAnchorElement, due: number): void {
  const badge = link.querySelector(".nav-due");
  link.setAttribute("aria-label", due > 0 ? `复习（${due} 个到期）` : "复习");
  if (due <= 0) { badge?.remove(); return; }
  const text = due > 99 ? "99+" : String(due);
  if (badge) badge.textContent = text;
  else link.append(h("span", { class: "nav-due", text, attrs: { "aria-hidden": "true" } }));
}

export function updateReviewBadge(due: number): void {
  document.querySelectorAll<HTMLAnchorElement>(".shell-links [data-review]").forEach((link) => reviewBadge(link, due));
}

function primaryLinks(section: Section, due: number): HTMLElement {
  const nav = h("nav", { class: "shell-links", attrs: { "aria-label": "全局导航" } });
  for (const group of navigationGroups) {
    const list = h("div", { class: "shell-group", attrs: { role: "group", "aria-label": group.label } },
      h("p", { class: "shell-group-label", text: group.label, attrs: { "aria-hidden": "true" } }));
    for (const item of group.items) {
      const { id, label, href } = sections.find(section => section.id === item)!;
      const link = h("a", {
        attrs: { href, ...(section === id ? { "aria-current": "page" } : {}) },
      }, navIcon(id), h("span", { text: label }));
      if (id === "review") {
        link.setAttribute("data-review", "");
        reviewBadge(link, due);
      }
      list.append(link);
    }
    nav.append(list);
  }
  return nav;
}

function brand(): HTMLElement {
  return h("a", { class: "shell-brand", attrs: { href: "#/chat", "aria-label": "Lena 聊天" } },
    h("span", { class: "shell-brand-mark", attrs: { "aria-hidden": "true" } }, avatarMark()),
    h("span", { text: "Lena" }),
  );
}

export function shell(opts: {
  title: string;
  eyebrow?: string;
  avatar?: string | HTMLElement;
  back?: string;
  action?: HTMLElement;
  body: HTMLElement;
  tab?: Tab;
  localHref?: string;
  flush?: boolean;
  due?: number;
  onOpenDrawer?: () => void;
}): HTMLElement {
  const section = opts.tab ?? getSection(location.hash);
  const due = opts.due ?? 0;
  const drawer = h("dialog", { class: "shell-drawer", attrs: { id: "workspace-navigation", "aria-label": "板块导航" } });
  const close = h("button", {
    class: "shell-control", attrs: { type: "button", "aria-label": "关闭侧栏", autofocus: "" },
    on: { click: () => drawer.close() },
  }, navIcon("close"));
  drawer.append(h("div", { class: "shell-drawer-heading" }, brand(), close), primaryLinks(section, due));
  let pointerStartedOnBackdrop = false;
  const menu = h("button", {
    class: "shell-control shell-menu",
    attrs: { type: "button", "aria-label": "打开侧栏", "aria-haspopup": "dialog", "aria-controls": drawer.id, "aria-expanded": "false" },
    on: { click: () => {
      opts.onOpenDrawer?.();
      menu.focus();
      pointerStartedOnBackdrop = false;
      drawer.showModal();
      menu.setAttribute("aria-expanded", "true");
    } },
  }, navIcon("menu"));
  const isBackdrop = (event: MouseEvent): boolean => {
    const { left, right, top, bottom } = drawer.getBoundingClientRect();
    return event.target === drawer && (
      event.clientX < left || event.clientX >= right || event.clientY < top || event.clientY >= bottom
    );
  };
  drawer.addEventListener("pointerdown", (event) => {
    pointerStartedOnBackdrop = isBackdrop(event);
  });
  drawer.addEventListener("close", () => menu.setAttribute("aria-expanded", "false"));
  drawer.addEventListener("click", (event) => {
    if (event.target instanceof Element && event.target.closest("a")) drawer.close();
    else if (pointerStartedOnBackdrop && isBackdrop(event)) drawer.close();
    pointerStartedOnBackdrop = false;
  });

  const back = opts.back ? h("a", {
    class: "shell-control shell-back", attrs: { href: opts.back, "aria-label": "返回" },
  }, backIcon()) : null;
  const avatar = opts.avatar ? h("div", { class: "avatar", attrs: { "aria-hidden": "true" } },
    typeof opts.avatar === "string" ? avatarMark() : opts.avatar,
  ) : null;
  const heading = h("div", { class: "title-wrap" },
    h("h1", { text: opts.title, attrs: { tabindex: "-1" } }), opts.eyebrow ? h("div", { class: "shell-subtitle", text: opts.eyebrow }) : null,
  );
  const action = opts.action ? h("div", { class: "shell-action" }, opts.action) : null;
  const header = h("header", { class: "appbar" }, back, avatar, heading, action, menu);
  const warning = h("div", { class: "save-warning", attrs: { role: "alert", "data-global-warning": "1" } });
  syncSaveWarning(warning);
  const wrap = h("main", { class: opts.flush ? "flush" : "page" }, opts.body);
  const root = h("div", { class: opts.flush ? "flush-root" : "app-root" }, header, warning, wrap);
  const destinations = getLocalNavigation(section, opts.localHref ?? location.hash);
  if (destinations.length) {
    root.append(h("nav", { class: "tabbar section-tabs", attrs: { "aria-label": `${sections.find((item) => item.id === section)?.label ?? "当前板块"}切换` } },
      ...destinations.map(({ href, label, active }) => h("a", {
        text: label,
        attrs: { href, ...(active ? { "aria-current": "page" } : {}) },
      })),
    ));
  }
  const sidebar = h("aside", { class: "shell-rail" }, brand(), primaryLinks(section, due));
  return h("div", { class: `workspace workspace-${section}` }, sidebar, root, drawer);
}
