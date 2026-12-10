import { h } from "../core/dom";

export function avatarMark(): HTMLElement {
  const svg = `<svg viewBox="0 0 40 40" role="img" aria-label="Lena">
    <circle cx="20" cy="20" r="18" fill="currentColor" opacity=".13"/>
    <path d="M20 6 L22.8 16.6 L33 18.2 L24.9 24.6 L27.5 34.5 L20 28.6 L12.5 34.5 L15.1 24.6 L7 18.2 L17.2 16.6 Z" fill="currentColor" opacity=".9"/>
    <circle cx="27.5" cy="11" r="2.2" fill="currentColor" opacity=".55"/>
  </svg>`;
  const mark = h("div", { class: "avatar-mark" });
  mark.innerHTML = svg;
  return mark;
}
