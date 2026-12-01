<script setup lang="ts">
import { computed, onMounted, reactive, ref } from "vue";
import { message } from "@/utils/message";
import { useRenderIcon } from "@/components/ReIcon/src/hooks";
import { pageApps, type AppItem } from "@/api/apps";
import {
  abortSession,
  pageSessions,
  type SessionQuery,
  type UploadSessionItem
} from "@/api/sessions";
import { formatBytes, formatDateTime } from "@/utils/format";

defineOptions({
  name: "Sessions"
});

const SESSION_STATUS_OPTIONS = [
  { label: "进行中", value: 1 },
  { label: "已完成", value: 2 },
  { label: "已放弃", value: 3 },
  { label: "已过期", value: 4 }
];

const headerCellStyle = {
  background: "var(--el-fill-color-light)",
  color: "var(--el-text-color-primary)"
};

const loading = ref(false);
const list = ref<UploadSessionItem[]>([]);
const total = ref(0);
const apps = ref<AppItem[]>([]);

const abortVisible = ref(false);
const abortLoading = ref(false);
const abortTarget = ref<UploadSessionItem | null>(null);
const abortReason = ref("");

const query = reactive<{
  appId: string | undefined;
  status: number | undefined;
  fileId: string;
  pageNo: number;
  pageSize: number;
}>({
  appId: undefined,
  status: undefined,
  fileId: "",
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
  status: number
): "success" | "info" | "warning" | "primary" {
  switch (status) {
    case 1:
      return "primary";
    case 2:
      return "success";
    case 4:
      return "warning";
    default:
      return "info";
  }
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
    const params: SessionQuery = {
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
    const result = await pageSessions(params);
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

function openAbort(row: UploadSessionItem) {
  abortTarget.value = row;
  abortReason.value = "";
  abortVisible.value = true;
}

async function submitAbort() {
  const target = abortTarget.value;
  const reason = abortReason.value.trim();
  if (!target || !reason) {
    return;
  }
  abortLoading.value = true;
  try {
    await abortSession(target.id, reason);
    message("会话已 abort，预占配额已释放", { type: "success" });
    abortVisible.value = false;
    await load();
  } catch {
    // 错误提示由请求层统一处理
  } finally {
    abortLoading.value = false;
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
      <el-form-item label="会话状态">
        <el-select
          v-model="query.status"
          class="w-45!"
          clearable
          placeholder="全部"
        >
          <el-option
            v-for="item in SESSION_STATUS_OPTIONS"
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
          <span class="text-text_color_regular text-sm">
            共 {{ total }} 个会话
          </span>
        </div>
      </template>

      <el-table
        v-loading="loading"
        :data="list"
        row-key="id"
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
        <el-table-column label="应用" min-width="110" show-overflow-tooltip>
          <template #default="{ row }">
            {{ appLabel(row.appId) }}
          </template>
        </el-table-column>
        <el-table-column label="uploadId" min-width="190">
          <template #default="{ row }">
            <span class="mono truncate" :title="row.uploadId">
              {{ row.uploadId || "-" }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="分片大小 / 数量" width="130">
          <template #default="{ row }">
            {{ formatBytes(row.partSize) }} × {{ row.partCount }}
          </template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="statusTagType(row.status)">
              {{ row.statusText }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="最后活动" min-width="160">
          <template #default="{ row }">
            {{ formatDateTime(row.lastActivityTime) }}
          </template>
        </el-table-column>
        <el-table-column label="过期时间" min-width="160">
          <template #default="{ row }">
            {{ formatDateTime(row.expireAt) }}
          </template>
        </el-table-column>
        <el-table-column label="操作" width="110" fixed="right">
          <template #default="{ row }">
            <el-button
              v-if="row.status === 1"
              link
              type="danger"
              @click="openAbort(row as UploadSessionItem)"
            >
              手动 abort
            </el-button>
            <span v-else class="text-text_color_regular">-</span>
          </template>
        </el-table-column>
        <template #empty>
          <el-empty>
            <template #description>
              <p>暂无上传会话</p>
              <p class="text-text_color_regular text-sm">
                业务方发起分片上传后，会话会出现在这里；普通上传不会产生会话。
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

    <el-dialog
      v-model="abortVisible"
      title="手动 abort 上传会话"
      width="560px"
      :close-on-click-modal="false"
      @closed="abortTarget = null"
    >
      <el-alert
        title="将调用 MinIO AbortMultipartUpload 并释放预占配额；已上传分片会被丢弃，业务方需重新发起上传。"
        type="warning"
        :closable="false"
        show-icon
        class="mb-3"
      />
      <el-descriptions :column="1" border size="small" class="mb-3">
        <el-descriptions-item label="fileId">
          <span class="mono wrap">{{ abortTarget?.fileId || "-" }}</span>
        </el-descriptions-item>
        <el-descriptions-item label="应用">
          {{ appLabel(abortTarget?.appId) }}（{{ abortTarget?.appId || "-" }}）
        </el-descriptions-item>
        <el-descriptions-item label="最后活动">
          {{ formatDateTime(abortTarget?.lastActivityTime) }}
        </el-descriptions-item>
      </el-descriptions>
      <el-form label-position="top">
        <el-form-item label="abort 原因（必填，最多 255 字）">
          <el-input
            v-model="abortReason"
            type="textarea"
            :rows="3"
            maxlength="255"
            show-word-limit
            placeholder="例如：业务方确认放弃本次上传"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="abortVisible = false">取消</el-button>
        <el-button
          type="danger"
          :loading="abortLoading"
          :disabled="!abortReason.trim()"
          @click="submitAbort"
        >
          确认 abort
        </el-button>
      </template>
    </el-dialog>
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
</style>
