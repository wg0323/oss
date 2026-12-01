import dayjs from "dayjs";

export const GIB = 1024 ** 3;
export const MIB = 1024 ** 2;

const UNITS = ["B", "KiB", "MiB", "GiB", "TiB"];

/** 字节数格式化为 B/KiB/MiB/GiB/TiB，最多两位小数。 */
export function formatBytes(value?: string | number | null): string {
  const bytes = Number(value || 0);
  if (!Number.isFinite(bytes) || bytes <= 0) {
    return "0 B";
  }
  let size = bytes;
  let index = 0;
  while (size >= 1024 && index < UNITS.length - 1) {
    size /= 1024;
    index += 1;
  }
  const formatted = index === 0 ? String(Math.round(size)) : size.toFixed(2);
  return `${formatted} ${UNITS[index]}`;
}

/** 字节转 GiB，保留两位小数。 */
export function bytesToGiB(value?: string | number | null): number {
  const bytes = Number(value || 0);
  return Math.round((bytes / GIB) * 100) / 100;
}

/** GiB 转字节。 */
export function gibToBytes(value: number): number {
  return Math.round(value * GIB);
}

/** 字节转 MiB。 */
export function bytesToMiB(value?: string | number | null): number {
  const bytes = Number(value || 0);
  return Math.round(bytes / MIB);
}

/** MiB 转字节。 */
export function mibToBytes(value: number): number {
  return Math.round(value * MIB);
}

/** 数字千分位。 */
export function formatNumber(value?: string | number | null): string {
  return Number(value || 0).toLocaleString("zh-CN");
}

/** ISO-8601 时间格式化。 */
export function formatDateTime(value?: string | null): string {
  return value ? dayjs(value).format("YYYY-MM-DD HH:mm:ss") : "-";
}
