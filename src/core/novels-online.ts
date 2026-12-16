import { validateJsonStructureBounds } from "./json-guard";
import { MAX_IMPORT_CHARS } from "./imports";
import type { VoiceClient } from "./voice";

export interface OnlineNovelHit {
  id: string;
  title: string;
  snippet: string;
  source: string;
}

const WIKISOURCE_API = "https://en.wikisource.org/w/api.php";
const MAX_SEARCH_BYTES = 1024 * 1024;
const MAX_CHAPTER_BYTES = 2 * 1024 * 1024;
const MAX_ONLINE_PARAGRAPHS = 80;
const CTRL_BIDI_RE = /[\u0000-\u0008\u000B\u000C\u000E-\u001F\u007F\u200E\u200F\u061C\u202A-\u202E\u2066-\u2069]/g;

function cleanText(raw: string): string {
  return raw.replace(CTRL_BIDI_RE, "").replace(/\s+/g, " ").trim();
}

function htmlToPlainText(html: string): string {
  if (typeof document === "undefined") {
    return cleanText(html.replace(/<[^>]+>/g, " "));
  }
  const tpl = document.createElement("template");
  tpl.innerHTML = html;
  tpl.content.querySelectorAll("script,style,iframe,object,embed,svg,img").forEach((n) => n.remove());
  return cleanText(tpl.content.textContent ?? "");
}

export function extractWikisourceParagraphs(html: string): string[] {
  const paragraphs: string[] = [];
  let totalChars = 0;
  const pushPara = (raw: string): void => {
    if (paragraphs.length >= MAX_ONLINE_PARAGRAPHS) return;
    const text = cleanText(raw);
    if (text.length < 20 || !/[A-Za-z]{3}/.test(text)) return;
    const remain = MAX_IMPORT_CHARS - totalChars;
    if (remain <= 20) return;
    const clipped = text.length > remain ? text.slice(0, remain).trim() : text;
    if (!clipped) return;
    paragraphs.push(clipped);
    totalChars += clipped.length + 1;
  };

  if (typeof document !== "undefined") {
    const tpl = document.createElement("template");
    tpl.innerHTML = html;
    tpl.content
      .querySelectorAll(
        "script,style,iframe,object,embed,table,svg,img,sup,.ws-noexport,.wst-header,.pagenum,.reference,.mw-editsection,.noprint",
      )
      .forEach((n) => n.remove());
    const pNodes = tpl.content.querySelectorAll("p");
    if (pNodes.length > 0) {
      pNodes.forEach((node) => pushPara(node.textContent ?? ""));
    } else {
      for (const line of (tpl.content.textContent ?? "").split(/\n+/)) pushPara(line);
    }
  } else {
    const stripped = html
      .replace(/<(script|style|table|svg|iframe)[^>]*>[\s\S]*?<\/\1>/gi, " ")
      .replace(/<\/p>/gi, "\n\n")
      .replace(/<[^>]+>/g, " ");
    for (const part of stripped.split(/\n\s*\n/)) pushPara(part);
  }
  return paragraphs;
}

async function fetchBoundedJson(url: string, maxBytes: number, signal?: AbortSignal): Promise<unknown> {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), 20_000);
  const onAbort = () => controller.abort();
  signal?.addEventListener("abort", onAbort, { once: true });
  try {
    const res = await fetch(url, {
      method: "GET",
      mode: "cors",
      credentials: "omit",
      redirect: "error",
      cache: "no-store",
      referrerPolicy: "no-referrer",
      signal: controller.signal,
    });
    if (!res.ok) throw new Error(`公版书库请求失败（HTTP ${res.status}）`);
    const ct = res.headers.get("content-type")?.toLowerCase() ?? "";
    if (!ct || !ct.includes("json")) throw new Error("公版书库返回了非 JSON 响应。");
    const declared = Number(res.headers.get("content-length") ?? 0);
    if (Number.isFinite(declared) && declared > maxBytes) throw new Error("公版书库响应体积超出安全上限。");
    let text = "";
    if (res.body && typeof res.body.getReader === "function") {
      const reader = res.body.getReader();
      const decoder = new TextDecoder("utf-8");
      const chunks: string[] = [];
      let total = 0;
      try {
        while (true) {
          const { done, value } = await reader.read();
          if (done) break;
          if (!value) continue;
          total += value.byteLength;
          if (total > maxBytes) {
            await reader.cancel().catch(() => undefined);
            throw new Error("公版书库响应体积超出安全上限。");
          }
          chunks.push(decoder.decode(value, { stream: true }));
        }
        chunks.push(decoder.decode());
        text = chunks.join("");
      } finally {
        reader.releaseLock();
      }
    } else {
      text = await res.text();
      if (new TextEncoder().encode(text).byteLength > maxBytes) {
        throw new Error("公版书库响应体积超出安全上限。");
      }
    }
    validateJsonStructureBounds(text);
    return JSON.parse(text);
  } finally {
    clearTimeout(timer);
    signal?.removeEventListener("abort", onAbort);
  }
}

