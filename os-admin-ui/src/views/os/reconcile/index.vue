<script setup lang="ts">
import { computed, onMounted, reactive, ref } from "vue";
import dayjs from "dayjs";
import { message } from "@/utils/message";
import { useRenderIcon } from "@/components/ReIcon/src/hooks";
import { pageApps, type AppItem } from "@/api/apps";
import {
  getReconcileSummary,
  handleReconcileItem,
  pageReconcileItems,
  type ReconcileAction,
  type ReconcileItem,
  type ReconcileQuery,
  type ReconcileSummary
} from "@/api/reconcile";
import { formatDateTime } from "@/utils/format";

defineOptions({
  name: "Reconcile"
});

const ITEM_TYPE_OPTIONS = [
  { label: "孤儿对象", value: 1 },
  { label: "幽灵记录", value: 2 },
  { label: "内容不一致", value: 3 },
  { label: "无主会话", value: 4 },
  { label: "COMPLETING 卡死", value: 5 },
  { label: "引用计数异常", value: 6 }
];

const ITEM_STATUS_OPTIONS = [
  { label: "待处理", value: 1 },
  { label: "已忽略", value: 2 },
  { label: "已处置", value: 3 }
];

const headerCellStyle = {
  background: "var(--el-fill-color-light)",
  color: "var(--el-text-color-primary)"
};

const date = ref(dayjs().format("YYYY-MM-DD"));
const loading = ref(false);
const summaryLoading = ref(false);
const summary = ref<ReconcileSummary | null>(null);
const list = ref<ReconcileItem[]>([]);
const total = ref(0);
const apps = ref<AppItem[]>([]);

const detailVisible = ref(false);
const detailTarget = ref<ReconcileItem | null>(null);

const actionVisible = ref(false);
const actionLoading = ref(false);
const action = ref<ReconcileAction | null>(null);
const actionTarget = ref<ReconcileItem | null>(null);
const actionReason = ref("");

const query = reactive<{
  itemType: number | undefined;
  status: number | undefined;
  pageNo: number;
  pageSize: number;
}>({
  itemType: undefined,
  status: undefined,
  pageNo: 1,
  pageSize: 20
});

const appNameById = computed(() => {
  const map = new Map<string, string>();
  apps.value.forEach(app => map.set(app.id, app.appName));
  return map;
});

const actionMeta = computed(() => {
  switch (action.value) {
    case "DELETE_ORPHAN":
      return {
        title: "删除孤儿对象",
        description:
          "删除前将再次复核对象仍无 DB 记录；删除不可恢复，且不属于回收站流程。",
        confirmText: "复核并删除",
        confirmType: "danger" as const,
        destructive: true
      };
    case "IGNORE":
      return {
        title: "忽略条目",
        description: "忽略后条目状态变为「已忽略」，仍保留在报告中供追溯。",
        confirmText: "确认忽略",
        confirmType: "primary" as const,
        destructive: false
      };
    case "MARK_ABNORMAL":
      return {
        title: "标记异常",
        description:
          "标记异常不修改文件状态，仅将条目置为「已处置」并记录操作人，供后续人工排查。",
        confirmText: "确认标记",
        confirmType: "primary" as const,
        destructive: false
      };
    case "ABORT_SESSION":
      return {
        title: "abort 无主会话",
        description:
          "将调用 MinIO AbortMultipartUpload 清理残留分片，无对应文件记录与配额变更。",
        confirmText: "确认 abort",
        confirmType: "danger" as const,
        destructive: true
      };
    default:
      return {
        title: "处置条目",
        description: "",
        confirmText: "确认",
        confirmType: "primary" as const,
        destructive: false
      };
  }
});

const showReason = computed(
  () => action.value === "IGNORE" || action.value === "MARK_ABNORMAL"
);

const prettyDetail = computed(() => {
  const raw = detailTarget.value?.detail;
  if (!raw) {
    return "-";
  }
  try {
    return JSON.stringify(JSON.parse(raw), null, 2);
  } catch {
    return raw;
  }
});

function appLabel(appId?: string): string {
  if (!appId) {
    return "-";
  }
  return appNameById.value.get(appId) || appId;
}

function itemTypeTagType(
  itemType: number
): "success" | "info" | "warning" | "danger" | "primary" {
  switch (itemType) {
    case 1:
      return "warning";
    case 2:
    case 3:
      return "danger";
    case 4:
      return "primary";
    case 6:
      return "info";
    default:
      return "warning";
  }
}

