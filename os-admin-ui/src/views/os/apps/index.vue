<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref } from "vue";
import { ElMessageBox, type FormInstance, type FormRules } from "element-plus";
import { message } from "@/utils/message";
import { useRenderIcon } from "@/components/ReIcon/src/hooks";
import {
  createApp,
  disableApp,
  enableApp,
  pageApps,
  resetSecret,
  updateApp,
  type AppItem,
  type AppPayload,
  type AppQuery,
  type AppSecret
} from "@/api/apps";
import {
  bytesToGiB,
  bytesToMiB,
  formatBytes,
  formatDateTime,
  formatNumber,
  gibToBytes,
  mibToBytes
} from "@/utils/format";

defineOptions({
  name: "Apps"
});

interface AppForm {
  appName: string;
  quotaBytes: number;
  quotaFiles: number;
  maxFileSize: number;
  multipartThreshold: number;
  instantUploadEnabled: boolean;
  allowedTypes: string[];
  remark: string;
}

const MIME_OPTIONS = [
  "image/*",
  "video/*",
  "audio/*",
  "application/pdf",
  "application/zip",
  "application/json",
  "text/plain",
  "application/octet-stream"
];

const loading = ref(false);
const submitLoading = ref(false);
const list = ref<AppItem[]>([]);
const total = ref(0);
const dialogVisible = ref(false);
const secretVisible = ref(false);
const editingId = ref<string | null>(null);
const currentAppKey = ref("");
const secret = ref<AppSecret | null>(null);
const formRef = ref<FormInstance>();

const query = reactive<{
  appNamePrefix: string;
  status: number | undefined;
  pageNo: number;
  pageSize: number;
}>({
  appNamePrefix: "",
  status: undefined,
  pageNo: 1,
  pageSize: 20
});

const form = reactive<AppForm>(emptyForm());

const dialogTitle = computed(() => (editingId.value ? "编辑应用" : "新建应用"));

const rules: FormRules = {
  appName: [
    { required: true, message: "请输入应用名称", trigger: "blur" },
    { max: 64, message: "应用名称不能超过 64 个字符", trigger: "blur" }
  ],
  quotaBytes: [{ required: true, message: "请输入容量配额", trigger: "blur" }],
  quotaFiles: [
    { required: true, message: "请输入文件数配额", trigger: "blur" }
  ],
  maxFileSize: [
    { required: true, message: "请输入单文件上限", trigger: "blur" }
  ],
  multipartThreshold: [
    { required: true, message: "请输入普通上传阈值", trigger: "blur" }
  ],
  allowedTypes: [
    {
      type: "array",
      required: true,
      message: "至少选择一项 MIME 类型",
      trigger: "change"
    }
  ]
};

function emptyForm(): AppForm {
  return {
    appName: "",
    quotaBytes: 10,
    quotaFiles: 100000,
    maxFileSize: 100,
    multipartThreshold: 8,
    instantUploadEnabled: true,
    allowedTypes: ["image/*", "application/pdf"],
    remark: ""
  };
}

