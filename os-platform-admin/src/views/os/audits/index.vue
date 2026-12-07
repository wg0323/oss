<script setup lang="ts">
import { computed, onMounted, reactive, ref } from "vue";
import { useRenderIcon } from "@/components/ReIcon/src/hooks";
import { pageApps, type AppItem } from "@/api/apps";
import { pageAudits, type AuditLogItem, type AuditQuery } from "@/api/audits";
import { formatDateTime } from "@/utils/format";

defineOptions({
  name: "Audits"
});

const AUDIT_ACTION_OPTIONS = [
  "PRESIGN_UPLOAD",
  "CONFIRM",
  "INSTANT_HIT",
  "MULTIPART_INIT",
  "PARTS_PRESIGN",
  "COMPLETE",
  "ABORT",
  "DOWNLOAD_URL",
  "BATCH_DOWNLOAD_URL",
  "DELETE",
  "RESTORE",
  "ADMIN_APP_CREATE",
  "ADMIN_APP_UPDATE",
  "ADMIN_SECRET_RESET",
  "ADMIN_SESSION_ABORT",
  "ADMIN_RECONCILE_HANDLE"
];

const RESULT_OPTIONS = [
  { label: "成功", value: 1 },
  { label: "失败", value: 0 }
];

const headerCellStyle = {
  background: "var(--el-fill-color-light)",
  color: "var(--el-text-color-primary)"
};

const loading = ref(false);
const list = ref<AuditLogItem[]>([]);
const total = ref(0);
const apps = ref<AppItem[]>([]);
const timeRange = ref<string[] | null>(null);

const query = reactive<{
  appId: string | undefined;
  fileId: string;
  action: string | undefined;
  result: number | undefined;
  pageNo: number;
  pageSize: number;
}>({
  appId: undefined,
  fileId: "",
  action: undefined,
  result: undefined,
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
    const params: AuditQuery = {
      pageNo: query.pageNo,
      pageSize: query.pageSize
    };
    const appId = query.appId?.trim();
    if (appId) {
      params.appId = appId;
    }
    const fileId = query.fileId.trim();
    if (fileId) {
      params.fileId = fileId;
    }
    if (query.action) {
      params.action = query.action;
    }
    if (typeof query.result === "number") {
      params.result = query.result;
    }
    const range = timeRange.value;
    if (range && range.length === 2) {
      params.startTime = range[0];
      params.endTime = range[1];
    }
    const result = await pageAudits(params);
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
  query.fileId = "";
  query.action = undefined;
  query.result = undefined;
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
      <el-form-item label="fileId">
        <el-input
          v-model="query.fileId"
          class="w-45!"
          clearable
          placeholder="精确匹配"
          @keyup.enter="handleSearch"
        />
      </el-form-item>
      <el-form-item label="动作">
        <el-select
          v-model="query.action"
          class="w-45!"
          clearable
          filterable
          placeholder="全部"
        >
          <el-option
            v-for="action in AUDIT_ACTION_OPTIONS"
            :key="action"
            :label="action"
            :value="action"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="结果">
        <el-select
          v-model="query.result"
          class="w-45!"
          clearable
          placeholder="全部"
        >
          <el-option
            v-for="item in RESULT_OPTIONS"
            :key="item.value"
            :label="item.label"
            :value="item.value"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="时间范围">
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
          <span class="text-text_color_regular text-sm">
            共 {{ total }} 条记录
          </span>
        </div>
      </template>

      <el-table
        v-loading="loading"
        :data="list"
        row-key="id"
        :header-cell-style="headerCellStyle"
      >
        <el-table-column label="时间" min-width="160">
          <template #default="{ row }">
            {{ formatDateTime(row.createTime) }}
          </template>
        </el-table-column>
        <el-table-column label="应用" min-width="120" show-overflow-tooltip>
          <template #default="{ row }">
            {{ appLabel(row.appId) }}
          </template>
        </el-table-column>
        <el-table-column
          prop="action"
          label="动作"
          min-width="190"
          show-overflow-tooltip
        />
        <el-table-column label="fileId" min-width="210">
          <template #default="{ row }">
            <span class="mono truncate" :title="row.fileId">
              {{ row.fileId || "-" }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="结果" width="80">
          <template #default="{ row }">
            <el-tag :type="row.result === 1 ? 'success' : 'danger'">
              {{ row.result === 1 ? "成功" : "失败" }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="错误码" width="90">
          <template #default="{ row }">
            <span class="mono">{{ row.errorCode ?? "-" }}</span>
          </template>
        </el-table-column>
        <el-table-column label="耗时" width="80">
          <template #default="{ row }"> {{ row.costMs ?? "-" }} ms </template>
        </el-table-column>
        <el-table-column label="IP" min-width="120">
          <template #default="{ row }">
            <span class="mono">{{ row.sourceIp || "-" }}</span>
          </template>
        </el-table-column>
        <template #empty>
          <el-empty>
            <template #description>
              <p>没有匹配的审计记录</p>
              <p class="text-text_color_regular text-sm">
                放宽时间范围或清空筛选条件后重试。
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

.truncate {
  display: inline-block;
  max-width: 180px;
  overflow: hidden;
  text-overflow: ellipsis;
  vertical-align: middle;
  white-space: nowrap;
}
</style>
