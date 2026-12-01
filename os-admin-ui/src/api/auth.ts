import { http } from "@/utils/http";

export interface AdminUser {
  id: string;
  username: string;
  role: string;
  lastLoginTime?: string;
}

export interface LoginPayload {
  username: string;
  password: string;
}

/** 登录（会话 Cookie + CSRF 由请求层处理） */
export const login = (data: LoginPayload) =>
  http.post<AdminUser>("/auth/login", data);

/** 当前登录用户 */
export const getMe = () => http.get<AdminUser>("/auth/me");

/** 登出 */
export const logout = () => http.post<void>("/auth/logout");

/** 主动获取 CSRF Token（登录前请求层会自动调用） */
export const getCsrf = () =>
  http.get<{ headerName: string; token: string }>("/auth/csrf");
