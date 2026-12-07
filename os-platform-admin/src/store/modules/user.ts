import { defineStore } from "pinia";
import {
  type userType,
  store,
  router,
  resetRouter,
  routerArrays
} from "../utils";
import { type AdminUser, getMe, login, logout } from "@/api/auth";
import { useMultiTagsStoreHook } from "./multiTags";

/**
 * 管理端会话用户：Cookie 会话由后端维护，前端只在内存保存当前用户。
 */
export const useUserStore = defineStore("pure-user", {
  state: (): userType => ({
    avatar: "",
    username: "",
    nickname: "",
    roles: [],
    permissions: [],
    isRemembered: false,
    loginDay: 7
  }),
  actions: {
    /** 模板 token 工具的兼容 setter（本项目使用会话 Cookie） */
    SET_AVATAR(avatar: string) {
      this.avatar = avatar;
    },
    SET_USERNAME(username: string) {
      this.username = username;
    },
    SET_NICKNAME(nickname: string) {
      this.nickname = nickname;
    },
    SET_ROLES(roles: Array<string>) {
      this.roles = roles;
    },
    SET_PERMS(permissions: Array<string>) {
      this.permissions = permissions;
    },
    SET_ISREMEMBERED(bool: boolean) {
      this.isRemembered = bool;
    },
    SET_LOGINDAY(value: number) {
      this.loginDay = Number(value);
    },
    applyUser(user: AdminUser) {
      this.username = user.username;
      this.nickname = user.username;
      this.roles = user.role ? [user.role] : [];
    },
    /** 登录并写入当前用户 */
    async loginByUsername(data: { username: string; password: string }) {
      const user = await login(data);
      this.applyUser(user);
      return user;
    },
    /** 页面刷新后恢复当前用户 */
    async fetchMe() {
      const user = await getMe();
      this.applyUser(user);
      return user;
    },
    /** 登出：清服务端会话与本地状态 */
    async logOut() {
      try {
        await logout();
      } catch {
        // 会话已失效时仍清理本地状态
      }
      this.username = "";
      this.nickname = "";
      this.avatar = "";
      this.roles = [];
      this.permissions = [];
      useMultiTagsStoreHook().handleTags("equal", [...routerArrays]);
      resetRouter();
      router.push("/login");
    }
  }
});

export function useUserStoreHook() {
  return useUserStore(store);
}
