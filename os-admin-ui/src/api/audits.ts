import { http } from "@/utils/http";
import type { PageResult } from "./types";

export interface AuditLogItem {
  /** Long 由后端序列化为字符串 */
  id: string;
  appId: string;
  fileId?: string;
  action: string;
  sourceIp?: string;
  result: number;
  errorCode?: number;
  costMs?: number;
  operator?: string;
  bizTraceId?: string;
  createTime?: string;
}

export interface AuditQuery {
  appId?: string;
  fileId?: string;
  action?: string;
  result?: number;
  startTime?: string;
  endTime?: string;
  pageNo: number;
  pageSize: number;
}

export const pageAudits = (params: AuditQuery) =>
  http.get<PageResult<AuditLogItem>>("/audits", { params });
