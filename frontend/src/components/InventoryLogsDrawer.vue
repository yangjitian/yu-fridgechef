<script setup lang="ts">
import { ref, watch } from 'vue'
import { pageInventoryLogs } from '@/api/inventory'
import { useFamilyStore } from '@/stores/family'
import type { InventoryLogVO, LogChangeType } from '@/types/domain'
import { LOG_CHANGE_LABELS } from '@/utils/category'
import { formatDateTime } from '@/utils/date'

const props = defineProps<{
  modelValue: boolean
}>()

const emit = defineEmits<{
  'update:modelValue': [val: boolean]
}>()

const familyStore = useFamilyStore()

const filterType = ref<LogChangeType | ''>('')
const loading = ref(false)
const logs = ref<InventoryLogVO[]>([])
const currentPage = ref(1)
const total = ref(0)

const FILTER_OPTIONS: Array<{ value: LogChangeType | ''; label: string }> = [
  { value: '', label: '全部' },
  { value: 'INBOUND', label: '入库' },
  { value: 'COOKING_DEDUCT', label: '做菜扣减' },
  { value: 'MANUAL_CONSUME', label: '吃掉' },
  { value: 'DISCARD', label: '扔掉' },
  { value: 'ADJUST', label: '调整' },
]

async function fetchLogs(page = 1) {
  const spaceId = familyStore.spaceId
  if (!spaceId) return
  loading.value = true
  try {
    const res = await pageInventoryLogs(spaceId, {
      changeType: filterType.value,
      current: page,
      size: 20,
    })
    logs.value = res.records
    currentPage.value = res.current
    total.value = res.total
  } finally {
    loading.value = false
  }
}

watch(
  () => props.modelValue,
  (open) => {
    if (open) {
      void fetchLogs(1)
    }
  },
)

function changeFilter(val: LogChangeType | '') {
  filterType.value = val
  void fetchLogs(1)
}

function badgeClass(type: LogChangeType): string {
  if (type === 'DISCARD') return 'badge-expired'
  if (type === 'INBOUND') return 'badge-fresh'
  return 'badge-ice'
}

function formatDelta(log: InventoryLogVO): string {
  const n = Number(log.quantityDelta) || 0
  const clean = Math.round(n * 1000) / 1000
  const prefix = clean > 0 ? '+' : ''
  return `${prefix}${clean} ${log.unit}`
}
</script>

<template>
  <ElDrawer
    :model-value="modelValue"
    size="min(480px, 100vw)"
    title="变动记录"
    @update:model-value="emit('update:modelValue', $event)"
  >
    <div class="logs-wrap">
      <div class="logs-filters">
        <button
          v-for="opt in FILTER_OPTIONS"
          :key="opt.label"
          type="button"
          class="chip"
          :class="{ active: filterType === opt.value }"
          @click="changeFilter(opt.value)"
        >
          {{ opt.label }}
        </button>
      </div>

      <div v-loading="loading" class="logs-list">
        <div v-if="!loading && logs.length === 0" class="empty-state">
          <div class="h-16">暂无库存变动记录</div>
        </div>

        <div v-for="item in logs" :key="item.id" class="card card-pad log-card">
          <div>
            <div class="log-head">
              <span class="badge" :class="badgeClass(item.changeType)">
                {{ LOG_CHANGE_LABELS[item.changeType] ?? item.changeType }}
              </span>
              <strong>{{ item.ingredientName }}</strong>
            </div>
            <div class="t-12 num log-meta">
              {{ formatDateTime(item.createdAt) }}
              <template v-if="item.remark"> · {{ item.remark }}</template>
            </div>
          </div>
          <strong class="num log-delta">{{ formatDelta(item) }}</strong>
        </div>
      </div>

      <div v-if="total > 20" class="logs-pager">
        <ElPagination
          layout="prev, pager, next"
          :total="total"
          :page-size="20"
          :current-page="currentPage"
          @current-change="fetchLogs"
        />
      </div>
    </div>
  </ElDrawer>
</template>

<style scoped>
.logs-wrap {
  padding: 16px;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.logs-filters {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.logs-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
  min-height: 180px;
}

.log-card {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.log-head {
  display: flex;
  align-items: center;
  gap: 8px;
}

.log-meta {
  margin-top: 4px;
}

.log-delta {
  white-space: nowrap;
}

.logs-pager {
  display: flex;
  justify-content: center;
  padding-top: 6px;
}
</style>