function itemStatusTagType(status: number): "success" | "info" | "primary" {
  if (status === 2) {
    return "info";
  }
  if (status === 3) {
    return "success";
  }
  return "primary";
}

function itemTarget(item?: ReconcileItem | null): string {
  if (!item) {
    return "-";
  }
  if (item.itemType === 4) {
    return item.itemKey || item.objectKey || "-";
  }
  if (item.itemType === 1) {
    return item.objectKey || item.itemKey || "-";
  }
  return item.fileId || item.itemKey || item.objectKey || "-";
}

function detailSummary(item: ReconcileItem): string {
  if (!item.detail) {
    return "-";
  }
  try {
    const parsed = JSON.parse(item.detail);
    if (parsed && typeof parsed === "object" && !Array.isArray(parsed)) {
      return Object.entries(parsed)
        .map(([key, value]) => {
          const text =
            typeof value === "object" ? JSON.stringify(value) : String(value);
          return `${key}: ${text}`;
        })
        .join("，");
    }
  } catch {
    // 非 JSON 时直接展示原文
  }
  return item.detail;
}

function summaryValueClass(value: number, danger = false): string {
  if (value <= 0) {
    return "value-success";
  }
  return danger ? "value-danger" : "value-warning";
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
  summaryLoading.value = true;
  try {
    const params: ReconcileQuery = {
      date: date.value,
      pageNo: query.pageNo,
      pageSize: query.pageSize
    };
    if (typeof query.itemType === "number") {
      params.itemType = query.itemType;
    }
    if (typeof query.status === "number") {
      params.status = query.status;
    }
    const [summaryResult, itemsResult] = await Promise.all([
      getReconcileSummary(date.value),
      pageReconcileItems(params)
    ]);
    summary.value = summaryResult;
    list.value = itemsResult.list;
    total.value = itemsResult.total;
    query.pageNo = itemsResult.pageNo;
    query.pageSize = itemsResult.pageSize;
  } catch {
    // 错误提示由请求层统一处理
  } finally {
    loading.value = false;
    summaryLoading.value = false;
  }
}

