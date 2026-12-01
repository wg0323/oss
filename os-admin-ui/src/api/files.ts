import { http } from "@/utils/http";
import type { PageResult } from "./types";
import type { AuditLogItem } from "./audits";
import type { ReconcileItem } from "./reconcile";

export interface FileItem {
  fileId: string;
  /** Long 由后端序列化为字符串 */
  appId: string;
  fileName: string;
  contentType: string;
  size: string;
  sha256: string;
  bizKey?: string;
  status: string;
  createTime?: string;
  updateTime?: string;
}

export interface ObjectInfo {
  objectKey: string;
  bucket: string;
  etag?: string;
  refCount: number;
  status: number;
  size: string;
  contentType?: string;
  createTime?: string;
}

export interface FileDetail {
  file: FileItem;
  object?: ObjectInfo | null;
  audits: AuditLogItem[];
  reconcileItems: ReconcileItem[];
}

export interface FileQuery {
  appId?: string;
  status?: number;
  fileId?: string;
  bizKey?: string;
  fileNamePrefix?: string;
  startTime?: string;
  endTime?: string;
  pageNo: number;
  pageSize: number;
}

export const pageFiles = (params: FileQuery) =>
  http.get<PageResult<FileItem>>("/files", { params });

export const getFileDetail = (fileId: string) =>
  http.get<FileDetail>(`/files/${fileId}`);
