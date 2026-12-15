import { importLegacyCampaign, newBookCampaign, sanitizeBookCampaign, type BookCampaign } from "./book-campaign";
import { readImportedArticles, sanitizeImportedArticles } from "./imports";
import { readWorkspacePrefs, sanitizeWorkspacePrefs, type WorkspacePrefs } from "./prefs";
import { sanitizeStateWithReport, type StateTruncationReport } from "./state";
import type { Article, State } from "./types";

const MAX_BACKUP_BYTES = 6 * 1024 * 1024;

export interface BackupTruncationReport extends StateTruncationReport {
  imports: number;
}

export function totalDroppedCount(report: BackupTruncationReport | undefined): number {
  if (!report) return 0;
  return report.words + report.reads + report.tasks + report.goals + report.visitDays + report.gameQueue + report.imports;
}

export function exportWorkspaceBackup(
  state: State,
  campaign: BookCampaign,
  prefs?: WorkspacePrefs,
  imports?: readonly Article[],
): string {
  const savedPrefs = prefs ?? readWorkspacePrefs();
  const savedImports = imports !== undefined ? sanitizeImportedArticles(imports).items : readImportedArticles();
  return JSON.stringify(
    {
      ...state,
      campaign,
      ...(Object.keys(savedPrefs).length > 0 ? { prefs: savedPrefs } : {}),
      ...(savedImports.length > 0 ? { imports: savedImports } : {}),
    },
    null,
    2,
  );
}

export type WorkspaceBackup = {
  state: State;
  prefs?: WorkspacePrefs;
  imports?: Article[];
  truncated?: BackupTruncationReport;
  warning?: string;
} & (
  | { campaignMode: "retain"; campaign?: undefined }
  | { campaignMode: "legacy" | "replace"; campaign: BookCampaign }
);

export function parseWorkspaceBackup(raw: string, current?: BookCampaign): WorkspaceBackup {
  if (raw.length > MAX_BACKUP_BYTES) throw new Error("备份文件过大（超过 6 MB）");
  let parsed: unknown;
  try {
    parsed = JSON.parse(raw);
  } catch {
    throw new Error("不是合法的 JSON");
  }
  const { state, dropped } = sanitizeStateWithReport(parsed);
  const record = parsed as { campaign?: unknown; prefs?: unknown; imports?: unknown };
  const prefs = record.prefs !== undefined ? sanitizeWorkspacePrefs(record.prefs) : undefined;
  let imports: Article[] | undefined;
  let droppedImports = 0;
  if (record.imports !== undefined) {
    const cleanImports = sanitizeImportedArticles(record.imports);
    imports = cleanImports.items;
    droppedImports = cleanImports.dropped;
  }
  const report: BackupTruncationReport = { ...dropped, imports: droppedImports };
  const truncated = totalDroppedCount(report) > 0 ? report : undefined;
  const base = {
    state,
    ...(prefs ? { prefs } : {}),
    ...(imports !== undefined ? { imports } : {}),
    ...(truncated ? { truncated } : {}),
  };
  const { campaign } = record;
  if (campaign && typeof campaign === "object" && "version" in campaign) {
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
    return {
      ...base,
      campaignMode: "retain",
      warning: `备份中的主线剧情版本（v${String(version)}）不被当前版本识别，将保留本机现有主线进度。`,
    };
  }
  return { ...base, campaignMode: "retain" };
}
