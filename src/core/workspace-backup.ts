import { importLegacyCampaign, newBookCampaign, sanitizeBookCampaign, type BookCampaign } from "./book-campaign";
import { readWordContexts, sanitizeWordContexts, type WordContextMap } from "./contexts";
import { readImportedArticles, sanitizeImportedArticles } from "./imports";
import { validateJsonStructureBounds } from "./json-guard";
import { readWorkspacePrefs, sanitizeWorkspacePrefs, type WorkspacePrefs } from "./prefs";
import { sanitizeStateWithReport, type StateTruncationReport } from "./state";
import type { Article, State } from "./types";

const MAX_BACKUP_BYTES = 6 * 1024 * 1024;

export interface BackupTruncationReport extends StateTruncationReport {
  imports: number;
  contexts: number;
}

export function totalDroppedCount(report: BackupTruncationReport | undefined): number {
  if (!report) return 0;
  return (
    report.words +
    report.reads +
    report.tasks +
    report.goals +
    report.visitDays +
    report.gameQueue +
    report.inbox +
    report.log +
    report.imports +
    report.contexts
  );
}

export function exportWorkspaceBackup(
  state: State,
  campaign: BookCampaign,
  prefs?: WorkspacePrefs,
  imports?: readonly Article[],
  contexts?: WordContextMap,
  opts?: { includePrivateImports?: boolean },
): string {
  const includePrivate = opts?.includePrivateImports ?? true;
  const savedPrefs = prefs ?? readWorkspacePrefs();
  const savedImports = includePrivate
    ? (imports !== undefined ? sanitizeImportedArticles(imports).items : readImportedArticles())
    : [];
  const rawContexts = contexts !== undefined ? sanitizeWordContexts(contexts).map : readWordContexts();
  const savedContexts: WordContextMap = includePrivate
    ? rawContexts
    : Object.fromEntries(
        Object.entries(rawContexts)
          .map(([w, list]) => [w, list.filter((e) => !e.sourceId.startsWith("own") && !e.sourceId.startsWith("user_"))] as const)
          .filter(([, list]) => list.length > 0),
      );
  // 紧凑序列化：避免美化缩进造成 1.6–1.75× 体积膨胀触碰双端 6 MB 导入门禁
  return JSON.stringify({
    ...state,
    campaign,
    ...(Object.keys(savedPrefs).length > 0 ? { prefs: savedPrefs } : {}),
    ...(savedImports.length > 0 ? { imports: savedImports } : {}),
    ...(Object.keys(savedContexts).length > 0 ? { contexts: savedContexts } : {}),
  });
}

export type WorkspaceBackup = {
  state: State;
  prefs?: WorkspacePrefs;
  imports?: Article[];
  contexts?: WordContextMap;
  truncated?: BackupTruncationReport;
  warning?: string;
} & (
  | { campaignMode: "retain"; campaign?: undefined }
  | { campaignMode: "legacy" | "replace"; campaign: BookCampaign }
);

export function parseWorkspaceBackup(raw: string, current?: BookCampaign): WorkspaceBackup {
  if (new TextEncoder().encode(raw).byteLength > MAX_BACKUP_BYTES) throw new Error("备份文件过大（超过 6 MB）");
  validateJsonStructureBounds(raw);
  let parsed: unknown;
  try {
    parsed = JSON.parse(raw);
  } catch {
    throw new Error("不是合法的 JSON");
  }
  const { state, dropped } = sanitizeStateWithReport(parsed);
  const record = parsed as { campaign?: unknown; prefs?: unknown; imports?: unknown; contexts?: unknown };
  const prefs =
    record.prefs && typeof record.prefs === "object" && !Array.isArray(record.prefs)
      ? sanitizeWorkspacePrefs(record.prefs)
      : undefined;
  let imports: Article[] | undefined;
  let droppedImports = 0;
  if (record.imports !== undefined && record.imports !== null) {
    if (!Array.isArray(record.imports)) {
      throw new Error("备份中的自导入文章字段格式非法（必须为数组）。");
    }
    const cleanImports = sanitizeImportedArticles(record.imports);
    imports = cleanImports.items;
    droppedImports = cleanImports.dropped;
  }
  let contexts: WordContextMap | undefined;
  let droppedContexts = 0;
  if (record.contexts !== undefined && record.contexts !== null) {
    if (typeof record.contexts !== "object" || Array.isArray(record.contexts)) {
      throw new Error("备份中的阅读原句字段格式非法（必须为对象）。");
    }
    const cleanContexts = sanitizeWordContexts(record.contexts);
    contexts = cleanContexts.map;
    droppedContexts = cleanContexts.dropped;
  }
  const report: BackupTruncationReport = { ...dropped, imports: droppedImports, contexts: droppedContexts };
  const truncated = totalDroppedCount(report) > 0 ? report : undefined;
  const base = {
    state,
    ...(prefs ? { prefs } : {}),
    ...(imports !== undefined ? { imports } : {}),
    ...(contexts !== undefined ? { contexts } : {}),
    ...(truncated ? { truncated } : {}),
  };
  const { campaign } = record;
  if (campaign && typeof campaign === "object" && !Array.isArray(campaign) && Object.hasOwn(campaign, "version")) {
    const version = (campaign as { version?: unknown }).version;
    if (version === 1) {
      return {
        ...base,
        campaignMode: "legacy",
        campaign: importLegacyCampaign(current ?? newBookCampaign(), campaign),
      };
    }
    if (version === 2) {
      return {
        ...base,
        campaignMode: "replace",
        campaign: sanitizeBookCampaign(campaign),
      };
    }
    const safeVersionLabel =
      typeof version === "number" && Number.isFinite(version)
        ? String(version).slice(0, 16)
        : typeof version === "string"
          ? version.replace(/[\u0000-\u001f\u007f]/g, "").slice(0, 16) || "?"
          : "?";
    return {
      ...base,
      campaignMode: "retain",
      warning: `备份中的主线剧情版本（v${safeVersionLabel}）不被当前版本识别，将保留本机现有主线进度。`,
    };
  }
  return { ...base, campaignMode: "retain" };
}
