import { importLegacyCampaign, newBookCampaign, sanitizeBookCampaign, type BookCampaign } from "./book-campaign";
import { importJson } from "./state";
import type { State } from "./types";

export function exportWorkspaceBackup(state: State, campaign: BookCampaign): string {
  return JSON.stringify({ ...state, campaign }, null, 2);
}

type WorkspaceBackup = { state: State } & (
  | { campaignMode: "retain"; campaign?: undefined }
  | { campaignMode: "legacy" | "replace"; campaign: BookCampaign }
);

export function parseWorkspaceBackup(raw: string, current?: BookCampaign): WorkspaceBackup {
  const state = importJson(raw);
  const { campaign } = JSON.parse(raw) as { campaign?: unknown };
  if (campaign && typeof campaign === "object" && "version" in campaign) {
    if (campaign.version === 1) {
      return { state, campaignMode: "legacy", campaign: importLegacyCampaign(current ?? newBookCampaign(), campaign) };
    }
    if (campaign.version === 2) return { state, campaignMode: "replace", campaign: sanitizeBookCampaign(campaign) };
  }
  return { state, campaignMode: "retain" };
}