/** 搜索 Wikisource 公版英文名著章节（纯公开 CC BY-SA / 公版接口，支持浏览器 CORS）。 */
export async function searchOnlineNovels(query: string, signal?: AbortSignal): Promise<OnlineNovelHit[]> {
  const clean = cleanText(query).slice(0, 80);
  if (!clean) return [];
  const params = new URLSearchParams({
    action: "query",
    list: "search",
    srsearch: clean,
    srnamespace: "0",
    srlimit: "12",
    format: "json",
    origin: "*",
  });
  const data = (await fetchBoundedJson(`${WIKISOURCE_API}?${params.toString()}`, MAX_SEARCH_BYTES, signal)) as {
    query?: { search?: Array<{ pageid?: unknown; title?: unknown; snippet?: unknown }> };
  };
  const items = Array.isArray(data?.query?.search) ? data.query.search : [];
  const out: OnlineNovelHit[] = [];
  for (const item of items) {
    if (typeof item.title !== "string" || !item.title.trim()) continue;
    const title = cleanText(item.title).slice(0, 120);
    const snippet = typeof item.snippet === "string" ? htmlToPlainText(item.snippet).slice(0, 180) : "";
    const id = typeof item.pageid === "number" && Number.isSafeInteger(item.pageid) ? `ws_${item.pageid}` : `ws_${out.length}`;
    out.push({ id, title, snippet, source: "Wikisource 公版文库" });
  }
  return out;
}

/** 拉取指定 Wikisource 页面的纯英文正文段落。 */
export async function fetchOnlineNovelChapter(
  title: string,
  signal?: AbortSignal,
): Promise<{ title: string; paragraphs: string[] }> {
  const cleanTitle = cleanText(title).slice(0, 160);
  if (!cleanTitle) throw new Error("章节标题无效。");
  const params = new URLSearchParams({
    action: "parse",
    page: cleanTitle,
    prop: "text",
    format: "json",
    origin: "*",
  });
  const data = (await fetchBoundedJson(`${WIKISOURCE_API}?${params.toString()}`, MAX_CHAPTER_BYTES, signal)) as {
    parse?: { title?: unknown; text?: { "*"?: unknown } };
    error?: { info?: unknown };
  };
  const html = data?.parse?.text?.["*"];
  if (typeof html !== "string" || !html.trim()) {
    throw new Error("未能读取该章节正文，请尝试其他章节。");
  }
  const paragraphs = extractWikisourceParagraphs(html);
  if (paragraphs.length === 0) {
    throw new Error("该页面没有足够的英文小说正文段落，建议选择带 Chapter 的具体章节。");
  }
  const resolvedTitle = typeof data.parse?.title === "string" ? cleanText(data.parse.title).slice(0, 100) : cleanTitle;
  return { title: resolvedTitle, paragraphs };
}

export function parseNumberedTranslationBatch(reply: string, expected: number): string[] | null {
  const re = /\[\[\s*\[?\s*(\d+)\s*\]?\s*\]\]/g;
  const matches = [...reply.matchAll(re)];
  if (matches.length !== expected) return null;
  const out = new Array<string>(expected);
  for (let i = 0; i < matches.length; i++) {
    const m = matches[i]!;
    const idx = Number(m[1]);
    if (idx !== i || out[idx] !== undefined) return null;
    const start = (m.index ?? 0) + m[0].length;
    const end = matches[i + 1]?.index ?? reply.length;
    const val = cleanText(reply.slice(start, end)).slice(0, 1800);
    if (!val) return null;
    out[idx] = val;
  }
  return out;
}

/**
 * 使用用户自配 BYOK 对话接口按需逐段生成自然中文双语对照（零内置密钥，严格受 AbortSignal 控制）。
 */
export async function translateParagraphsWithByok(
  paragraphs: readonly string[],
  client: VoiceClient,
  onProgress?: (done: number, total: number) => void,
  signal?: AbortSignal,
): Promise<string[]> {
  const BATCH_SIZE = 5;
  const total = paragraphs.length;
  const result = new Array<string>(total).fill("");
  const sysPrompt =
    "You are a literary English-to-Simplified-Chinese translator. Translate each numbered English paragraph faithfully and naturally into Simplified Chinese. Preserve every marker [[[0]]], [[[1]]], ... exactly in order, with no extra commentary.";

  for (let start = 0; start < total; start += BATCH_SIZE) {
    if (signal?.aborted) throw new DOMException("Aborted", "AbortError");
    const slice = paragraphs.slice(start, start + BATCH_SIZE);
    const prompt = slice.map((p, idx) => `[[[${idx}]]] ${p.slice(0, 1600)}`).join("\n\n");
    const reply = await client.chat(
      [
        { role: "system", content: sysPrompt },
        { role: "user", content: prompt },
      ],
      signal,
    );
    const parsed = parseNumberedTranslationBatch(reply.text, slice.length);
    if (parsed) {
      for (let i = 0; i < parsed.length; i++) result[start + i] = parsed[i]!;
    } else {
      // 编号漂移时退回单段逐句翻译，确保每段精准对齐
      for (let i = 0; i < slice.length; i++) {
        if (signal?.aborted) throw new DOMException("Aborted", "AbortError");
        const single = await client.chat(
          [
            { role: "system", content: "Translate the English paragraph into natural Simplified Chinese. Output only the Chinese translation." },
            { role: "user", content: slice[i]!.slice(0, 1600) },
          ],
          signal,
        );
        result[start + i] = cleanText(single.text).slice(0, 1800);
      }
    }
    onProgress?.(Math.min(total, start + slice.length), total);
  }
  return result;
}
