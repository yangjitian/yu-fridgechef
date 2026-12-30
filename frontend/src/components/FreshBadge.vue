<script setup lang="ts">
import { computed } from 'vue'
import AppIcon from '@/components/AppIcon.vue'
import type { ExpiryStatus } from '@/types/domain'
import type { IconName } from '@/utils/category'
import { formatDaysRemaining } from '@/utils/date'

const props = defineProps<{
  status: ExpiryStatus
  daysRemaining: number
}>()

const META_MAP: Record<ExpiryStatus, { cls: string; icon: IconName; label: string }> = {
  EXPIRED: { cls: 'badge-expired', icon: 'xcircle', label: '已过期' },
  URGENT: { cls: 'badge-urgent', icon: 'alert', label: '临期' },
  NOTICE: { cls: 'badge-notice', icon: 'clock', label: '注意' },
  FRESH: { cls: 'badge-fresh', icon: 'checkCircle', label: '新鲜' },
}

const meta = computed(() => META_MAP[props.status] ?? META_MAP.FRESH)
const dayText = computed(() => formatDaysRemaining(props.daysRemaining))
</script>

<template>
  <span class="badge" :class="meta.cls">
    <AppIcon :name="meta.icon" :size="12" />
    <span>{{ meta.label }}</span>
    <span class="num">{{ dayText }}</span>
  </span>
</template>
