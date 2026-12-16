import type { Ctx } from "../app";
import { annotate } from "../core/annotate";
import { h } from "../core/dom";
import { dueCount } from "../core/review";
import { AudioCache, createVoiceClient, isVoiceSessionRoute, loadVoiceConfig, saveVoiceConfig, VoiceConversation, voiceChatTestText, voiceDraftLimit, voiceHintLimit, voiceSlideCancels, voiceTurnLimit } from "../core/voice";
import type { VoiceClient, VoiceConfig } from "../core/voice";
import { shell } from "./shell";
import { openWordModal } from "./word-modal";
import "./voice.css";

const recordingTypes = ["audio/webm;codecs=opus", "audio/mp4", "audio/webm", "audio/ogg;codecs=opus"];
const recordingSeconds = 60;
const holdThresholdMs = 250;
const providerTestTimeoutMs = 15_000;
const chatVerifiedText = "对话接口已验证。转写和语音合成未测试。";

type RecordingCapture = { recorder?: MediaRecorder; timer?: number; released?: boolean };

type VoiceSession = {
  conversation: VoiceConversation;
  cache: AudioCache;
  provider?: { client: VoiceClient; config: VoiceConfig; origin: string; chatVerified: boolean; token: string };
  cachedTokens?: number | null;
};

let activeSession: VoiceSession | undefined;

function wipeActiveSession(): void {
  if (!activeSession) return;
  activeSession.provider = undefined;
  activeSession.cachedTokens = undefined;
  activeSession.conversation.clear();
  activeSession.cache.clear();
  activeSession = undefined;
  window.removeEventListener("route:before", clearSessionOutsideChat);
  window.removeEventListener("pagehide", wipeActiveSession);
}

function clearSessionOutsideChat(): void {
  if (isVoiceSessionRoute(location.hash) || !activeSession) return;
  wipeActiveSession();
}

function ensureActiveSession(): VoiceSession {
  if (!activeSession) {
    activeSession = { conversation: new VoiceConversation(), cache: new AudioCache() };
    window.addEventListener("route:before", clearSessionOutsideChat);
    window.addEventListener("pagehide", wipeActiveSession);
  }
  return activeSession;
}

function providerField(id: string, label: string, placeholder: string, options: { hint?: string; type?: string; required?: boolean } = {}) {
  const { hint, type = "text", required = true } = options;
  const input = h("input", {
    attrs: {
      id,
      type,
      placeholder,
      autocomplete: type === "password" ? "new-password" : "off",
      autocapitalize: "off",
      spellcheck: "false",
      ...(type === "password" ? { "data-1p-ignore": "true", "data-lpignore": "true" } : {}),
    },
  });
  input.required = required;
  const field = h("div", { class: "voice-provider-field" }, h("label", { text: label, attrs: { for: id } }), input);
  if (hint) {
    const helpId = `${id}-help`;
    input.setAttribute("aria-describedby", helpId);
    field.append(h("p", { class: "voice-meta", text: hint, attrs: { id: helpId } }));
  }
  return { input, field };
}

function button(text: string, action?: () => void) {
  return h("button", { text, attrs: { type: action ? "button" : "submit" }, on: action ? { click: action } : undefined });
}

