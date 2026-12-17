import { h } from "../core/dom";
import type { Ctx } from "../app";
import { ARTICLE_CAT_FILES } from "../core/articles";
import {
  clearUnsavedBookCampaign,
  hasBlockedCampaignLoad,
  readBookCampaign,
  restoreBookCampaignMemory,
  snapshotBookCampaignMemory,
  writeBookCampaign,
} from "../core/book-campaign";
import { writeWordContexts } from "../core/contexts";
import { bumpCrossTabRevForce, isCrossTabStale, verifyAndBumpCrossTabRev } from "../core/cross-tab";
import { writeImportedArticles } from "../core/imports";
import { validateJsonStructureBounds } from "../core/json-guard";
import {
  applyTheme,
  PREF_KEYS,
  restoreWorkspacePrefsRaw,
  snapshotWorkspacePrefsRaw,
  writeWorkspacePrefs,
} from "../core/prefs";
import { localDay } from "../core/random";
import { dueCount } from "../core/review";
import { SCENES } from "../core/scenes";
import { STORAGE_KEY } from "../core/state";
import { hasBlockedStateLoad } from "../core/storage";
import { evictRegenerableCache, STORAGE_KEYS } from "../core/storage-keys";
import { SENTENCE_SOURCE_LABEL, type SentenceSource, type ThemeMode } from "../core/types";
import { SHARED_SPEC } from "../shared/spec";
import { activeBookId, BOOK_LABELS, DEFAULT_BOOK, type BookId } from "../core/wordbooks";
import { exportWorkspaceBackup, parseWorkspaceBackup, totalDroppedCount } from "../core/workspace-backup";
import { shell } from "./shell";

export function bookOfflineDataFiles(book: BookId): string[] {
  return [
    "lookup.json",
    "word-details.json",
    `chat-examples/${book}.json`,
    ...(book === DEFAULT_BOOK ? [] : [`wordbooks/${book}.json`, `sentences/${book}.json`]),
    ...Array.from({ length: 6 }, (_, i) => `stories/${book}/${i + 1}.json`),
  ];
}

/** 逐个核对所有真实资源 URL 是否已真实落盘于 CacheStorage（不再依赖 localStorage 标记或猜 chunk 名）。 */
export async function verifyCachedUrls(urls: readonly string[]): Promise<boolean> {
  if (typeof caches === "undefined" || urls.length === 0) return false;
  try {
    for (const url of urls) {
      if (!(await caches.match(url))) return false;
    }
    return true;
  } catch {
    return false;
  }
}

function sourceRow(name: string, detail: string, href: string): HTMLElement {
  return h(
    "div",
    { class: "source-row" },
    h(
      "div",
      {},
      h("div", { class: "source-name", text: name }),
      h("div", { class: "muted", text: detail }),
    ),
    h("a", {
      class: "plain source-link",
      text: "来源",
      attrs: { href, target: "_blank", rel: "noreferrer" },
    }),
  );
}

function examSummary(goals: Ctx["state"]["goals"]): { date: string; time: string; name: string } | null {
  const upcoming = goals
    .map((g) => ({ ...g, ms: +new Date(g.date) }))
    .filter((g) => !Number.isNaN(g.ms))
    .sort((a, b) => a.ms - b.ms);
  const next = upcoming.find((g) => g.ms >= Date.now()) ?? upcoming[upcoming.length - 1];
  if (!next) return null;
  const when = new Date(next.ms);
  return {
    date: when.toLocaleDateString("zh-CN", { year: "numeric", month: "long", day: "numeric" }),
    time: when.toLocaleTimeString("zh-CN", { hour: "2-digit", minute: "2-digit", hour12: false }),
    name: next.name,
  };
}

