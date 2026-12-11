/** 零外部依赖的 Web Audio 轻量合成音效（受设置页声音开关控制，在无音频环境自动静默）。 */
export type SfxKind = "tap" | "good" | "combo" | "bad" | "win";

let audioCtx: AudioContext | null = null;

function getCtx(): AudioContext | null {
  if (typeof window === "undefined") return null;
  const Ctor = window.AudioContext ?? (window as unknown as { webkitAudioContext?: typeof AudioContext }).webkitAudioContext;
  if (!Ctor) return null;
  if (!audioCtx) {
    try {
      audioCtx = new Ctor();
    } catch {
      return null;
    }
  }
  if (audioCtx.state === "suspended") void audioCtx.resume().catch(() => {});
  return audioCtx;
}

const PENTATONIC = [523.25, 587.33, 659.25, 783.99, 880.0, 1046.5, 1174.66, 1318.51];

function tone(ctx: AudioContext, freq: number, start: number, dur: number, gainPeak: number, type: OscillatorType = "triangle"): void {
  const osc = ctx.createOscillator();
  const gain = ctx.createGain();
  osc.type = type;
  osc.frequency.setValueAtTime(freq, start);
  gain.gain.setValueAtTime(0.0001, start);
  gain.gain.exponentialRampToValueAtTime(gainPeak, start + 0.012);
  gain.gain.exponentialRampToValueAtTime(0.0001, start + dur);
  osc.connect(gain);
  gain.connect(ctx.destination);
  osc.start(start);
  osc.stop(start + dur + 0.02);
}

export function playSfx(kind: SfxKind, enabled: boolean, streak = 1): void {
  if (!enabled) return;
  const ctx = getCtx();
  if (!ctx) return;
  const t = ctx.currentTime;
  if (kind === "tap") {
    tone(ctx, 440, t, 0.045, 0.04, "sine");
  } else if (kind === "good") {
    const idx = Math.min(PENTATONIC.length - 2, Math.max(0, streak - 1));
    tone(ctx, PENTATONIC[idx]!, t, 0.11, 0.075, "triangle");
    tone(ctx, PENTATONIC[idx + 1]!, t + 0.055, 0.14, 0.065, "triangle");
  } else if (kind === "combo") {
    const idx = Math.min(PENTATONIC.length - 3, Math.max(1, streak - 1));
    tone(ctx, PENTATONIC[idx]!, t, 0.1, 0.08, "triangle");
    tone(ctx, PENTATONIC[idx + 1]!, t + 0.05, 0.1, 0.08, "triangle");
    tone(ctx, PENTATONIC[idx + 2]!, t + 0.1, 0.18, 0.085, "triangle");
  } else if (kind === "bad") {
    tone(ctx, 220, t, 0.1, 0.065, "sawtooth");
    tone(ctx, 175, t + 0.08, 0.14, 0.055, "sawtooth");
  } else if (kind === "win") {
    tone(ctx, 523.25, t, 0.12, 0.08, "triangle");
    tone(ctx, 659.25, t + 0.08, 0.12, 0.08, "triangle");
    tone(ctx, 783.99, t + 0.16, 0.14, 0.085, "triangle");
    tone(ctx, 1046.5, t + 0.24, 0.28, 0.09, "triangle");
  }
}
