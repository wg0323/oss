// 这里存放本地图标，在 src/layout/index.vue 文件中加载，避免在首启动加载
import { getSvgInfo } from "@pureadmin/utils";
import { addIcon } from "@iconify/vue/dist/offline";

// https://icon-sets.iconify.design/ep/?keyword=ep
import EpHomeFilled from "~icons/ep/home-filled?raw";

// https://icon-sets.iconify.design/ri/?keyword=ri
import RiSearchLine from "~icons/ri/search-line?raw";
import RiInformationLine from "~icons/ri/information-line?raw";
import RiAddLine from "~icons/ri/add-line?raw";
import RiRefreshLine from "~icons/ri/refresh-line?raw";
import RiApps2Line from "~icons/ri/apps-2-line?raw";
import RiFileList3Line from "~icons/ri/file-list-3-line?raw";
import RiUploadCloud2Line from "~icons/ri/upload-cloud-2-line?raw";
import RiShieldCheckLine from "~icons/ri/shield-check-line?raw";
import RiFileChartLine from "~icons/ri/file-chart-line?raw";
import RiPieChartLine from "~icons/ri/pie-chart-line?raw";

const icons = [
  // Element Plus Icon: https://github.com/element-plus/element-plus-icons
  ["ep/home-filled", EpHomeFilled],
  // Remix Icon: https://github.com/Remix-Design/RemixIcon
  ["ri/search-line", RiSearchLine],
  ["ri/information-line", RiInformationLine],
  ["ri/add-line", RiAddLine],
  ["ri/refresh-line", RiRefreshLine],
  ["ri/apps-2-line", RiApps2Line],
  ["ri/file-list-3-line", RiFileList3Line],
  ["ri/upload-cloud-2-line", RiUploadCloud2Line],
  ["ri/shield-check-line", RiShieldCheckLine],
  ["ri/file-chart-line", RiFileChartLine],
  ["ri/pie-chart-line", RiPieChartLine]
];

// 本地菜单图标，后端在路由的 icon 中返回对应的图标字符串并且前端在此处使用 addIcon 添加即可渲染菜单图标
icons.forEach(([name, icon]) => {
  addIcon(name as string, getSvgInfo(icon as string));
});