function offlineCard(book: ReturnType<typeof activeBookId>): HTMLElement {
  const base = import.meta.env.BASE_URL;
  const status = h("p", { class: "muted", attrs: { role: "status" } });
  const cacheName = "lena-corpus-v1";
  const supported = typeof caches !== "undefined";

  const dataUrl = (file: string): string => new URL(`${base}data/${file}`, location.href).href;
  const coreBookFiles = bookOfflineDataFiles(book);
  const novelFiles = [
    "articles-index.json",
    ...ARTICLE_CAT_FILES.map((slug) => `articles/${slug}.json`),
  ];

  // 共享互斥锁与路由中止控制器：防止 3 个离线包并发写入与离页后后台继续拉取大文件
  let offlineCacheBusy = false;
  const packButtons: HTMLButtonElement[] = [];
  const routeAbort = new AbortController();
  const onRouteBefore = (): void => {
    routeAbort.abort();
  };
  window.addEventListener("route:before", onRouteBefore, { once: true });

  const setAllPackButtonsDisabled = (disabled: boolean): void => {
    for (const b of packButtons) {
      b.disabled = disabled || !supported;
    }
  };

  async function hasAll(files: readonly string[]): Promise<boolean> {
    if (!supported) return false;
    return verifyCachedUrls(files.map(dataUrl));
  }

  async function readTextWithByteLimit(res: Response, maxBytes: number): Promise<string> {
    const lenHeader = Number(res.headers.get("content-length") ?? 0);
    if (Number.isFinite(lenHeader) && lenHeader > maxBytes) {
      throw new Error("离线资源体积超过 16 MB 安全上限");
    }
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
            throw new Error("离线资源体积超过 16 MB 安全上限");
          }
          chunks.push(decoder.decode(value, { stream: true }));
        }
        chunks.push(decoder.decode());
        return chunks.join("");
      } finally {
        reader.releaseLock();
      }
    }
    const text = await res.text();
    if (new TextEncoder().encode(text).byteLength > maxBytes) {
      throw new Error("离线资源体积超过 16 MB 安全上限");
    }
    return text;
  }

  async function cacheFiles(files: readonly string[], signal: AbortSignal): Promise<boolean> {
    if (!supported) return false;
    const MAX_CACHE_JSON_BYTES = 16 * 1024 * 1024;
    const cache = await caches.open(cacheName);
    const urls = files.map(dataUrl);
    const staged: { url: string; text: string }[] = [];
    for (const url of urls) {
      if (signal.aborted) throw new DOMException("Aborted", "AbortError");
      const reqController = new AbortController();
      const onParentAbort = () => reqController.abort();
      signal.addEventListener("abort", onParentAbort, { once: true });
      const timer = window.setTimeout(() => reqController.abort(), 30_000);
      try {
        const res = await fetch(url, { cache: "reload", redirect: "error", signal: reqController.signal });
        if (res.status !== 200 || res.redirected || (res.type && res.type !== "basic")) {
          throw new Error(`HTTP ${res.status}`);
        }
        const ct = res.headers.get("content-type")?.toLowerCase() ?? "";
        if (!ct || (!ct.includes("json") && !ct.includes("octet-stream"))) {
          throw new Error("离线资源返回了非 JSON 响应（可能遇到网络登录门户）");
        }
        const text = await readTextWithByteLimit(res, MAX_CACHE_JSON_BYTES);
        try {
          validateJsonStructureBounds(text);
          JSON.parse(text);
        } catch {
          throw new Error("离线资源内容不是有效的 JSON，已保留原有缓存");
        }
        staged.push({ url, text });
      } finally {
        window.clearTimeout(timer);
        signal.removeEventListener("abort", onParentAbort);
      }
    }
    for (const item of staged) {
      if (signal.aborted) throw new DOMException("Aborted", "AbortError");
      const safeHeaders = new Headers({ "content-type": "application/json; charset=utf-8" });
      await cache.put(item.url, new Response(item.text, { status: 200, statusText: "OK", headers: safeHeaders }));
    }
    return verifyCachedUrls(urls);
  }

  const hasSwController = (): boolean =>
    typeof navigator !== "undefined" && "serviceWorker" in navigator && Boolean(navigator.serviceWorker.controller);

  function makePackRow(title: string, detail: string, files: readonly string[]): HTMLElement {
    const stateText = h("small", { class: "muted", text: supported ? "检测缓存中…" : "当前环境不支持离线缓存" });
    const btn = h("button", {
      class: "chip quiet",
      text: "离线缓存",
      attrs: { type: "button" },
      on: {
        click: async () => {
          if (offlineCacheBusy || !supported) return;
          offlineCacheBusy = true;
          setAllPackButtonsDisabled(true);
          stateText.textContent = "正在缓存…";
          status.textContent = `正在下载「${title}」…`;
          try {
            const verified = await cacheFiles(files, routeAbort.signal);
            if (!stateText.isConnected) return;
            if (verified) {
              const swReady = hasSwController();
              stateText.textContent = swReady ? "已离线可用" : "已缓存，等待离线服务生效";
              btn.textContent = "更新缓存";
              status.textContent = swReady
                ? `「${title}」已完整缓存并核验，断网也可正常使用。`
                : `「${title}」已写入本机缓存，刷新页面待离线服务接管后即可断网使用。`;
            } else {
              stateText.textContent = "缓存未完整落盘，请检查存储空间";
              status.textContent = `「${title}」下载完成但核验未通过，请释放存储空间后重试。`;
            }
          } catch (err) {
            if (!stateText.isConnected || routeAbort.signal.aborted) return;
            const reason = err instanceof Error && err.message ? err.message : "请检查网络或存储空间";
            stateText.textContent = "缓存失败";
            status.textContent = `「${title}」缓存失败：${reason}`;
          } finally {
            offlineCacheBusy = false;
            if (stateText.isConnected) setAllPackButtonsDisabled(false);
          }
        },
      },
    }) as HTMLButtonElement;
    packButtons.push(btn);
    if (!supported) btn.disabled = true;
    else {
      void hasAll(files).then((cached) => {
        if (!stateText.isConnected) return;
        const swReady = hasSwController();
        stateText.textContent = cached
          ? (swReady ? "已离线可用" : "已缓存，等待离线服务生效")
          : "尚未完整缓存（访问对应页面也会逐步缓存）";
        if (cached) btn.textContent = "更新缓存";
      });
    }
    return h(
      "div",
      { class: "source-row" },
      h("div", {}, h("div", { class: "source-name", text: title }), h("div", { class: "muted", text: detail }), stateText),
      btn,
    );
  }

  return h(
    "section",
    { class: "card stack source-card" },
    h("h2", { text: "离线资源包" }),
    h("p", { class: "muted", text: "基础词库与剧情骨架已随应用缓存。需要断网读小说、看资讯或推完当前词书全部六章剧情时，可提前一键缓存。" }),
    makePackRow(
      `${BOOK_LABELS[book]}完整学习包`,
      "全量查词 + 10,875 词结构化搭配 + 例句语境 + 当前词书六章剧情正文",
      coreBookFiles,
    ),
    makePackRow(
      "小说书架（304 本 · 2,194 节）",
      "索引 + 10 个分类正文分包（含 600 节中英译文）",
      novelFiles,
    ),
    makePackRow("英文资讯库（1,083 篇）", "约 2.2 MB，NASA 科学报道与论坛原帖", ["feed.json"]),
    status,
  );
}

