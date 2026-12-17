import type { Ctx } from "../app";
import { annotate, resolveWord } from "../core/annotate";
import { h } from "../core/dom";
import { dueCount, dueWords, recordWordOutcome } from "../core/review";
import { enqueueInbox } from "../core/session";
import { AudioCache, createVoiceClient, isVoiceSessionRoute, loadVoiceConfig, saveVoiceConfig, VoiceConversation, voiceDraftLimit, voiceHintLimit, voiceSlideCancels, voiceTurnLimit } from "../core/voice";
import type { VoiceClient, VoiceConfig } from "../core/voice";
import { shell } from "./shell";
import { openWordModal } from "./word-modal";
import "./voice.css";

const recordingTypes = ["audio/webm;codecs=opus", "audio/mp4", "audio/webm", "audio/ogg;codecs=opus"];
const recordingSeconds = 60;
const holdThresholdMs = 250;
const providerTestTimeoutMs = 15_000;
const chatVerifiedText = "对话接口已验证。转写和语音合成未测试。";

const quickStarters: ReadonlyArray<readonly [string, string]> = [
  ["日常闲聊", "Hi! Let's have a casual English chat about my day."],
  ["咖啡点单", "Can we roleplay ordering coffee at a cafe in English?"],
  ["职场面试", "Let's practice a short English job interview together."],
  ["旅行问路", "Let's practice asking for directions while traveling."],
];

type RecordingCapture = { recorder?: MediaRecorder; timer?: number; released?: boolean };

