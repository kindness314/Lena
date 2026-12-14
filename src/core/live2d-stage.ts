export type Live2dWeatherKind = "none" | "rain" | "mist" | "dust" | "dusk";

/** 内置多层骨骼 Live2D 立绘包白名单（含独立 body/head 与手绘眨眼/口型差分，杜绝对其余 12 位角色发起无效请求）。 */
export const BUNDLED_LIVE2D_RIG_IDS: ReadonlySet<string> = new Set([
  "lena_winter_neutral",
  "lena_winter_smile",
  "lena_winter_think",
  "lena_winter_sad",
]);

export function bundledLive2dRigIdForSprite(spriteSrc: string | null | undefined): string | null {
  if (!spriteSrc) return null;
  const clean = spriteSrc.split("?")[0]?.split("#")[0] ?? "";
  const file = clean.split("/").pop() ?? "";
  const dot = file.lastIndexOf(".");
  const stem = (dot > 0 ? file.slice(0, dot) : file).toLowerCase();
  return BUNDLED_LIVE2D_RIG_IDS.has(stem) ? stem : null;
}

export function resolveLive2dRigBaseUrl(spriteSrc: string, rigId: string): string {
  const clean = spriteSrc.split("?")[0]?.split("#")[0] ?? "";
  const idx = clean.lastIndexOf("/anime_sprites/");
  if (idx >= 0) {
    return `${clean.slice(0, idx)}/live2d_rigs/${rigId}/`;
  }
  const relIdx = clean.indexOf("anime_sprites/");
  if (relIdx >= 0) {
    return `${clean.slice(0, relIdx)}live2d_rigs/${rigId}/`;
  }
  return `art/story/live2d_rigs/${rigId}/`;
}

/** 真实二阶弹簧阻尼物理振子（Hooke 定律半隐式欧拉积分），驱动头部微倾、点触回弹与衣摆滞后。 */
export class Live2dSpring1D {
  value: number;
  velocity: number;
  private readonly stiffness: number;
  private readonly damping: number;

  constructor(stiffness: number, damping: number, initialValue = 0) {
    this.stiffness = stiffness;
    this.damping = damping;
    this.value = initialValue;
    this.velocity = 0;
  }

  step(target: number, dt: number): number {
    if (dt <= 0 || !Number.isFinite(target)) return this.value;
    const safeDt = Math.min(0.04, Math.max(0, dt));
    const accel = -this.stiffness * (this.value - target) - this.damping * this.velocity;
    this.velocity = Math.max(-600, Math.min(600, this.velocity + accel * safeDt));
    this.value += this.velocity * safeDt;
    if (!Number.isFinite(this.value) || !Number.isFinite(this.velocity)) {
      this.value = Math.max(-100, Math.min(100, target));
      this.velocity = 0;
    }
    return this.value;
  }

  impulse(deltaVelocity: number): void {
    if (Number.isFinite(deltaVelocity)) {
      this.velocity = Math.max(-600, Math.min(600, this.velocity + deltaVelocity));
    }
  }

  reset(v = 0): void {
    this.value = Number.isFinite(v) ? v : 0;
    this.velocity = 0;
  }
}

function smoothStep(edge0: number, edge1: number, x: number): number {
  const t = Math.max(0, Math.min(1, (x - edge0) / (edge1 - edge0)));
  return t * t * (3 - 2 * t);
}

/** 计算身体经锚点缩放与摇摆旋转后颈部转轴在画布上的精确世界坐标，确保头部与身体 0.00px 严丝合缝。 */
export function computeTransformedNeckPivot(
  neckX: number,
  neckY: number,
  anchorX: number,
  anchorY: number,
  scaleX: number,
  scaleY: number,
  swayRad: number,
): { x: number; y: number } {
  const dx = (neckX - anchorX) * scaleX;
  const dy = (neckY - anchorY) * scaleY;
  const cosR = Math.cos(swayRad);
  const sinR = Math.sin(swayRad);
  return {
    x: anchorX + dx * cosR - dy * sinR,
    y: anchorY + dx * sinR + dy * cosR,
  };
}

export interface SpeechLipSegment {
  charStart: number;
  charEnd: number;
  startSec: number;
  endSec: number;
  peak: number;
  syllables: number;
}

export function estimateWebWordOpenness(token: string): number {
  const clean = token.trim().toLowerCase();
  if (!clean) return 0;
  let hasLetter = false;
  let wideVowel = false;
  let midVowel = false;
  for (const ch of clean) {
    if (ch === "a" || ch === "o" || ch === "u") {
      hasLetter = true;
      wideVowel = true;
    } else if (ch === "e" || ch === "i" || ch === "y") {
      hasLetter = true;
      midVowel = true;
    } else if (/[a-z0-9\u4e00-\u9fff]/i.test(ch)) {
      hasLetter = true;
    }
  }
  if (!hasLetter) return 0;
  if (wideVowel) return 0.92;
  if (midVowel) return 0.64;
  return 0.48;
}

function countWebSyllables(token: string): number {
  const letters = token.toLowerCase().replace(/[^a-z]/g, "");
  if (!letters) return Math.max(1, (token.match(/[\u4e00-\u9fff]/g) ?? []).length);
  let groups = 0;
  let prevV = false;
  for (const ch of letters) {
    const isV = "aeiouy".includes(ch);
    if (isV && !prevV) groups++;
    prevV = isV;
  }
  if (letters.endsWith("e") && groups > 1) groups--;
  return Math.max(1, Math.min(5, groups));
}

/** 根据真实台词与朗读语速构建词/标点停顿时间轴；真实 onboundary 到达时脉冲驱动并重锚时间轴，若后续边界中断则无缝续播。 */
export class WebSpeechLipSyncDriver {
  private active = false;
  private text = "";
  private rate = 1;
  private startSec = 0;
  private segments: SpeechLipSegment[] = [];
  private hasBoundaryEvents = false;
  private boundaryTimeSec = 0;
  private boundaryPeak = 0;
  private boundaryDurSec = 0.22;
  private lastBoundaryCharStart = -1;
  private timelineOffsetSec = 0;
  private smoothed = 0;

  isActive(): boolean {
    return this.active;
  }

  begin(text: string, rate = 1, nowSec = performance.now() / 1000): void {
    this.active = true;
    this.text = text;
    this.rate = Math.max(0.5, Math.min(2.0, Number.isFinite(rate) ? rate : 1));
    this.startSec = nowSec;
    this.hasBoundaryEvents = false;
    this.boundaryPeak = 0;
    this.lastBoundaryCharStart = -1;
    this.timelineOffsetSec = 0;
    this.segments = WebSpeechLipSyncDriver.buildTimeline(text, this.rate);
  }