export function renderSettings(ctx: Ctx): HTMLElement {
  const st = ctx.state;
  const exam = examSummary(st.goals);
  const note = h("div", { class: "muted", attrs: { role: "status" } });
  const activeBook = activeBookId(st);
  const newCap = h("select", {
    attrs: { "aria-label": "每天最多几条新词" },
    on: {
      change: () => {
        st.settings.newCap = Number(newCap.value);
        ctx.save();
        note.textContent = "已保存，明天生效；多余名额会优先留给到期复习词。";
      },
    },
  });
  const syncNewCapOptions = (): void => {
    const cap = Math.min(st.settings.newCap, st.settings.quota);
    newCap.replaceChildren(
      ...Array.from({ length: st.settings.quota }, (_, i) => i + 1).map((n) =>
        h("option", {
          text: n === st.settings.quota ? `${n} 条（全部新词）` : `${n} 条（留 ${st.settings.quota - n} 条给复习）`,
          attrs: { value: String(n), ...(cap === n ? { selected: "" } : {}) },
        }),
      ),
    );
    newCap.value = String(cap);
  };
  syncNewCapOptions();

  const quotaChoices = [...new Set([...SHARED_SPEC.quotaPresets, st.settings.quota])].sort((a, b) => a - b);
  const quota = h(
    "select",
    {
      attrs: { "aria-label": "每天默认几条" },
      on: {
        change: () => {
          const v = Number((quota as HTMLSelectElement).value);
          st.settings.quota = Math.min(SHARED_SPEC.quotaMax, Math.max(SHARED_SPEC.quotaMin, Math.trunc(v) || 12));
          st.settings.newCap = Math.min(st.settings.newCap, st.settings.quota);
          syncNewCapOptions();
          ctx.save();
          note.textContent = "已保存，明天生效；今天想多聊可以点「再聊 5 个词」。";
        },
      },
    },
    ...quotaChoices.map((n) =>
      h("option", { text: `${n} 条`, attrs: { value: String(n), ...(st.settings.quota === n ? { selected: "" } : {}) } }),
    ),
  );

  const sceneSelect = h(
    "select",
    {
      attrs: { "aria-label": "六级聊天主题" },
      on: {
        change: () => {
          st.storySceneId = sceneSelect.value;
          ctx.save();
          note.textContent = "已保存主题，下次选新词时生效。";
        },
      },
    },
    h("option", { text: "自动轮换", attrs: { value: "" } }),
    ...SCENES.map((scene) => h("option", { text: scene.title, attrs: { value: scene.id } })),
  );
  sceneSelect.value = SCENES.some((scene) => scene.id === st.storySceneId) ? st.storySceneId : "";

  const appearanceStatus = h("div", { class: "muted tiny", attrs: { role: "status" } });
  const themeMode = h(
    "select",
    {
      attrs: { "aria-label": "外观主题" },
      on: {
        change: () => {
          const val = themeMode.value as ThemeMode;
          st.settings.theme = val;
          applyTheme(val);
          ctx.save();
          appearanceStatus.textContent = val === "auto" ? "已切换为跟随系统外观。" : val === "dark" ? "已切换为深色模式。" : "已切换为浅色模式。";
        },
      },
    },
    ...(
      [
        ["auto", "跟随系统"],
        ["light", "浅色暖纸"],
        ["dark", "深色护眼"],
      ] as const
    ).map(([v, label]) =>
      h("option", { text: label, attrs: { value: v, ...((st.settings.theme ?? "auto") === v ? { selected: "" } : {}) } }),
    ),
  );

  const sound = h("input", {
    attrs: { type: "checkbox", ...(st.settings.sound ? { checked: "" } : {}) },
    on: {
      change: () => {
        st.settings.sound = (sound as HTMLInputElement).checked;
        ctx.save();
        appearanceStatus.textContent = st.settings.sound ? "已开启单词朗读发音。" : "已关闭单词朗读发音。";
      },
    },
  });

  const sfxChecked = st.settings.sfx ?? st.settings.sound;
  const sfxToggle = h("input", {
    attrs: { type: "checkbox", ...(sfxChecked ? { checked: "" } : {}) },
    on: {
      change: () => {
        st.settings.sfx = (sfxToggle as HTMLInputElement).checked;
        ctx.save();
        appearanceStatus.textContent = st.settings.sfx ? "已开启游戏交互音效。" : "已关闭游戏交互音效。";
      },
    },
  });

  const backupStatus = h("div", { class: "muted", attrs: { role: "status" } });
  const preview = h("div", { class: "stack", attrs: { style: "display: none" } });
  let selection = 0;

  function clearPreview(): void {
    selection++;
    preview.replaceChildren();
    preview.style.display = "none";
  }

  const file = h("input", {
    class: "file-input",
    attrs: { type: "file", accept: ".json,application/json" },
    on: { change: () => void previewFile() },
  });

  async function previewFile(): Promise<void> {
    const chosen = file.files?.[0];
    if (!chosen) return;
    file.value = "";
    clearPreview();
    if (chosen.size > 6 * 1024 * 1024) {
      backupStatus.textContent = "备份文件超过 6 MB 上限，无法读取。";
      return;
    }
    const request = selection;
    backupStatus.textContent = "正在读取备份…";

    try {
      const raw = await chosen.text();
      if (request !== selection || !file.isConnected) return;
      const backup = parseWorkspaceBackup(raw);
      const { state, campaign, campaignMode, prefs, imports, contexts, truncated, warning } = backup;
      const campaignSummary =
        warning ??
        (campaignMode === "retain"
          ? "此文件没有可恢复的主线数据，会保留本机的主线和任务簿。"
          : campaignMode === "legacy"
            ? `旧版备份会替换六级主线路线和任务簿（${campaign.journal.length} 个词），保留其他词书的路线和主线翻译设置。`
            : `会替换所有词书的主线路线、主线翻译设置和任务簿（${Object.keys(campaign.books).length} 本词书有主线存档，任务簿有 ${campaign.journal.length} 个词）。`);
      const prefCount = prefs ? Object.keys(prefs).length : 0;
      const importCount = imports ? imports.length : 0;
      const contextCount = contexts ? Object.keys(contexts).length : 0;
      const droppedTotal = totalDroppedCount(truncated);
      const heading = h("h3", { text: "导入预览", attrs: { tabindex: "-1" } });
      const cancel = h("button", {
        class: "chip quiet",
        text: "取消导入",
        attrs: { type: "button" },
        on: {
          click: () => {
            clearPreview();
            backupStatus.textContent = "已取消导入。";
            importBtn.focus();
          },
        },
      });
      const confirm = h("button", {
        class: "chip",
        text: "确认导入并替换",
        attrs: { type: "button" },
        on: {
          click: () => {
            if (request !== selection || !preview.isConnected || confirm.disabled) return;
            confirm.disabled = true;
            try {
              if (isCrossTabStale() || !verifyAndBumpCrossTabRev()) {
                throw new Error("检测到其他标签页已修改学习进度，请刷新本页后再导入备份。");
              }
              const prevCampaignMem = snapshotBookCampaignMemory();
              const current = campaign ? readBookCampaign() : undefined;
              const nextCampaign =
                campaignMode === "legacy" && current && campaign
                  ? {
                      ...current,
                      books: { ...current.books, ...(campaign.books.cet6 ? { cet6: campaign.books.cet6 } : {}) },
                      journal: campaign.journal,
                    }
                  : campaign;
              const previousState = localStorage.getItem(STORAGE_KEY);
              const previousCampaignRaw = localStorage.getItem(STORAGE_KEYS.campaign);
              const previousImportsRaw = localStorage.getItem(STORAGE_KEYS.importsV2);
              const previousLegacyImportRaw = localStorage.getItem(STORAGE_KEYS.importLegacy);
              const previousContextsRaw = localStorage.getItem(STORAGE_KEYS.wordContexts);
              const previousPrefs = snapshotWorkspacePrefsRaw();
              const restoreRawKey = (key: string, val: string | null): boolean => {
                try {
                  if (val === null) localStorage.removeItem(key);
                  else localStorage.setItem(key, val);
                  return true;
                } catch {
                  return false;
                }
              };
              const rollbackAll = (): boolean => {
                // 先清空所有可能已写入的新键与偏好键腾出满额空间，再按「先核心 state、后辅助键」恢复原始快照与内存主线缓冲
                for (const key of [
                  STORAGE_KEYS.wordContexts,
                  STORAGE_KEYS.importsV2,
                  STORAGE_KEYS.importLegacy,
                  STORAGE_KEYS.campaign,
                  ...Object.values(PREF_KEYS),
                  STORAGE_KEY,
                ]) {
                  try { localStorage.removeItem(key); } catch { /* noop */ }
                }
                try {
                  if (previousState !== null) localStorage.setItem(STORAGE_KEY, previousState);
                } catch {
                  restoreBookCampaignMemory(prevCampaignMem);
                  throw new Error("无法恢复原有学习数据，请检查本机存储后从备份恢复。");
                }
                const auxOk = [
                  restoreRawKey(STORAGE_KEYS.campaign, previousCampaignRaw),
                  restoreRawKey(STORAGE_KEYS.importsV2, previousImportsRaw),
                  restoreRawKey(STORAGE_KEYS.importLegacy, previousLegacyImportRaw),
                  restoreRawKey(STORAGE_KEYS.wordContexts, previousContextsRaw),
                  restoreWorkspacePrefsRaw(previousPrefs),
                ].every(Boolean);
                restoreBookCampaignMemory(prevCampaignMem);
                return auxOk;
              };
              const failWithRollback = (msg: string): never => {
                const full = rollbackAll();
                throw new Error(
                  full ? `${msg}，已恢复原有学习数据。` : `${msg}；核心学习数据已恢复，但部分辅助记录未能完整回滚，请刷新核对。`,
                );
              };
              // 写入新 state 前先释放可再生缓存及将被替换的旧辅助键，避免 newState + oldAux 双倍峰值触碰 5 MB 配额
              evictRegenerableCache();
              if (nextCampaign && current) try { localStorage.removeItem(STORAGE_KEYS.campaign); } catch { /* noop */ }
              if (imports !== undefined) {
                try {
                  localStorage.removeItem(STORAGE_KEYS.importsV2);
                  localStorage.removeItem(STORAGE_KEYS.importLegacy);
                } catch { /* noop */ }
              }
              if (contexts !== undefined) try { localStorage.removeItem(STORAGE_KEYS.wordContexts); } catch { /* noop */ }
              const stateJson = JSON.stringify(state);
              try {
                localStorage.setItem(STORAGE_KEY, stateJson);
              } catch {
                failWithRollback("本机存储空间不足，无法写入学习数据");
              }
              if (nextCampaign && current && !writeBookCampaign(nextCampaign, { force: true, skipUnsavedBuffer: true })) {
                failWithRollback("无法写入主线和任务簿");
              }
              if (imports !== undefined && !writeImportedArticles(imports, { force: true })) {
                failWithRollback("无法写入自导入文章（可能存储空间不足）");
              }
              if (contexts !== undefined && !writeWordContexts(contexts, { force: true })) {
                failWithRollback("无法写入阅读原句收藏（可能存储空间不足）");
              }
              if (prefs && !writeWorkspacePrefs(prefs, { replace: true, force: true })) {
                failWithRollback("无法写入偏好设置（可能存储空间不足）");
              }
              let holdReloadForUnsavedCampaign = false;
              if (nextCampaign && current) {
                clearUnsavedBookCampaign();
              } else if (prevCampaignMem.unsaved) {
                // retain 模式若存在因配额不足滞留在内存的未落盘剧情，在释放缓存后尝试先安全落盘；若仍失败则禁止重载以免丢失内存进度
                if (!writeBookCampaign(prevCampaignMem.unsaved, { force: true })) {
                  holdReloadForUnsavedCampaign = true;
                }
              }
              bumpCrossTabRevForce();
              if (holdReloadForUnsavedCampaign) {
                // 清空旧存档全部自有属性（含 bookChats/visitDays/log 等可选字段）再写入新存档，同时锁定全部写盘入口防旧视图控件覆写
                const stRecord = st as unknown as Record<string, unknown>;
                for (const key of Object.keys(stRecord)) {
                  delete stRecord[key];
                }
                Object.assign(st, structuredClone(state));
                ctx.save = () => {};
                ctx.selectBook = () => {};
                ctx.regen = () => {};
                clearPreview();
                backupStatus.textContent = "核心学习数据已导入，但本机存储空间仍不足以保存未落盘的主线剧情，已同步最新进度并保留未落盘剧情在当前内存中（暂缓自动刷新，请立即点击「导出备份」或清理空间后手动刷新）。";
                return;
              }
            } catch (err) {
              backupStatus.textContent = `导入失败：${(err as Error).message}`;
              confirm.disabled = false;
              return;
            }
            clearPreview();
            backupStatus.textContent = "导入成功，正在重新打开。";
            location.reload();
          },
        },
      });
      preview.replaceChildren(
        heading,
        h("p", { text: chosen.name, attrs: { style: "overflow-wrap: anywhere" } }),
        h("p", {
          text: `会替换本机的学习进度和学习设置。备份包含 ${Object.keys(state.words).length} 条单词记录、${state.chat.msgs.length} 条当前聊天消息、${state.goals.length} 个目标、${Object.keys(state.reads).length} 条阅读记录和 ${Object.keys(state.tasks).length} 条任务记录${prefCount > 0 ? `，以及 ${prefCount} 项界面与阅读偏好（按备份完整替换）` : ""}${imports !== undefined ? `，以及 ${importCount} 篇自导入文章` : ""}${contexts !== undefined ? `，以及 ${contextCount} 个词的阅读原句` : ""}。`,
        }),
        h("p", { text: campaignSummary }),
        ...(droppedTotal > 0
          ? [h("p", { class: "muted", text: `注意：备份中有 ${droppedTotal} 条超出上限或格式无效的记录将在导入时跳过。` })]
          : []),
        h("div", { class: "row" }, cancel, confirm),
      );
      preview.style.removeProperty("display");
      backupStatus.textContent = "";
      heading.focus();
    } catch (err) {
      if (request !== selection || !file.isConnected) return;
      backupStatus.textContent = `无法预览备份：${(err as Error).message}`;
    }
  }

  const includePrivateBackup = h("input", {
    attrs: { type: "checkbox", checked: "" },
  }) as HTMLInputElement;

  const exportBtn = h("button", {
    class: "chip",
    text: "导出备份",
    attrs: { type: "button" },
    on: {
      click: () => {
        if (hasBlockedStateLoad() || hasBlockedCampaignLoad()) {
          backupStatus.textContent = "当前本地存档处于损坏保护态，暂不可导出残缺进度，请先导入历史备份或重置后再导出。";
          return;
        }
        const blob = new Blob(
          [exportWorkspaceBackup(st, readBookCampaign(), undefined, undefined, undefined, { includePrivateImports: includePrivateBackup.checked })],
          { type: "application/json" },
        );
        const a = document.createElement("a");
        a.href = URL.createObjectURL(blob);
        a.download = `lena-backup-${localDay(Date.now())}.json`;
        document.body.append(a);
        a.click();
        a.remove();
        setTimeout(() => URL.revokeObjectURL(a.href), 1000);
      },
    },
  });
  const importBtn = h("button", {
    class: "chip quiet",
    text: "选择备份文件",
    attrs: { type: "button" },
    on: { click: () => file.click() },
  });

  const sentenceCounts = new Map<SentenceSource, number>();
  for (const list of Object.values(ctx.sentences)) {
    for (const pair of list) {
      const source = pair[2] ?? "tatoeba";
      sentenceCounts.set(source, (sentenceCounts.get(source) ?? 0) + 1);
    }
  }
  const sentenceSummary = [...sentenceCounts]
    .sort((a, b) => b[1] - a[1])
    .map(([source, count]) => `${SENTENCE_SOURCE_LABEL[source]} ${count}`)
    .join(" · ");

  const body = h(
    "div",
    { class: "page settings-page" },
    h(
      "section",
      { class: "card stack" },
      h("h2", { text: "词书" }),
      h(
        "div",
        { class: "field" },
        h("span", { text: `${BOOK_LABELS[activeBookId(st)]} · ${ctx.words.length.toLocaleString("zh-CN")} 词` }),
        h("a", { class: "chip", text: "更换词书", attrs: { href: "#/books" } }),
      ),
    ),
    h(
      "section",
      { class: "card stack" },
      h("h2", { text: "每天几句就好" }),
      h("p", { class: "muted", text: "不追连续天数，也不扣分。哪天没来，第二天照常开始。" }),
      h("label", { class: "field" }, h("span", { text: "默认条数" }), quota),
      h("label", { class: "field" }, h("span", { text: "每日新词上限" }), newCap),
      activeBook === DEFAULT_BOOK ? h("label", { class: "field" }, h("span", { text: "六级聊天主题" }), sceneSelect) : null,
      note,
    ),
    h(
      "section",
      { class: "card stack" },
      h("h2", { text: "外观与声音" }),
      h("label", { class: "field" }, h("span", { text: "外观主题" }), themeMode),
      h(
        "label",
        { class: "switch-row" },
        sound,
        h(
          "span",
          {},
          h("strong", { text: "单词发音" }),
          h("small", { class: "muted", text: "用浏览器自带语音朗读英文单词与例句；部分浏览器默认语音可能将文本发往系统云端合成，能否离线取决于系统语音包。" }),
        ),
      ),
      h(
        "label",
        { class: "switch-row" },
        sfxToggle,
        h(
          "span",
          {},
          h("strong", { text: "游戏音效" }),
          h("small", { class: "muted", text: "词汇游乐场连击与结算轻音效（本地合成，零流量）。" }),
        ),
      ),
      appearanceStatus,
    ),
    h(
      "section",
      { class: "card stack" },
      h("h2", { text: "考试日期" }),
      exam
        ? h("div", { class: "exam-line" }, h("strong", { text: exam.date }), h("span", { text: `${exam.time} · ${exam.name}` }))
        : h("div", { class: "exam-line" }, h("strong", { text: "还没设日期" }), h("a", { class: "plain", text: "去「学习进度」里加一个", attrs: { href: "#/goals" } })),
      h("p", { class: "muted", text: exam ? "日期只是提醒，不是倒计时压力。可在「学习进度」里随时增删。" : "日期只是提醒。加不加、什么时候加，都由你决定。" }),
    ),
    offlineCard(activeBook),
    h(
      "section",
      { class: "card stack" },
      h("h2", { text: "学习备份" }),
      h("p", { class: "muted", text: "可手动下载 JSON，无损备份学习进度、设置、主线、任务簿、书架阅读进度、复习与画风偏好、游戏纪录。语音供应商配置与访问令牌不入备份。" }),
      h(
        "label",
        { class: "switch-row" },
        includePrivateBackup,
        h(
          "span",
          {},
          h("strong", { text: "包含自导入文章与私密阅读原句" }),
          h("small", { class: "muted", text: "取消勾选后，导出的 JSON 将排除个人粘贴文章及对应原句摘录。" }),
        ),
      ),
      h("div", { class: "row" }, exportBtn, importBtn),
      file,
      preview,
      backupStatus,
    ),
    h(
      "section",
      { class: "card stack source-card" },
      h("h2", { text: "内容与语料来源" }),
      h("p", { class: "muted", text: "下面是这座小书房里每样东西的来处。" }),
      sourceRow(
        "2016 四、六级大纲",
        "官方词表 5418 个词目，分四级和六级，六级词带星标；这是累计词表。本项目只取高频子集，不复制官方表。",
        "https://cet.neea.edu.cn/res/Home/1704/55b02330ac17274664f06d9d3db8249d.pdf",
      ),
      sourceRow(
        "ECDICT 词典",
        `当前词书 ${ctx.words.length} 词 · ${Object.keys(ctx.lookup).length.toLocaleString("zh-CN")} 条查词索引。考试标签和释义来自这部采用 MIT 许可的社区词典。`,
        "https://github.com/skywind3000/ECDICT",
      ),
      sourceRow(
        "例句语料",
        `${Object.keys(ctx.sentences).length} 个词有例句（${sentenceSummary}）；每条都标了来源。`,
        "https://tatoeba.org/",
      ),
      sourceRow("Tatoeba", "社区众包句对，CC BY 2.0 FR；优先作为生活化例句与高频短语排序语料。", "https://tatoeba.org/"),
      sourceRow("UNPC", "联合国平行语料，须注明联合国为来源并引用 Ziemski et al. (2016)。", "https://opus.nlpl.eu/datasets/UNPC"),
      sourceRow("WikiMatrix", "维基百科句对，CC BY-SA 4.0；引用 Schwenk et al. (2019)，补正式与科普语境。", "https://opus.nlpl.eu/datasets/WikiMatrix"),
      sourceRow("OpenSubtitles", "影视字幕句对，ODC-BY；只作最后兜底，口语和翻译质量波动较大。", "https://opus.nlpl.eu/datasets/OpenSubtitles"),
      sourceRow("Project Gutenberg 文章", "书架收录来自 Project Gutenberg 的英文选段，按类别浏览；原作在美国属于公有领域，选段做了删节。", "https://www.gutenberg.org/"),
      sourceRow("英文资讯 · 科学报道", "NASA Earth Observatory 英文原文与逐篇来源链接。", "https://science.nasa.gov/earth/earth-observatory/"),
      sourceRow("英文资讯 · 论坛", "Stack Exchange 英文问题原帖，逐条署名并标注 CC BY-SA 版本。", "https://stackoverflow.com/help/licensing"),
      sourceRow("剧情立绘与场景美术", "收录 8 位角色 143 种动作/服装/表情组合（LisadiKaprio CC BY 4.0、Aeihu CC BY 3.0、YunaRoe 作者自定条款）、场景插画与项目自制/AI 辅助二次元图包。", `${import.meta.env.BASE_URL}art/story/CREDITS.md`),
      sourceRow("书架原著历史封面", "296 本公有领域经典原著封面，源自 Project Gutenberg 与 Wikimedia Commons。", `${import.meta.env.BASE_URL}art/covers/CREDITS.md`),
    ),
    h("p", { class: "muted center tiny", text: "Lena · 无账号 · 无追踪" }),
  );

  return shell({ title: "设置", body, tab: "me", localHref: "#/settings", due: dueCount(ctx) });
}