async function load() {
  loading.value = true;
  try {
    const params: AppQuery = {
      pageNo: query.pageNo,
      pageSize: query.pageSize
    };
    const prefix = query.appNamePrefix.trim();
    if (prefix) {
      params.appNamePrefix = prefix;
    }
    if (typeof query.status === "number") {
      params.status = query.status;
    }
    const result = await pageApps(params);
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
  query.appNamePrefix = "";
  query.status = undefined;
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

function openCreate() {
  editingId.value = null;
  currentAppKey.value = "";
  Object.assign(form, emptyForm());
  dialogVisible.value = true;
  nextTick(() => formRef.value?.clearValidate());
}

function openEdit(row: AppItem) {
  editingId.value = row.id;
  currentAppKey.value = row.appKey;
  Object.assign(form, {
    appName: row.appName,
    quotaBytes: bytesToGiB(row.quotaBytes),
    quotaFiles: Number(row.quotaFiles),
    maxFileSize: bytesToGiB(row.maxFileSize),
    multipartThreshold: bytesToMiB(row.multipartThreshold),
    instantUploadEnabled: row.instantUploadEnabled,
    allowedTypes: [...(row.allowedTypes || [])],
    remark: row.remark || ""
  });
  dialogVisible.value = true;
  nextTick(() => formRef.value?.clearValidate());
}

async function submit() {
  if (!formRef.value) {
    return;
  }
  const valid = await formRef.value.validate().catch(() => false);
  if (!valid) {
    return;
  }
  submitLoading.value = true;
  try {
    const payload: AppPayload = {
      appName: form.appName.trim(),
      quotaBytes: gibToBytes(form.quotaBytes),
      quotaFiles: Math.round(form.quotaFiles),
      maxFileSize: gibToBytes(form.maxFileSize),
      multipartThreshold: mibToBytes(form.multipartThreshold),
      instantUploadEnabled: form.instantUploadEnabled,
      allowedTypes: form.allowedTypes
    };
    const remark = form.remark.trim();
    if (remark) {
      payload.remark = remark;
    }
    if (editingId.value) {
      await updateApp(editingId.value, payload);
      message("应用已更新", { type: "success" });
      dialogVisible.value = false;
      await load();
    } else {
      const created = await createApp(payload);
      dialogVisible.value = false;
      showSecret(created);
      await load();
    }
  } catch {
    // 错误提示由请求层统一处理
  } finally {
    submitLoading.value = false;
  }
}

function showSecret(data: AppSecret) {
  secret.value = data;
  secretVisible.value = true;
}

async function toggleStatus(row: AppItem) {
  const disabling = row.status === 1;
  const action = disabling ? "禁用" : "启用";
  try {
    await ElMessageBox.confirm(
      `确认${action}应用「${row.appName}」？`,
      "操作确认",
      {
        type: "warning",
        confirmButtonText: "确认",
        cancelButtonText: "取消"
      }
    );
  } catch {
    return;
  }
  try {
    if (disabling) {
      await disableApp(row.id);
    } else {
      await enableApp(row.id);
    }
    message(`应用已${action}`, { type: "success" });
    await load();
  } catch {
    // 错误提示由请求层统一处理
  }
}

async function handleResetSecret(row: AppItem) {
  try {
    await ElMessageBox.confirm(
      `重置后旧密钥立即失效，确认重置「${row.appName}」的密钥？`,
      "重置密钥",
      {
        type: "warning",
        confirmButtonText: "确认重置",
        cancelButtonText: "取消"
      }
    );
  } catch {
    return;
  }
  try {
    const data = await resetSecret(row.id);
    showSecret(data);
    await load();
  } catch {
    // 错误提示由请求层统一处理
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
      <el-form-item label="应用名称前缀">
        <el-input
          v-model="query.appNamePrefix"
          class="w-45!"
          clearable
          placeholder="请输入名称前缀"
          @keyup.enter="handleSearch"
        />
      </el-form-item>
      <el-form-item label="状态">
        <el-select
          v-model="query.status"
          class="w-45!"
          clearable
          placeholder="全部"
        >
          <el-option label="启用" :value="1" />
          <el-option label="禁用" :value="0" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button
          type="primary"
          :icon="useRenderIcon('ri/search-line')"
          :loading="loading"
          @click="handleSearch"
        >
          搜索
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
        <div class="flex justify-end">
          <el-button
            type="primary"
            :icon="useRenderIcon('ri/add-line')"
            @click="openCreate"
          >
            新建应用
          </el-button>
        </div>
      </template>

      <el-table
        v-loading="loading"
        :data="list"
        row-key="id"
        :header-cell-style="{
          background: 'var(--el-fill-color-light)',
          color: 'var(--el-text-color-primary)'
        }"
      >
        <el-table-column
          prop="appName"
          label="应用名称"
          min-width="130"
          show-overflow-tooltip
        />
        <el-table-column label="AppKey" min-width="230">
          <template #default="{ row }">
            <span class="app-key">
              <span class="mono">{{ row.appKey }}</span>
              <el-button link type="primary" @click="copy(row.appKey)">
                复制
              </el-button>
            </span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="80">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'info'">
              {{ row.status === 1 ? "启用" : "禁用" }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="容量配额" min-width="100">
          <template #default="{ row }">
            {{ formatBytes(row.quotaBytes) }}
          </template>
        </el-table-column>
        <el-table-column label="文件数配额" min-width="100">
          <template #default="{ row }">
            {{ formatNumber(row.quotaFiles) }}
          </template>
        </el-table-column>
        <el-table-column label="单文件上限" min-width="100">
          <template #default="{ row }">
            {{ formatBytes(row.maxFileSize) }}
          </template>
        </el-table-column>
        <el-table-column label="秒传" width="70">
          <template #default="{ row }">
            <el-tag :type="row.instantUploadEnabled ? 'success' : 'info'">
              {{ row.instantUploadEnabled ? "开启" : "关闭" }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="创建时间" min-width="160">
          <template #default="{ row }">
            {{ formatDateTime(row.createTime) }}
          </template>
        </el-table-column>
        <el-table-column label="操作" width="210" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(row as AppItem)">
              编辑
            </el-button>
            <el-button
              link
              :type="row.status === 1 ? 'warning' : 'success'"
              @click="toggleStatus(row as AppItem)"
            >
              {{ row.status === 1 ? "禁用" : "启用" }}
            </el-button>
            <el-button
              link
              type="danger"
              @click="handleResetSecret(row as AppItem)"
            >
              重置密钥
            </el-button>
          </template>
        </el-table-column>
        <template #empty>
          <el-empty description="暂无应用" />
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
      v-model="dialogVisible"
      :title="dialogTitle"
      width="640px"
      destroy-on-close
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="160px">
        <el-form-item v-if="editingId" label="AppKey">
          <el-input :model-value="currentAppKey" disabled />
        </el-form-item>
        <el-form-item label="应用名称" prop="appName">
          <el-input
            v-model="form.appName"
            maxlength="64"
            placeholder="请输入应用名称"
          />
        </el-form-item>
        <el-form-item label="容量配额 (GiB)" prop="quotaBytes">
          <el-input-number
            v-model="form.quotaBytes"
            class="w-full"
            :min="0.01"
            :precision="2"
            :step="1"
          />
        </el-form-item>
        <el-form-item label="文件数配额" prop="quotaFiles">
          <el-input-number
            v-model="form.quotaFiles"
            class="w-full"
            :min="1"
            :precision="0"
            :step="1000"
          />
        </el-form-item>
        <el-form-item label="单文件上限 (GiB)" prop="maxFileSize">
          <el-input-number
            v-model="form.maxFileSize"
            class="w-full"
            :min="0.01"
            :precision="2"
            :step="1"
          />
        </el-form-item>
        <el-form-item label="上传阈值 (MiB)" prop="multipartThreshold">
          <el-input-number
            v-model="form.multipartThreshold"
            class="w-full"
            :min="1"
            :precision="0"
            :step="1"
          />
        </el-form-item>
        <el-form-item label="秒传开关" prop="instantUploadEnabled">
          <el-switch v-model="form.instantUploadEnabled" />
        </el-form-item>
        <el-form-item label="MIME 白名单" prop="allowedTypes">
          <el-select
            v-model="form.allowedTypes"
            class="w-full"
            multiple
            filterable
            allow-create
            default-first-option
            placeholder="选择或输入 MIME 类型"
          >
            <el-option
              v-for="item in MIME_OPTIONS"
              :key="item"
              :label="item"
              :value="item"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="备注" prop="remark">
          <el-input
            v-model="form.remark"
            type="textarea"
            :rows="2"
            maxlength="255"
            show-word-limit
            placeholder="可选"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitLoading" @click="submit">
          保存
        </el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="secretVisible"
      title="应用密钥（仅本次显示）"
      width="560px"
      :close-on-click-modal="false"
      @closed="secret = null"
    >
      <el-alert
        title="关闭后不可再查看，请立即复制并妥善保存"
        type="warning"
        :closable="false"
        show-icon
        class="mb-3"
      />
      <el-descriptions v-if="secret" :column="1" border>
        <el-descriptions-item label="AppKey">
          <span class="mono">{{ secret.appKey }}</span>
          <el-button link type="primary" @click="copy(secret.appKey)">
            复制
          </el-button>
        </el-descriptions-item>
        <el-descriptions-item label="AppSecret">
          <span class="mono">{{ secret.appSecret }}</span>
          <el-button link type="primary" @click="copy(secret.appSecret)">
            复制
          </el-button>
        </el-descriptions-item>
      </el-descriptions>
      <template #footer>
        <el-button type="primary" @click="secretVisible = false">
          我已复制，关闭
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

.app-key {
  display: inline-flex;
  gap: 6px;
  align-items: center;
}
</style>
