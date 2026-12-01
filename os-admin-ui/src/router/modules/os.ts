const Layout = () => import("@/layout/index.vue");

/**
 * 侧边栏只保留一级菜单：SidebarItem 对“只有一个子路由”的父路由会直接渲染成菜单项，
 * 所以每个页面统一写成「挂载父路由（/os/xxx）+ 绝对路径子路由（/xxx）」。
 * 父路由只用于挂载与菜单语义，真实地址仍是子路由的 /apps、/files 等。
 */
export default [
  {
    path: "/",
    name: "OsAdmin",
    component: Layout,
    redirect: "/apps",
    meta: {
      title: "对象存储平台",
      showLink: false,
      rank: 0
    }
  },
  {
    path: "/os/apps",
    name: "AppsRoot",
    redirect: "/apps",
    meta: {
      title: "应用管理",
      icon: "ri/apps-2-line",
      rank: 1
    },
    children: [
      {
        path: "/apps",
        name: "Apps",
        component: () => import("@/views/os/apps/index.vue"),
        meta: {
          title: "应用管理",
          icon: "ri/apps-2-line"
        }
      }
    ]
  },
  {
    path: "/os/files",
    name: "FilesRoot",
    redirect: "/files",
    meta: {
      title: "文件浏览",
      icon: "ri/file-list-3-line",
      rank: 2
    },
    children: [
      {
        path: "/files",
        name: "Files",
        component: () => import("@/views/os/files/index.vue"),
        meta: {
          title: "文件浏览",
          icon: "ri/file-list-3-line"
        }
      }
    ]
  },
  {
    path: "/os/sessions",
    name: "SessionsRoot",
    redirect: "/sessions",
    meta: {
      title: "上传会话",
      icon: "ri/upload-cloud-2-line",
      rank: 3
    },
    children: [
      {
        path: "/sessions",
        name: "Sessions",
        component: () => import("@/views/os/sessions/index.vue"),
        meta: {
          title: "上传会话",
          icon: "ri/upload-cloud-2-line"
        }
      }
    ]
  },
  {
    path: "/os/audits",
    name: "AuditsRoot",
    redirect: "/audits",
    meta: {
      title: "审计日志",
      icon: "ri/shield-check-line",
      rank: 4
    },
    children: [
      {
        path: "/audits",
        name: "Audits",
        component: () => import("@/views/os/audits/index.vue"),
        meta: {
          title: "审计日志",
          icon: "ri/shield-check-line"
        }
      }
    ]
  },
  {
    path: "/os/reconcile",
    name: "ReconcileRoot",
    redirect: "/reconcile",
    meta: {
      title: "对账报告",
      icon: "ri/file-chart-line",
      rank: 5
    },
    children: [
      {
        path: "/reconcile",
        name: "Reconcile",
        component: () => import("@/views/os/reconcile/index.vue"),
        meta: {
          title: "对账报告",
          icon: "ri/file-chart-line"
        }
      }
    ]
  },
  {
    path: "/os/quota",
    name: "QuotaRoot",
    redirect: "/quota",
    meta: {
      title: "配额看板",
      icon: "ri/pie-chart-line",
      rank: 6
    },
    children: [
      {
        path: "/quota",
        name: "Quota",
        component: () => import("@/views/os/quota/index.vue"),
        meta: {
          title: "配额看板",
          icon: "ri/pie-chart-line"
        }
      }
    ]
  }
] satisfies Array<RouteConfigsTable>;
