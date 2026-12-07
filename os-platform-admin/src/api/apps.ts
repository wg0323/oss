import { http } from "@/utils/http";
import type { PageResult } from "./types";

export interface AppItem {
  /** Long 由后端序列化为字符串 */
  id: string;
  appName: string;
  appKey: string;
  status: number;
  quotaBytes: string;
  quotaFiles: string;
  maxFileSize: string;
  multipartThreshold: number;
  instantUploadEnabled: boolean;
  allowedTypes: string[];
  remark?: string;
  createTime?: string;
  updateTime?: string;
}

export interface AppSecret {
  id: string;
  appKey: string;
  appSecret: string;
}

export interface AppQuery {
  appNamePrefix?: string;
  status?: number;
  pageNo: number;
  pageSize: number;
}

export interface AppPayload {
  appName: string;
  quotaBytes: number;
  quotaFiles: number;
  maxFileSize: number;
  multipartThreshold: number;
  instantUploadEnabled: boolean;
  allowedTypes: string[];
  remark?: string;
}

export const pageApps = (params: AppQuery) =>
  http.get<PageResult<AppItem>>("/apps", { params });

export const createApp = (data: AppPayload) =>
  http.post<AppSecret>("/apps", data);

export const updateApp = (id: string, data: AppPayload) =>
  http.put<AppItem>(`/apps/${id}`, data);

export const enableApp = (id: string) => http.post<void>(`/apps/${id}/enable`);

export const disableApp = (id: string) =>
  http.post<void>(`/apps/${id}/disable`);

export const resetSecret = (id: string) =>
  http.post<AppSecret>(`/apps/${id}/secret-reset`);
