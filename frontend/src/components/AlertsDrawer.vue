<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import AppIcon from '@/components/AppIcon.vue'
import AssetThumb from '@/components/AssetThumb.vue'
import FreshBadge from '@/components/FreshBadge.vue'
import { markAllAlertsRead, markAlertRead, pageExpiryAlerts } from '@/api/inventory'
import { useBasketStore } from '@/stores/basket'
import { useFamilyStore } from '@/stores/family'
import type { ExpiryAlertVO, ExpiryStatus } from '@/types/domain'

const props = defineProps<{
  modelValue: boolean
}>()

const emit = defineEmits<{
  'update:modelValue': [val: boolean]
  updated: [unreadCount: number]
}>()

const router = useRouter()
const familyStore = useFamilyStore()
const basketStore = useBasketStore()

const loading = ref(false)
const alerts = ref<ExpiryAlertVO[]>([])

const unreadCount = computed(() => alerts.value.filter((a) => !a.isRead).length)

async function loadAlerts() {
  const spaceId = familyStore.spaceId
  if (!spaceId) {
    alerts.value = []
    emit('updated', 0)
    return
  }
  loading.value = true
  try {
    const res = await pageExpiryAlerts(spaceId, { current: 1, size: 50 })
    alerts.value = res.records
    emit('updated', res.records.filter((a) => !a.isRead).length)
  } finally {
    loading.value = false
  }
}

watch(
  () => props.modelValue,
  (open) => {
    if (open) {
      void loadAlerts()
    }
  },
)

function toExpiryStatus(level: ExpiryAlertVO['alertLevel']): ExpiryStatus {
  return level
}

async function handleMarkRead(alert: ExpiryAlertVO) {
  const spaceId = familyStore.spaceId
  if (!spaceId || alert.isRead) return
  const updated = await markAlertRead(spaceId, alert.id)
  alerts.value = alerts.value.map((item) => (item.id === alert.id ? updated : item))
  emit('updated', unreadCount.value)
}

async function handleMarkAllRead() {
  const spaceId = familyStore.spaceId
  if (!spaceId || unreadCount.value === 0) return
  await markAllAlertsRead(spaceId)
  alerts.value = alerts.value.map((item) => ({ ...item, isRead: true }))
  emit('updated', 0)
  ElMessage.success('已全部标记为已读')
}

function handleUseInPlan(alert: ExpiryAlertVO) {
  basketStore.add(alert.ingredientName)
  emit('update:modelValue', false)
  void router.push('/plan')
}
</script>

<template>
  <ElDrawer
    :model-value="modelValue"
    size="min(460px, 100vw)"
    title="临期提醒"
    @update:model-value="emit('update:modelValue', $event)"
  >
    <template #header>
      <div class="alerts-hd">
        <span class="h-16">临期提醒（<span class="num">{{ alerts.length }}</span>）</span>
        <button
          v-if="unreadCount > 0"
          type="button"
          class="btn btn-outline btn-sm"
          @click="handleMarkAllRead"
        >
          全部已读
        </button>
      </div>
    </template>

    <div class="alerts-body" v-loading="loading">
      <div v-if="!loading && alerts.length === 0" class="empty-state">
        <div class="h-16">暂无临期或过期提醒</div>
        <p class="t-13">冰箱食材状态良好，每天定时扫描有异常时会在此提示。</p>
      </div>

      <div
        v-for="alert in alerts"
        :key="alert.id"
        class="card card-pad alert-card"
        :class="{ 'is-read': alert.isRead }"
      >
        <div class="alert-row">
          <div class="alert-info">
            <AssetThumb kind="ingredient" :name="alert.ingredientName" size="40" />
            <div class="alert-text">
              <div class="h-16">{{ alert.ingredientName }}</div>
              <div class="t-12">
                {{ alert.alertDate }} · {{ alert.isRead ? '已读' : '未读' }}
              </div>
            </div>
          </div>
          <FreshBadge
            :status="toExpiryStatus(alert.alertLevel)"
            :days-remaining="alert.daysRemaining"
          />
        </div>

        <div class="alert-actions">
          <button
            v-if="!alert.isRead"
            type="button"
            class="btn btn-ghost btn-sm"
            @click="handleMarkRead(alert)"
          >
            标为已读
          </button>
          <button
            v-if="alert.alertLevel !== 'EXPIRED'"
            type="button"
            class="btn btn-primary btn-sm"
            @click="handleUseInPlan(alert)"
          >
            <AppIcon name="chef" :size="14" /> 加入做饭篮并配餐
          </button>
        </div>
      </div>
    </div>
  </ElDrawer>
</template>

<style scoped>
.alerts-hd {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  width: 100%;
  padding-right: 8px;
}

.alerts-body {
  padding: 16px;
  display: flex;
  flex-direction: column;
  gap: 10px;
  min-height: 200px;
}

.alert-card {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.alert-card.is-read {
  opacity: 0.72;
}

.alert-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.alert-info {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}

.alert-text {
  min-width: 0;
}

.alert-actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
}
</style>