function handleSearch() {
  query.pageNo = 1;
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

function openDetail(item: ReconcileItem) {
  detailTarget.value = item;
  detailVisible.value = true;
}

function openAction(item: ReconcileItem, nextAction: ReconcileAction) {
  actionTarget.value = item;
  action.value = nextAction;
  actionReason.value = "";
  actionVisible.value = true;
}

async function submitAction() {
  const target = actionTarget.value;
  const currentAction = action.value;
  if (!target || !currentAction) {
    return;
  }
  actionLoading.value = true;
  try {
    const reason = actionReason.value.trim();
    await handleReconcileItem(target.id, {
      action: currentAction,
      ...(reason ? { reason } : {})
    });
    const successText =
      currentAction === "DELETE_ORPHAN"
        ? "孤儿对象已删除"
        : currentAction === "IGNORE"
          ? "条目已忽略"
          : currentAction === "MARK_ABNORMAL"
            ? "条目已标记异常"
            : "无主会话已 abort";
    message(successText, { type: "success" });
    actionVisible.value = false;
    await load();
  } catch {
    // 错误提示由请求层统一处理
  } finally {
    actionLoading.value = false;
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
      <el-form-item label="对账日期">
        <el-date-picker
          v-model="date"
          type="date"
          value-format="YYYY-MM-DD"
          :clearable="false"
          style="width: 180px"
        />
      </el-form-item>
      <el-form-item label="类型">
        <el-select
          v-model="query.itemType"
          class="w-45!"
          clearable
          placeholder="全部"
        >
          <el-option
            v-for="item in ITEM_TYPE_OPTIONS"
            :key="item.value"
            :label="item.label"
            :value="item.value"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="处理状态">
        <el-select
          v-model="query.status"
          class="w-45!"
          clearable
          placeholder="全部"
        >
          <el-option
            v-for="item in ITEM_STATUS_OPTIONS"
            :key="item.value"
            :label="item.label"
            :value="item.value"
          />
        </el-select>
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
      </el-form-item>
    </el-form>

    <el-card v-loading="summaryLoading" shadow="never" class="mt-2">
      <template #header>
        <span class="text-text_color_primary">
          汇总（{{ summary?.taskDate || date }}）
        </span>
      </template>
      <div class="summary-grid">
        <div class="summary-card">
          <div class="summary-label">孤儿对象</div>
          <div
            class="summary-value"
            :class="summaryValueClass(summary?.orphanObject ?? 0)"
          >
            {{ summary?.orphanObject ?? 0 }}
          </div>
        </div>
        <div class="summary-card">
          <div class="summary-label">幽灵记录</div>
          <div
            class="summary-value"
            :class="summaryValueClass(summary?.ghostFile ?? 0, true)"
          >
            {{ summary?.ghostFile ?? 0 }}
          </div>
        </div>
        <div class="summary-card">
          <div class="summary-label">内容不一致</div>
          <div
            class="summary-value"
            :class="summaryValueClass(summary?.contentMismatch ?? 0, true)"
          >
            {{ summary?.contentMismatch ?? 0 }}
          </div>
        </div>
        <div class="summary-card">
          <div class="summary-label">无主会话</div>
          <div
            class="summary-value"
            :class="summaryValueClass(summary?.orphanSession ?? 0)"
          >
            {{ summary?.orphanSession ?? 0 }}
          </div>
        </div>
        <div class="summary-card">
          <div class="summary-label">COMPLETING 卡死</div>
          <div
            class="summary-value"
            :class="summaryValueClass(summary?.stuckCompleting ?? 0)"
          >
            {{ summary?.stuckCompleting ?? 0 }}
          </div>
        </div>
        <div class="summary-card">
          <div class="summary-label">引用计数异常</div>
          <div
            class="summary-value"
            :class="summaryValueClass(summary?.refCountAbnormal ?? 0)"
          >
            {{ summary?.refCountAbnormal ?? 0 }}
          </div>
        </div>
        <div class="summary-card">
          <div class="summary-label">待处理条目</div>
          <div class="summary-value">{{ summary?.pending ?? 0 }}</div>
        </div>
      </div>
    </el-card>

    <el-card shadow="never" class="mt-2">
      <template #header>
        <div class="flex-bc">
          <span class="text-text_color_primary">对账条目</span>
          <span class="text-text_color_regular text-sm">共 {{ total }} 条</span>
        </div>
      </template>

      <el-table
        v-loading="loading"
        :data="list"
        row-key="id"
        :header-cell-style="headerCellStyle"
      >
        <el-table-column label="类型" width="120">
          <template #default="{ row }">
            <el-tag :type="itemTypeTagType(row.itemType)">
              {{ row.itemTypeText }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="对象键 / fileId" min-width="240">
          <template #default="{ row }">
            <span
              class="mono truncate"
              :title="itemTarget(row as ReconcileItem)"
            >
              {{ itemTarget(row as ReconcileItem) }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="应用" min-width="120" show-overflow-tooltip>
          <template #default="{ row }">
            {{ appLabel(row.appId) }}
          </template>
        </el-table-column>
        <el-table-column label="明细摘要" min-width="210">
          <template #default="{ row }">
            <span class="truncate" :title="detailSummary(row as ReconcileItem)">
              {{ detailSummary(row as ReconcileItem) }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="itemStatusTagType(row.status)">
              {{ row.statusText }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="210" fixed="right">
          <template #default="{ row }">
            <el-button
              link
              type="primary"
              @click="openDetail(row as ReconcileItem)"
            >
              明细
            </el-button>
            <template v-if="row.status === 1">
              <template v-if="row.itemType === 1">
                <el-button
                  link
                  type="danger"
                  @click="openAction(row as ReconcileItem, 'DELETE_ORPHAN')"
                >
                  删除
                </el-button>
                <el-button
                  link
                  type="primary"
                  @click="openAction(row as ReconcileItem, 'IGNORE')"
                >
                  忽略
                </el-button>
              </template>
              <el-button
                v-else-if="row.itemType === 4"
                link
                type="danger"
                @click="openAction(row as ReconcileItem, 'ABORT_SESSION')"
              >
                手动 abort
              </el-button>
              <el-button
                v-else
                link
                type="warning"
                @click="openAction(row as ReconcileItem, 'MARK_ABNORMAL')"
              >
                标记异常
              </el-button>
            </template>
          </template>
        </el-table-column>
        <template #empty>
          <el-empty>
            <template #description>
              <p>当日无对账差异</p>
              <p class="text-text_color_regular text-sm">
                {{ date }} 未发现孤儿对象、幽灵记录或内容不一致，无需处置。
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
      v-model="detailVisible"
      :title="`条目明细 · ${detailTarget?.itemTypeText || ''}`"
      width="640px"
      @closed="detailTarget = null"
    >
      <template v-if="detailTarget">
        <el-descriptions :column="1" border size="small">
          <el-descriptions-item label="task_date">
            {{ detailTarget.taskDate }}
          </el-descriptions-item>
          <el-descriptions-item label="item_type">
            {{ detailTarget.itemType }}（{{ detailTarget.itemTypeText }}）
          </el-descriptions-item>
          <el-descriptions-item label="item_key">
            <span class="mono wrap">{{ detailTarget.itemKey || "-" }}</span>
          </el-descriptions-item>
          <el-descriptions-item label="fileId">
            <span class="mono wrap">{{ detailTarget.fileId || "-" }}</span>
          </el-descriptions-item>
          <el-descriptions-item label="objectKey">
            <span class="mono wrap">{{ detailTarget.objectKey || "-" }}</span>
          </el-descriptions-item>
          <el-descriptions-item label="应用">
            {{ appLabel(detailTarget.appId) }}（{{
              detailTarget.appId || "-"
            }}）
          </el-descriptions-item>
          <el-descriptions-item label="状态">
            <el-tag :type="itemStatusTagType(detailTarget.status)">
              {{ detailTarget.statusText }}
            </el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="处置时间">
            {{ formatDateTime(detailTarget.handleTime) }}
          </el-descriptions-item>
        </el-descriptions>
        <div class="section-title">detail JSON</div>
        <pre class="code-block">{{ prettyDetail }}</pre>
      </template>
      <template #footer>
        <el-button type="primary" @click="detailVisible = false">
          关闭
        </el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="actionVisible"
      :title="actionMeta.title"
      width="520px"
      :close-on-click-modal="false"
      @closed="actionTarget = null"
    >
      <el-alert
        v-if="actionMeta.destructive"
        :title="actionMeta.description"
        type="warning"
        :closable="false"
        show-icon
        class="mb-3"
      />
      <p v-else class="mb-3 text-text_color_regular">
        {{ actionMeta.description }}
      </p>

      <div
        v-if="action === 'DELETE_ORPHAN' || action === 'ABORT_SESSION'"
        class="mb-3"
      >
        <span class="text-text_color_regular">
          {{ action === "DELETE_ORPHAN" ? "对象键：" : "uploadId：" }}
        </span>
        <span class="mono wrap">
          {{
            action === "DELETE_ORPHAN"
              ? actionTarget?.objectKey || itemTarget(actionTarget)
              : actionTarget?.itemKey || "-"
          }}
        </span>
      </div>

      <el-form v-if="showReason" label-position="top">
        <el-form-item :label="action === 'IGNORE' ? '忽略原因' : '处理说明'">
          <el-input
            v-model="actionReason"
            type="textarea"
            :rows="2"
            maxlength="255"
            show-word-limit
            :placeholder="
              action === 'IGNORE'
                ? '例如：确认为业务方已知的测试对象'
                : '例如：待业务方确认后重新上传'
            "
          />
        </el-form-item>
      </el-form>

      <template #footer>
        <el-button @click="actionVisible = false">取消</el-button>
        <el-button
          :type="actionMeta.confirmType"
          :loading="actionLoading"
          @click="submitAction"
        >
          {{ actionMeta.confirmText }}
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

.summary-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(120px, 1fr));
  gap: 12px;
}

.summary-card {
  padding: 12px 14px;
  background: var(--el-fill-color-light);
  border-radius: 4px;
}

.summary-label {
  font-size: 12px;
  color: var(--el-text-color-regular);
}

.summary-value {
  margin-top: 6px;
  font-size: 22px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.value-warning {
  color: var(--el-color-warning);
}

.value-danger {
  color: var(--el-color-danger);
}

.value-success {
  color: var(--el-color-success);
}

.mono {
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
}

.wrap {
  word-break: break-all;
}

.truncate {
  display: inline-block;
  max-width: 200px;
  overflow: hidden;
  text-overflow: ellipsis;
  vertical-align: middle;
  white-space: nowrap;
}

.section-title {
  margin: 16px 0 8px;
  font-weight: 500;
  color: var(--el-text-color-primary);
}

.code-block {
  max-height: 320px;
  padding: 12px;
  margin: 0;
  overflow: auto;
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  font-size: 12px;
  line-height: 1.6;
  color: var(--el-text-color-regular);
  word-break: break-all;
  white-space: pre-wrap;
  background: var(--el-fill-color-light);
  border-radius: 4px;
}
</style>
