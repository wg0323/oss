<script setup lang="ts">
import { computed, onMounted, reactive, ref } from "vue";
import { message } from "@/utils/message";
import { useRenderIcon } from "@/components/ReIcon/src/hooks";
import { pageApps, type AppItem } from "@/api/apps";
import {
  getFileDetail,
  pageFiles,
  type FileDetail,
  type FileItem,
  type FileQuery
} from "@/api/files";
import { formatBytes, formatDateTime, formatNumber } from "@/utils/format";

defineOptions({
  name: "Files"
});

const FILE_STATUS_OPTIONS = [
  { label: "PENDING", value: 1 },
  { label: "UPLOADING", value: 2 },
  { label: "COMPLETING", value: 3 },
  { label: "AVAILABLE", value: 4 },
  { label: "DELETED", value: 5 },
  { label: "EXPIRED", value: 6 },
  { label: "ABORTED", value: 7 },
  { label: "FAILED", value: 8 }
];

const headerCellStyle = {
  background: "var(--el-fill-color-light)",
  color: "var(--el-text-color-primary)"
};

const loading = ref(false);
const list = ref<FileItem[]>([]);
const total = ref(0);
const apps = ref<AppItem[]>([]);
const timeRange = ref<string[] | null>(null);

const detailVisible = ref(false);
const detailLoading = ref(false);
const detail = ref<FileDetail | null>(null);

const query = reactive<{
  appId: string | undefined;
  status: number | undefined;
  fileId: string;
  bizKey: string;
  fileNamePrefix: string;
  pageNo: number;
  pageSize: number;
}>({
  appId: undefined,
  status: undefined,
  fileId: "",
  bizKey: "",
  fileNamePrefix: "",
  pageNo: 1,
  pageSize: 20
});

const appNameById = computed(() => {
  const map = new Map<string, string>();
  apps.value.forEach(app => map.set(app.id, app.appName));
  return map;
});

function appLabel(appId?: string): string {
  if (!appId) {
    return "-";
  }
  return appNameById.value.get(appId) || appId;
}

function statusTagType(
  status: string
): "success" | "info" | "warning" | "danger" | "primary" {
  switch (status) {
    case "AVAILABLE":
      return "success";
    case "UPLOADING":
    case "COMPLETING":
      return "primary";
    case "PENDING":
    case "EXPIRED":
      return "warning";
    case "DELETED":
      return "info";
    case "ABORTED":
    case "FAILED":
      return "danger";
    default:
      return "info";
  }
}

function objectStatusText(status: number): string {
  if (status === 1) {
    return "ACTIVE";
  }
  if (status === 2) {
    return "RECLAIMED";
  }
  return String(status);
}

function auditResultText(result: number, errorCode?: number): string {
  if (result === 1) {
    return "成功";
  }
  return errorCode ? `失败（${errorCode}）` : "失败";
}

async function loadApps() {
  try {
    const result = await pageApps({ pageNo: 1, pageSize: 100 });
    apps.value = result.list;
  } catch {
    // 错误提示由请求层统一处理
  }
}

async function load() {
  loading.value = true;
  try {
    const params: FileQuery = {
      pageNo: query.pageNo,
      pageSize: query.pageSize
    };
    const appId = query.appId?.trim();
    if (appId) {
      params.appId = appId;
    }
    if (typeof query.status === "number") {
      params.status = query.status;
    }
    const fileId = query.fileId.trim();
    if (fileId) {
      params.fileId = fileId;
    }
    const bizKey = query.bizKey.trim();
    if (bizKey) {
      params.bizKey = bizKey;
    }
    const fileNamePrefix = query.fileNamePrefix.trim();
    if (fileNamePrefix) {
      params.fileNamePrefix = fileNamePrefix;
    }
    const range = timeRange.value;
    if (range && range.length === 2) {
      params.startTime = range[0];
      params.endTime = range[1];
    }
    const result = await pageFiles(params);
    list.value = result.list;
    total.value = result.total;
    query.pageNo = result.pageNo;
    query.pageSize = result.pageSize;
  } catch {
    // 错误提示由请求层统一处理
  } finally {
    loading.value = false;
  }
}

