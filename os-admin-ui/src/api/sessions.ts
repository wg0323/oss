import { http } from "@/utils/http";
import type { PageResult } from "./types";

export interface UploadSessionItem {
  /** Long 由后端序列化为字符串 */
  id: string;
  appId: string;
  fileId: string;
  uploadId?: string;
  partSize: number;
  partCount: number;
  bizKey?: string;
  status: number;
  statusText: string;
  expireAt?: string;
  lastActivityTime?: string;
  createTime?: string;
}

export interface SessionQuery {
  appId?: string;
  status?: number;
  fileId?: string;
  pageNo: number;
  pageSize: number;
}

export const pageSessions = (params: SessionQuery) =>
  http.get<PageResult<UploadSessionItem>>("/sessions", { params });

export const abortSession = (id: string, reason: string) =>
  http.post<void>(`/sessions/${id}/abort`, { reason });
