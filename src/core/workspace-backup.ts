import { importLegacyCampaign, newBookCampaign, sanitizeBookCampaign, type BookCampaign } from "./book-campaign";
import { readWorkspacePrefs, sanitizeWorkspacePrefs, type WorkspacePrefs } from "./prefs";
import { sanitizeState } from "./state";
import type { State } from "./types";

const MAX_BACKUP_BYTES = 6 * 1024 * 1024;

export function exportWorkspaceBackup(state: State, campaign: BookCampaign, prefs?: WorkspacePrefs): string {
  const savedPrefs = prefs ?? readWorkspacePrefs();
  return JSON.stringify(
    {
      ...state,
      campaign,
      ...(Object.keys(savedPrefs).length > 0 ? { prefs: savedPrefs } : {}),
    },
    null,
    2,
  );
}

export type WorkspaceBackup = { state: State; prefs?: WorkspacePrefs; warning?: string } & (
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
  const state = sanitizeState(parsed);
  const record = parsed as { campaign?: unknown; prefs?: unknown };
  const prefs = record.prefs !== undefined ? sanitizeWorkspacePrefs(record.prefs) : undefined;
  const { campaign } = record;
  if (campaign && typeof campaign === "object" && "version" in campaign) {
    const version = (campaign as { version?: unknown }).version;
    if (version === 1) {
      return {
        state,
        ...(prefs ? { prefs } : {}),
        campaignMode: "legacy",
        campaign: importLegacyCampaign(current ?? newBookCampaign(), campaign),
      };
    }
    if (version === 2) {
      return {
        state,
        ...(prefs ? { prefs } : {}),
        campaignMode: "replace",
        campaign: sanitizeBookCampaign(campaign),
      };
    }
    return {
      state,
      ...(prefs ? { prefs } : {}),
      campaignMode: "retain",
      warning: `备份中的主线剧情版本（v${String(version)}）不被当前版本识别，将保留本机现有主线进度。`,
    };
  }
  return { state, ...(prefs ? { prefs } : {}), campaignMode: "retain" };
}