export function renderVoice(ctx: Ctx): HTMLElement {
  let session = ensureActiveSession();
  let { conversation, cache } = session;
  let client = session.provider?.client;
  let requests = new AbortController();
  let disposed = false;
  let busy = false;
  let capture: RecordingCapture | undefined;
  let hold: { id: number; y: number; startedAt: number } | undefined;
  let suppressPointerClick = false;
  const route = location.hash;
  let audioUrl: string | undefined;
  const replayButtons: HTMLButtonElement[] = [];
  let settingsInvoker: HTMLButtonElement | undefined;

  let testRequest: AbortController | undefined;
  let checkedSettings: { config: VoiceConfig; token: string } | undefined;
  let clearTokenRequested = false;
  const base = providerField("voice-base", "API 基础地址（HTTPS）", "https://provider.example/v1", {
    type: "url", hint: "填供应商给出的 API 基础地址（常以 /v1 结尾）。请勿在地址中填写令牌。",
  });
  const chat = providerField("voice-chat-model", "对话模型", "gpt-4o-mini", { hint: "填写支持 Chat Completions 的模型 ID。" });
  const stt = providerField("voice-stt-model", "转写模型", "whisper-1");
  const tts = providerField("voice-tts-model", "语音合成模型", "tts-1", { hint: "填写供应商支持的文字转语音模型 ID。" });
  const voice = providerField("voice-name", "音色", "alloy", { hint: "填写语音合成模型支持的音色名称。" });
  const token = providerField("voice-token", "访问令牌（可选）", "可信无密钥代理可留空", {
    type: "password", required: false, hint: "如需认证，填供应商提供的密钥，无需加 Bearer。令牌只保留在内存，离开聊天板块或关闭页面立即清除。",
  });
  const tokenStateHint = h("span", { class: "voice-meta" });
  const clearTokenBtn = button("清除内存令牌", () => {
    clearTokenRequested = true;
    token.input.value = "";
    if (session.provider) {
      session.provider.token = "";
      try {
        session.provider.client = createVoiceClient(session.provider.config, "");
        client = session.provider.client;
      } catch {
        /* keep cleared */
      }
      session.provider.chatVerified = false;
      providerStatus.textContent = appliedProviderText(session.provider);
    }
    resetProviderTest();
    syncTokenBadge();
    providerFeedback.textContent = "已清除当前会话内存中的访问令牌。";
  });
  const tokenBadgeRow = h("div", { class: "row" }, tokenStateHint, clearTokenBtn);
  const syncTokenBadge = (): void => {
    const hasMemToken = Boolean(!clearTokenRequested && session.provider?.token);
    tokenBadgeRow.hidden = !hasMemToken;
    tokenStateHint.textContent = hasMemToken ? "当前已保留内存令牌（同地址留空将沿用）" : "";
  };
  token.input.addEventListener("input", () => {
    if (token.input.value.trim()) clearTokenRequested = false;
  });
  token.field.append(tokenBadgeRow);
  syncTokenBadge();
  const saved = session.provider?.config ?? loadVoiceConfig();
  base.input.value = saved?.baseUrl ?? "";
  chat.input.value = saved?.chatModel ?? "gpt-4o-mini";
  stt.input.value = saved?.sttModel ?? "whisper-1";
  tts.input.value = saved?.ttsModel ?? "tts-1";
  voice.input.value = saved?.voice ?? "alloy";

  const accurateModel = button("填入 gpt-4o-transcribe", () => {
    stt.input.value = "gpt-4o-transcribe";
    resetProviderTest();
    stt.input.focus();
  });
  const modelHelp = h("p", { class: "voice-meta", attrs: { id: "voice-stt-help" } },
    "填写供应商支持的音频转写模型 ID。",
    " ", h("a", { text: "转写文档", attrs: { href: "https://developers.openai.com/api/docs/guides/speech-to-text", target: "_blank", rel: "noreferrer" } }),
  );
  stt.input.setAttribute("aria-describedby", "voice-stt-help");
  const providerStatus = h("p", { class: "voice-meta", attrs: { role: "status" }, text: session.provider
    ? appliedProviderText(session.provider)
    : saved ? "已填入上次保存的设置，尚未应用。请按需重新输入令牌，然后应用设置。" : "尚未应用供应商设置。" });
  const providerSave = button("应用设置，开始新对话");
  const providerTest = button("测试对话接口", () => void verifyProviderChat());
  providerTest.setAttribute("aria-describedby", "voice-provider-test-help");
  const providerTestHelp = h("p", { class: "voice-meta", attrs: { id: "voice-provider-test-help" } },
    "测试时会向填写的地址发送固定句子「", h("span", { text: voiceChatTestText, attrs: { lang: "en" } }),
    "」、对话模型名称和填写的令牌，可能计费。录音、草稿和聊天记录不会随测试发送。你也可以直接应用设置。",
  );
  const providerTestStatus = h("p", { class: "voice-meta", attrs: { role: "status" } });
  const providerFeedback = h("p", { class: "voice-meta", attrs: { role: "alert" } });
  const privacy = h("details", { class: "voice-privacy" },
    h("summary", { text: "数据与隐私" }),
    h("p", { class: "voice-meta", text: "松开录音键或点击结束录音后，录音和手动填写的转写提示会发送给当前供应商。发送消息时，对话接口会收到本次对话记录。播放未缓存的回复时，语音接口会收到该条回复。请求会携带你填写的令牌。供应商可能保留数据或计费。" }),
    h("p", { class: "voice-meta", text: "地址、模型和音色保存在此浏览器。聊天板块内切换时，令牌、已完成的语音对话和回放缓存只保留在内存中。离开语音页会停止录音、播放和进行中的请求，并清除草稿与提示。离开聊天板块会清除整个语音会话。语音设置和内容均不进入学习备份。" }),
  );
  const provider = h("form", { class: "voice-provider" }, base.field, token.field, chat.field,
    h("div", { class: "voice-transcription" }, stt.field, modelHelp, accurateModel), tts.field, voice.field,
    h("div", { class: "voice-provider-footer" }, providerTestHelp,
      h("div", { class: "voice-provider-actions" }, providerTest, providerSave), providerTestStatus, providerFeedback),
  );
  const promptStats = h("p", { class: "voice-meta" });
  const audioStats = h("p", { class: "voice-meta" });
  const configuration = h("dialog", { class: "voice-settings", attrs: { id: "voice-settings", "aria-labelledby": "voice-settings-title" } });
  const closeSettings = button("关闭", () => configuration.close());
  configuration.addEventListener("click", (event) => {
    if (event.target === configuration) configuration.close();
  });
  configuration.append(
    h("div", { class: "voice-settings-header" }, h("h2", { text: "语音供应商设置", attrs: { id: "voice-settings-title" } }), closeSettings),
    providerStatus,
    h("p", { class: "voice-meta", text: "请使用支持浏览器跨域访问（CORS）的 OpenAI 兼容服务。" }),
    provider,
    privacy,
    h("details", { class: "voice-metrics" }, h("summary", { text: "对话与回放缓存" }), promptStats, audioStats),
  );

  const settings = button("语音设置", () => openSettings(settings));
  settings.className = "voice-settings-trigger";
  const setup = button("配置语音供应商", () => openSettings(setup));
  setup.className = "voice-setup";
  for (const trigger of [settings, setup]) {
    trigger.setAttribute("aria-haspopup", "dialog");
    trigger.setAttribute("aria-controls", configuration.id);
    trigger.setAttribute("aria-expanded", "false");
  }

  function openSettings(invoker: HTMLButtonElement): void {
    stopShadowRecorder(true);
    configuration.returnValue = "";
    configuration.showModal();
    settingsInvoker = invoker;
    invoker.setAttribute("aria-expanded", "true");
  }

  configuration.addEventListener("cancel", cancelProviderTest);
  configuration.addEventListener("close", () => {
    cancelProviderTest();
    const invoker = settingsInvoker;
    settingsInvoker = undefined;
    invoker?.setAttribute("aria-expanded", "false");
    if (disposed) return;
    const target = configuration.returnValue === "applied" ? holdButton : invoker?.hidden ? settings : invoker;
    target?.focus({ preventScroll: true });
  });

  const status = h("p", { class: "voice-status", attrs: { role: "status" }, text: conversation.full
    ? `已完成 ${voiceTurnLimit} 轮。点击「新对话」继续练习。`
    : "" });
  const recipient = h("p", { class: "voice-meta", text: session.provider ? `接收方 · ${session.provider.origin}` : "" });
  const emptyNote = h("p", {});
  // 零门槛离线跟读练习（无需配置任何外部 API，用系统语音示范 + 本地录音对比）
  const shadowPool = Object.entries(ctx.sentences)
    .flatMap(([w, pairs]) => pairs.slice(0, 1).map(([en, zh]) => ({ w, en, zh })))
    .filter((item) => item.en.length >= 16 && item.en.length <= 110);
  let shadowIdx = shadowPool.length ? Math.floor(Math.random() * shadowPool.length) : 0;
  let shadowAudioUrl: string | undefined;
  let shadowRec: MediaRecorder | undefined;
  const shadowEn = h("p", { class: "voice-shadow-en", attrs: { lang: "en" } });
  const shadowZh = h("p", { class: "voice-meta" });
  const shadowAudio = h("audio", { attrs: { controls: "", preload: "none", "aria-label": "我的跟读回放" } });
  shadowAudio.hidden = true;
  const shadowStatus = h("p", { class: "voice-meta", attrs: { role: "status" } });
  const renderLinked = (sentence: string): (Node | string)[] =>
    annotate(sentence, ctx.forms, ctx.lookup, ctx.targets).map((tok) => {
      if (!tok.word) return tok.text;
      const cls = tok.target ? "w target" : "w";
      return h("span", {
        class: cls,
        text: tok.text,
        attrs: { "data-w": tok.word, role: "button", tabindex: "0" },
      });
    });
  const bindWordLookup = (container: HTMLElement, getContextEn: () => string | undefined): void => {
    const activate = (target: EventTarget | null): void => {
      const el = (target as HTMLElement | null)?.closest<HTMLElement>(".w[data-w]");
      if (!el?.dataset.w) return;
      openWordModal(ctx, { word: el.dataset.w, surface: el.textContent ?? undefined, contextEn: getContextEn(), opener: el });
    };
    container.addEventListener("click", (e) => activate(e.target));
    container.addEventListener("keydown", (e) => {
      if (e.key !== "Enter" && e.key !== " ") return;
      const el = (e.target as HTMLElement | null)?.closest<HTMLElement>(".w[data-w]");
      if (!el) return;
      e.preventDefault();
      activate(el);
    });
  };
  const paintShadow = () => {
    const cur = shadowPool[shadowIdx];
    if (!cur) return;
    shadowEn.replaceChildren(...renderLinked(cur.en));
    shadowZh.textContent = cur.zh;
  };
  bindWordLookup(shadowEn, () => shadowPool[shadowIdx]?.en);
  const shadowSpeakBtn = button("听示范朗读", () => {
    const cur = shadowPool[shadowIdx];
    if (!cur || typeof speechSynthesis === "undefined") {
      shadowStatus.textContent = "当前环境不支持浏览器语音朗读。";
      return;
    }
    const u = new SpeechSynthesisUtterance(cur.en);
    u.lang = "en-US";
    speechSynthesis.cancel();
    speechSynthesis.speak(u);
    shadowStatus.textContent = "听完后可以点「录一句对照」或换下一句。";
  });
  let shadowBusy = false;
  let shadowTimer: number | undefined;
  let shadowSeq = 0;
  const stopShadowRecorder = (discard = false) => {
    if (discard) shadowSeq += 1;
    if (shadowTimer !== undefined) {
      window.clearTimeout(shadowTimer);
      shadowTimer = undefined;
    }
    const rec = shadowRec;
    if (!rec) return;
    shadowRec = undefined;
    if (discard) {
      rec.onstop = null;
      rec.onerror = null;
    }
    try {
      if (rec.state === "recording") rec.stop();
    } catch { /* noop */ }
    rec.stream.getTracks().forEach((t) => t.stop());
    shadowRecordBtn.textContent = "录一句对照";
  };
  const shadowRecordBtn = button("录一句对照", async () => {
    if (shadowBusy) return;
    if (shadowRec?.state === "recording") {
      stopShadowRecorder(false);
      return;
    }
    if (!navigator.mediaDevices?.getUserMedia || typeof MediaRecorder === "undefined") {
      shadowStatus.textContent = "当前浏览器不支持本地录音回放。";
      return;
    }
    shadowBusy = true;
    const mySeq = ++shadowSeq;
    let stream: MediaStream | undefined;
    try {
      stream = await navigator.mediaDevices.getUserMedia({ audio: true });
      if (disposed || mySeq !== shadowSeq || emptyState.hidden || document.hidden || busy || capture || configuration.open) {
        stream.getTracks().forEach((t) => t.stop());
        return;
      }
      const chunks: BlobPart[] = [];
      const supportedMime = ["audio/webm;codecs=opus", "audio/webm", "audio/mp4", "audio/ogg;codecs=opus"]
        .find((m) => typeof MediaRecorder.isTypeSupported === "function" && MediaRecorder.isTypeSupported(m));
      const rec = supportedMime ? new MediaRecorder(stream, { mimeType: supportedMime }) : new MediaRecorder(stream);
      shadowRec = rec;
      rec.ondataavailable = (ev) => { if (ev.data.size > 0) chunks.push(ev.data); };
      rec.onerror = () => {
        stopShadowRecorder(true);
        if (!disposed) shadowStatus.textContent = "本地录音出错，已释放麦克风。";
      };
      rec.onstop = () => {
        if (shadowTimer !== undefined) {
          window.clearTimeout(shadowTimer);
          shadowTimer = undefined;
        }
        if (shadowRec === rec) shadowRec = undefined;
        rec.stream.getTracks().forEach((t) => t.stop());
        if (disposed || mySeq !== shadowSeq || emptyState.hidden) return;
        shadowRecordBtn.textContent = "录一句对照";
        if (shadowAudioUrl) URL.revokeObjectURL(shadowAudioUrl);
        shadowAudioUrl = URL.createObjectURL(new Blob(chunks, { type: rec.mimeType || supportedMime || "audio/webm" }));
        shadowAudio.src = shadowAudioUrl;
        shadowAudio.hidden = false;
        shadowStatus.textContent = "录好了，点下方播放器听听自己的语调。";
      };
      rec.start();
      shadowTimer = window.setTimeout(() => {
        if (shadowRec === rec && rec.state === "recording") stopShadowRecorder(false);
      }, 60_000);
      shadowRecordBtn.textContent = "停止录音";
      shadowStatus.textContent = "正在本地录音（不上传任何服务器，最长 60 秒）…";
    } catch {
      stream?.getTracks().forEach((t) => t.stop());
      if (mySeq === shadowSeq) {
        shadowRec = undefined;
        shadowRecordBtn.textContent = "录一句对照";
        shadowStatus.textContent = "未能获得麦克风权限，仍可正常使用「听示范朗读」。";
      }
    } finally {
      shadowBusy = false;
    }
  });
  const shadowNextBtn = button("换一句", () => {
    if (!shadowPool.length) return;
    shadowIdx = (shadowIdx + 1) % shadowPool.length;
    paintShadow();
    shadowStatus.textContent = "";
  });
  paintShadow();
  const shadowCard = shadowPool.length
    ? h(
        "section",
        { class: "card stack voice-shadow-card" },
        h("h3", { text: "离线跟读热身（零门槛，无需 API）" }),
        shadowEn,
        shadowZh,
        h("div", { class: "row" }, shadowSpeakBtn, shadowRecordBtn, shadowNextBtn),
        shadowAudio,
        shadowStatus,
      )
    : null;

  const emptyState = h("div", { class: "voice-empty" }, shadowCard, emptyNote, setup);
  const log = h("ol", { class: "voice-log", attrs: { role: "log", "aria-label": "英文对话", "aria-relevant": "additions" } });
  const transcript = h("div", { class: "voice-transcript", attrs: { role: "region", "aria-label": "对话记录", tabindex: "0" } },
    h("div", { class: "voice-content voice-transcript-content" }, emptyState, log),
  );
  const draft = h("textarea", { attrs: { id: "voice-draft", lang: "en", rows: "2", maxlength: String(voiceDraftLimit), placeholder: "What would you like to talk about?" } });
  const audio = h("audio", { attrs: { controls: "", preload: "none", "aria-label": "供应商生成的回复语音" } });
  audio.hidden = true;

  const holdButton = h("button", { class: "voice-hold", text: "按住说话", attrs: { type: "button", "aria-describedby": "voice-record-help" } });
  const cancel = button("取消录音", () => cancelRecording("已取消录音。"));
  const hint = h("input", { attrs: { type: "text", lang: "en", maxlength: String(voiceHintLimit), placeholder: "e.g. weekend plans", autocomplete: "off" } });
  const send = button("发送");
  const newChat = button("新对话", () => {
    clearConversation();
    update();
    status.textContent = "已开始新对话。";
    draft.focus();
  });
  const toolbar = h("div", { class: "voice-content voice-toolbar" }, recipient, newChat);
  const composer = h("form", { class: "voice-content voice-composer" },
    h("div", { class: "voice-feedback" }, status, cancel),
    audio,
    h("label", { text: "英文草稿", attrs: { for: "voice-draft" } }),
    draft,
    h("div", { class: "voice-actions" }, holdButton, send),
    h("p", { class: "voice-meta", attrs: { id: "voice-record-help" }, text: "按住录音，松开转写，上滑取消。也可点按或用键盘开始和结束录音。" }),
    h("details", { class: "voice-hint" }, h("summary", { text: "添加英文转写提示（可选）" }),
      h("label", {}, h("span", { text: "话题或单词，仅在转写时发送给供应商" }), hint)),
  );
  const dock = h("div", { class: "voice-dock" }, composer);

  function showCache(): void {
    const { hits, misses, coalesced, entries, bytes } = cache.stats;
    audioStats.textContent = `语音回放缓存 · 命中 ${hits} · 未命中 ${misses} · 合并 ${coalesced} · ${entries} 条 / ${Math.ceil(bytes / 1024)} KB`;
  }

  function update(): void {
    const running = busy || Boolean(capture);
    const unavailable = !client || running || conversation.full;
    toolbar.hidden = !client;
    dock.hidden = !client;
    settings.hidden = !client;
    settings.disabled = running;
    emptyState.hidden = Boolean(log.childElementCount);
    if (emptyState.hidden && shadowRec) stopShadowRecorder(true);
    setup.hidden = Boolean(client);
    const emptyText = client ? "按住说话或输入英文，开始和 Lena 练习。" : "配置供应商后即可与 Lena 练习英文。";
    if (emptyNote.textContent !== emptyText) emptyNote.textContent = emptyText;
    providerSave.disabled = running;
    providerTest.disabled = running;
    holdButton.disabled = Boolean(capture?.released) || (!capture && unavailable);
    holdButton.dataset.recording = String(Boolean(capture && !capture.released));
    holdButton.textContent = hold ? "松开转写" : capture ? "结束并转写" : "按住说话";
    cancel.hidden = !capture || Boolean(capture.released);
    hint.disabled = running;
    draft.disabled = unavailable;
    send.disabled = unavailable || !draft.value.trim();
    newChat.disabled = !client || running || !log.childElementCount;
    for (const replay of replayButtons) replay.disabled = running;
    showCache();
  }

  function stopPlayback(): void {
    if (!audioUrl) return;
    audio.pause();
    audio.removeAttribute("src");
    audio.load();
    URL.revokeObjectURL(audioUrl);
    audioUrl = undefined;
    audio.hidden = true;
  }

  function clearConversation(): void {
    stopPlayback();
    stopShadowRecorder(true);
    conversation.clear();
    hint.value = "";
    log.replaceChildren();
    replayButtons.length = 0;
    draft.value = "";
    session.cachedTokens = undefined;
    showPromptStats();
  }

  function showPromptStats(): void {
    const count = session.cachedTokens;
    promptStats.textContent = `最近一次对话请求的缓存词元数 · ${count === undefined ? "暂无请求" : count ?? "供应商未报告"}`;
  }

  function scrollToLatest(): void {
    transcript.scrollTop = transcript.scrollHeight;
  }

  async function perform(message: string, action: () => Promise<void>): Promise<void> {
    if (busy || disposed) return;
    busy = true;
    status.textContent = message;
    update();
    try {
      await action();
    } catch (error) {
      if (!disposed) status.textContent = error instanceof Error && error.name === "Error" ? error.message : "操作失败，请重试。";
    } finally {
      busy = false;
      if (!disposed) update();
    }
  }

  function clearHold(): void {
    const pointer = hold;
    hold = undefined;
    if (pointer && holdButton.hasPointerCapture(pointer.id)) holdButton.releasePointerCapture(pointer.id);
  }

  function releaseRecording(): void {
    const current = capture;
    capture = undefined;
    clearHold();
    if (!current) return;
    window.clearTimeout(current.timer);
    const recorder = current.recorder;
    if (!recorder) return;
    recorder.onstop = recorder.ondataavailable = recorder.onerror = null;
    try {
      if (recorder.state !== "inactive") recorder.stop();
    } catch { /* noop */ } finally {
      for (const track of recorder.stream.getTracks()) track.stop();
    }
  }

  function cancelRecording(message: string): void {
    releaseRecording();
    status.textContent = message;
    const restoreFocus = document.activeElement === cancel;
    update();
    if (restoreFocus) holdButton.focus();
  }

  async function startRecording(): Promise<void> {
    if (!client || disposed || busy || capture || conversation.full) return;
    if (!navigator.mediaDevices?.getUserMedia || typeof MediaRecorder === "undefined") {
      cancelRecording("当前浏览器无法录音，请直接输入英文。录音需要 HTTPS 与麦克风支持。");
      return;
    }
    stopPlayback();
    stopShadowRecorder(true);
    const current: RecordingCapture = {};
    capture = current;
    status.textContent = "正在请求麦克风权限…";
    update();
    let stream: MediaStream;
    try {
      stream = await navigator.mediaDevices.getUserMedia({ audio: true });
    } catch {
      if (capture === current) cancelRecording("无法使用麦克风。请检查浏览器权限或输入英文。");
      return;
    }
    if (capture !== current || disposed || location.hash !== route) {
      for (const track of stream.getTracks()) track.stop();
      return;
    }
    try {
      const mimeType = recordingTypes.find((type) => MediaRecorder.isTypeSupported(type));
      const recorder = new MediaRecorder(stream, mimeType ? { mimeType } : undefined);
      const chunks: Blob[] = [];
      const providerClient = client;
      const prompt = hint.value;
      recorder.ondataavailable = ({ data }) => {
        if (data.size) chunks.push(data);
      };
      recorder.onstop = () => {
        if (capture !== current) return;
        const uploaded = current.released && !disposed && location.hash === route;
        releaseRecording();
        if (!uploaded) {
          status.textContent = "录音已中断，请重试。";
          update();
          return;
        }
        const clip = new Blob(chunks, { type: chunks[0]?.type || recorder.mimeType });
        if (!clip.size) {
          status.textContent = "没有录到音频，请重试。";
          update();
          return;
        }
        void perform("正在转写英文录音…", async () => {
          const text = await providerClient.transcribe(clip, requests.signal, prompt);
          if (disposed) return;
          const combined = [draft.value.trim(), text].filter(Boolean).join("\n");
          if (combined.length > voiceDraftLimit) throw new Error("草稿空间不足。请先发送或缩短草稿，再录音。");
          draft.value = combined;
          status.textContent = "检查或修改转写结果后即可发送。";
        }).then(() => { if (!disposed && !draft.disabled) draft.focus(); });
      };
      recorder.onerror = () => cancelRecording("录音失败，请重试或输入英文。");
      current.recorder = recorder;
      recorder.start();
      current.timer = window.setTimeout(() => {
        status.textContent = `已到 ${recordingSeconds} 秒上限，正在自动转写…`;
        finishRecording();
      }, recordingSeconds * 1000);
      status.textContent = hold ? "正在录音 · 松开转写 · 上滑取消" : "正在录音 · 点击结束并转写";
    } catch {
      if (!current.recorder) for (const track of stream.getTracks()) track.stop();
      cancelRecording("无法开始录音，请重试或输入英文。");
    }
  }

  function finishRecording(): void {
    const current = capture;
    if (!current || current.released) return;
    if (current.recorder?.state !== "recording") {
      cancelRecording("麦克风尚未就绪，请授权后再录音。");
      return;
    }
    current.released = true;
    clearHold();
    window.clearTimeout(current.timer);
    try {
      current.recorder.stop();
    } catch {
      cancelRecording("录音已中断，请重试。");
      return;
    } finally {
      for (const track of current.recorder.stream.getTracks()) track.stop();
    }
    status.textContent = "正在结束录音…";
    update();
  }

  holdButton.addEventListener("pointerdown", (event) => {
    if (event.button !== 0 || !event.isPrimary || hold) return;
    suppressPointerClick = false;
    if (capture || busy || !client || conversation.full) return;
    event.preventDefault();
    holdButton.focus({ preventScroll: true });
    holdButton.setPointerCapture(event.pointerId);
    hold = { id: event.pointerId, y: event.clientY, startedAt: event.timeStamp };
    // This gesture starts on pointerdown, so its synthesized click must not toggle it.
    suppressPointerClick = true;
    void startRecording();
  });
  holdButton.addEventListener("pointermove", (event) => {
    if (hold?.id === event.pointerId && voiceSlideCancels(hold.y, event.clientY)) cancelRecording("已取消录音。");
  });
  holdButton.addEventListener("pointerup", (event) => {
    if (hold?.id !== event.pointerId) return;
    if (voiceSlideCancels(hold.y, event.clientY)) cancelRecording("已取消录音。");
    else if (event.timeStamp - hold.startedAt >= holdThresholdMs) finishRecording();
    else {
      clearHold();
      if (capture?.recorder) status.textContent = "正在录音 · 点击结束并转写";
      update();
    }
  });
  for (const type of ["pointercancel", "lostpointercapture"] as const) {
    holdButton.addEventListener(type, (event) => {
      if (hold?.id !== event.pointerId) return;
      // 首次弹起浏览器麦克风权限弹窗时会触发 lostpointercapture，此时 recorder 尚未就绪，切为点按模式而非误取消
      if (capture?.recorder?.state === "recording") cancelRecording("已取消录音。");
      else clearHold();
    });
  }
  holdButton.addEventListener("contextmenu", (event) => event.preventDefault());
  holdButton.addEventListener("click", (event) => {
    if (hold || (event.detail > 0 && suppressPointerClick)) return;
    if (capture) finishRecording();
    else void startRecording();
  });
  composer.addEventListener("keydown", (event) => {
    if (event.repeat && event.target === holdButton && (event.key === "Enter" || event.key === " ")) {
      event.preventDefault();
    }
    if (event.key !== "Escape" || !capture || capture.released) return;
    event.preventDefault();
    cancelRecording("已取消录音。");
  });

  async function replay(text: string): Promise<void> {
    if (!client || capture) return;
    const providerClient = client;
    await perform("正在准备回复语音…", async () => {
      stopPlayback();
    stopShadowRecorder(true);
      const clip = await cache.get(text, () => providerClient.speech(text, requests.signal));
      if (disposed) return;
      audioUrl = URL.createObjectURL(clip);
      audio.src = audioUrl;
      audio.hidden = false;
      try {
        await audio.play();
        if (!disposed) status.textContent = "正在播放供应商生成的语音。";
      } catch {
        if (!disposed) status.textContent = "请使用播放器中的播放按钮。";
      }
    });
  }

  function appendTurn(text: string, reply: string): void {
    const replayButton = button("播放回复", () => void replay(reply));
    replayButtons.push(replayButton);
    const replyP = h("p", { class: "voice-reply-text", attrs: { lang: "en" } }, ...renderLinked(reply));
    bindWordLookup(replyP, () => reply);
    log.append(
      h("li", { class: "voice-turn voice-user" }, h("strong", { text: "你" }), h("p", { text, attrs: { lang: "en" } })),
      h("li", { class: "voice-turn" }, h("strong", { text: "Lena" }), replyP, replayButton),
    );
  }

  function appliedProviderText({ origin, chatVerified }: NonNullable<VoiceSession["provider"]>): string {
    const verification = chatVerified ? chatVerifiedText : "接口尚未测试。";
    return `已应用 · ${origin}。${verification}重新应用会清空对话和语音缓存。`;
  }

  function readProviderConfig(): VoiceConfig {
    return {
      baseUrl: base.input.value.trim(),
      chatModel: chat.input.value.trim(),
      sttModel: stt.input.value.trim(),
      ttsModel: tts.input.value.trim(),
      voice: voice.input.value.trim(),
    };
  }

  function cancelProviderTest(): void {
    if (!testRequest) return;
    const pending = testRequest;
    testRequest = undefined;
    pending.abort();
    providerTest.removeAttribute("aria-disabled");
    providerTestStatus.textContent = "";
  }

  function resetProviderTest(): void {
    cancelProviderTest();
    checkedSettings = undefined;
    providerTestStatus.textContent = "";
    providerFeedback.textContent = "";
  }

  function resolveEffectiveCredential(config: VoiceConfig): string {
    const inputToken = token.input.value.trim();
    if (inputToken) return inputToken;
    if (clearTokenRequested) return "";
    const prevProvider = session.provider;
    return prevProvider && prevProvider.config.baseUrl === config.baseUrl ? prevProvider.token : "";
  }

  async function verifyProviderChat(): Promise<void> {
    if (disposed || busy || capture || testRequest || !provider.reportValidity()) return;
    resetProviderTest();
    const config = readProviderConfig();
    const credential = resolveEffectiveCredential(config);
    const pending = new AbortController();
    const timeout = window.setTimeout(() => pending.abort(), providerTestTimeoutMs);
    testRequest = pending;
    providerTest.setAttribute("aria-disabled", "true");
    providerTestStatus.textContent = "正在测试对话接口…";
    try {
      await createVoiceClient(config, credential).verifyChat(pending.signal);
      if (testRequest !== pending) return;
      checkedSettings = { config, token: credential };
      providerTestStatus.textContent = chatVerifiedText;
    } catch (error) {
      if (testRequest !== pending) return;
      providerTestStatus.textContent = "";
      providerFeedback.textContent = pending.signal.aborted
        ? "对话接口测试超时。请检查网络或稍后重试。"
        : `对话接口测试失败。${error instanceof Error ? error.message : "请检查设置或稍后重试。"}`;
    } finally {
      window.clearTimeout(timeout);
      if (testRequest === pending) {
        testRequest = undefined;
        providerTest.removeAttribute("aria-disabled");
      }
    }
  }

  provider.addEventListener("input", resetProviderTest);
  provider.addEventListener("submit", (event) => {
    event.preventDefault();
    if (disposed || busy || capture) return;
    const checked = checkedSettings;
    resetProviderTest();
    try {
      const config = readProviderConfig();
      const prevProvider = session.provider;
      const credential = resolveEffectiveCredential(config);
      const chatVerified = checked !== undefined && checked.token === credential &&
        Object.entries(config).every(([field, value]) => checked.config[field as keyof VoiceConfig] === value);
      client = createVoiceClient(config, credential);
      token.input.value = "";
      clearTokenRequested = false;
      const sameChatEndpoint =
        prevProvider &&
        prevProvider.config.baseUrl === config.baseUrl &&
        prevProvider.config.chatModel === config.chatModel;
      if (!sameChatEndpoint) clearConversation();
      cache.clear();
      const origin = new URL(config.baseUrl).origin;
      session = ensureActiveSession();
      conversation = session.conversation;
      cache = session.cache;
      session.provider = { client, config, origin, chatVerified, token: credential };
      syncTokenBadge();
      recipient.textContent = `接收方 · ${origin}`;
      const persisted = saveVoiceConfig(config);
      providerStatus.textContent = appliedProviderText(session.provider);
      if (persisted) configuration.close("applied");
      else providerFeedback.textContent = "已应用。浏览器未能保存设置，下次需要重新填写。";
      status.textContent = sameChatEndpoint ? "已更新语音设置（保留当前对话）。" : "已应用语音设置。";
      update();
    } catch (error) {
      providerFeedback.textContent = error instanceof Error ? error.message : "无法应用供应商设置。";
    }
  });

  draft.addEventListener("input", update);
  draft.addEventListener("keydown", (event) => {
    if ((event.ctrlKey || event.metaKey) && event.key === "Enter" && !send.disabled) {
      event.preventDefault();
      composer.requestSubmit();
    }
  });
  composer.addEventListener("submit", (event) => {
    event.preventDefault();
    if (!client || capture || conversation.full) return;
    const providerClient = client;
    const text = draft.value.trim();
    if (!text) return;
    void perform("正在等待英文回复…", async () => {
      const { text: reply, cachedTokens } = await providerClient.chat(conversation.request(text), requests.signal);
      if (disposed) return;
      conversation.append(text, reply);
      appendTurn(text, reply);
      draft.value = "";
      scrollToLatest();
      session.cachedTokens = cachedTokens;
      showPromptStats();
      status.textContent = conversation.full ? `已完成 ${voiceTurnLimit} 轮。点击「新对话」继续练习。` : "收到回复。";
    }).then(() => { if (!disposed && !draft.disabled) draft.focus(); });
  });
  const onVisibilityOrHide = () => {
    if (document.hidden) {
      if (capture && !capture.released) cancelRecording("页面切入后台，已停止录音。");
      stopShadowRecorder(true);
    }
  };
  const onPageHide = () => {
    requests.abort();
    requests = new AbortController();
    resetProviderTest();
    releaseRecording();
    stopShadowRecorder(true);
    shadowAudio.pause();
    shadowAudio.removeAttribute("src");
    shadowAudio.load();
    shadowAudio.hidden = true;
    if (shadowAudioUrl) {
      URL.revokeObjectURL(shadowAudioUrl);
      shadowAudioUrl = undefined;
    }
    clearConversation();
    stopPlayback();
    token.input.value = "";
    clearTokenRequested = false;
    wipeActiveSession();
    client = undefined;
    recipient.textContent = "";
    providerStatus.textContent = loadVoiceConfig()
      ? "已填入上次保存的设置，尚未应用。请按需重新输入令牌，然后应用设置。"
      : "尚未应用供应商设置。";
    if (configuration.open) configuration.close();
    syncTokenBadge();
    update();
  };
  const onPageShow = (event: PageTransitionEvent) => {
    if (!event.persisted || disposed) return;
    session = ensureActiveSession();
    conversation = session.conversation;
    cache = session.cache;
    client = session.provider?.client;
    syncTokenBadge();
    update();
  };
  document.addEventListener("visibilitychange", onVisibilityOrHide);
  window.addEventListener("pagehide", onPageHide);
  window.addEventListener("pageshow", onPageShow);
  window.addEventListener("route:before", () => {
    disposed = true;
    document.removeEventListener("visibilitychange", onVisibilityOrHide);
    window.removeEventListener("pagehide", onPageHide);
    window.removeEventListener("pageshow", onPageShow);
    requests.abort();
    resetProviderTest();
    releaseRecording();
    stopShadowRecorder(true);
    shadowAudio.pause();
    shadowAudio.removeAttribute("src");
    shadowAudio.load();
    if (shadowAudioUrl) {
      URL.revokeObjectURL(shadowAudioUrl);
      shadowAudioUrl = undefined;
    }
    client = undefined;
    if (configuration.open) configuration.close();
    token.input.value = "";
    stopPlayback();
    cache.discardPending();
    draft.value = "";
    hint.value = "";
    log.replaceChildren();
    replayButtons.length = 0;
  }, { once: true });

  for (const [text, reply] of conversation.turns()) appendTurn(text, reply);
  if (log.childElementCount) requestAnimationFrame(() => { if (!disposed) scrollToLatest(); });
  showPromptStats();
  update();
  const body = h("section", { class: "voice-page", attrs: { "aria-label": "口语练习" } },
    toolbar,
    transcript,
    dock,
    configuration,
  );
  return shell({
    title: "英语口语", tab: "chat", body, action: settings, flush: true, due: dueCount(ctx),
    onOpenDrawer: () => {
      if (capture && !capture.released) cancelRecording("已取消录音。");
      stopShadowRecorder(true);
    },
  });
}
