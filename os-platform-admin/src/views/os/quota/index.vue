<script setup lang="ts">
import { computed, onMounted, ref } from "vue";
import { useRenderIcon } from "@/components/ReIcon/src/hooks";
import { getQuotaOverview, type QuotaOverviewItem } from "@/api/quota";
import { formatBytes, formatDateTime, formatNumber } from "@/utils/format";

defineOptions({
  name: "Quota"
});

const headerCellStyle = {
  background: "var(--el-fill-color-light)",
  color: "var(--el-text-color-primary)"
};

const loading = ref(false);
const list = ref<QuotaOverviewItem[]>([]);
const pageNo = ref(1);
const pageSize = ref(20);

const pagedList = computed(() => {
  const start = (pageNo.value - 1) * pageSize.value;
  return list.value.slice(start, start + pageSize.value);
});

function usagePercent(used?: string, quota?: string): number {
  const quotaValue = Number(quota || 0);
  if (quotaValue <= 0) {
    return 0;
  }
  const usedValue = Number(used || 0);
  return Math.round((usedValue / quotaValue) * 1000) / 10;
}

function percentText(used?: string, quota?: string): string {
  if (Number(quota || 0) <= 0) {
    return "-";
  }
  return `${usagePercent(used, quota)}%`;
}

function progressColor(percent: number): string {
  if (percent >= 95) {
    return "var(--el-color-danger)";
  }
  if (percent >= 80) {
    return "var(--el-color-warning)";
  }
  return "var(--el-color-primary)";
}

function progressValue(percent: number): number {
  return Math.min(Math.max(percent, 0), 100);
}

function percentClass(percent: number): string {
  if (percent >= 95) {
    return "percent-danger";
  }
  if (percent >= 80) {
    return "percent-warning";
  }
  return "";
}

async function load() {
  loading.value = true;
  try {
    list.value = await getQuotaOverview();
    pageNo.value = 1;
  } catch {
    // 错误提示由请求层统一处理
  } finally {
    loading.value = false;
  }
}

onMounted(load);
</script>

<template>
  <div class="p-4">
    <el-card shadow="never">
      <template #header>
        <div class="flex-bc">
          <div class="flex items-center">
            <span class="text-text_color_regular text-sm">
              共 {{ list.length }} 个应用
            </span>
          </div>
          <el-button
            :icon="useRenderIcon('ri/refresh-line')"
            :loading="loading"
            @click="load"
          >
            刷新
          </el-button>
        </div>
      </template>

      <el-table
        v-loading="loading"
        :data="pagedList"
        row-key="appId"
        :header-cell-style="headerCellStyle"
      >
        <el-table-column label="应用" min-width="140">
          <template #default="{ row }">
            <span class="cell-strong">
              {{ row.appName || row.appId }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="已用容量 / 配额" min-width="240">
          <template #default="{ row }">
            <div class="progress-label">
              <span>
                {{ formatBytes(row.usedBytes) }} /
                {{ formatBytes(row.quotaBytes) }}
              </span>
              <span
                :class="
                  percentClass(usagePercent(row.usedBytes, row.quotaBytes))
                "
              >
                {{ percentText(row.usedBytes, row.quotaBytes) }}
              </span>
            </div>
            <el-progress
              :percentage="
                progressValue(usagePercent(row.usedBytes, row.quotaBytes))
              "
              :color="
                progressColor(usagePercent(row.usedBytes, row.quotaBytes))
              "
              :stroke-width="8"
              :show-text="false"
            />
          </template>
        </el-table-column>
        <el-table-column label="已用文件数 / 配额" min-width="230">
          <template #default="{ row }">
            <div class="progress-label">
              <span>
                {{ formatNumber(row.usedFiles) }} /
                {{ formatNumber(row.quotaFiles) }}
              </span>
              <span
                :class="
                  percentClass(usagePercent(row.usedFiles, row.quotaFiles))
                "
              >
                {{ percentText(row.usedFiles, row.quotaFiles) }}
              </span>
            </div>
            <el-progress
              :percentage="
                progressValue(usagePercent(row.usedFiles, row.quotaFiles))
              "
              :color="
                progressColor(usagePercent(row.usedFiles, row.quotaFiles))
              "
              :stroke-width="8"
              :show-text="false"
            />
          </template>
        </el-table-column>
        <el-table-column label="预占容量" min-width="120">
          <template #default="{ row }">
            {{ formatBytes(row.reservedBytes) }}
          </template>
        </el-table-column>
        <el-table-column label="预占文件数" min-width="110">
          <template #default="{ row }">
            {{ formatNumber(row.reservedFiles) }}
          </template>
        </el-table-column>
        <el-table-column label="最近校准时间" min-width="170">
          <template #default="{ row }">
            {{ row.calibratedAt ? formatDateTime(row.calibratedAt) : "未校准" }}
          </template>
        </el-table-column>
        <template #empty>
          <el-empty>
            <template #description>
              <p>暂无应用配额数据</p>
              <p class="text-text_color_regular text-sm">
                创建应用后会自动初始化配额行，此处随即可见。
              </p>
            </template>
          </el-empty>
        </template>
      </el-table>

      <div class="flex-bc mt-3">
        <el-pagination
          v-model:current-page="pageNo"
          v-model:page-size="pageSize"
          :total="list.length"
          :page-sizes="[20, 50, 100]"
          layout="total, sizes, prev, pager, next"
          background
        />
      </div>
    </el-card>
  </div>
</template>

<style lang="scss" scoped>
.cell-strong {
  font-weight: 500;
  color: var(--el-text-color-primary);
}

.progress-label {
  display: flex;
  justify-content: space-between;
  margin-bottom: 4px;
  font-size: 13px;
  color: var(--el-text-color-regular);
}

.percent-warning {
  color: var(--el-color-warning);
}

.percent-danger {
  color: var(--el-color-danger);
}
</style>
