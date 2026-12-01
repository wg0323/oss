import { getConfig } from "@/config";
import NProgress from "@/utils/progress";
import { buildHierarchyTree } from "@/utils/tree";
import remainingRouter from "./modules/remaining";
import { usePermissionStoreHook } from "@/store/modules/permission";
import { cloneDeep } from "@pureadmin/utils";
import {
  ascending,
  getHistoryMode,
  formatTwoStageRoutes,
  formatFlatteningRoutes
} from "./utils";
import {
  type Router,
  type RouteRecordRaw,
  type RouteComponent,
  createRouter
} from "vue-router";

/** 自动导入全部静态路由，无需再手动引入！匹配 src/router/modules 目录中具有 .ts 扩展名的所有文件，除了 remaining.ts 文件 */
const modules: Record<string, any> = import.meta.glob(
  ["./modules/**/*.ts", "!./modules/**/remaining.ts"],
  { eager: true }
);

/** 原始静态路由（未做任何处理） */
const routes = [];

Object.keys(modules).forEach(key => {
  routes.push(modules[key].default);
});

/** 导出处理后的静态路由（三级及以上的路由全部拍成二级） */
export const constantRoutes: Array<RouteRecordRaw> = formatTwoStageRoutes(
  formatFlatteningRoutes(buildHierarchyTree(ascending(routes.flat(Infinity))))
);

/** 初始的静态路由，用于退出登录时重置路由 */
const initConstantRoutes: Array<RouteRecordRaw> = cloneDeep(constantRoutes);

/** 用于渲染菜单，保持原始层级 */
export const constantMenus: Array<RouteComponent> = ascending(
  routes.flat(Infinity)
).concat(...remainingRouter);

/** 不参与菜单的路由 */
export const remainingPaths = Object.keys(remainingRouter).map(v => {
  return remainingRouter[v].path;
});

/** 创建路由实例 */
export const router: Router = createRouter({
  history: getHistoryMode(import.meta.env.VITE_ROUTER_HISTORY),
  routes: constantRoutes.concat(...(remainingRouter as any)),
  strict: true,
  scrollBehavior(to, from, savedPosition) {
    return new Promise(resolve => {
      if (savedPosition) {
        return savedPosition;
      }
      if (from.meta.saveSrollTop) {
        const top: number =
          document.documentElement.scrollTop || document.body.scrollTop;
        resolve({ left: 0, top });
      }
    });
  }
});

/** 重置路由 */
export function resetRouter() {
  router.clearRoutes();
  for (const route of initConstantRoutes.concat(...(remainingRouter as any))) {
    router.addRoute(route);
  }
  router.options.routes = formatTwoStageRoutes(
    formatFlatteningRoutes(buildHierarchyTree(ascending(routes.flat(Infinity))))
  );
  usePermissionStoreHook().clearAllCachePage();
}

/** 不需要登录即可访问的路径 */
const whiteList = ["/login", "/access-denied", "/server-error", "/redirect"];

/**
 * 会话守卫：登录页直接放行；其余页面先确认会话，再确保静态菜单已装载。
 * 用户信息只放在内存，页面刷新通过 /auth/me 恢复。
 */
router.beforeEach(async (to, _from, next) => {
  NProgress.start();
  const title = to.meta?.title as string | undefined;
  const appTitle = getConfig()?.Title || "对象存储平台";
  document.title = title ? `${title} | ${appTitle}` : appTitle;

  if (whiteList.some(path => to.path.startsWith(path))) {
    next();
    return;
  }

  const { useUserStoreHook } = await import("@/store/modules/user");
  const userStore = useUserStoreHook();
  if (!userStore.username) {
    try {
      await userStore.fetchMe();
    } catch {
      next({ path: "/login", query: { redirect: to.fullPath } });
      return;
    }
  }
  if (usePermissionStoreHook().wholeMenus.length === 0) {
    usePermissionStoreHook().handleWholeMenus([]);
  }
  next();
});

router.afterEach(() => {
  NProgress.done();
});

export default router;
