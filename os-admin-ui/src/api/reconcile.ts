import { http } from "@/utils/http";
import type { PageResult } from "./types";

export type ReconcileAction =
  | "DELETE_ORPHAN"
  | "IGNORE"
  | "MARK_ABNORMAL"
  | "ABORT_SESSION";

export interface ReconcileItem {
  /** Long 由后端序列化为字符串 */
  id: string;
  taskDate: string;
  itemType: number;
  itemTypeText: string;
  itemKey?: string;
  appId?: string;
  fileId?: string;
  objectKey?: string;
  detail?: string;
  status: number;
  statusText: string;
  handleUserId?: string;
  handleTime?: string;
  createTime?: string;
}

export interface ReconcileSummary {
  taskDate: string;
  orphanObject: number;
  ghostFile: number;
  contentMismatch: number;
  orphanSession: number;
  stuckCompleting: number;
  refCountAbnormal: number;
  pending: number;
  ignored: number;
  handled: number;
}

export interface ReconcileQuery {
  date?: string;
  itemType?: number;
  status?: number;
  pageNo: number;
  pageSize: number;
}

export const getReconcileSummary = (date?: string) =>
  http.get<ReconcileSummary>("/reconcile/summary", {
    params: date ? { date } : {}
  });

export const pageReconcileItems = (params: ReconcileQuery) =>
  http.get<PageResult<ReconcileItem>>("/reconcile/items", { params });

export const handleReconcileItem = (
  id: string,
  data: { action: ReconcileAction; reason?: string }
) => http.post<void>(`/reconcile/items/${id}/handle`, data);
