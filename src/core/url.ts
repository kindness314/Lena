/** 只放行安全的 http/https 外链，防止外部数据中混入 javascript: / data: 等伪协议。 */
export function safeExternalUrl(raw: string | undefined | null): string | null {
  if (!raw || typeof raw !== "string") return null;
  const trimmed = raw.trim();
  if (!trimmed) return null;
  try {
    const url = new URL(trimmed);
    if (url.protocol === "https:" || url.protocol === "http:") return url.href;
    return null;
  } catch {
    return null;
  }
}