function handleSearch() {
  query.pageNo = 1;
  load();
}

function resetSearch() {
  query.appId = undefined;
  query.status = undefined;
  query.fileId = "";
  query.bizKey = "";
  query.fileNamePrefix = "";
  timeRange.value = null;
  query.pageNo = 1;
  query.pageSize = 20;
  load();
}

function handleSizeChange(size: number) {
  query.pageSize = size;
  query.pageNo = 1;
  load();
}

function handleCurrentChange(page: number) {
  query.pageNo = page;
  load();
}

async function openDetail(row: FileItem) {
  detailVisible.value = true;
  detailLoading.value = true;
  detail.value = null;
  try {
    detail.value = await getFileDetail(row.fileId);
  } catch {
    detailVisible.value = false;
  } finally {
    detailLoading.value = false;
  }
}

async function copy(text: string) {
  try {
    await navigator.clipboard.writeText(text);
    message("已复制", { type: "success" });
  } catch {
    message("复制失败，请手动选择文本", { type: "warning" });
  }
}

onMounted(() => {
  loadApps();
  load();
});
</script>

<template>
  <div class="p-4">
    <el-form
      :inline="true"
      :model="query"
      class="search-form bg-bg_color w-full pl-8 pt-3"
      @submit.prevent
    >
      <el-form-item label="应用">
        <el-select
          v-model="query.appId"
          class="w-45!"
          clearable
          filterable
          placeholder="全部应用"
        >
          <el-option
            v-for="app in apps"
            :key="app.id"
            :label="app.appName"
            :value="app.id"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="状态">
        <el-select
          v-model="query.status"
          class="w-45!"
          clearable
          placeholder="全部"
        >
          <el-option
            v-for="item in FILE_STATUS_OPTIONS"
            :key="item.value"
            :label="item.label"
            :value="item.value"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="fileId">
        <el-input
          v-model="query.fileId"
          class="w-45!"
          clearable
          placeholder="精确匹配，36 字符"
          @keyup.enter="handleSearch"
        />
      </el-form-item>
      <el-form-item label="bizKey">
        <el-input
          v-model="query.bizKey"
          class="w-45!"
          clearable
          placeholder="精确匹配"
          @keyup.enter="handleSearch"
        />
      </el-form-item>
      <el-form-item label="文件名前缀">
        <el-input
          v-model="query.fileNamePrefix"
          class="w-45!"
          clearable
          placeholder="仅右模糊"
          @keyup.enter="handleSearch"
        />
      </el-form-item>
      <el-form-item label="创建时间">
        <el-date-picker
          v-model="timeRange"
          type="datetimerange"
          value-format="YYYY-MM-DDTHH:mm:ss"
          range-separator="至"
          start-placeholder="开始时间"
          end-placeholder="结束时间"
          class="w-90!"
        />
      </el-form-item>
      <el-form-item>
        <el-button
          type="primary"
          :icon="useRenderIcon('ri/search-line')"
          :loading="loading"
          @click="handleSearch"
        >
          查询
        </el-button>
        <el-button
          :icon="useRenderIcon('ri/refresh-line')"
          @click="resetSearch"
        >
          重置
        </el-button>
      </el-form-item>
    </el-form>

    <el-card shadow="never" class="mt-2">
      <template #header>
        <div class="flex-bc">
          <span class="text-text_color_regular text-sm"
            >共 {{ total }} 个文件</span
          >
        </div>
      </template>

      <el-table
        v-loading="loading"
        :data="list"
        row-key="fileId"
        :header-cell-style="headerCellStyle"
      >
        <el-table-column label="fileId" min-width="220">
          <template #default="{ row }">
            <span class="cell-id">
              <span class="mono truncate">{{ row.fileId }}</span>
              <el-button link type="primary" @click="copy(row.fileId)">
                复制
              </el-button>
            </span>
          </template>
        </el-table-column>
        <el-table-column
          prop="fileName"
          label="文件名"
          min-width="150"
          show-overflow-tooltip
        />
        <el-table-column label="应用" min-width="110" show-overflow-tooltip>
          <template #default="{ row }">
            {{ appLabel(row.appId) }}
          </template>
        </el-table-column>
        <el-table-column
          prop="contentType"
          label="类型"
          min-width="110"
          show-overflow-tooltip
        />
        <el-table-column label="大小" width="90">
          <template #default="{ row }">
            {{ formatBytes(row.size) }}
          </template>
        </el-table-column>
        <el-table-column label="状态" width="110">
          <template #default="{ row }">
            <el-tag :type="statusTagType(row.status)">
              {{ row.status }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="bizKey" min-width="120" show-overflow-tooltip>
          <template #default="{ row }">
            <span class="mono">{{ row.bizKey || "-" }}</span>
          </template>
        </el-table-column>
        <el-table-column label="创建时间" min-width="160">
          <template #default="{ row }">
            {{ formatDateTime(row.createTime) }}
          </template>
        </el-table-column>
        <el-table-column label="操作" width="70" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row as FileItem)">
              详情
            </el-button>
          </template>
        </el-table-column>
        <template #empty>
          <el-empty>
            <template #description>
              <p>没有符合条件的文件</p>
              <p class="text-text_color_regular text-sm">
                调整筛选条件后重试，或让业务方通过 OpenAPI 先完成一次上传。
              </p>
            </template>
          </el-empty>
        </template>
      </el-table>

      <div class="flex-bc mt-3">
        <el-pagination
          v-model:current-page="query.pageNo"
          v-model:page-size="query.pageSize"
          :total="total"
          :page-sizes="[20, 50, 100]"
          layout="total, sizes, prev, pager, next"
          background
          @size-change="handleSizeChange"
          @current-change="handleCurrentChange"
        />
      </div>
    </el-card>

    <el-drawer
      v-model="detailVisible"
      title="文件详情"
      size="640px"
      @closed="detail = null"
    >
      <div v-loading="detailLoading" class="detail-body">
        <template v-if="detail">
          <div class="section-title">文件元数据</div>
          <el-descriptions :column="1" border size="small">
            <el-descriptions-item label="fileId">
              <span class="mono wrap">{{ detail.file.fileId }}</span>
              <el-button link type="primary" @click="copy(detail.file.fileId)">
                复制
              </el-button>
            </el-descriptions-item>
            <el-descriptions-item label="文件名">
              {{ detail.file.fileName }}
            </el-descriptions-item>
            <el-descriptions-item label="应用">
              {{ appLabel(detail.file.appId) }}（{{ detail.file.appId }}）
            </el-descriptions-item>
            <el-descriptions-item label="类型 / 大小">
              {{ detail.file.contentType }} ·
              {{ formatBytes(detail.file.size) }}（{{
                formatNumber(detail.file.size)
              }}
              字节）
            </el-descriptions-item>
            <el-descriptions-item label="状态">
              <el-tag :type="statusTagType(detail.file.status)">
                {{ detail.file.status }}
              </el-tag>
            </el-descriptions-item>
            <el-descriptions-item label="sha256">
              <span class="mono wrap">{{ detail.file.sha256 }}</span>
            </el-descriptions-item>
            <el-descriptions-item label="bizKey">
              <span class="mono">{{ detail.file.bizKey || "-" }}</span>
            </el-descriptions-item>
            <el-descriptions-item label="创建 / 更新">
              {{ formatDateTime(detail.file.createTime) }} /
              {{ formatDateTime(detail.file.updateTime) }}
            </el-descriptions-item>
          </el-descriptions>

          <div class="section-title">对象信息（仅平台可见）</div>
          <el-descriptions v-if="detail.object" :column="1" border size="small">
            <el-descriptions-item label="objectKey">
              <span class="mono wrap">{{ detail.object.objectKey }}</span>
            </el-descriptions-item>
            <el-descriptions-item label="bucket">
              <span class="mono">{{ detail.object.bucket }}</span>
            </el-descriptions-item>
            <el-descriptions-item label="ETag">
              <span class="mono wrap">{{ detail.object.etag || "-" }}</span>
            </el-descriptions-item>
            <el-descriptions-item label="refCount / 状态">
              {{ detail.object.refCount }} /
              {{ objectStatusText(detail.object.status) }}
            </el-descriptions-item>
            <el-descriptions-item label="大小 / 类型">
              {{ formatBytes(detail.object.size) }} /
              {{ detail.object.contentType || "-" }}
            </el-descriptions-item>
            <el-descriptions-item label="创建时间">
              {{ formatDateTime(detail.object.createTime) }}
            </el-descriptions-item>
          </el-descriptions>
          <el-alert
            v-else
            title="对象记录缺失（文件可能未完成上传或已被回收）"
            type="info"
            :closable="false"
            show-icon
          />

          <div class="section-title">最近 20 条审计</div>
          <el-table
            v-if="detail.audits.length"
            :data="detail.audits"
            size="small"
            max-height="260"
            :header-cell-style="headerCellStyle"
          >
            <el-table-column label="时间" min-width="140">
              <template #default="{ row }">
                {{ formatDateTime(row.createTime) }}
              </template>
            </el-table-column>
            <el-table-column
              prop="action"
              label="动作"
              min-width="150"
              show-overflow-tooltip
            />
            <el-table-column label="结果" width="90">
              <template #default="{ row }">
                <el-tag
                  :type="row.result === 1 ? 'success' : 'danger'"
                  size="small"
                >
                  {{ auditResultText(row.result, row.errorCode) }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="耗时" width="70">
              <template #default="{ row }">{{ row.costMs ?? "-" }} ms</template>
            </el-table-column>
            <el-table-column
              prop="sourceIp"
              label="IP"
              min-width="110"
              show-overflow-tooltip
            />
          </el-table>
          <el-alert
            v-else
            title="该文件暂无审计记录"
            type="info"
            :closable="false"
          />

          <div class="section-title">相关对账条目</div>
          <el-table
            v-if="detail.reconcileItems.length"
            :data="detail.reconcileItems"
            size="small"
            max-height="220"
            :header-cell-style="headerCellStyle"
          >
            <el-table-column prop="taskDate" label="日期" width="110" />
            <el-table-column prop="itemTypeText" label="类型" width="120" />
            <el-table-column prop="statusText" label="状态" width="90" />
            <el-table-column
              prop="detail"
              label="明细"
              min-width="160"
              show-overflow-tooltip
            />
          </el-table>
          <el-alert
            v-else
            title="该文件暂无对账条目"
            type="info"
            :closable="false"
          />
        </template>
        <el-empty v-else-if="!detailLoading" description="暂无详情" />
      </div>
    </el-drawer>
  </div>
</template>

<style lang="scss" scoped>
// 筛选表单项多行排列时收紧下边距，避免搜索区过高
.search-form {
  :deep(.el-form-item) {
    margin-bottom: 12px;
  }
}

.mono {
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
}

.wrap {
  word-break: break-all;
}

.truncate {
  display: inline-block;
  max-width: 160px;
  overflow: hidden;
  text-overflow: ellipsis;
  vertical-align: middle;
  white-space: nowrap;
}

.cell-id {
  display: inline-flex;
  gap: 6px;
  align-items: center;
}

.detail-body {
  min-height: 200px;
}

.section-title {
  margin: 20px 0 10px;
  font-weight: 500;
  color: var(--el-text-color-primary);

  &:first-child {
    margin-top: 0;
  }
}
</style>
