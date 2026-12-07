import Axios, { type AxiosInstance, type AxiosRequestConfig } from "axios";
import { message } from "@/utils/message";

const API_BASE = import.meta.env.VITE_API_BASE_URL || "/admin/v1";
const XSRF_COOKIE = "XSRF-TOKEN";
const XSRF_HEADER = "X-XSRF-TOKEN";

export interface ApiError extends Error {
  code?: number;
  requestId?: string;
  status?: number;
}

const instance: AxiosInstance = Axios.create({
  baseURL: API_BASE,
  timeout: 15000,
  withCredentials: true,
  withXSRFToken: true,
  xsrfCookieName: XSRF_COOKIE,
  xsrfHeaderName: XSRF_HEADER,
  headers: {
    Accept: "application/json",
    "Content-Type": "application/json"
  }
});

let csrfPromise: Promise<void> | null = null;

function hasXsrfCookie(): boolean {
  return document.cookie
    .split(";")
    .some(item => item.trim().startsWith(`${XSRF_COOKIE}=`));
}

function isMutating(method?: string): boolean {
  return ["post", "put", "patch", "delete"].includes(
    (method || "get").toLowerCase()
  );
}

function isIdempotent(method?: string): boolean {
  return ["post", "put", "patch"].includes((method || "get").toLowerCase());
}

async function ensureCsrf(): Promise<void> {
  if (hasXsrfCookie()) {
    return;
  }
  if (!csrfPromise) {
    csrfPromise = instance
      .get("/auth/csrf")
      .then(() => undefined)
      .finally(() => {
        csrfPromise = null;
      });
  }
  await csrfPromise;
}

function randomKey(): string {
  const bytes = new Uint8Array(16);
  window.crypto.getRandomValues(bytes);
  return Array.from(bytes, byte => byte.toString(16).padStart(2, "0")).join("");
}

async function contentDigest(data: unknown): Promise<string | null> {
  if (data === undefined || data === null) {
    return null;
  }
  const text = typeof data === "string" ? data : JSON.stringify(data);
  if (!text) {
    return null;
  }
  if (!window.crypto?.subtle) {
    throw new Error("当前环境不支持 Content-Digest，请使用 HTTPS 或 localhost");
  }
  const digest = await window.crypto.subtle.digest(
    "SHA-256",
    new TextEncoder().encode(text)
  );
  let binary = "";
  new Uint8Array(digest).forEach(byte => {
    binary += String.fromCharCode(byte);
  });
  return `sha-256=:${btoa(binary)}:`;
}

function toApiError(
  messageText: string,
  code?: number,
  requestId?: string,
  status?: number
): ApiError {
  const error = new Error(messageText) as ApiError;
  error.code = code;
  error.requestId = requestId;
  error.status = status;
  return error;
}

function errorText(error: ApiError): string {
  return error.requestId
    ? `${error.message}（requestId: ${error.requestId}）`
    : error.message;
}

function redirectToLogin(): void {
  if (window.location.hash !== "#/login") {
    window.location.hash = "#/login";
  }
}

instance.interceptors.request.use(async config => {
  const method = (config.method || "get").toLowerCase();
  if (!isMutating(method)) {
    return config;
  }
  await ensureCsrf();
  const url = config.url || "";
  if (isIdempotent(method) && !url.startsWith("/auth/")) {
    if (!config.headers.has("Idempotency-Key")) {
      config.headers.set("Idempotency-Key", randomKey());
    }
    const digest = await contentDigest(config.data);
    if (digest) {
      config.headers.set("Content-Digest", digest);
    }
  }
  return config;
});

instance.interceptors.response.use(
  response => {
    const body = response.data;
    if (body && typeof body.code === "number") {
      if (body.code === 0) {
        return body.data;
      }
      const error = toApiError(
        body.message || "请求失败",
        body.code,
        body.requestId,
        response.status
      );
      if (body.code === 40100) {
        message("登录已失效，请重新登录", { type: "warning" });
        redirectToLogin();
      } else {
        message(errorText(error), { type: "error" });
      }
      return Promise.reject(error);
    }
    return body;
  },
  error => {
    const status = error.response?.status as number | undefined;
    const body = error.response?.data;
    const apiError = toApiError(
      body?.message || error.message || "网络异常",
      body?.code,
      body?.requestId,
      status
    );
    if (status === 401 || body?.code === 40100) {
      message("登录已失效，请重新登录", { type: "warning" });
      redirectToLogin();
    } else {
      message(errorText(apiError), { type: "error" });
    }
    return Promise.reject(apiError);
  }
);

export const http = {
  get<T>(url: string, config?: AxiosRequestConfig): Promise<T> {
    return instance.get(url, config) as unknown as Promise<T>;
  },
  post<T>(
    url: string,
    data?: unknown,
    config?: AxiosRequestConfig
  ): Promise<T> {
    return instance.post(url, data, config) as unknown as Promise<T>;
  },
  put<T>(url: string, data?: unknown, config?: AxiosRequestConfig): Promise<T> {
    return instance.put(url, data, config) as unknown as Promise<T>;
  },
  delete<T>(url: string, config?: AxiosRequestConfig): Promise<T> {
    return instance.delete(url, config) as unknown as Promise<T>;
  }
};
