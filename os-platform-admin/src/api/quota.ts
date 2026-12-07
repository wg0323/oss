import { http } from "@/utils/http";

export interface QuotaOverviewItem {
  /** Long 由后端序列化为字符串 */
  appId: string;
  appName: string;
  quotaBytes: string;
  usedBytes: string;
  reservedBytes: string;
  quotaFiles: string;
  usedFiles: string;
  reservedFiles: string;
  calibratedAt?: string;
}

export const getQuotaOverview = () =>
  http.get<QuotaOverviewItem[]>("/quota/overview");
