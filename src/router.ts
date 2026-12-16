export type View = (param?: string) => HTMLElement;

const routes = new Map<string, View>();

export function route(path: string, view: View): void {
  routes.set(path, view);
}

export function focusRouteHeading(root: ParentNode): void {
  root.querySelector<HTMLElement>(".appbar h1")?.focus({ preventScroll: true });
}

export function replacePendingView(pending: HTMLElement, next: HTMLElement): void {
  const restoreFocus = pending.contains(document.activeElement);
  pending.replaceWith(next);
  if (restoreFocus) focusRouteHeading(next);
}

export function render(): void {
  if (typeof speechSynthesis !== "undefined") speechSynthesis.cancel();
  window.dispatchEvent(new Event("route:before"));
  const raw = location.hash.replace(/^#\/?/, "");
  const qIdx = raw.indexOf("?");
  const pathPart = qIdx >= 0 ? raw.slice(0, qIdx) : raw;
  const queryPart = qIdx >= 0 ? raw.slice(qIdx) : "";
  const [head, ...rest] = pathPart.split("/");
  const name = head ?? "";
  const decodedRest = rest.length
    ? rest.map((seg) => {
        try { return decodeURIComponent(seg); } catch { return seg; }
      }).join("/")
    : "";
  const param = decodedRest ? `${decodedRest}${queryPart}` : undefined;
  const view = routes.get(name || "chat") ?? routes.get("chat");
  const app = document.getElementById("app");
  if (!app || !view) return;
  app.replaceChildren(view(param));
  app.scrollTop = 0;
  window.scrollTo(0, 0);
  focusRouteHeading(app);
}

export function start(): void {
  window.addEventListener("hashchange", render);
  render();
}