  notifyBoundary(charIndex: number, charLength = 0, nowSec = performance.now() / 1000): boolean {
    if (!this.active || !this.text) return false;
    const start = Math.max(0, Math.min(this.text.length, charIndex));
    let token = "";
    if (charLength > 0) {
      token = this.text.slice(start, Math.min(this.text.length, start + charLength));
    } else {
      const m = this.text.slice(start).match(/^[A-Za-z0-9'\u4E00-\u9FFF]+/);
      token = m ? m[0] : "";
    }
    const peak = estimateWebWordOpenness(token);
    // 忽略空串或纯标点边界事件，杜绝无效事件永久打断时间轴回退
    if (peak <= 0) return false;
    this.hasBoundaryEvents = true;
    this.boundaryTimeSec = nowSec;
    this.boundaryPeak = peak;
    const syl = countWebSyllables(token);
    this.boundaryDurSec = Math.max(0.11, (0.09 + syl * 0.085) / this.rate);
    // 左闭右开区间 [charStart, charEnd) 精确匹配词段，并将时间轴重锚到当前词起点
    const seg =
      this.segments.find((s) => start >= s.charStart && start < s.charEnd) ??
      this.segments.find((s) => s.charStart >= start);
    if (seg) {
      this.lastBoundaryCharStart = seg.charStart;
      this.timelineOffsetSec = seg.startSec - (nowSec - this.startSec);
    } else {
      this.lastBoundaryCharStart = start;
    }
    return true;
  }

  end(): void {
    if (!this.active && this.segments.length === 0) return;
    this.active = false;
    this.hasBoundaryEvents = false;
    this.boundaryPeak = 0;
    this.lastBoundaryCharStart = -1;
    this.timelineOffsetSec = 0;
    this.segments.length = 0;
  }

  sample(nowSec: number, dt: number): number {
    let raw = 0;
    if (this.active) {
      if (this.hasBoundaryEvents) {
        const elapsed = nowSec - this.boundaryTimeSec;
        if (elapsed >= 0 && elapsed <= this.boundaryDurSec && this.boundaryPeak > 0) {
          const u = elapsed / this.boundaryDurSec;
          raw = this.boundaryPeak * Math.sin(u * Math.PI);
        } else if (elapsed > this.boundaryDurSec) {
          // 当前词边界脉冲结束后立即无缝续播后续词的时间轴（跳过已播过的当前词），杜绝高语速吞词
          raw = WebSpeechLipSyncDriver.sampleTimelineAfter(
            this.segments,
            nowSec - this.startSec + this.timelineOffsetSec,
            this.lastBoundaryCharStart,
          );
        }
      } else {
        raw = WebSpeechLipSyncDriver.sampleTimeline(this.segments, nowSec - this.startSec);
      }
    }
    const speed = raw > this.smoothed ? 22 : 15;
    this.smoothed += (raw - this.smoothed) * Math.min(1, Math.max(0, dt) * speed);
    if (!this.active && this.smoothed < 0.005) this.smoothed = 0;
    return Math.max(0, Math.min(1, this.smoothed));
  }

  static buildTimeline(text: string, rate = 1): SpeechLipSegment[] {
    const safeRate = Math.max(0.5, Math.min(2.0, Number.isFinite(rate) ? rate : 1));
    const out: SpeechLipSegment[] = [];
    let cursor = 0;
    const re = /[A-Za-z0-9'\u4E00-\u9FFF]+|[,.!?;:，。！？；：—-]+/g;
    for (const m of text.matchAll(re)) {
      const tok = m[0];
      const idx = m.index ?? 0;
      const openness = estimateWebWordOpenness(tok);
      if (openness <= 0) {
        const pause = /[.!?。！？]/.test(tok) ? 0.3 : /[,;:，；：—]/.test(tok) ? 0.17 : 0.08;
        cursor += pause / safeRate;
      } else {
        const syl = countWebSyllables(tok);
        const dur = (0.11 + syl * 0.095) / safeRate;
        out.push({ charStart: idx, charEnd: idx + tok.length, startSec: cursor, endSec: cursor + dur, peak: openness, syllables: syl });
        cursor += dur + 0.045 / safeRate;
      }
    }
    return out;
  }

  static sampleTimeline(segments: readonly SpeechLipSegment[], elapsedSec: number): number {
    return WebSpeechLipSyncDriver.sampleTimelineAfter(segments, elapsedSec, -1);
  }

  static sampleTimelineAfter(
    segments: readonly SpeechLipSegment[],
    elapsedSec: number,
    skipCharStartAtOrBefore: number,
  ): number {
    if (!segments.length || elapsedSec < 0) return 0;
    for (const seg of segments) {
      if (seg.charStart <= skipCharStartAtOrBefore) continue;
      if (elapsedSec < seg.startSec) return 0;
      if (elapsedSec <= seg.endSec) {
        const dur = Math.max(0.02, seg.endSec - seg.startSec);
        const u = Math.max(0, Math.min(1, (elapsedSec - seg.startSec) / dur));
        const sylWave = Math.abs(Math.sin(u * seg.syllables * Math.PI));
        const env = Math.sin(u * Math.PI);
        return Math.max(0, Math.min(1, seg.peak * (0.35 + 0.65 * sylWave) * env));
      }
    }
    return 0;
  }
}

interface WebRigLayer {
  img: HTMLImageElement;
  x: number;
  y: number;
  w: number;
  h: number;
}

interface LoadedWebRig {
  id: string;
  canvasW: number;
  canvasH: number;
  neckPivotX: number;
  neckPivotY: number;
  body: WebRigLayer;
  head: WebRigLayer;
  eyesHalf: WebRigLayer;
  eyesClosed: WebRigLayer;
  mouthMid: WebRigLayer;
  mouthOpen: WebRigLayer;
}

const MAX_WEB_RIG_CACHE = 8;
const webRigCache = new Map<string, LoadedWebRig>();

function putWebRigCache(key: string, rig: LoadedWebRig): void {
  if (webRigCache.has(key)) webRigCache.delete(key);
  webRigCache.set(key, rig);
  while (webRigCache.size > MAX_WEB_RIG_CACHE) {
    const oldest = webRigCache.keys().next().value;
    if (oldest !== undefined) webRigCache.delete(oldest);
    else break;
  }
}

function loadRigImage(url: string): Promise<HTMLImageElement> {
  return new Promise((resolve, reject) => {
    const img = new Image();
    img.crossOrigin = "anonymous";
    img.onload = () => resolve(img);
    img.onerror = () => reject(new Error(`rig image load failed: ${url}`));
    img.src = url;
  });
}

async function fetchWebLive2dRig(rigId: string, baseUrl: string, signal: AbortSignal): Promise<LoadedWebRig | null> {
  const cacheKey = `${rigId}:${baseUrl}`;
  const cached = webRigCache.get(cacheKey);
  if (cached) return cached;

  const resp = await fetch(`${baseUrl}rig.json`, { signal });
  if (!resp.ok) return null;
  const raw = (await resp.json()) as {
    canvas?: unknown;
    neckPivot?: unknown;
    body?: { file?: unknown; box?: unknown };
    head?: { file?: unknown; box?: unknown };
    patches?: Record<string, { file?: unknown; box?: unknown } | undefined>;
  };
  if (!Array.isArray(raw.canvas) || raw.canvas.length < 2 || !Array.isArray(raw.neckPivot) || raw.neckPivot.length < 2) {
    return null;
  }
  const canvasW = Number(raw.canvas[0]);
  const canvasH = Number(raw.canvas[1]);
  const neckPivotX = Math.max(0.1, Math.min(0.9, Number(raw.neckPivot[0])));
  const neckPivotY = Math.max(0.1, Math.min(0.85, Number(raw.neckPivot[1])));
  if (!(canvasW >= 64 && canvasH >= 64)) return null;

  const parseLayer = async (spec?: { file?: unknown; box?: unknown }): Promise<WebRigLayer | null> => {
    if (!spec || typeof spec.file !== "string" || !Array.isArray(spec.box) || spec.box.length < 4) return null;
    const file = spec.file.trim();
    if (!file || file.includes("/") || file.includes("\\") || file.includes("..")) return null;
    const [x, y, w, h] = spec.box.map(Number);
    if (!(w > 1 && h > 1 && x >= 0 && y >= 0 && x + w <= canvasW + 2 && y + h <= canvasH + 2)) return null;
    const img = await loadRigImage(`${baseUrl}${encodeURIComponent(file)}`);
    if (signal.aborted) return null;
    return { img, x, y, w, h };
  };

  const [body, head, eyesHalf, eyesClosed, mouthMid, mouthOpen] = await Promise.all([
    parseLayer(raw.body),
    parseLayer(raw.head),
    parseLayer(raw.patches?.eyes_half),
    parseLayer(raw.patches?.eyes_closed),
    parseLayer(raw.patches?.mouth_mid),
    parseLayer(raw.patches?.mouth_open),
  ]);
  // 统一 6 层完整性契约：任一必需图层缺失或加载失败则整体回退至超清单层立绘
  if (signal.aborted || !body || !head || !eyesHalf || !eyesClosed || !mouthMid || !mouthOpen) return null;

  const loaded: LoadedWebRig = {
    id: rigId,
    canvasW,
    canvasH,
    neckPivotX,
    neckPivotY,
    body,
    head,
    eyesHalf,
    eyesClosed,
    mouthMid,
    mouthOpen,
  };
  putWebRigCache(cacheKey, loaded);
  return loaded;
}

/**
 * 按纯无人物二次元底图文件名自动匹配 Galgame 实时场景天气/光影粒子层（与 Android Live2dSceneClassifier 100% 一致）。
 */
export function classifyWebSceneWeather(backdropFile: string): Live2dWeatherKind {
  const name = backdropFile.split("/").pop()?.toLowerCase() ?? "";
  if (!name) return "none";
  if (name.includes("rain") || name === "bg_letters_entry_night.webp" || name === "night.webp") {
    return "rain";
  }
  if (name.includes("harbor_mist") || name.includes("upper-road") || name === "station.webp" || name.includes("ship-corridor")) {
    return "mist";
  }
  if (
    name.includes("coast-dusk") ||
    name.includes("ship-sunset") ||
    name === "bridge.webp" ||
    name.includes("lake-park") ||
    name.includes("bell-river") ||
    name.includes("cafe") ||
    name.includes("shop") ||
    name.includes("riverside") ||
    name.includes("school-yard") ||
    name.includes("moon-school") ||
    name === "bg_letters_entry_day.webp" ||
    name === "day.webp"
  ) {
    return "dusk";
  }
  return "dust";
}

interface Particle {
  x: number;
  y: number;
  speed: number;
  size: number;
  alpha: number;
  phase: number;
}

function makeParticles(kind: Live2dWeatherKind): Particle[] {
  const count = kind === "rain" ? 56 : kind === "dust" ? 34 : kind === "dusk" ? 26 : kind === "mist" ? 5 : 0;
  let seed = kind.charCodeAt(0) * 997 + count * 31;
  const rnd = () => {
    seed = (seed * 1664525 + 1013904223) >>> 0;
    return seed / 4294967296;
  };
  return Array.from({ length: count }, () => ({
    x: rnd(),
    y: rnd(),
    speed: 0.45 + rnd() * 0.85,
    size: 0.5 + rnd() * 1.0,
    alpha: 0.25 + rnd() * 0.55,
    phase: rnd() * Math.PI * 2,
  }));
}

interface SharedCubismModelPayload {
  name: string;
  modelJsonText: string;
  mocBytes: ArrayBuffer;
  textures: Array<{ mime: string; bytes: ArrayBuffer }>;
  textureSlots: number[];
  role: "lena" | "all";
}

const MAX_MODEL_FILES = 600;
const MAX_MODEL_TOTAL_BYTES = 80 * 1024 * 1024;
const MAX_MODEL_JSON_BYTES = 2 * 1024 * 1024;
const MAX_MODEL_TEXTURES = 16;
const MAX_TEXTURE_BYTES = 24 * 1024 * 1024;
const SANDBOX_BOOT_TIMEOUT_MS = 8_000;

// 进程级共享用户导入的 Core 文本与当前已验证的 .moc3 模型数据（仅保存在内存，执行严格隔离在 sandbox iframe 内）
let sharedCubismCoreText: string | null = null;
let sharedCubismModel: SharedCubismModelPayload | null = null;

/**
 * 隔离沙盒 HTML（运行在 `<iframe sandbox="allow-scripts">` 不透明 null origin 中）：
 * - 严格隔离主站 origin（零父页面 DOM / localStorage / Cookie 权限），并施加 `base-uri/form-action/object-src/frame-src 'none'` 与 `'wasm-unsafe-eval'` CSP；
 * - 仅允许导入官方 Live2D Cubism SDK 发布的 `live2dcubismcore.min.js`，每个沙盒实例仅接受单次初始化；
 * - 严格校验 `e.source === window.parent` 与 `gen` 代际号，杜绝异步竞态；
 * - 正确读取 `Live2DCubismCore.Utils` / `0x01/0x02/0x04/0x08` 标志位、使用 `blendFuncSeparate` 保护透明画布 Alpha；
 * - 连续 Alpha Mask FBO 裁剪（支持正向/反向遮罩与遮罩透明度）、`model.canvasinfo` 自适应缩放、支持隐藏时暂停 rAF。
 */
const SANDBOX_CUBISM_HTML = `<!doctype html>
<html>
<head>
<meta charset="utf-8" />
<meta http-equiv="Content-Security-Policy" content="default-src 'none'; base-uri 'none'; form-action 'none'; object-src 'none'; frame-src 'none'; script-src 'unsafe-inline' 'wasm-unsafe-eval' blob:; img-src blob:; connect-src blob:; style-src 'unsafe-inline';" />
<style>
html,body{margin:0;padding:0;width:100%;height:100%;overflow:hidden;background:transparent;}
canvas{width:100%;height:100%;display:block;}
</style>
</head>
<body>
<canvas id="c"></canvas>
<script>
(function(){
  let activeGen = 0;
  let initAccepted = false;
  let failed = false;
  let paused = false;
  let gl = null;
  let model = null;
  let moc = null;
  let textures = [];
  let uniqueTextures = [];
  let uvBufs = [];
  let idxBufs = [];
  let prog = null, vs = null, fs = null, posBuf = null;
  let dummyMaskTex = null, maskFbo = null, maskTex = null, maskW = 0, maskH = 0, maskSupported = false;
  let rafId = 0;
  let renderFn = null;
  let nextBlink = 2.4, blinkStart = -1;
  const state = { mood: 'neutral', speaking: false, px: 0, py: 0, tapTime: -10 };

  const notify = (type, gen, detail) => {
    try { window.parent.postMessage({ source: 'lena-live2d-sandbox', type, gen, detail }, '*'); } catch(e){}
  };
  const cleanup = () => {
    if (rafId) { cancelAnimationFrame(rafId); rafId = 0; }
    renderFn = null;
    if (gl) {
      for (const t of uniqueTextures) { try { gl.deleteTexture(t); } catch(e){} }
      uniqueTextures = [];
      textures = [];
      for (const b of uvBufs) { if (b) { try { gl.deleteBuffer(b); } catch(e){} } }
      uvBufs = [];
      for (const b of idxBufs) { if (b) { try { gl.deleteBuffer(b); } catch(e){} } }
      idxBufs = [];
      if (posBuf) { gl.deleteBuffer(posBuf); posBuf = null; }
      if (maskFbo) { gl.deleteFramebuffer(maskFbo); maskFbo = null; }
      if (maskTex) { gl.deleteTexture(maskTex); maskTex = null; }
      if (dummyMaskTex) { gl.deleteTexture(dummyMaskTex); dummyMaskTex = null; }
      maskW = 0; maskH = 0; maskSupported = false;
      if (prog) { gl.deleteProgram(prog); prog = null; }
      if (vs) { gl.deleteShader(vs); vs = null; }
      if (fs) { gl.deleteShader(fs); fs = null; }
    }
    try { model && model.release && model.release(); } catch(e){}
    try { moc && moc.release && moc.release(); } catch(e){}
    model = null; moc = null;
  };
  const fail = (gen, msg) => {
    if (gen !== activeGen || failed) return;
    failed = true;
    cleanup();
    notify('error', gen, String(msg || 'unknown'));
  };

  async function boot(payload, gen) {
    activeGen = gen;
    failed = false;
    cleanup();
    try {
      if (!window.Live2DCubismCore) {
        const blob = new Blob([payload.coreText], { type: 'application/javascript' });
        const url = URL.createObjectURL(blob);
        try {
          await new Promise((resolve, reject) => {
            const s = document.createElement('script');
            s.src = url;
            s.onload = () => resolve();
            s.onerror = () => reject(new Error('core load failed'));
            document.head.appendChild(s);
          });
        } finally { URL.revokeObjectURL(url); }
      }
      if (gen !== activeGen) return;
      if (!window.Live2DCubismCore) { fail(gen, 'No Live2DCubismCore'); return; }

      const canvas = document.getElementById('c');
      canvas.addEventListener('webglcontextlost', (e) => { e.preventDefault(); fail(gen, 'webglcontextlost'); }, { once: true });
      gl = canvas.getContext('webgl2', { alpha: true, premultipliedAlpha: true, antialias: true })
        || canvas.getContext('webgl', { alpha: true, premultipliedAlpha: true, antialias: true });
      if (!gl) { fail(gen, 'No WebGL'); return; }
      while (gl.getError() !== gl.NO_ERROR) {}

      moc = window.Live2DCubismCore.Moc.fromArrayBuffer(payload.mocBytes);
      if (!moc) { fail(gen, 'moc parse failed'); return; }
      model = window.Live2DCubismCore.Model.fromMoc(moc);
      if (!model) { fail(gen, 'model create failed'); return; }

      const MAX_TEX_DIM = 4096;
      const MAX_TOTAL_PIXELS = 32000000;
      let totalPixels = 0;
      uniqueTextures = [];
      for (const texItem of payload.textures) {
        if (gen !== activeGen) { cleanup(); return; }
        const b = new Blob([texItem.bytes], { type: texItem.mime || 'image/png' });
        const u = URL.createObjectURL(b);
        try {
          const img = await new Promise((resolve, reject) => {
            const el = new Image();
            el.onload = () => resolve(el);
            el.onerror = () => reject(new Error('texture decode failed'));
            el.src = u;
          });
          if (gen !== activeGen) { cleanup(); return; }
          const nw = img.naturalWidth || 0;
          const nh = img.naturalHeight || 0;
          if (nw <= 0 || nh <= 0 || nw > MAX_TEX_DIM || nh > MAX_TEX_DIM) {
            fail(gen, 'texture dimension out of bounds'); return;
          }
          totalPixels += nw * nh;
          if (totalPixels > MAX_TOTAL_PIXELS) {
            fail(gen, 'texture pixel budget exceeded'); return;
          }
          const tex = gl.createTexture();
          gl.bindTexture(gl.TEXTURE_2D, tex);
          gl.pixelStorei(gl.UNPACK_FLIP_Y_WEBGL, true);
          gl.pixelStorei(gl.UNPACK_PREMULTIPLY_ALPHA_WEBGL, true);
          gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, gl.RGBA, gl.UNSIGNED_BYTE, img);
          gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR);
          gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.LINEAR);
          gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE);
          gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE);
          uniqueTextures.push(tex);
        } finally { URL.revokeObjectURL(u); }
      }
      if (gen !== activeGen) { cleanup(); return; }
      const slots = Array.isArray(payload.textureSlots) ? payload.textureSlots : uniqueTextures.map((_, idx) => idx);
      textures = slots.map((idx) => uniqueTextures[idx] || null);

      const compileShader = (type, src) => {
        const s = gl.createShader(type);
        gl.shaderSource(s, src);
        gl.compileShader(s);
        if (!gl.getShaderParameter(s, gl.COMPILE_STATUS)) throw new Error('shader compile failed');
        return s;
      };
      vs = compileShader(gl.VERTEX_SHADER,
        'attribute vec2 aPos; attribute vec2 aUv; uniform vec2 uScale; uniform vec2 uOffset; varying vec2 vUv;' +
        'void main(){ vUv = aUv; gl_Position = vec4(aPos * uScale + uOffset, 0.0, 1.0); }');
      fs = compileShader(gl.FRAGMENT_SHADER,
        'precision mediump float; uniform sampler2D uTex; uniform sampler2D uMaskTex; uniform float uAlpha;' +
        'uniform int uUseMask; uniform int uInvertMask; uniform vec2 uViewport; varying vec2 vUv;' +
        'void main(){ vec4 c = texture2D(uTex, vUv) * uAlpha;' +
        'if (uUseMask == 1) { float m = texture2D(uMaskTex, gl_FragCoord.xy / uViewport).a; float k = (uInvertMask == 1) ? (1.0 - m) : m; c *= k; }' +
        'gl_FragColor = c; }');
      prog = gl.createProgram();
      gl.attachShader(prog, vs); gl.attachShader(prog, fs); gl.linkProgram(prog);
      if (!gl.getProgramParameter(prog, gl.LINK_STATUS)) { fail(gen, 'program link failed'); return; }
      gl.useProgram(prog);

      const aPos = gl.getAttribLocation(prog, 'aPos');
      const aUv = gl.getAttribLocation(prog, 'aUv');
      const uTexLoc = gl.getUniformLocation(prog, 'uTex');
      const uMaskTexLoc = gl.getUniformLocation(prog, 'uMaskTex');
      const uScale = gl.getUniformLocation(prog, 'uScale');
      const uOffset = gl.getUniformLocation(prog, 'uOffset');
      const uAlpha = gl.getUniformLocation(prog, 'uAlpha');
      const uUseMask = gl.getUniformLocation(prog, 'uUseMask');
      const uInvertMask = gl.getUniformLocation(prog, 'uInvertMask');
      const uViewport = gl.getUniformLocation(prog, 'uViewport');
      gl.uniform1i(uTexLoc, 0);
      gl.uniform1i(uMaskTexLoc, 1);

      const drawables = model.drawables;
      posBuf = gl.createBuffer();
      uvBufs = new Array(drawables.count);
      idxBufs = new Array(drawables.count);
      for (let i = 0; i < drawables.count; i++) {
        const vUv = drawables.vertexUvs[i];
        const indices = drawables.indices[i];
        if (vUv && vUv.length) {
          const b = gl.createBuffer();
          gl.bindBuffer(gl.ARRAY_BUFFER, b);
          gl.bufferData(gl.ARRAY_BUFFER, vUv, gl.STATIC_DRAW);
          uvBufs[i] = b;
        }
        if (indices && indices.length) {
          const ib = gl.createBuffer();
          gl.bindBuffer(gl.ELEMENT_ARRAY_BUFFER, ib);
          gl.bufferData(gl.ELEMENT_ARRAY_BUFFER, indices, gl.STATIC_DRAW);
          idxBufs[i] = ib;
        }
      }

      dummyMaskTex = gl.createTexture();
      gl.activeTexture(gl.TEXTURE1);
      gl.bindTexture(gl.TEXTURE_2D, dummyMaskTex);
      gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, 1, 1, 0, gl.RGBA, gl.UNSIGNED_BYTE, new Uint8Array([0, 0, 0, 0]));
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.NEAREST);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.NEAREST);
      gl.activeTexture(gl.TEXTURE0);
      if (gl.getError() !== gl.NO_ERROR) { fail(gen, 'gl init resource error'); return; }

      const ensureMaskFbo = (w, h) => {
        const tw = Math.max(1, Math.min(w, 1024));
        const th = Math.max(1, Math.min(h, 1024));
        if (maskFbo && maskW === tw && maskH === th) return;
        if (maskFbo) gl.deleteFramebuffer(maskFbo);
        if (maskTex) gl.deleteTexture(maskTex);
        maskTex = gl.createTexture();
        gl.activeTexture(gl.TEXTURE1);
        gl.bindTexture(gl.TEXTURE_2D, maskTex);
        gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, tw, th, 0, gl.RGBA, gl.UNSIGNED_BYTE, null);
        gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR);
        gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.LINEAR);
        gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE);
        gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE);
        gl.bindTexture(gl.TEXTURE_2D, dummyMaskTex);
        maskFbo = gl.createFramebuffer();
        gl.bindFramebuffer(gl.FRAMEBUFFER, maskFbo);
        gl.framebufferTexture2D(gl.FRAMEBUFFER, gl.COLOR_ATTACHMENT0, gl.TEXTURE_2D, maskTex, 0);
        maskSupported = gl.checkFramebufferStatus(gl.FRAMEBUFFER) === gl.FRAMEBUFFER_COMPLETE;
        gl.bindFramebuffer(gl.FRAMEBUFFER, null);
        gl.activeTexture(gl.TEXTURE0);
        maskW = tw; maskH = th;
      };

      const ci = model.canvasinfo || {};
      const ppu = Number(ci.PixelsPerUnit) > 0 ? Number(ci.PixelsPerUnit) : 1;
      let modelW = (Number(ci.CanvasWidth) || 0) / ppu;
      let modelH = (Number(ci.CanvasHeight) || 0) / ppu;
      let modelCx = modelW * 0.5 - (Number(ci.CanvasOriginX) || 0) / ppu;
      let modelCy = (Number(ci.CanvasOriginY) || 0) / ppu - modelH * 0.5;
      if (!(modelW > 0.05 && modelH > 0.05)) {
        model.update();
        let minX = Infinity, maxX = -Infinity, minY = Infinity, maxY = -Infinity;
        for (let i = 0; i < drawables.count; i++) {
          const vp = drawables.vertexPositions[i];
          if (!vp) continue;
          for (let j = 0; j < vp.length; j += 2) {
            if (vp[j] < minX) minX = vp[j];
            if (vp[j] > maxX) maxX = vp[j];
            if (vp[j + 1] < minY) minY = vp[j + 1];
            if (vp[j + 1] > maxY) maxY = vp[j + 1];
          }
        }
        if (isFinite(minX) && maxX > minX && maxY > minY) {
          modelW = maxX - minX;
          modelH = maxY - minY;
          modelCx = (minX + maxX) * 0.5;
          modelCy = (minY + maxY) * 0.5;
        } else {
          modelW = 1.6; modelH = 1.6; modelCx = 0; modelCy = 0.08;
        }
      }

      const coreUtils = window.Live2DCubismCore.Utils || {};
      const isAdditive = (cf) => coreUtils.hasBlendAdditiveBit ? coreUtils.hasBlendAdditiveBit(cf) : ((cf & 0x01) !== 0);
      const isMultiplicative = (cf) => coreUtils.hasBlendMultiplicativeBit ? coreUtils.hasBlendMultiplicativeBit(cf) : ((cf & 0x02) !== 0);
      const isInvertedMask = (cf) => coreUtils.hasIsInvertedMaskBit ? coreUtils.hasIsInvertedMaskBit(cf) : ((cf & 0x08) !== 0);

      const paramIdx = new Map();
      const params = model.parameters;
      for (let i = 0; i < params.count; i++) paramIdx.set(params.ids[i], i);
      const setParam = (id, v) => {
        const idx = paramIdx.get(id);
        if (idx === undefined) return;
        params.values[idx] = Math.max(params.minimumValues[idx], Math.min(params.maximumValues[idx], v));
      };
      const orderIdx = Array.from({ length: drawables.count }, (_, i) => i);

      const drawOne = (i) => {
        const indices = drawables.indices[i];
        // 合法的空几何 drawable（0 三角形）显式跳过，不与残缺资源混淆
        if (!indices || !indices.length) return 'skip';
        const tex = textures[drawables.textureIndices[i]];
        const vPos = drawables.vertexPositions[i];
        const uvb = uvBufs[i];
        const idxb = idxBufs[i];
        if (!tex || !vPos || !uvb || !idxb) return 'err';
        gl.activeTexture(gl.TEXTURE0);
        gl.bindTexture(gl.TEXTURE_2D, tex);
        gl.uniform1f(uAlpha, drawables.opacities[i]);
        gl.bindBuffer(gl.ARRAY_BUFFER, posBuf);
        gl.bufferData(gl.ARRAY_BUFFER, vPos, gl.DYNAMIC_DRAW);
        gl.enableVertexAttribArray(aPos);
        gl.vertexAttribPointer(aPos, 2, gl.FLOAT, false, 0, 0);
        gl.bindBuffer(gl.ARRAY_BUFFER, uvb);
        gl.enableVertexAttribArray(aUv);
        gl.vertexAttribPointer(aUv, 2, gl.FLOAT, false, 0, 0);
        gl.bindBuffer(gl.ELEMENT_ARRAY_BUFFER, idxb);
        gl.drawElements(gl.TRIANGLES, indices.length, gl.UNSIGNED_SHORT, 0);
        return 'ok';
      };

      let notifiedReady = false;
      const frame = (nowMs) => {
        rafId = 0;
        if (gen !== activeGen || failed || !gl || !model) return;
        try {
          const dpr = Math.min(window.devicePixelRatio || 1, 2);
          const w = Math.max(1, Math.floor((canvas.clientWidth || 300) * dpr));
          const h = Math.max(1, Math.floor((canvas.clientHeight || 400) * dpr));
          if (canvas.width !== w || canvas.height !== h) { canvas.width = w; canvas.height = h; }
          ensureMaskFbo(w, h);

          const t = nowMs / 1000;
          const tapDt = t - state.tapTime;
          const tapNod = tapDt >= 0 && tapDt < 0.45 ? Math.sin(tapDt * Math.PI * 2.2) * (1 - tapDt / 0.45) : 0;
          if (blinkStart < 0 && t >= nextBlink) blinkStart = t;
          let eyeOpen = 1.0;
          if (blinkStart >= 0) {
            const bp = (t - blinkStart) / 0.14;
            if (bp >= 1) { blinkStart = -1; nextBlink = t + 2.6 + Math.random() * 2.8; }
            else eyeOpen = 1.0 - Math.sin(bp * Math.PI);
          }
          const mouthOpen = state.speaking ? Math.abs(Math.sin(t * 11.5) * 0.65 + Math.sin(t * 17.2) * 0.35) * 0.85 : 0.0;
          const mouthForm = state.mood === 'smile' || state.mood === 'smile-blush' ? 1.0 : (state.mood === 'sad' || state.mood === 'angry' ? -0.6 : 0.15);

          setParam('ParamBreath', 0.5 + 0.5 * Math.sin(t * 1.65));
          setParam('ParamAngleX', state.px * 22 + Math.sin(t * 0.8) * 4);
          setParam('ParamAngleY', -state.py * 16 + tapNod * 18);
          setParam('ParamAngleZ', Math.sin(t * 0.65) * 5 - state.px * 6);
          setParam('ParamBodyAngleX', state.px * 6 + Math.sin(t * 0.7) * 2.5);
          setParam('ParamEyeLOpen', eyeOpen);
          setParam('ParamEyeROpen', eyeOpen);
          setParam('ParamEyeBallX', state.px * 0.85);
          setParam('ParamEyeBallY', -state.py * 0.7);
          setParam('ParamMouthOpenY', mouthOpen);
          setParam('ParamMouthForm', mouthForm);
          model.update();

          const aspect = w / Math.max(1, h);
          const unitScale = Math.min(1.92 / modelH, (1.92 * aspect) / modelW);
          const sx = unitScale / aspect;
          const sy = unitScale;
          gl.uniform2f(uScale, sx, sy);
          gl.uniform2f(uOffset, -modelCx * sx, -modelCy * sy);

          gl.bindFramebuffer(gl.FRAMEBUFFER, null);
          gl.viewport(0, 0, w, h);
          gl.clearColor(0, 0, 0, 0);
          gl.clear(gl.COLOR_BUFFER_BIT);
          gl.enable(gl.BLEND);
          gl.disable(gl.CULL_FACE);

          const cFlags = drawables.constantFlags || [];
          const maskCounts = drawables.maskCounts || [];
          const masks = drawables.masks || [];
          orderIdx.sort((a, b) => drawables.renderOrders[a] - drawables.renderOrders[b]);
          let drewMain = 0;
          for (let k = 0; k < orderIdx.length; k++) {
            const i = orderIdx[k];
            const op = drawables.opacities[i];
            if (op <= 0.004 || !(drawables.dynamicFlags[i] & 1)) continue;
            const cf = cFlags[i] || 0;
            const mc = maskCounts[i] || 0;
            if (mc > 0) {
              const maskList = masks[i];
              if (!maskList || maskList.length < mc || !maskSupported || !maskFbo) {
                fail(gen, 'mask resources or framebuffer invalid');
                return;
              }
              gl.activeTexture(gl.TEXTURE1);
              gl.bindTexture(gl.TEXTURE_2D, dummyMaskTex);
              gl.bindFramebuffer(gl.FRAMEBUFFER, maskFbo);
              gl.viewport(0, 0, maskW, maskH);
              gl.clearColor(0, 0, 0, 0);
              gl.clear(gl.COLOR_BUFFER_BIT);
              gl.uniform1i(uUseMask, 0);
              gl.blendFuncSeparate(gl.ONE, gl.ONE_MINUS_SRC_ALPHA, gl.ONE, gl.ONE_MINUS_SRC_ALPHA);
              for (let m = 0; m < mc; m++) {
                const mi = maskList[m];
                if (mi < 0 || mi >= drawables.count || drawOne(mi) !== 'ok') {
                  fail(gen, 'mask drawable invalid: ' + mi);
                  return;
                }
              }

              gl.bindFramebuffer(gl.FRAMEBUFFER, null);
              gl.viewport(0, 0, w, h);
              gl.activeTexture(gl.TEXTURE1);
              gl.bindTexture(gl.TEXTURE_2D, maskTex);
              gl.uniform1i(uUseMask, 1);
              gl.uniform1i(uInvertMask, isInvertedMask(cf) ? 1 : 0);
              gl.uniform2f(uViewport, w, h);
            } else {
              gl.activeTexture(gl.TEXTURE1);
              gl.bindTexture(gl.TEXTURE_2D, dummyMaskTex);
              gl.uniform1i(uUseMask, 0);
            }
            if (isAdditive(cf)) {
              gl.blendFuncSeparate(gl.ONE, gl.ONE, gl.ZERO, gl.ONE);
            } else if (isMultiplicative(cf)) {
              gl.blendFuncSeparate(gl.DST_COLOR, gl.ONE_MINUS_SRC_ALPHA, gl.ZERO, gl.ONE);
            } else {
              gl.blendFuncSeparate(gl.ONE, gl.ONE_MINUS_SRC_ALPHA, gl.ONE, gl.ONE_MINUS_SRC_ALPHA);
            }
            const mainRes = drawOne(i);
            if (mainRes === 'err') {
              fail(gen, 'main drawable missing texture or buffer: ' + i);
              return;
            }
            if (mainRes === 'ok') drewMain++;
          }

          if (!notifiedReady) {
            const glErr = gl.getError();
            if (drewMain <= 0 || glErr !== gl.NO_ERROR) {
              fail(gen, 'first frame invalid: drew=' + drewMain + ' glErr=' + glErr);
              return;
            }
            notifiedReady = true;
            notify('ready', gen, 'ok');
          }
          if (!paused) {
            rafId = requestAnimationFrame(frame);
          }
        } catch (err) {
          fail(gen, err && err.message ? err.message : String(err));
        }
      };
      renderFn = frame;
      rafId = requestAnimationFrame(frame);
    } catch (err) {
      fail(gen, err && err.message ? err.message : String(err));
    }
  }

  window.addEventListener('message', (e) => {
    if (e.source !== window.parent) return;
    const d = e.data;
    if (!d || typeof d !== 'object') return;
    if (d.type === 'init' && d.payload && typeof d.gen === 'number') {
      if (initAccepted) return;
      initAccepted = true;
      paused = false;
      void boot(d.payload, d.gen);
    } else if (d.type === 'state') {
      state.mood = typeof d.mood === 'string' ? d.mood : 'neutral';
      state.speaking = !!d.speaking;
      state.px = Number(d.px) || 0;
      state.py = Number(d.py) || 0;
    } else if (d.type === 'tap') {
      state.tapTime = performance.now() / 1000;
    } else if (d.type === 'pause') {
      paused = !!d.paused;
      if (paused && rafId) {
        cancelAnimationFrame(rafId);
        rafId = 0;
      } else if (!paused && !failed && renderFn && !rafId) {
        rafId = requestAnimationFrame(renderFn);
      }
    } else if (d.type === 'dispose') {
      activeGen++;
      paused = true;
      cleanup();
    }
  });
  notify('loaded', 0, 'ok');
})();
</script>
</body>
</html>`;

export interface Live2dProState {
  enabled: boolean;
  spriteSrc: string | null;
  mood: string;
  speaking: boolean;
  weather: Live2dWeatherKind;
  useCubismForCurrent: boolean;
}

/**
 * Web 端 Live2D Pro 双核渲染控制器：
 * - 核 A（延迟初始化 WebGL + Premultiplied Alpha + 独立 2D 降级画布）：14×28 顶点网格变形 + 场景天气粒子；
 * - 核 B（严格隔离 `sandbox="allow-scripts"` iframe，不透明 null origin，零主页面权限）：
 *   支持首帧就绪后才切换显示、原子模型试跑替换（失败完整保留旧模型与核 A）、隐藏时自动暂停 rAF。
 */
export class WebLive2dProController {
  readonly weatherCanvas: HTMLCanvasElement;
  readonly meshCanvas: HTMLDivElement;
  readonly cubismFrame: HTMLDivElement;

  private activeMeshCanvas: HTMLCanvasElement;
  private rigCanvas: HTMLCanvasElement;
  private rigCtx: CanvasRenderingContext2D | null = null;
  private activeRig: LoadedWebRig | null = null;
  private spriteLoadSeq = 0;
  private rigAbort: AbortController | null = null;
  private weatherCtx: CanvasRenderingContext2D | null = null;
  private meshGl: WebGLRenderingContext | null = null;
  private meshProg: WebGLProgram | null = null;
  private meshVs: WebGLShader | null = null;
  private meshFs: WebGLShader | null = null;
  private meshPosBuf: WebGLBuffer | null = null;
  private meshUvBuf: WebGLBuffer | null = null;
  private meshIdxBuf: WebGLBuffer | null = null;
  private meshTex: WebGLTexture | null = null;
  private meshAPos = -1;
  private meshAUv = -1;
  private meshUAlpha: WebGLUniformLocation | null = null;
  private meshTexW = 760;
  private meshTexH = 1250;
  private meshIndexCount = 0;
  private meshVerts: Float32Array;
  private meshCols = 12;
  private meshRows = 22;
  private meshInited = false;
  private meshLoadedSrc = "";
  private meshReady = false;
  private meshFallback2d: CanvasRenderingContext2D | null = null;
  private meshFallbackImg: HTMLImageElement | null = null;

  private readonly headAngleSpring = new Live2dSpring1D(72, 9.5);
  private readonly headNodSpring = new Live2dSpring1D(95, 11.5);
  private readonly coatSwaySpring = new Live2dSpring1D(38, 5.6);
  private readonly lipSync = new WebSpeechLipSyncDriver();
  private headAngleDeg = 0;
  private headNodNorm = 0;
  private coatSwayNorm = 0;
  private mouthLevel = 0;
  private tapCount = 0;

  private sandboxIframe: HTMLIFrameElement | null = null;
  private nextGen = 0;
  private liveSandboxGen = 0;
  private importEpoch = 0;
  private coreLoadEpoch = 0;
  private coreVersion = 0;
  private isStaging = false;
  private sandboxLoaded = false;
  private sandboxReady = false;
  private sandboxFailed = false;
  private sandboxPaused = false;
  private sandboxBootTimer: number | undefined;
  private sandboxBootedModelName = "";
  private activeStagingCleanup: (() => void) | null = null;
  private onMessageBound: (e: MessageEvent) => void;

  private rafId = 0;
  private startMs = 0;
  private lastMs = 0;
  private nextBlinkSec = 2.4;
  private blinkPhase = -1;
  private doubleBlink = false;
  private blinkAmt = 0;
  private entryMs = 0;

  private targetPx = 0;
  private targetPy = 0;
  private px = 0;
  private py = 0;
  private bgTarget: HTMLElement | null = null;
  private particles: Particle[] = [];
  private state: Live2dProState = {
    enabled: false,
    spriteSrc: null,
    mood: "neutral",
    speaking: false,
    weather: "none",
    useCubismForCurrent: false,
  };
  private destroyed = false;

  constructor(bgElement: HTMLElement | null) {
    this.bgTarget = bgElement;
    this.weatherCanvas = document.createElement("canvas");
    this.weatherCanvas.className = "gal-live2d-weather";
    this.weatherCanvas.setAttribute("aria-hidden", "true");
    this.weatherCanvas.hidden = true;

    this.meshCanvas = document.createElement("div");
    this.meshCanvas.className = "gal-live2d-mesh";
    this.meshCanvas.setAttribute("aria-hidden", "true");
    this.meshCanvas.hidden = true;
    this.activeMeshCanvas = this.createInnerMeshCanvas();
    this.rigCanvas = this.createInnerMeshCanvas();
    this.rigCanvas.hidden = true;
    this.meshCanvas.append(this.activeMeshCanvas, this.rigCanvas);

    this.cubismFrame = document.createElement("div");
    this.cubismFrame.className = "gal-live2d-cubism";
    this.cubismFrame.setAttribute("aria-hidden", "true");
    this.cubismFrame.hidden = true;

    this.meshVerts = new Float32Array((this.meshCols + 1) * (this.meshRows + 1) * 2);

    this.onMessageBound = (e: MessageEvent) => {
      if (this.destroyed || !this.sandboxIframe || e.source !== this.sandboxIframe.contentWindow) return;
      const d = e.data as { source?: string; type?: string; gen?: number } | null;
      if (!d || d.source !== "lena-live2d-sandbox") return;
      if (d.type === "loaded") {
        // 单次握手保护：每个沙盒实例仅接受一次 loaded 并推送初始化载荷，防止重复触发 init
        if (this.sandboxLoaded) return;
        this.sandboxLoaded = true;
        this.pushModelToSandbox();
      } else if (d.type === "ready" && d.gen === this.liveSandboxGen) {
        this.clearBootTimer();
        this.sandboxFailed = false;
        this.sandboxReady = true;
        this.pushStateToSandbox();
        this.syncLayerVisibility();
      } else if (d.type === "error" && d.gen === this.liveSandboxGen) {
        this.clearBootTimer();
        this.sandboxFailed = true;
        this.sandboxReady = false;
        this.teardownSandboxIframe();
        this.syncLayerVisibility();
      }
    };
    window.addEventListener("message", this.onMessageBound);
  }

  private createInnerMeshCanvas(): HTMLCanvasElement {
    const c = document.createElement("canvas");
    c.className = "gal-live2d-mesh-el";
    c.setAttribute("aria-hidden", "true");
    return c;
  }

  private switchMeshTo2dFallback(): void {
    this.disposeMeshGlResources();
    const fresh = this.createInnerMeshCanvas();
    this.activeMeshCanvas.replaceWith(fresh);
    this.activeMeshCanvas = fresh;
    this.meshFallback2d = fresh.getContext?.("2d") ?? null;
  }

  private clearBootTimer(): void {
    if (this.sandboxBootTimer !== undefined) {
      window.clearTimeout(this.sandboxBootTimer);
      this.sandboxBootTimer = undefined;
    }
  }

  hasCubismCore(): boolean {
    return Boolean(sharedCubismCoreText && sharedCubismCoreText.length >= 10_000);
  }

  hasLoadedCubismModel(): boolean {
    return Boolean(sharedCubismCoreText && sharedCubismModel && !this.sandboxFailed);
  }

  isCubismReady(): boolean {
    return this.hasLoadedCubismModel() && this.sandboxReady;
  }

  getCubismModelName(): string {
    return sharedCubismModel?.name ?? "";
  }

  getCubismRole(): "lena" | "all" {
    return sharedCubismModel?.role ?? "lena";
  }

  setCubismRole(role: "lena" | "all"): void {
    if (sharedCubismModel) sharedCubismModel.role = role;
  }

  clearCubismModel(): void {
    this.importEpoch += 1;
    this.activeStagingCleanup?.();
    this.activeStagingCleanup = null;
    sharedCubismModel = null;
    this.sandboxBootedModelName = "";
    this.sandboxFailed = false;
    this.sandboxReady = false;
    this.teardownSandboxIframe();
    this.cubismFrame.hidden = true;
    this.syncLayerVisibility();
  }

  async loadCubismCoreFile(file: File): Promise<void> {
    if (this.destroyed) return;
    if (file.size < 10_000 || file.size > 3 * 1024 * 1024) {
      throw new Error("live2dcubismcore.min.js 体积需在 10 KB – 3 MB 之间");
    }
    // 首次 await 前分配 Core 导入代际，防止较早发起但晚完成的 Core 读取逆序覆盖较新 Core
    const myCoreLoadEpoch = ++this.coreLoadEpoch;
    const text = await file.text();
    if (this.destroyed || myCoreLoadEpoch !== this.coreLoadEpoch) {
      throw new Error("Core 导入已被更新的操作取消");
    }
    if (!text.includes("Live2DCubismCore") || (!text.includes("csmGetVersion") && !text.includes("fromArrayBuffer"))) {
      throw new Error("所选文件不是有效的 Live2D Cubism Core 脚本");
    }
    // 取消任何正在进行的旧 Core 候选模型试跑，递增代际防止旧试跑反向提交
    this.importEpoch += 1;
    this.coreVersion += 1;
    this.activeStagingCleanup?.();
    this.activeStagingCleanup = null;
    sharedCubismCoreText = text;
    this.sandboxFailed = false;
    this.sandboxReady = false;
    this.sandboxBootedModelName = "";
    this.teardownSandboxIframe();
    // 立即恢复核 A 显示，避免重载 Core 期间角色空白
    this.syncLayerVisibility();
    if (sharedCubismModel && this.state.enabled && this.state.useCubismForCurrent) {
      this.ensureSandboxMounted();
    }
  }

  async loadCubismModelFiles(files: FileList | File[]): Promise<string> {
    if (this.destroyed) throw new Error("页面已离开");
    if (!this.hasCubismCore() || !sharedCubismCoreText) {
      throw new Error("请先通过独立入口导入官方 live2dcubismcore.min.js（模型包不自动执行 JS）");
    }
    const myEpoch = ++this.importEpoch;
    const myCoreVersion = this.coreVersion;
    const coreSnapshot = sharedCubismCoreText;
    this.activeStagingCleanup?.();
    this.activeStagingCleanup = null;
    const assertStillCurrent = () => {
      if (this.destroyed) throw new Error("页面已离开");
      if (myEpoch !== this.importEpoch || myCoreVersion !== this.coreVersion) {
        throw new Error("模型导入已被更新的操作取消");
      }
    };

    const list = Array.from(files);
    if (list.length > MAX_MODEL_FILES) {
      throw new Error(`模型文件夹条目超过 ${MAX_MODEL_FILES} 上限`);
    }
    let totalFilesBytes = 0;
    const byRel = new Map<string, File>();
    const byBase = new Map<string, File[]>();
    for (const f of list) {
      totalFilesBytes += f.size;
      if (totalFilesBytes > MAX_MODEL_TOTAL_BYTES) {
        throw new Error("模型资源累计体积超过 80 MB 上限");
      }
      const lower = f.name.toLowerCase();
      if (lower.endsWith(".js") || lower.endsWith(".mjs") || lower.endsWith(".html") || lower.endsWith(".htm")) continue;
      const rel = ((f as File & { webkitRelativePath?: string }).webkitRelativePath || f.name).replace(/\\/g, "/").replace(/^\/+/, "");
      byRel.set(rel, f);
      const arr = byBase.get(f.name) ?? [];
      arr.push(f);
      byBase.set(f.name, arr);
    }

    const modelJsonEntry = list.find((f) => f.name.toLowerCase().endsWith(".model3.json"));
    if (!modelJsonEntry) {
      throw new Error("所选文件中未找到 .model3.json");
    }
    if (modelJsonEntry.size > MAX_MODEL_JSON_BYTES) {
      throw new Error(".model3.json 超过 2 MB 体积上限");
    }
    const modelJsonText = await modelJsonEntry.text();
    assertStillCurrent();
    const meta = JSON.parse(modelJsonText) as {
      FileReferences?: { Moc?: string; Textures?: string[] };
    };
    const refs = meta.FileReferences;
    if (!refs?.Moc || !Array.isArray(refs.Textures) || !refs.Textures.length) {
      throw new Error(".model3.json 缺少 FileReferences.Moc 或 Textures");
    }
    if (refs.Textures.length > MAX_MODEL_TEXTURES) {
      throw new Error(`模型贴图数量超过 ${MAX_MODEL_TEXTURES} 张上限`);
    }

    const jsonRel = ((modelJsonEntry as File & { webkitRelativePath?: string }).webkitRelativePath || modelJsonEntry.name)
      .replace(/\\/g, "/")
      .replace(/^\/+/, "");
    const baseDir = jsonRel.includes("/") ? jsonRel.slice(0, jsonRel.lastIndexOf("/") + 1) : "";
    const lookup = (rel: string): File | undefined => {
      const cleanRel = rel.replace(/\\/g, "/").replace(/^\/+/, "");
      const exact = byRel.get(baseDir + cleanRel) ?? byRel.get(cleanRel);
      if (exact) return exact;
      const base = cleanRel.split("/").pop() ?? "";
      const cands = byBase.get(base);
      return cands && cands.length === 1 ? cands[0] : undefined;
    };

    const mocFile = lookup(refs.Moc);
    if (!mocFile) throw new Error(`未找到骨骼文件：${refs.Moc}`);
    const mocBytes = await mocFile.arrayBuffer();
    assertStillCurrent();

    const uniqueTexMap = new Map<File, number>();
    const textures: Array<{ mime: string; bytes: ArrayBuffer }> = [];
    const textureSlots: number[] = [];
    for (const texRel of refs.Textures) {
      const tf = lookup(texRel);
      if (!tf) throw new Error(`未找到贴图文件：${texRel}`);
      const existingSlot = uniqueTexMap.get(tf);
      if (existingSlot !== undefined) {
        textureSlots.push(existingSlot);
        continue;
      }
      if (tf.size > MAX_TEXTURE_BYTES) {
        throw new Error(`单张贴图 ${texRel} 超过 24 MB 上限`);
      }
      const bytes = await tf.arrayBuffer();
      assertStillCurrent();
      const mime = tf.type || (texRel.toLowerCase().endsWith(".webp") ? "image/webp" : "image/png");
      const slot = textures.length;
      textures.push({ mime, bytes });
      uniqueTexMap.set(tf, slot);
      textureSlots.push(slot);
    }

    const candidate: SharedCubismModelPayload = {
      name: modelJsonEntry.name.replace(/\.model3\.json$/i, ""),
      modelJsonText,
      mocBytes,
      textures,
      textureSlots,
      role: sharedCubismModel?.role ?? "lena",
    };

    // 在独立隐藏试跑沙盒中完成解析与首帧渲染，成功后才原子替换旧模型与旧沙盒（失败 100% 保留旧模型与核 A）
    await this.stageAndCommitCandidate(candidate, coreSnapshot, myEpoch, myCoreVersion);
    return candidate.name;
  }

  private stageAndCommitCandidate(
    candidate: SharedCubismModelPayload,
    coreText: string,
    expectedEpoch: number,
    expectedCoreVersion: number,
  ): Promise<void> {
    this.activeStagingCleanup?.();
    this.activeStagingCleanup = null;

    return new Promise((resolve, reject) => {
      if (this.destroyed || expectedEpoch !== this.importEpoch || expectedCoreVersion !== this.coreVersion) {
        reject(new Error("模型导入已被更新的操作取消"));
        return;
      }
      // 候选代际与正式实例 liveSandboxGen 严格分离：试跑失败不破坏仍在运行的旧沙盒代际校验
      const stageGen = ++this.nextGen;
      const stagingIframe = this.createSandboxIframeElement();
      stagingIframe.style.opacity = "0";
      stagingIframe.style.position = "absolute";
      stagingIframe.style.inset = "0";
      this.isStaging = true;
      let settled = false;
      let sentInit = false;

      const cleanupStaging = (removeFromDom: boolean) => {
        window.removeEventListener("message", onStageMsg);
        window.clearTimeout(timer);
        this.isStaging = false;
        if (this.activeStagingCleanup === cancelActive) this.activeStagingCleanup = null;
        if (removeFromDom) {
          stagingIframe.contentWindow?.postMessage({ type: "dispose" }, "*");
          stagingIframe.removeAttribute("srcdoc");
          stagingIframe.remove();
          this.syncLayerVisibility();
        }
      };

      const cancelActive = () => {
        if (settled) return;
        settled = true;
        cleanupStaging(true);
        reject(new Error("模型导入已被取消"));
      };
      this.activeStagingCleanup = cancelActive;

      const timer = window.setTimeout(() => {
        if (settled) return;
        settled = true;
        cleanupStaging(true);
        reject(new Error("Live2D 模型初始化超时（8 秒），已保持原有模型"));
      }, SANDBOX_BOOT_TIMEOUT_MS);

      const onStageMsg = (e: MessageEvent) => {
        if (settled || e.source !== stagingIframe.contentWindow) return;
        const d = e.data as { source?: string; type?: string; gen?: number; detail?: string } | null;
        if (!d || d.source !== "lena-live2d-sandbox") return;
        if (d.type === "loaded") {
          if (sentInit) return;
          sentInit = true;
          this.sendInitMessage(stagingIframe, coreText, candidate, stageGen);
        } else if (d.type === "ready" && d.gen === stageGen) {
          settled = true;
          cleanupStaging(false);
          if (this.destroyed || expectedEpoch !== this.importEpoch || expectedCoreVersion !== this.coreVersion) {
            stagingIframe.contentWindow?.postMessage({ type: "dispose" }, "*");
            stagingIframe.removeAttribute("srcdoc");
            stagingIframe.remove();
            this.syncLayerVisibility();
            reject(new Error("模型导入已被更新的操作取消"));
            return;
          }
          // 首帧成功：原子提交新模型并保留最新角色绑定，移除旧 iframe 但原地保留 stagingIframe（严禁 replaceChildren 重建上下文）
          sharedCubismModel = { ...candidate, role: sharedCubismModel?.role ?? candidate.role };
          this.teardownSandboxIframe();
          stagingIframe.style.opacity = "";
          stagingIframe.style.position = "";
          stagingIframe.style.inset = "";
          this.sandboxIframe = stagingIframe;
          this.liveSandboxGen = stageGen;
          this.sandboxLoaded = true;
          this.sandboxReady = true;
          this.sandboxFailed = false;
          this.sandboxPaused = false;
          this.sandboxBootedModelName = candidate.name;
          this.pushStateToSandbox();
          this.syncLayerVisibility();
          resolve();
        } else if (d.type === "error" && d.gen === stageGen) {
          settled = true;
          cleanupStaging(true);
          reject(new Error(d.detail ? `模型初始化失败：${d.detail}` : "模型初始化失败，已保留原模型"));
        }
      };

      window.addEventListener("message", onStageMsg);
      // 保持宿主非 display:none（仅对试跑 iframe 设 opacity:0），防止 Firefox 等浏览器挂起隐藏 iframe 的 rAF
      this.cubismFrame.hidden = false;
      this.cubismFrame.append(stagingIframe);
    });
  }

  private createSandboxIframeElement(): HTMLIFrameElement {
    const iframe = document.createElement("iframe");
    iframe.className = "gal-live2d-cubism-iframe";
    iframe.setAttribute("sandbox", "allow-scripts");
    iframe.setAttribute("aria-hidden", "true");
    iframe.setAttribute("title", "Live2D Pro Model Stage");
    iframe.srcdoc = SANDBOX_CUBISM_HTML;
    return iframe;
  }

  private sendInitMessage(
    iframe: HTMLIFrameElement,
    coreText: string,
    model: SharedCubismModelPayload,
    gen: number,
  ): void {
    // 拷贝独立 ArrayBuffer 并通过 transfer list 零拷贝转移给沙盒，避免长期双份驻留且不清空父级缓存
    const mocCopy = model.mocBytes.slice(0);
    const texCopies = model.textures.map((t) => ({ mime: t.mime, bytes: t.bytes.slice(0) }));
    const transferables: Transferable[] = [mocCopy, ...texCopies.map((t) => t.bytes)];
    iframe.contentWindow?.postMessage(
      {
        type: "init",
        gen,
        payload: {
          coreText,
          modelJsonText: model.modelJsonText,
          mocBytes: mocCopy,
          textures: texCopies,
          textureSlots: model.textureSlots,
        },
      },
      "*",
      transferables,
    );
  }

  setPointer(nx: number, ny: number): void {
    if (this.destroyed) return;
    this.targetPx = Math.max(-1, Math.min(1, nx));
    this.targetPy = Math.max(-1, Math.min(1, ny));
  }

  triggerTap(): void {
    if (this.destroyed) return;
    this.tapCount += 1;
    const dir = this.tapCount % 2 === 0 ? 1 : -1;
    this.headAngleSpring.impulse(dir * 16);
    this.headNodSpring.impulse(0.075);
    if (!this.cubismFrame.hidden && this.sandboxReady) {
      this.sandboxIframe?.contentWindow?.postMessage({ type: "tap" }, "*");
    }
  }

  beginSpeech(text: string, rate = 1): void {
    if (this.destroyed) return;
    this.lipSync.begin(text, rate, performance.now() / 1000);
    this.updateState({ speaking: true });
  }

  notifySpeechBoundary(charIndex: number, charLength = 0): void {
    if (this.destroyed) return;
    this.lipSync.notifyBoundary(charIndex, charLength, performance.now() / 1000);
  }

  endSpeech(): void {
    if (this.destroyed) return;
    this.lipSync.end();
    this.updateState({ speaking: false });
  }

  updateState(next: Partial<Live2dProState>): void {
    if (this.destroyed) return;
    const prevEnabled = this.state.enabled;
    const prevWeather = this.state.weather;
    const prevSrc = this.state.spriteSrc;
    this.state = { ...this.state, ...next };

    if (this.state.enabled) {
      if (!this.weatherCtx) this.weatherCtx = this.weatherCanvas.getContext?.("2d") ?? null;
      if (!this.rigCtx) this.rigCtx = this.rigCanvas.getContext?.("2d") ?? null;
      if (!this.meshInited) this.initMeshWebGl();
    }

    if (this.state.weather !== prevWeather) {
      this.particles = makeParticles(this.state.weather);
    }
    if (!this.state.enabled) {
      if (prevEnabled || this.rigAbort) {
        this.spriteLoadSeq += 1;
        this.rigAbort?.abort();
        this.rigAbort = null;
      }
      if (!this.state.spriteSrc) {
        this.meshLoadedSrc = "";
        this.activeRig = null;
        this.meshReady = false;
        this.clearMeshCanvas();
      }
    } else if (this.state.spriteSrc !== prevSrc || (!prevEnabled && this.state.spriteSrc !== this.meshLoadedSrc) || (!prevEnabled && !this.meshReady)) {
      if (this.state.spriteSrc) {
        this.loadMeshSprite(this.state.spriteSrc);
      } else {
        this.spriteLoadSeq += 1;
        this.rigAbort?.abort();
        this.rigAbort = null;
        this.meshLoadedSrc = "";
        this.activeRig = null;
        this.meshReady = false;
        this.clearMeshCanvas();
      }
    }

    const wantCubism = this.state.enabled && this.state.useCubismForCurrent && this.hasLoadedCubismModel();
    if (wantCubism) {
      this.ensureSandboxMounted();
      if (this.sandboxReady) this.pushStateToSandbox();
    }
    this.syncLayerVisibility();

    if (!this.state.enabled && this.bgTarget) {
      this.bgTarget.style.transform = "";
    }

    if (this.state.enabled && !this.rafId && !this.destroyed) {
      this.startMs = performance.now();
      this.lastMs = this.startMs;
      this.rafId = requestAnimationFrame(this.tick);
    } else if (!this.state.enabled && this.rafId) {
      cancelAnimationFrame(this.rafId);
      this.rafId = 0;
    }
  }

  destroy(): void {
    this.destroyed = true;
    this.spriteLoadSeq += 1;
    this.rigAbort?.abort();
    this.rigAbort = null;
    this.activeRig = null;
    this.activeStagingCleanup?.();
    this.activeStagingCleanup = null;
    this.clearBootTimer();
    window.removeEventListener("message", this.onMessageBound);
    if (this.rafId) {
      cancelAnimationFrame(this.rafId);
      this.rafId = 0;
    }
    if (this.bgTarget) this.bgTarget.style.transform = "";
    this.teardownSandboxIframe();
    this.disposeMeshGlResources();
  }

  private disposeMeshGlResources(): void {
    if (this.meshGl) {
      const gl = this.meshGl;
      if (this.meshTex) { gl.deleteTexture(this.meshTex); this.meshTex = null; }
      if (this.meshPosBuf) { gl.deleteBuffer(this.meshPosBuf); this.meshPosBuf = null; }
      if (this.meshUvBuf) { gl.deleteBuffer(this.meshUvBuf); this.meshUvBuf = null; }
      if (this.meshIdxBuf) { gl.deleteBuffer(this.meshIdxBuf); this.meshIdxBuf = null; }
      if (this.meshProg) { gl.deleteProgram(this.meshProg); this.meshProg = null; }
      if (this.meshVs) { gl.deleteShader(this.meshVs); this.meshVs = null; }
      if (this.meshFs) { gl.deleteShader(this.meshFs); this.meshFs = null; }
      this.meshGl = null;
    }
    this.meshAPos = -1;
    this.meshAUv = -1;
    this.meshUAlpha = null;
  }

  private syncLayerVisibility(): void {
    if (this.destroyed) return;
    const active = this.state.enabled;
    const showWeather = active && this.state.weather !== "none";
    const wantCubism = active && this.state.useCubismForCurrent && this.hasLoadedCubismModel();
    // 核 B 首帧就绪前持续保留核 A 立绘，杜绝加载窗口角色消失
    const showCubism = wantCubism && this.sandboxReady;
    const showMesh = active && !showCubism && Boolean(this.state.spriteSrc);
    this.weatherCanvas.hidden = !showWeather;
    this.cubismFrame.hidden = !(wantCubism || this.isStaging);
    if (this.sandboxIframe) {
      this.sandboxIframe.style.visibility = showCubism ? "visible" : "hidden";
    }
    this.meshCanvas.hidden = !showMesh;

    // 隐藏核 B 时主动暂停沙盒内部 rAF，停止后台 GPU 开销
    if (this.sandboxIframe && this.sandboxReady) {
      const shouldPause = !showCubism;
      if (shouldPause !== this.sandboxPaused) {
        this.sandboxPaused = shouldPause;
        this.sandboxIframe.contentWindow?.postMessage({ type: "pause", paused: shouldPause }, "*");
      }
    }
  }

  private teardownSandboxIframe(): void {
    this.clearBootTimer();
    if (this.sandboxIframe) {
      this.sandboxIframe.contentWindow?.postMessage({ type: "dispose" }, "*");
      this.sandboxIframe.removeAttribute("srcdoc");
      this.sandboxIframe.remove();
      this.sandboxIframe = null;
    }
    this.sandboxLoaded = false;
    this.sandboxReady = false;
    this.sandboxPaused = false;
  }

  private ensureSandboxMounted(): void {
    if (this.destroyed || !sharedCubismCoreText || !sharedCubismModel || this.sandboxFailed) return;
    // 模型变更时严格销毁旧沙盒重建新实例，绝不向同一沙盒实例二次发送 init
    if (this.sandboxIframe && this.sandboxBootedModelName !== sharedCubismModel.name) {
      this.teardownSandboxIframe();
      this.syncLayerVisibility();
    }
    if (!this.sandboxIframe) {
      const iframe = this.createSandboxIframeElement();
      iframe.style.visibility = "hidden";
      this.sandboxLoaded = false;
      this.sandboxReady = false;
      this.sandboxPaused = false;
      this.sandboxBootedModelName = sharedCubismModel.name;
      const bootGen = ++this.nextGen;
      this.liveSandboxGen = bootGen;
      this.sandboxIframe = iframe;
      // 使用 append() 挂载正式 iframe，绝不 replaceChildren 误删正在试跑的候选 iframe
      this.cubismFrame.append(iframe);
      this.armLiveBootTimer(bootGen);
    }
  }

  private armLiveBootTimer(expectedGen: number): void {
    this.clearBootTimer();
    this.sandboxBootTimer = window.setTimeout(() => {
      if (this.destroyed || expectedGen !== this.liveSandboxGen || this.sandboxReady) return;
      this.sandboxFailed = true;
      this.teardownSandboxIframe();
      this.syncLayerVisibility();
    }, SANDBOX_BOOT_TIMEOUT_MS);
  }

  private pushModelToSandbox(): void {
    if (this.destroyed || !this.sandboxLoaded || !this.sandboxIframe || !sharedCubismCoreText || !sharedCubismModel) return;
    this.sandboxReady = false;
    this.sandboxBootedModelName = sharedCubismModel.name;
    // 复用 ensureSandboxMounted 已分配并绑定超时器的 liveSandboxGen，确保 8s 超时严格生效
    this.sendInitMessage(this.sandboxIframe, sharedCubismCoreText, sharedCubismModel, this.liveSandboxGen);
  }

  private pushStateToSandbox(): void {
    if (this.destroyed || !this.sandboxLoaded || !this.sandboxReady || this.sandboxFailed || this.sandboxPaused) return;
    this.sandboxIframe?.contentWindow?.postMessage(
      {
        type: "state",
        mood: this.state.mood,
        speaking: this.state.speaking,
        px: this.px,
        py: this.py,
      },
      "*",
    );
  }

  private initMeshWebGl(): void {
    this.meshInited = true;
    let gl: WebGLRenderingContext | null = null;
    try {
      gl = this.activeMeshCanvas.getContext("webgl", { alpha: true, premultipliedAlpha: true, antialias: true });
    } catch {
      gl = null;
    }
    if (!gl) {
      this.switchMeshTo2dFallback();
      return;
    }
    this.activeMeshCanvas.addEventListener("webglcontextlost", (e) => {
      e.preventDefault();
      if (this.destroyed) return;
      // 独立新画布承接 2D 降级，避免在已锁定 WebGL 的旧 canvas 上调用 getContext("2d") 返回 null
      this.switchMeshTo2dFallback();
    });
    const compile = (type: number, src: string): WebGLShader | null => {
      const s = gl!.createShader(type);
      if (!s) return null;
      gl!.shaderSource(s, src);
      gl!.compileShader(s);
      if (!gl!.getShaderParameter(s, gl!.COMPILE_STATUS)) {
        gl!.deleteShader(s);
        return null;
      }
      return s;
    };
    const vs = compile(gl.VERTEX_SHADER, "attribute vec2 aPos; attribute vec2 aUv; varying vec2 vUv; void main(){ vUv = aUv; gl_Position = vec4(aPos, 0.0, 1.0); }");
    const fs = compile(gl.FRAGMENT_SHADER, "precision mediump float; uniform sampler2D uTex; uniform float uAlpha; varying vec2 vUv; void main(){ vec4 c = texture2D(uTex, vUv); gl_FragColor = c * uAlpha; }");
    const prog = vs && fs ? gl.createProgram() : null;
    if (!vs || !fs || !prog) {
      if (vs) gl.deleteShader(vs);
      if (fs) gl.deleteShader(fs);
      this.switchMeshTo2dFallback();
      return;
    }
    gl.attachShader(prog, vs);
    gl.attachShader(prog, fs);
    gl.linkProgram(prog);
    if (!gl.getProgramParameter(prog, gl.LINK_STATUS)) {
      gl.deleteProgram(prog);
      gl.deleteShader(vs);
      gl.deleteShader(fs);
      this.switchMeshTo2dFallback();
      return;
    }
    this.meshGl = gl;
    this.meshVs = vs;
    this.meshFs = fs;
    this.meshProg = prog;
    this.meshAPos = gl.getAttribLocation(prog, "aPos");
    this.meshAUv = gl.getAttribLocation(prog, "aUv");
    this.meshUAlpha = gl.getUniformLocation(prog, "uAlpha");

    const uvs: number[] = [];
    for (let r = 0; r <= this.meshRows; r++) {
      for (let c = 0; c <= this.meshCols; c++) {
        uvs.push(c / this.meshCols, r / this.meshRows);
      }
    }
    const indices: number[] = [];
    const stride = this.meshCols + 1;
    for (let r = 0; r < this.meshRows; r++) {
      for (let c = 0; c < this.meshCols; c++) {
        const i0 = r * stride + c;
        const i1 = i0 + 1;
        const i2 = i0 + stride;
        const i3 = i2 + 1;
        indices.push(i0, i2, i1, i1, i2, i3);
      }
    }
    this.meshIndexCount = indices.length;

    this.meshPosBuf = gl.createBuffer();
    this.meshUvBuf = gl.createBuffer();
    gl.bindBuffer(gl.ARRAY_BUFFER, this.meshUvBuf);
    gl.bufferData(gl.ARRAY_BUFFER, new Float32Array(uvs), gl.STATIC_DRAW);

    this.meshIdxBuf = gl.createBuffer();
    gl.bindBuffer(gl.ELEMENT_ARRAY_BUFFER, this.meshIdxBuf);
    gl.bufferData(gl.ELEMENT_ARRAY_BUFFER, new Uint16Array(indices), gl.STATIC_DRAW);
  }

  private clearMeshCanvas(): void {
    if (this.meshGl) {
      this.meshGl.clearColor(0, 0, 0, 0);
      this.meshGl.clear(this.meshGl.COLOR_BUFFER_BIT);
    } else if (this.meshFallback2d) {
      this.meshFallback2d.clearRect(0, 0, this.activeMeshCanvas.width, this.activeMeshCanvas.height);
    }
    if (this.rigCtx) {
      this.rigCtx.clearRect(0, 0, this.rigCanvas.width, this.rigCanvas.height);
    }
    this.rigCanvas.style.opacity = "";
  }

  private loadSingleMeshImage(src: string, seq: number): void {
    const img = new Image();
    img.crossOrigin = "anonymous";
    img.onload = () => {
      if (this.destroyed || this.spriteLoadSeq !== seq || this.meshLoadedSrc !== src) return;
      this.activeRig = null;
      this.rigCanvas.hidden = true;
      this.activeMeshCanvas.hidden = false;
      this.meshTexW = img.naturalWidth || 760;
      this.meshTexH = img.naturalHeight || 1250;
      this.meshFallbackImg = img;
      if (this.meshGl) {
        const gl = this.meshGl;
        if (!this.meshTex) this.meshTex = gl.createTexture();
        gl.bindTexture(gl.TEXTURE_2D, this.meshTex);
        gl.pixelStorei(gl.UNPACK_FLIP_Y_WEBGL, false);
        gl.pixelStorei(gl.UNPACK_PREMULTIPLY_ALPHA_WEBGL, true);
        gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, gl.RGBA, gl.UNSIGNED_BYTE, img);
        gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR);
        gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.LINEAR);
        gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE);
        gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE);
      }
      this.meshReady = true;
      this.entryMs = performance.now();
    };
    img.onerror = () => {
      if (this.destroyed || this.spriteLoadSeq !== seq || this.meshLoadedSrc !== src) return;
      this.activeRig = null;
      this.meshReady = false;
      this.meshFallbackImg = null;
      this.clearMeshCanvas();
    };
    img.src = src;
  }

  private loadMeshSprite(src: string): void {
    const seq = ++this.spriteLoadSeq;
    this.rigAbort?.abort();
    this.rigAbort = null;
    this.meshLoadedSrc = src;
    this.activeRig = null;
    this.meshReady = false;
    this.clearMeshCanvas();

    const rigId = bundledLive2dRigIdForSprite(src);
    if (rigId) {
      const ac = new AbortController();
      this.rigAbort = ac;
      const baseUrl = resolveLive2dRigBaseUrl(src, rigId);
      void fetchWebLive2dRig(rigId, baseUrl, ac.signal)
        .then((rig) => {
          if (this.destroyed || this.spriteLoadSeq !== seq || this.meshLoadedSrc !== src) return;
          if (rig && (this.rigCtx ?? (this.rigCtx = this.rigCanvas.getContext?.("2d") ?? null))) {
            this.activeRig = rig;
            this.activeMeshCanvas.hidden = true;
            this.rigCanvas.hidden = false;
            this.meshReady = true;
            this.entryMs = performance.now();
            return;
          }
          this.loadSingleMeshImage(src, seq);
        })
        .catch(() => {
          if (this.destroyed || this.spriteLoadSeq !== seq || this.meshLoadedSrc !== src) return;
          this.loadSingleMeshImage(src, seq);
        });
      return;
    }

    this.loadSingleMeshImage(src, seq);
  }

  private tick = (nowMs: number): void => {
    if (this.destroyed || !this.state.enabled) {
      this.rafId = 0;
      return;
    }
    this.rafId = requestAnimationFrame(this.tick);
    if (document.hidden) return;

    const dt = Math.min(0.05, Math.max(0, (nowMs - this.lastMs) / 1000));
    this.lastMs = nowMs;
    const t = (nowMs - this.startMs) / 1000;

    this.px += (this.targetPx - this.px) * 0.1;
    this.py += (this.targetPy - this.py) * 0.1;
    if (this.bgTarget) {
      if (this.state.weather !== "none") {
        this.bgTarget.style.transform = `scale(1.05) translate3d(${(-this.px * 14).toFixed(2)}px, ${(-this.py * 9).toFixed(2)}px, 0)`;
      } else {
        this.bgTarget.style.transform = "";
      }
    }

    if (this.blinkPhase < 0) {
      if (t >= this.nextBlinkSec) {
        this.blinkPhase = 0;
        this.doubleBlink = Math.random() < 0.22;
      }
      this.blinkAmt = 0;
    } else {
      this.blinkPhase += dt / 0.165;
      if (this.blinkPhase >= 1) {
        if (this.doubleBlink) {
          this.doubleBlink = false;
          this.blinkPhase = 0;
        } else {
          this.blinkPhase = -1;
          this.nextBlinkSec = t + 2.6 + Math.random() * 2.8;
        }
        this.blinkAmt = 0;
      } else if (this.blinkPhase < 0.4) {
        this.blinkAmt = Math.sin((this.blinkPhase / 0.4) * (Math.PI * 0.5));
      } else {
        this.blinkAmt = Math.cos(((this.blinkPhase - 0.4) / 0.6) * (Math.PI * 0.5));
      }
    }

    if (!this.state.speaking && this.lipSync.isActive()) {
      this.lipSync.end();
    }
    this.mouthLevel = this.lipSync.sample(nowMs / 1000, dt);

    const moodLower = this.state.mood.toLowerCase();
    const moodTiltBias = moodLower === "think" ? -1.4 : moodLower === "sad" ? 1.1 : (moodLower === "smile" || moodLower === "smile-blush" || moodLower === "blush" ? 0.6 : 0);
    const speakAccent = this.mouthLevel > 0.04 ? Math.sin(t * 5.2) * 0.72 * this.mouthLevel : 0;
    const targetAngle = Math.max(-7.5, Math.min(7.5, this.px * 4.6 + Math.sin(t * 0.85) * 1.75 + 0.5 * Math.sin(t * 1.48 + 0.9) + moodTiltBias + speakAccent));
    const targetNod = Math.max(-0.018, Math.min(0.018, -this.py * 0.007 + this.mouthLevel * 0.0042));
    this.headAngleDeg = Math.max(-9, Math.min(9, this.headAngleSpring.step(targetAngle, dt)));
    this.headNodNorm = Math.max(-0.025, Math.min(0.025, this.headNodSpring.step(targetNod, dt)));
    const targetCoat = Math.max(-1.6, Math.min(1.6, this.px * 0.85 + Math.sin(t * 1.32 + 0.4) * 0.62));
    this.coatSwayNorm = Math.max(-2.2, Math.min(2.2, this.coatSwaySpring.step(targetCoat, dt)));

    if (!this.weatherCanvas.hidden) this.renderWeather(t);
    if (!this.cubismFrame.hidden && this.sandboxReady && !this.sandboxPaused) {
      this.pushStateToSandbox();
    }
    if (!this.meshCanvas.hidden && this.meshReady) {
      if (this.activeRig) this.renderMultiLayerRig(t, nowMs);
      else this.renderMesh(t, nowMs);
    }
  };

  private renderWeather(t: number): void {
    const ctx = this.weatherCtx;
    if (!ctx) return;
    const dpr = Math.min(window.devicePixelRatio || 1, 2);
    const w = Math.max(1, Math.floor(this.weatherCanvas.clientWidth * dpr));
    const h = Math.max(1, Math.floor(this.weatherCanvas.clientHeight * dpr));
    if (this.weatherCanvas.width !== w || this.weatherCanvas.height !== h) {
      this.weatherCanvas.width = w;
      this.weatherCanvas.height = h;
    }
    ctx.clearRect(0, 0, w, h);
    const px = this.px * w * 0.025;
    const py = this.py * h * 0.015;
    const kind = this.state.weather;

    if (kind === "rain") {
      const wind = -0.14;
      ctx.lineCap = "round";
      for (const p of this.particles) {
        const prog = (p.y + t * (0.95 + p.speed * 0.75)) % 1.15;
        const sy = prog * h;
        const sx = ((((p.x + prog * wind) % 1.2) + 1.2) % 1.2 - 0.1) * w + px * p.size;
        const len = (18 + p.size * 22) * dpr;
        ctx.strokeStyle = `rgba(220, 235, 255, ${(p.alpha * 0.42).toFixed(3)})`;
        ctx.lineWidth = (1 + p.size * 0.65) * dpr;
        ctx.beginPath();
        ctx.moveTo(sx, sy);
        ctx.lineTo(sx + len * wind, sy + len);
        ctx.stroke();
      }
    } else if (kind === "mist") {
      this.particles.forEach((p, idx) => {
        const drift = ((p.x + t * (0.018 + p.speed * 0.012)) % 1.6) - 0.3;
        const cx = drift * w + px;
        const cy = h * (0.38 + idx * 0.12) + py * (0.5 + idx * 0.15);
        const r = w * (0.52 + p.size * 0.22);
        const grad = ctx.createRadialGradient(cx, cy, 0, cx, cy, r);
        grad.addColorStop(0, `rgba(230, 239, 248, ${(0.13 * p.alpha).toFixed(3)})`);
        grad.addColorStop(1, "rgba(230, 239, 248, 0)");
        ctx.fillStyle = grad;
        ctx.fillRect(0, Math.max(0, cy - r), w, r * 2);
      });
    } else if (kind === "dust" || kind === "dusk") {
      const rgb = kind === "dust" ? "255, 232, 184" : "255, 201, 214";
      for (const p of this.particles) {
        const fy = (((p.y - t * (0.02 + p.speed * 0.016)) % 1) + 1) % 1;
        const fx = (((p.x + (kind === "dusk" ? t * 0.012 : 0) + Math.sin(t * 0.8 + p.phase) * 0.028) % 1) + 1) % 1;
        const tw = Math.max(0, Math.min(1, 0.55 + 0.45 * Math.sin(t * 1.8 + p.phase)));
        ctx.fillStyle = `rgba(${rgb}, ${(p.alpha * tw * 0.45).toFixed(3)})`;
        ctx.beginPath();
        ctx.arc(fx * w + px * p.size, fy * h + py * p.size, (2.2 + p.size * 3.4) * dpr, 0, Math.PI * 2);
        ctx.fill();
      }
    }
  }

  private drawRigLayerAt(
    ctx: CanvasRenderingContext2D,
    layer: WebRigLayer,
    baseLeft: number,
    baseTop: number,
    scale: number,
    alpha: number,
  ): void {
    const a = Math.max(0, Math.min(1, alpha));
    if (a <= 0.01) return;
    ctx.globalAlpha = a;
    ctx.drawImage(
      layer.img,
      baseLeft + layer.x * scale,
      baseTop + layer.y * scale,
      layer.w * scale,
      layer.h * scale,
    );
  }

  private renderMultiLayerRig(t: number, nowMs: number): void {
    const rig = this.activeRig;
    const ctx = this.rigCtx;
    if (!rig || !ctx) return;

    const dpr = Math.min(window.devicePixelRatio || 1, 2);
    const w = Math.max(1, Math.floor(this.meshCanvas.clientWidth * dpr));
    const h = Math.max(1, Math.floor(this.meshCanvas.clientHeight * dpr));
    if (this.rigCanvas.width !== w || this.rigCanvas.height !== h) {
      this.rigCanvas.width = w;
      this.rigCanvas.height = h;
    }
    ctx.clearRect(0, 0, w, h);

    const scale = Math.min(w / rig.canvasW, h / rig.canvasH);
    const drawW = rig.canvasW * scale;
    const drawH = rig.canvasH * scale;
    const entryT = Math.min(1, Math.max(0, (nowMs - this.entryMs) / 260));
    const entryEase = 1 - (1 - entryT) ** 3;
    const baseAlpha = Math.max(0, Math.min(1, 0.25 + 0.75 * entryEase));
    // 统一由画布元素 GPU opacity 施加整体入场淡入，杜绝头/身/差分重叠处二次叠色暗斑
    this.rigCanvas.style.opacity = baseAlpha >= 0.995 ? "" : baseAlpha.toFixed(3);

    const entryDy = (1 - entryEase) * drawH * 0.024;
    const baseLeft = (w - drawW) * 0.5 + this.px * w * 0.02;
    const baseTop = h - drawH + this.py * h * 0.01 + entryDy;

    const m = this.state.mood.toLowerCase();
    const breathRate = m === "angry" || m === "surprise" ? 2.1 : m === "sad" || m === "think" ? 1.32 : 1.62;
    const breath = Math.sin(t * breathRate);

    // Pass 1: 独立身体层（底部锚定 + 胸腔自然呼吸缩放 + 轻柔摆动）
    const body = rig.body;
    const bx = baseLeft + body.x * scale;
    const by = baseTop + body.y * scale;
    const bw = body.w * scale;
    const bh = body.h * scale;
    const bodyScaleX = 1 + breath * 0.008;
    const bodyScaleY = 1 + breath * 0.0072;
    const bodyAnchorX = bx + bw * 0.5;
    const bodyAnchorY = by + bh;
    const bodySwayRad = (this.coatSwayNorm * 0.38 * Math.PI) / 180;

    ctx.save();
    ctx.globalAlpha = 1;
    ctx.translate(bodyAnchorX, bodyAnchorY);
    ctx.rotate(bodySwayRad);
    ctx.scale(bodyScaleX, bodyScaleY);
    ctx.translate(-bodyAnchorX, -bodyAnchorY);
    ctx.drawImage(body.img, bx, by, bw, bh);
    ctx.restore();

    // 使用完整身体旋转+缩放变换矩阵计算变换后颈部转轴世界坐标，实现 0.000px 严丝合缝颈轴联动
    const neckLocalX = baseLeft + rig.neckPivotX * drawW;
    const neckLocalY = baseTop + rig.neckPivotY * drawH;
    const worldNeck = computeTransformedNeckPivot(
      neckLocalX,
      neckLocalY,
      bodyAnchorX,
      bodyAnchorY,
      bodyScaleX,
      bodyScaleY,
      bodySwayRad,
    );
    const headShiftX = this.px * drawW * 0.009;
    const headShiftY = this.headNodNorm * drawH;

    // Pass 2: 独立头部层（继承身体颈轴位移与旋转，再叠加独立头部旋转、点头与纯手绘 3 阶表情差分）
    ctx.save();
    ctx.translate(worldNeck.x + headShiftX, worldNeck.y + headShiftY);
    ctx.rotate(bodySwayRad + (this.headAngleDeg * Math.PI) / 180);
    ctx.translate(-neckLocalX, -neckLocalY);

    this.drawRigLayerAt(ctx, rig.head, baseLeft, baseTop, scale, 1);

    if (this.blinkAmt > 0.02) {
      this.drawRigLayerAt(ctx, rig.eyesHalf, baseLeft, baseTop, scale, smoothStep(0.06, 0.44, this.blinkAmt));
      this.drawRigLayerAt(ctx, rig.eyesClosed, baseLeft, baseTop, scale, smoothStep(0.44, 0.9, this.blinkAmt));
    }

    if (this.mouthLevel > 0.04) {
      this.drawRigLayerAt(ctx, rig.mouthMid, baseLeft, baseTop, scale, smoothStep(0.08, 0.44, this.mouthLevel));
      this.drawRigLayerAt(ctx, rig.mouthOpen, baseLeft, baseTop, scale, smoothStep(0.44, 0.84, this.mouthLevel));
    }
    ctx.restore();
  }

  private renderMesh(t: number, nowMs: number): void {
    const dpr = Math.min(window.devicePixelRatio || 1, 2);
    const w = Math.max(1, Math.floor(this.meshCanvas.clientWidth * dpr));
    const h = Math.max(1, Math.floor(this.meshCanvas.clientHeight * dpr));
    if (this.activeMeshCanvas.width !== w || this.activeMeshCanvas.height !== h) {
      this.activeMeshCanvas.width = w;
      this.activeMeshCanvas.height = h;
    }

    const scale = Math.min(w / this.meshTexW, h / this.meshTexH);
    const drawW = this.meshTexW * scale;
    const drawH = this.meshTexH * scale;
    const baseLeft = (w - drawW) * 0.5 + this.px * w * 0.02;
    const baseTop = h - drawH + this.py * h * 0.01;

    const entryT = Math.min(1, Math.max(0, (nowMs - this.entryMs) / 260));
    const entryEase = 1 - (1 - entryT) ** 3;
    const entryDy = (1 - entryEase) * drawH * 0.026;

    const m = this.state.mood.toLowerCase();
    const breathRate = m === "angry" || m === "surprise" ? 2.1 : m === "sad" || m === "think" ? 1.32 : 1.62;
    const breath = Math.sin(t * breathRate);

    const gl = this.meshGl;
    if (!gl || !this.meshProg || !this.meshTex || this.meshAPos < 0 || this.meshAUv < 0) {
      const ctx = this.meshFallback2d;
      if (ctx && this.meshFallbackImg) {
        ctx.clearRect(0, 0, w, h);
        ctx.save();
        ctx.globalAlpha = 0.25 + 0.75 * entryEase;
        const dy = -breath * drawH * 0.0075 + entryDy + this.headNodNorm * drawH;
        ctx.drawImage(this.meshFallbackImg, baseLeft, baseTop + dy, drawW, drawH);
        ctx.restore();
      }
      return;
    }

    let ptr = 0;
    for (let r = 0; r <= this.meshRows; r++) {
      const v = r / this.meshRows;
      const anchorW = Math.max(0, Math.min(1, 1 - v));
      const upperW = Math.max(0, Math.min(1, (0.8 - v) / 0.8));
      const headW = Math.max(0, Math.min(1, (0.3 - v) / 0.3));
      const chestBell = Math.max(0, Math.sin(((Math.max(0.18, Math.min(0.88, v)) - 0.18) / 0.7) * Math.PI));

      const breathDy = -breath * drawH * 0.0078 * upperW;
      const speakNodDy = this.headNodNorm * drawH * headW;
      const headDx = this.headAngleDeg * drawW * 0.0026 * headW * headW;
      const clothWave = this.coatSwayNorm * drawW * 0.0062 + Math.sin(t * 1.95 - v * 2.8) * drawW * 0.0042;

      for (let c = 0; c <= this.meshCols; c++) {
        const u = c / this.meshCols;
        const du = u - 0.5;
        const edgeW = Math.max(0, Math.min(1, (Math.abs(du) - 0.22) / 0.28));

        const vx = baseLeft + u * drawW + headDx + du * breath * drawW * 0.01 * chestBell + clothWave * edgeW * (0.3 + 0.7 * anchorW);
        const vy = baseTop + v * drawH + entryDy + breathDy + speakNodDy +
          Math.cos(t * 1.95 - v * 2.8) * drawH * 0.0018 * edgeW * anchorW;

        this.meshVerts[ptr++] = (vx / w) * 2 - 1;
        this.meshVerts[ptr++] = 1 - (vy / h) * 2;
      }
    }

    gl.viewport(0, 0, w, h);
    gl.clearColor(0, 0, 0, 0);
    gl.clear(gl.COLOR_BUFFER_BIT);
    gl.enable(gl.BLEND);
    gl.blendFunc(gl.ONE, gl.ONE_MINUS_SRC_ALPHA);
    gl.useProgram(this.meshProg);

    gl.activeTexture(gl.TEXTURE0);
    gl.bindTexture(gl.TEXTURE_2D, this.meshTex);
    gl.uniform1f(this.meshUAlpha, 0.25 + 0.75 * entryEase);

    gl.bindBuffer(gl.ARRAY_BUFFER, this.meshPosBuf);
    gl.bufferData(gl.ARRAY_BUFFER, this.meshVerts, gl.DYNAMIC_DRAW);
    gl.enableVertexAttribArray(this.meshAPos);
    gl.vertexAttribPointer(this.meshAPos, 2, gl.FLOAT, false, 0, 0);

    gl.bindBuffer(gl.ARRAY_BUFFER, this.meshUvBuf);
    gl.enableVertexAttribArray(this.meshAUv);
    gl.vertexAttribPointer(this.meshAUv, 2, gl.FLOAT, false, 0, 0);

    gl.bindBuffer(gl.ELEMENT_ARRAY_BUFFER, this.meshIdxBuf);
    gl.drawElements(gl.TRIANGLES, this.meshIndexCount, gl.UNSIGNED_SHORT, 0);
  }
}
