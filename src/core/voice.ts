import { validateJsonStructureBounds } from "./json-guard";
import { STORAGE_KEYS } from "./storage-keys";

const instruction = "You are Lena, an English conversation partner. Reply in brief, natural English and respond to what the learner says. Ask follow-up questions when they fit the conversation. Give brief feedback only on important mistakes that affect meaning. Vary how you respond and avoid stock teacher phrases.";
export const voiceTurnLimit = 20;
export const voiceDraftLimit = 2000;
export const voiceHintLimit = 240;
export const voiceChatTestText = "Reply with OK.";

export function voiceSlideCancels(startY: number, currentY: number): boolean {
  return startY - currentY >= 64;
}

export function isVoiceSessionRoute(hash: string): boolean {
  const [name] = hash.replace(/^#\/?/, "").split(/[/?]/);
  return !name || name === "chat" || name === "voice";
}
const replyLimit = 4096;
const audioByteLimit = 8 * 1024 * 1024;
const jsonByteLimit = 2 * 1024 * 1024;
const defaultRequestTimeoutMs = 45_000;

type Message = Readonly<{ role: "system" | "user" | "assistant"; content: string }>;

export class VoiceConversation {
  private readonly history: Message[] = [{ role: "system", content: instruction }];

  constructor(private readonly limit = voiceTurnLimit) {}

  setTargetWords(words: readonly string[]): void {
    const clean = words.map((w) => w.trim()).filter(Boolean).slice(0, 5);
    const content = clean.length
      ? `${instruction} When it fits naturally, weave 1-2 of these target words into your replies and invite the learner to use them: ${clean.join(", ")}.`
      : instruction;
    this.history[0] = { role: "system", content };
  }

  get full(): boolean {
    return (this.history.length - 1) / 2 >= this.limit;
  }

  *turns(): IterableIterator<readonly [string, string]> {
    for (let i = 1; i < this.history.length; i += 2) {
      yield [this.history[i].content, this.history[i + 1].content];
    }
  }

  request(text: string): Message[] {
    if (this.full) throw new Error("本轮对话已达上限，请开启新对话。");
    if (!text.trim() || text.length > voiceDraftLimit) throw new Error("请输入有效的对话内容。");
    return [...this.history, { role: "user", content: text }];
  }

  append(text: string, reply: string): void {
    this.history.push({ role: "user", content: text }, { role: "assistant", content: reply });
  }

  clear(): void {
    this.history.length = 1;
  }
}

export interface VoiceConfig {
  baseUrl: string;
  chatModel: string;
  sttModel: string;
  ttsModel: string;
  voice: string;
}

export interface VoiceClient {
  chat(messages: readonly Message[], signal?: AbortSignal): Promise<{ text: string; cachedTokens: number | null; truncated?: boolean }>;
  verifyChat(signal?: AbortSignal): Promise<void>;
  transcribe(recording: Blob, signal?: AbortSignal, hint?: string): Promise<string>;
  speech(input: string, signal?: AbortSignal): Promise<Blob>;
}

const voiceConfigKey = STORAGE_KEYS.voiceProvider;
type VoiceSettingsStorage = Pick<Storage, "getItem" | "setItem">;

function isValidVoiceField(value: string): boolean {
  const trimmed = value.trim();
  return trimmed.length > 0 && trimmed.length <= 128 && !/[\u0000-\u001f\u007f]/.test(trimmed);
}

function providerSettings(value: Partial<VoiceConfig>): VoiceConfig | null {
  const { baseUrl, chatModel, sttModel, ttsModel, voice } = value;
  if (typeof baseUrl !== "string" || typeof chatModel !== "string" || typeof sttModel !== "string" ||
      typeof ttsModel !== "string" || typeof voice !== "string") return null;
  if (![chatModel, sttModel, ttsModel, voice].every(isValidVoiceField)) return null;
  voiceBase(baseUrl);
  return { baseUrl: baseUrl.trim(), chatModel: chatModel.trim(), sttModel: sttModel.trim(), ttsModel: ttsModel.trim(), voice: voice.trim() };
}

export function loadVoiceConfig(storage?: VoiceSettingsStorage): VoiceConfig | null {
  try {
    const raw = (storage ?? localStorage).getItem(voiceConfigKey);
    return raw ? providerSettings(JSON.parse(raw)) : null;
  } catch {
    return null;
  }
}

export function saveVoiceConfig(config: VoiceConfig, storage?: VoiceSettingsStorage): boolean {
  try {
    const settings = providerSettings(config);
    if (!settings) return false;
    (storage ?? localStorage).setItem(voiceConfigKey, JSON.stringify(settings));
    return true;
  } catch {
    return false;
  }
}

const recordingExtensions: Record<string, string> = {
  "audio/mp4": "mp4",
  "video/mp4": "mp4",
  "audio/webm": "webm",
  "video/webm": "webm",
  "audio/ogg": "ogg",
  "audio/wav": "wav",
  "audio/mpeg": "mp3",
};

function isBlockedMetadataHost(hostname: string): boolean {
  const clean = hostname.trim().toLowerCase().replace(/^\[|\]$/g, "").replace(/\.+$/, "");
  if (!clean) return true;
  if (clean === "0.0.0.0" || clean === "::" || clean === "metadata.google.internal") return true;
  if (clean.startsWith("169.254.") || clean.startsWith("0.")) return true;
  if (clean.includes(":")) {
    if (/^fe[89ab][0-9a-f]:/.test(clean) || clean === "fd00:ec2::254" || clean.includes("169.254.") || clean.includes("a9fe:")) return true;
  }
  return false;
}

export function voiceBase(value: string): string {
  const message = "请输入 HTTPS API 基础地址，地址中不可包含账号、密码、查询参数或片段。";
  const trimmed = value.trim();
  if (!trimmed || trimmed.length > 2048 || /[\u0000-\u001f\u007f]/.test(trimmed)) throw new Error(message);
  let url: URL;
  try {
    url = new URL(trimmed);
  } catch {
    throw new Error(message);
  }
  if (url.protocol !== "https:" || url.username || url.password || /[?#]/.test(url.href)) throw new Error(message);
  if (isBlockedMetadataHost(url.hostname)) {
    throw new Error("出于安全限制，不允许连接元数据或无效主机地址。");
  }
  if (trimmed.includes("\\")) {
    throw new Error("API 基础地址路径不能包含目录穿越或反斜杠片段。");
  }
  const afterScheme = trimmed.slice(trimmed.indexOf("://") + 3);
  const firstSlash = afterScheme.search(/[\\/]/);
  const rawPath = firstSlash >= 0 ? afterScheme.slice(firstSlash) : "";
  const hasTraversal = (p: string): boolean =>
    p.split(/[\\/]/).some((seg) => {
      const low = seg.toLowerCase();
      return low === ".." || low === "." || low.includes("%2e") || low.includes("%2f") || low.includes("%5c") || low.includes("%25");
    });
  if (hasTraversal(rawPath) || hasTraversal(url.pathname)) {
    throw new Error("API 基础地址路径不能包含目录穿越或编码斜杠片段。");
  }
  let end = url.href.length;
  while (end > 0 && url.href.charCodeAt(end - 1) === 47 /* / */) end--;
  return url.href.slice(0, end);
}

function responseText(value: unknown, limit: number): string {
  if (typeof value !== "string" || !value.trim()) throw new Error("供应商未返回有效文本。");
  const text = value.trim();
  if (text.length > limit) throw new Error("供应商返回的文本超过长度上限。");
  return text;
}

function requestError(status: number): Error {
  let hint: string;
  switch (status) {
    case 400:
    case 422:
      hint = "供应商无法处理请求。请确认所填模型支持对应的接口。";
      break;
    case 401:
      hint = "供应商未通过身份验证。请检查访问令牌是否正确、是否过期。";
      break;
    case 403:
      hint = "供应商拒绝访问。请检查令牌的权限是否允许使用该接口和模型。";
      break;
    case 404:
    case 405:
      hint = "供应商无法使用该接口。请检查 API 基础地址和模型名称。";
      break;
    case 429:
      hint = "供应商限制了请求。请检查账户用量和余额，或稍后重试。";
      break;
    default:
      hint = status >= 500 ? "供应商暂时无法处理请求。请稍后重试。" : "供应商请求失败。请检查设置或稍后重试。";
  }
  return new Error(`${hint}（HTTP ${status}）`);
}

export function createVoiceClient(config: VoiceConfig, token: string, request: typeof fetch = fetch): VoiceClient {
  const base = voiceBase(config.baseUrl);
  const { chatModel, sttModel, ttsModel, voice } = config;
  for (const [value, label] of [[chatModel, "对话模型"], [sttModel, "转写模型"], [ttsModel, "语音合成模型"], [voice, "音色"]]) {
    if (!isValidVoiceField(value)) throw new Error(`请填写有效的${label}。`);
  }
  const authorization = token.trim();
  if (/[^\x21-\x7e]/.test(authorization)) throw new Error("访问令牌不能包含空格或特殊字符。");

  async function postAndConsume<T>(
    path: string,
    payload: FormData | object,
    signal: AbortSignal | undefined,
    consume: (response: Response) => Promise<T>,
  ): Promise<T> {
    const multipart = payload instanceof FormData;
    const headers = new Headers();
    if (!multipart) headers.set("Content-Type", "application/json");
    if (authorization) headers.set("Authorization", `Bearer ${authorization}`);
    const timeoutController = new AbortController();
    let timedOut = false;
    const timer = setTimeout(() => {
      timedOut = true;
      timeoutController.abort();
    }, defaultRequestTimeoutMs);
    const onExternalAbort = () => timeoutController.abort();
    if (signal) {
      if (signal.aborted) {
        clearTimeout(timer);
        timeoutController.abort();
      } else {
        signal.addEventListener("abort", onExternalAbort, { once: true });
      }
    }
    try {
      let response: Response;
      try {
        response = await request(`${base}/${path}`, {
          method: "POST",
          headers,
          body: multipart ? payload : JSON.stringify(payload),
          mode: "cors",
          credentials: "omit",
          redirect: "error",
          cache: "no-store",
          referrerPolicy: "no-referrer",
          signal: timeoutController.signal,
        });
      } catch (error) {
        if (timedOut) {
          throw new Error("供应商请求超时，请检查网络或稍后重试。");
        }
        if (signal?.aborted || (error instanceof DOMException && error.name === "AbortError")) {
          throw error;
        }
        throw new Error("无法连接供应商。请检查网络和 API 基础地址，并确认该地址允许浏览器跨域访问（CORS）且无需跳转。");
      }
      if (!response.ok) {
        void response.body?.cancel().catch(() => undefined);
        throw requestError(response.status);
      }
      try {
        return await consume(response);
      } catch (error) {
        if (timedOut) {
          throw new Error("供应商响应读取超时，请检查网络或稍后重试。");
        }
        if (signal?.aborted || (error instanceof DOMException && error.name === "AbortError")) {
          throw error;
        }
        throw error;
      }
    } finally {
      clearTimeout(timer);
      signal?.removeEventListener("abort", onExternalAbort);
    }
  }

  async function json(response: Response) {
    const contentType = response.headers.get("content-type")?.toLowerCase() ?? "";
    if (contentType && !contentType.includes("json")) {
      void response.body?.cancel().catch(() => undefined);
      throw new Error("供应商未返回有效的 JSON。");
    }
    const declared = Number(response.headers.get("content-length"));
    if (Number.isFinite(declared) && declared > jsonByteLimit) {
      void response.body?.cancel().catch(() => undefined);
      throw new Error("供应商返回的 JSON 响应过大。");
    }
    try {
      if (response.body) {
        const reader = response.body.getReader();
        const decoder = new TextDecoder();
        let text = "";
        let total = 0;
        try {
          for (;;) {
            const { done, value } = await reader.read();
            if (done) break;
            total += value.byteLength;
            if (total > jsonByteLimit) {
              await reader.cancel().catch(() => undefined);
              throw new Error("供应商返回的 JSON 响应过大。");
            }
            text += decoder.decode(value, { stream: true });
          }
          text += decoder.decode();
          validateJsonStructureBounds(text);
          return JSON.parse(text);
        } finally {
          reader.releaseLock();
        }
      }
      const text = await response.text();
      if (new TextEncoder().encode(text).byteLength > jsonByteLimit) {
        throw new Error("供应商返回的 JSON 响应过大。");
      }
      validateJsonStructureBounds(text);
      return JSON.parse(text);
    } catch (err) {
      if (err instanceof DOMException && err.name === "AbortError") throw err;
      if (err instanceof Error && (err.message.includes("过大") || err.message.includes("超时"))) throw err;
      throw new Error("供应商未返回有效的 JSON。");
    }
  }

  async function chat(messages: readonly Message[], signal?: AbortSignal) {
    const data = await postAndConsume("chat/completions", { model: chatModel, messages }, signal, json);
    const usage = data?.usage;
    const count = usage?.prompt_tokens_details?.cached_tokens ?? usage?.cached_tokens;
    const firstChoice = Array.isArray(data?.choices) ? data.choices[0] : undefined;
    const finishReason = typeof firstChoice?.finish_reason === "string" ? firstChoice.finish_reason.toLowerCase() : "";
    return {
      text: responseText(firstChoice?.message?.content, replyLimit),
      cachedTokens: Number.isSafeInteger(count) && count >= 0 ? Number(count) : null,
      ...(finishReason === "length" ? { truncated: true } : {}),
    };
  }

  return {
    chat,
    async verifyChat(signal) {
      await chat([{ role: "user", content: voiceChatTestText }], signal);
    },
    async transcribe(recording, signal, hint) {
      if (recording.size <= 0) throw new Error("录音内容为空，请重试。");
      if (recording.size > audioByteLimit) throw new Error("录音文件超过 8 MB 上限，请缩短单次录音时长。");
      const mime = (recording.type || "").split(";")[0].trim().toLowerCase();
      const extension = mime
        ? (Object.hasOwn(recordingExtensions, mime) ? recordingExtensions[mime] : undefined)
        : "webm";
      if (!extension) throw new Error("当前浏览器的录音格式无法上传。");
      const form = new FormData();
      form.set("file", recording, `recording.${extension}`);
      form.set("model", sttModel);
      form.set("language", "en");
      const prompt = hint?.replace(/\s+/g, " ").trim().slice(0, voiceHintLimit);
      if (prompt) form.set("prompt", prompt);
      const data = await postAndConsume("audio/transcriptions", form, signal, json);
      return responseText(data?.text, voiceDraftLimit);
    },
    async speech(input: string, signal?: AbortSignal) {
      return postAndConsume("audio/speech", { model: ttsModel, voice, input, response_format: "mp3" }, signal, async (response) => {
        const type = response.headers.get("content-type")?.split(";")[0]?.trim().toLowerCase();
        if (!response.body || !type || (!type.startsWith("audio/") && type !== "application/octet-stream")) {
          void response.body?.cancel().catch(() => undefined);
          throw new Error("供应商未返回音频。");
        }
        const declared = Number(response.headers.get("content-length"));
        if (Number.isFinite(declared) && declared > audioByteLimit) {
          void response.body.cancel().catch(() => undefined);
          throw new Error("供应商返回的音频过大。");
        }
        const reader = response.body.getReader();
        const chunks: Uint8Array<ArrayBuffer>[] = [];
        let size = 0;
        try {
          while (true) {
            const { value, done } = await reader.read();
            if (done) break;
            size += value.byteLength;
            if (size > audioByteLimit) {
              await reader.cancel().catch(() => undefined);
              throw new Error("供应商返回的音频超过大小上限。");
            }
            chunks.push(value);
          }
        } finally {
          reader.releaseLock();
        }
        if (!size) throw new Error("供应商返回了空音频。");
        if (type === "application/octet-stream") {
          const head = new Uint8Array(Math.min(12, size));
          let off = 0;
          for (const chunk of chunks) {
            const take = Math.min(chunk.byteLength, head.byteLength - off);
            head.set(chunk.subarray(0, take), off);
            off += take;
            if (off >= head.byteLength) break;
          }
          const isAudioMagic =
            (head.length >= 3 && head[0] === 0x49 && head[1] === 0x44 && head[2] === 0x33) || // ID3 (MP3)
            (head.length >= 2 && head[0] === 0xff && (head[1]! & 0xe0) === 0xe0) || // MPEG frame sync
            (head.length >= 4 && head[0] === 0x4f && head[1] === 0x67 && head[2] === 0x67 && head[3] === 0x53) || // OggS
            (head.length >= 4 && head[0] === 0x52 && head[1] === 0x49 && head[2] === 0x46 && head[3] === 0x46) || // RIFF/WAV
            (head.length >= 4 && head[0] === 0x66 && head[1] === 0x4c && head[2] === 0x61 && head[3] === 0x43) || // fLaC
            (head.length >= 4 && head[0] === 0x1a && head[1] === 0x45 && head[2] === 0xdf && head[3] === 0xa3) || // WebM/EBML
            (head.length >= 8 && head[4] === 0x66 && head[5] === 0x74 && head[6] === 0x79 && head[7] === 0x70); // MP4/M4A ftyp
          if (!isAudioMagic) throw new Error("供应商返回了无法识别的非音频二进制数据。");
        }
        return new Blob(chunks, { type: type === "application/octet-stream" ? "audio/mpeg" : type });
      });
    },
  };
}

export class AudioCache {
  private readonly entries = new Map<string, Blob>();
  private readonly pending = new Map<string, Promise<Blob>>();
  private bytes = 0;
  private hits = 0;
  private misses = 0;
  private coalesced = 0;

  constructor(private readonly entryLimit = 12, private readonly byteLimit = audioByteLimit) {}

  get stats() {
    return { hits: this.hits, misses: this.misses, coalesced: this.coalesced, entries: this.entries.size, bytes: this.bytes };
  }

  get(text: string, load: () => Promise<Blob>): Promise<Blob> {
    const cached = this.entries.get(text);
    if (cached) {
      this.hits++;
      this.entries.delete(text);
      this.entries.set(text, cached);
      return Promise.resolve(cached);
    }
    const active = this.pending.get(text);
    if (active) {
      this.coalesced++;
      return active;
    }
    this.misses++;
    const request = Promise.resolve().then(load).then((audio) => {
      if (this.pending.get(text) === request && audio.size <= this.byteLimit) {
        this.entries.set(text, audio);
        this.bytes += audio.size;
        for (const [key, entry] of this.entries) {
          if (this.entries.size <= this.entryLimit && this.bytes <= this.byteLimit) break;
          this.entries.delete(key);
          this.bytes -= entry.size;
        }
      }
      return audio;
    }).finally(() => {
      if (this.pending.get(text) === request) this.pending.delete(text);
    });
    this.pending.set(text, request);
    return request;
  }

  discardPending(): void {
    this.pending.clear();
  }

  clear(): void {
    this.entries.clear();
    this.discardPending();
    this.bytes = this.hits = this.misses = this.coalesced = 0;
  }
}