type VoiceSession = {
  conversation: VoiceConversation;
  cache: AudioCache;
  provider?: { client: VoiceClient; config: VoiceConfig; origin: string; chatVerified: boolean; token: string };
  cachedTokens?: number | null;
  targetWords?: string[];
  hitWords?: Set<string>;
  autoSend?: boolean;
  autoSpeak?: boolean;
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
  let inputMode: "voice" | "text" = "voice";
  let capture: RecordingCapture | undefined;
  let hold: { id: number; y: number; startedAt: number } | undefined;
  let suppressPointerClick = false;
  const route = location.hash;
  let audioUrl: string | undefined;
  const replayButtons: HTMLButtonElement[] = [];
  const starterButtons: HTMLButtonElement[] = [];
  let settingsInvoker: HTMLButtonElement | undefined;

  let testRequest: AbortController | undefined;
  let checkedSettings: { config: VoiceConfig; token: string } | undefined;
  let clearTokenRequested = false;
  const base = providerField("voice-base", "API 基础地址（HTTPS）", "https://api.openai.com/v1", {
    type: "url", hint: "OpenAI 兼容接口地址（常以 /v1 结尾），请勿包含令牌。",
  });
  const chat = providerField("voice-chat-model", "对话模型", "gpt-4o-mini");
  const stt = providerField("voice-stt-model", "转写模型", "whisper-1");
  const tts = providerField("voice-tts-model", "语音合成模型", "tts-1");
  const voice = providerField("voice-name", "音色", "alloy");
  const token = providerField("voice-token", "访问令牌（可选）", "sk-...（无密钥代理可留空）", {
    type: "password", required: false, hint: "仅存于当前会话内存，离开聊天板块或关闭页面立即清除。",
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

  const accurateModel = button("gpt-4o-transcribe", () => {
    stt.input.value = "gpt-4o-transcribe";
    resetProviderTest();
    stt.input.focus();
  });
  const whisperModel = button("whisper-1", () => {
    stt.input.value = "whisper-1";
    resetProviderTest();
    stt.input.focus();
  });
  const providerStatus = h("p", { class: "voice-meta", attrs: { role: "status" }, text: session.provider
    ? appliedProviderText(session.provider)
    : saved ? "已填入上次保存的设置，尚未应用。请按需填写令牌后保存。" : "请填写支持 CORS 的 OpenAI 兼容接口。" });
  const providerSave = button("保存并应用");
  const providerTest = button("测试连接", () => void verifyProviderChat());
  const providerTestStatus = h("p", { class: "voice-meta", attrs: { role: "status" } });
  const providerFeedback = h("p", { class: "voice-meta", attrs: { role: "alert" } });
  const hint = h("input", { attrs: { id: "voice-hint", type: "text", lang: "en", maxlength: String(voiceHintLimit), placeholder: "如话题词或专有名词（可选）", autocomplete: "off" } });
  const hintField = h("div", { class: "voice-provider-field" }, h("label", { text: "转写提示词（可选）", attrs: { for: "voice-hint" } }), hint);
  const privacy = h("details", { class: "voice-privacy" },
    h("summary", { text: "数据与隐私说明" }),
    h("p", { class: "voice-meta", text: "录音、转写提示、本轮目标练习词和消息仅直接发往你填写的供应商地址。地址、模型和音色保存在此浏览器，令牌仅留内存，离开聊天板块或关闭页面即清，不进学习备份。" }),
  );
  const autoSendCheckbox = h("input", { attrs: { type: "checkbox", id: "voice-auto-send" } }) as HTMLInputElement;
  autoSendCheckbox.checked = session.autoSend ?? true;
  autoSendCheckbox.addEventListener("change", () => {
    session.autoSend = autoSendCheckbox.checked;
  });
  const autoSpeakCheckbox = h("input", { attrs: { type: "checkbox", id: "voice-auto-speak" } }) as HTMLInputElement;
  autoSpeakCheckbox.checked = session.autoSpeak ?? true;
  autoSpeakCheckbox.addEventListener("change", () => {
    session.autoSpeak = autoSpeakCheckbox.checked;
  });
  const flowSwitches = h("div", { class: "row" },
    h("label", { class: "voice-meta" }, autoSendCheckbox, " 转写后自动发送"),
    h("label", { class: "voice-meta" }, autoSpeakCheckbox, " 自动朗读回复（本机语音）"),
  );
  const promptStats = h("p", { class: "voice-meta" });
  const audioStats = h("p", { class: "voice-meta" });
  const metricsDetails = h("details", { class: "voice-metrics" },
    h("summary", { text: "对话与回放缓存" }),
    promptStats,
    audioStats,
  );
  const sectionConnect = h("fieldset", { class: "voice-section" },
    h("legend", { text: "1. AI 接口连接" }),
    h("div", { class: "voice-section-grid" }, base.field, token.field, chat.field),
    h("div", { class: "voice-test-row" }, providerTest, providerTestStatus, providerFeedback),
  );
  const sectionSpeech = h("fieldset", { class: "voice-section" },
    h("legend", { text: "2. 语音转写与朗读" }),
    flowSwitches,
    h("div", { class: "voice-section-grid" },
      h("div", { class: "voice-transcription" }, stt.field, h("div", { class: "voice-presets" }, whisperModel, accurateModel)),
      tts.field,
      voice.field,
      hintField,
    ),
  );
  const sectionPrivacy = h("fieldset", { class: "voice-section" },
    h("legend", { text: "3. 隐私与缓存" }),
    privacy,
    metricsDetails,
  );
  const configuration = h("dialog", { class: "voice-settings", attrs: { id: "voice-settings", "aria-labelledby": "voice-settings-title" } });
  const closeSettings = button("关闭", () => configuration.close());
  const cancelSettings = button("取消", () => configuration.close());
  const provider = h("form", { class: "voice-provider" },
    sectionConnect,
    sectionSpeech,
    sectionPrivacy,
    h("div", { class: "voice-provider-footer" },
      h("div", { class: "voice-provider-actions" }, cancelSettings, providerSave),
    ),
  );
  configuration.addEventListener("click", (event) => {
    if (event.target === configuration) configuration.close();
  });
  configuration.append(
    h("div", { class: "voice-settings-header" }, h("h2", { text: "语音对话设置", attrs: { id: "voice-settings-title" } }), closeSettings),
    providerStatus,
    provider,
  );

  const settings = button("语音设置", () => openSettings(settings));
  settings.className = "voice-settings-trigger";
  const setup = button("配置 AI 接口", () => openSettings(setup));
  setup.className = "voice-setup";
  for (const trigger of [settings, setup]) {
    trigger.setAttribute("aria-haspopup", "dialog");
    trigger.setAttribute("aria-controls", configuration.id);
    trigger.setAttribute("aria-expanded", "false");
  }

  function openSettings(invoker: HTMLButtonElement): void {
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
    const target = configuration.returnValue === "applied"
      ? (inputMode === "voice" ? holdButton : draft)
      : invoker?.hidden ? settings : invoker;
    target?.focus({ preventScroll: true });
  });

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

  const status = h("p", { class: "voice-status", attrs: { role: "status" }, text: conversation.full
    ? `已完成 ${voiceTurnLimit} 轮。点击「新对话」继续练习。`
    : "" });
  const recipient = h("p", { class: "voice-meta voice-recipient" });
  const syncRecipient = (): void => {
    const active = session.provider;
    if (!active) {
      recipient.textContent = "";
      return;
    }
    const host = active.origin.replace(/^https?:\/\//, "");
    recipient.textContent = `${active.config.chatModel} · ${host}`;
  };
  syncRecipient();

  const onboardingCard = h("section", { class: "card voice-onboarding" },
    h("h3", { text: "随时与 AI 聊英语" }),
    h("p", { class: "voice-meta", text: "连接 OpenAI 兼容接口后即可按住说话或打字对话，AI 回复支持朗读与点词查释义。" }),
    setup,
  );
  const starterRow = h("div", { class: "voice-starters" }, ...quickStarters.map(([label, prompt]) => {
    const btn = h("button", {
      class: "voice-starter",
      text: label,
      attrs: { type: "button" },
      on: { click: () => sendMessage(prompt) },
    });
    starterButtons.push(btn);
    return btn;
  }));
  const welcomeCard = h("div", { class: "voice-welcome" },
    h("h3", { text: "直接开口说英语吧" }),
    h("p", { class: "voice-meta", text: "按住下方说话，或选一个话题立刻开聊" }),
    starterRow,
  );
  // 选取本轮 3–5 个目标练习词（优先到期词 + 今日聊天词）注入系统提示词，并在用户说出时计入 SRS
  const pickTargetWords = (): string[] => {
    const out: string[] = [];
    const seen = new Set<string>();
    const add = (w: string) => {
      const clean = w.trim();
      if (!clean || seen.has(clean.toLowerCase()) || out.length >= 5) return;
      seen.add(clean.toLowerCase());
      out.push(clean);
    };
    for (const w of dueWords(ctx.words, ctx.state.words, Date.now(), ctx.lookup)) add(w.w);
    for (const m of ctx.state.chat.msgs) add(m.w);
    for (const w of ctx.words) add(w.w);
    return out;
  };
  if (!session.targetWords?.length) session.targetWords = pickTargetWords();
  session.hitWords ??= new Set<string>();
  conversation.setTargetWords(session.targetWords);

  const targetBar = h("div", { class: "voice-content row", attrs: { "aria-label": "本轮目标词" } });
  const renderTargetBar = () => {
    const targets = session.targetWords ?? [];
    const hits = session.hitWords ?? new Set<string>();
    if (!targets.length) {
      targetBar.hidden = true;
      return;
    }
    targetBar.hidden = false;
    targetBar.replaceChildren(
      h("span", { class: "voice-meta", text: `目标词 ${hits.size}/${targets.length}：` }),
      ...targets.map((w) => {
        const hit = hits.has(w.toLowerCase());
        return h("button", {
          class: hit ? "chip" : "chip quiet",
          text: hit ? `✓ ${w}` : w,
          attrs: { type: "button", lang: "en", title: hit ? "本轮已说出并计入复习" : "点击查词或加入生词本" },
          on: {
            click: () => {
              enqueueInbox(ctx, w, { source: "voice" });
              openWordModal(ctx, { word: w });
            },
          },
        });
      }),
    );
  };
  renderTargetBar();

  const recordTargetHits = (utterance: string) => {
    const targets = session.targetWords ?? [];
    if (!targets.length) return;
    const hits = (session.hitWords ??= new Set<string>());
    const tokens = utterance.toLowerCase().match(/[a-z]+(?:[-'][a-z]+)*/g) ?? [];
    const lemmas = new Set<string>();
    for (const tok of tokens) {
      lemmas.add(tok);
      const resolved = resolveWord(tok, ctx.forms, ctx.lookup);
      if (resolved) lemmas.add(resolved.toLowerCase());
    }
    let changed = false;
    for (const target of targets) {
      const key = target.toLowerCase();
      if (!hits.has(key) && lemmas.has(key)) {
        hits.add(key);
        recordWordOutcome(ctx, target, "good", Date.now());
        changed = true;
      }
    }
    if (changed) renderTargetBar();
  };

  const speakLocalReply = (text: string) => {
    if (!ctx.state.settings.sound || typeof speechSynthesis === "undefined") return;
    try {
      const u = new SpeechSynthesisUtterance(text);
      u.lang = "en-US";
      speechSynthesis.cancel();
      speechSynthesis.speak(u);
    } catch { /* ignore */ }
  };

  const emptyState = h("div", { class: "voice-empty" }, onboardingCard, welcomeCard);
  const log = h("ol", { class: "voice-log", attrs: { role: "log", "aria-label": "英文对话", "aria-relevant": "additions" } });
  const transcript = h("div", { class: "voice-transcript", attrs: { role: "region", "aria-label": "对话记录", tabindex: "0" } },
    h("div", { class: "voice-content voice-transcript-content" }, targetBar, emptyState, log),
  );
  const draft = h("textarea", {
    attrs: {
      id: "voice-draft",
      lang: "en",
      rows: "1",
      maxlength: String(voiceDraftLimit),
      placeholder: "输入英文和 AI 聊天…",
      "aria-label": "输入英文消息",
    },
  });
  const audio = h("audio", { attrs: { controls: "", preload: "none", "aria-label": "供应商生成的回复语音" } });
  audio.hidden = true;

  const modeToggle = h("button", {
    class: "voice-mode-toggle",
    text: "打字",
    attrs: { type: "button", "aria-label": "切换语音或键盘输入" },
    on: {
      click: () => {
        if (capture) return;
        inputMode = inputMode === "voice" ? "text" : "voice";
        update();
        if (inputMode === "text" && !draft.disabled) draft.focus();
      },
    },
  });
  const holdButton = h("button", { class: "voice-hold", text: "按住说话 / 点按录音", attrs: { type: "button" } });
  const cancel = button("取消", () => cancelRecording("已取消录音。"));
  const send = button("发送");
  const newChat = button("新对话", () => {
    clearConversation();
    status.textContent = "";
    update();
    if (inputMode === "text" && !draft.disabled) draft.focus();
  });
  const toolbar = h("div", { class: "voice-content voice-toolbar" },
    h("div", { class: "voice-toolbar-info" }, h("span", { class: "voice-dot", attrs: { "aria-hidden": "true" } }), recipient),
    newChat,
  );
  const feedbackBar = h("div", { class: "voice-feedback" }, status, cancel);
  const textInputRow = h("div", { class: "voice-text-row" }, draft, send);
  const dockBar = h("div", { class: "voice-bar" }, modeToggle, holdButton, textInputRow);
  const composer = h("form", { class: "voice-content voice-composer" },
    feedbackBar,
    audio,
    dockBar,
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
    onboardingCard.hidden = Boolean(client);
    welcomeCard.hidden = !client;
    providerSave.disabled = running;
    providerTest.disabled = running;
    modeToggle.disabled = Boolean(capture);
    modeToggle.textContent = inputMode === "voice" ? "打字" : "语音";
    modeToggle.setAttribute("aria-label", inputMode === "voice" ? "切换键盘输入" : "切换语音说话");
    holdButton.hidden = inputMode !== "voice";
    textInputRow.hidden = inputMode !== "text";
    holdButton.disabled = Boolean(capture?.released) || (!capture && unavailable);
    holdButton.dataset.recording = String(Boolean(capture && !capture.released));
    holdButton.textContent = conversation.full
      ? "本轮已满，请开始新对话"
      : hold ? "松开转写 · 上滑取消" : capture ? "点击结束并转写" : "按住说话 / 点按录音";
    cancel.hidden = !capture || Boolean(capture.released);
    feedbackBar.hidden = !status.textContent.trim() && cancel.hidden;
    hint.disabled = running;
    draft.disabled = unavailable;
    send.disabled = unavailable || !draft.value.trim();
    newChat.disabled = !client || running || !log.childElementCount;
    for (const replayBtn of replayButtons) replayBtn.disabled = running;
    for (const starterBtn of starterButtons) starterBtn.disabled = unavailable;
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
    conversation.clear();
    session.targetWords = pickTargetWords();
    session.hitWords = new Set<string>();
    conversation.setTargetWords(session.targetWords);
    renderTargetBar();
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

  function sendMessage(rawText: string, clearDraft = false): void {
    if (!client || capture || busy || conversation.full) return;
    const providerClient = client;
    const text = rawText.trim();
    if (!text) return;
    void perform("正在等待 AI 回复…", async () => {
      const { text: reply, cachedTokens } = await providerClient.chat(conversation.request(text), requests.signal);
      if (disposed) return;
      conversation.append(text, reply);
      recordTargetHits(text);
      appendTurn(text, reply);
      if (clearDraft) draft.value = "";
      scrollToLatest();
      session.cachedTokens = cachedTokens;
      showPromptStats();
      status.textContent = conversation.full ? `已完成 ${voiceTurnLimit} 轮。点击「新对话」继续练习。` : "";
      if (autoSpeakCheckbox.checked) speakLocalReply(reply);
    }).then(() => {
      if (!disposed && inputMode === "text" && !draft.disabled) draft.focus();
    });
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
    if (restoreFocus && !holdButton.hidden) holdButton.focus();
  }

  async function startRecording(): Promise<void> {
    if (!client || disposed || busy || capture || conversation.full) return;
    if (!navigator.mediaDevices?.getUserMedia || typeof MediaRecorder === "undefined") {
      cancelRecording("当前浏览器无法录音，请切换打字输入。录音需要 HTTPS 与麦克风支持。");
      return;
    }
    stopPlayback();
    const current: RecordingCapture = {};
    capture = current;
    status.textContent = "正在请求麦克风权限…";
    update();
    let stream: MediaStream;
    try {
      stream = await navigator.mediaDevices.getUserMedia({ audio: true });
    } catch {
      if (capture === current) cancelRecording("无法使用麦克风，请检查浏览器权限或切换打字输入。");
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
        let autoSendText = "";
        void perform("正在转写英文录音…", async () => {
          const text = await providerClient.transcribe(clip, requests.signal, prompt);
          if (disposed) return;
          const combined = [draft.value.trim(), text].filter(Boolean).join(" ");
          if (combined.length > voiceDraftLimit) throw new Error("草稿空间不足。请先发送或缩短草稿，再录音。");
          if (autoSendCheckbox.checked && combined.trim() && !conversation.full) {
            autoSendText = combined.trim();
            draft.value = "";
            status.textContent = "已转写，正在自动发送…";
          } else {
            draft.value = combined;
            inputMode = "text";
            status.textContent = "已转写，确认后按回车或点击发送。";
          }
        }).then(() => {
          if (disposed) return;
          if (autoSendText) sendMessage(autoSendText, true);
          else if (!draft.disabled) draft.focus();
        });
      };
      recorder.onerror = () => cancelRecording("录音失败，请重试或切换打字输入。");
      current.recorder = recorder;
      recorder.start();
      current.timer = window.setTimeout(() => {
        status.textContent = `已到 ${recordingSeconds} 秒上限，正在自动转写…`;
        finishRecording();
      }, recordingSeconds * 1000);
      status.textContent = hold ? "正在录音 · 松开转写 · 上滑取消" : "正在录音 · 点击结束并转写";
    } catch {
      if (!current.recorder) for (const track of stream.getTracks()) track.stop();
      cancelRecording("无法开始录音，请重试或切换打字输入。");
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
      const clip = await cache.get(text, () => providerClient.speech(text, requests.signal));
      if (disposed) return;
      audioUrl = URL.createObjectURL(clip);
      audio.src = audioUrl;
      audio.hidden = false;
      try {
        await audio.play();
        if (!disposed) status.textContent = "";
      } catch {
        if (!disposed) status.textContent = "请使用播放器中的播放按钮。";
      }
    });
  }

  function appendTurn(text: string, reply: string): void {
    const turnIdx = replayButtons.length;
    const replayButton = button("朗读", () => void replay(reply));
    replayButton.className = "voice-replay";
    replayButtons.push(replayButton);
    const replyP = h("p", { class: "voice-reply-text", attrs: { lang: "en" } }, ...renderLinked(reply));
    bindWordLookup(replyP, () => reply);
    const footer = h("div", { class: "voice-turn-footer" },
      h("span", { class: "voice-meta", text: turnIdx === 0 ? "点词查释义" : `#${turnIdx + 1}` }),
      replayButton,
    );
    log.append(
      h("li", { class: "voice-turn voice-user" }, h("p", { text, attrs: { lang: "en" } })),
      h("li", { class: "voice-turn" }, replyP, footer),
    );
  }

  function appliedProviderText({ origin, chatVerified }: NonNullable<VoiceSession["provider"]>): string {
    const verification = chatVerified ? chatVerifiedText : "接口尚未测试。";
    return `已应用 · ${origin}。${verification}更换地址或模型时会开启新对话。`;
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
      syncRecipient();
      const persisted = saveVoiceConfig(config);
      providerStatus.textContent = appliedProviderText(session.provider);
      if (persisted) configuration.close("applied");
      else providerFeedback.textContent = "已应用。浏览器未能保存设置，下次需要重新填写。";
      status.textContent = "";
      update();
    } catch (error) {
      providerFeedback.textContent = error instanceof Error ? error.message : "无法应用供应商设置。";
    }
  });

  draft.addEventListener("input", update);
  draft.addEventListener("keydown", (event) => {
    if (event.key === "Enter" && !event.shiftKey && !event.isComposing && !send.disabled) {
      event.preventDefault();
      composer.requestSubmit();
    }
  });
  composer.addEventListener("submit", (event) => {
    event.preventDefault();
    sendMessage(draft.value, true);
  });
  const onVisibilityOrHide = () => {
    if (document.hidden && capture && !capture.released) {
      cancelRecording("页面切入后台，已停止录音。");
    }
  };
  const onPageHide = () => {
    requests.abort();
    requests = new AbortController();
    resetProviderTest();
    releaseRecording();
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
    syncRecipient();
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
  const body = h("section", { class: "voice-page", attrs: { "aria-label": "AI 英语对话" } },
    toolbar,
    transcript,
    dock,
    configuration,
  );
  return shell({
    title: "英语口语", tab: "chat", body, action: settings, flush: true, due: dueCount(ctx),
    onOpenDrawer: () => {
      if (capture && !capture.released) cancelRecording("已取消录音。");
    },
  });
}
