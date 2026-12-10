import type { Section } from "../core/navigation";

export type NavIcon = Section | "menu" | "close" | "voice";

const ICONS: Record<NavIcon, string> = {
  chat: `<path d="M5 6.5A3.5 3.5 0 0 1 8.5 3h7A3.5 3.5 0 0 1 19 6.5v5a3.5 3.5 0 0 1-3.5 3.5H10l-3.8 3v-3.4A3.5 3.5 0 0 1 5 11.5Z"/><path d="M9 9.5h6M9 12h3.5"/>`,
  story: `<path d="M4 5.5c3-1.2 5.4-.7 8 1.2 2.6-1.9 5-2.4 8-1.2v12c-3-1.1-5.4-.6-8 1.2-2.6-1.8-5-2.3-8-1.2Z"/><path d="M12 6.7V18"/><path d="m18.5 3 .7 1.7 1.8.7-1.8.7-.7 1.7-.7-1.7-1.8-.7 1.8-.7Z"/>`,
  read: `<path d="M6 3.5h9.5A2.5 2.5 0 0 1 18 6v14.5H8.5A2.5 2.5 0 0 1 6 18Z"/><path d="M6 18a2.5 2.5 0 0 1 2.5-2.5H18"/><path d="M10 7.5h4.5"/>`,
  feed: `<path d="M5 4.5h12.5A1.5 1.5 0 0 1 19 6v13.5H6.5A1.5 1.5 0 0 1 5 18Z"/><path d="M8.5 8h7m-7 4h7m-7 4h4"/>`,
  game: `<rect x="3.5" y="7" width="7" height="7" rx="1.6"/><rect x="13.5" y="7" width="7" height="7" rx="1.6"/><rect x="8.5" y="14.5" width="7" height="6" rx="1.6"/>`,
  review: `<path d="M20 8.5A8.5 8.5 0 1 0 20 15"/><path d="M20 3.5v5h-5"/><path d="M9 12.5 11 14l4-4.5"/>`,
  goals: `<circle cx="12" cy="12" r="8.5"/><path d="M12 7.5V12l3 2"/><path d="m18.5 3 .7 1.7 1.8.7-1.8.7-.7 1.7-.7-1.7-1.8-.7 1.8-.7Z"/>`,
  books: `<rect x="4" y="5" width="5" height="14" rx="1.3"/><rect x="9" y="5" width="5" height="14" rx="1.2"/><path d="m15 6 3.8-1 3.2 13-3.8 1zM6.5 8v2M11.5 8v2"/>`,
  settings: `<path d="M4 7h16M4 12h16M4 17h16"/><circle cx="8" cy="7" r="1.7" fill="var(--panel)"/><circle cx="15" cy="12" r="1.7" fill="var(--panel)"/><circle cx="10" cy="17" r="1.7" fill="var(--panel)"/>`,
  menu: `<rect x="3.5" y="5" width="17" height="14" rx="2"/><path d="M9 5v14M6 9h.5M6 12h.5"/>`,
  close: `<path d="m6 6 12 12M18 6 6 18"/>`,
  voice: `<rect x="9" y="3.5" width="6" height="11" rx="3"/><path d="M6 11.5a6 6 0 0 0 12 0M12 17.5v3m-3 0h6"/>`,
};

export function navIcon(name: NavIcon): HTMLElement {
  const span = document.createElement("span");
  span.className = "nav-icon";
  span.setAttribute("aria-hidden", "true");
  span.innerHTML = `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round">${ICONS[name]}</svg>`;
  return span;
}

export function backIcon(): HTMLElement {
  const span = document.createElement("span");
  span.className = "back-icon";
  span.setAttribute("aria-hidden", "true");
  span.innerHTML = `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="m14.5 5-7 7 7 7"/><path d="M8 12h11"/></svg>`;
  return span;
}
