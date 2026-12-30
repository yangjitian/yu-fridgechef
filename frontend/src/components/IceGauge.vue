<script setup lang="ts">
import { computed } from 'vue'

const props = withDefaults(
  defineProps<{
    quantity: number
    initialQuantity: number
    unit: string
    compact?: boolean
  }>(),
  {
    compact: false,
  },
)

function formatQty(val: number): string {
  const num = Number(val)
  if (!Number.isFinite(num)) return '0'
  return String(Math.round(num * 1000) / 1000)
}

const safeQty = computed(() => Math.max(0, Number(props.quantity) || 0))
const safeInit = computed(() => Math.max(0.01, Number(props.initialQuantity) || safeQty.value || 1))
const ratio = computed(() => Math.max(0, Math.min(1, safeQty.value / safeInit.value)))
const filledCells = computed(() =>
  safeQty.value > 0 ? Math.max(1, Math.min(10, Math.ceil(ratio.value * 10))) : 0,
)
const pct = computed(() => Math.round(ratio.value * 100))
const qtyText = computed(() => formatQty(safeQty.value))
const initText = computed(() => formatQty(safeInit.value))
const ariaText = computed(
  () => `剩余 ${qtyText.value} ${props.unit}，共 ${initText.value} ${props.unit}`,
)
</script>

<template>
  <div
    v-if="compact"
    class="ice-gauge-compact"
    role="meter"
    :aria-valuenow="safeQty"
    aria-valuemin="0"
    :aria-valuemax="safeInit"
    :aria-label="ariaText"
  >
    <span class="ice-cells" aria-hidden="true">
      <span
        v-for="idx in 10"
        :key="idx"
        class="ice-cell"
        :class="{ on: idx <= filledCells }"
      />
    </span>
    <span class="t-12 num">{{ qtyText }}/{{ initText }} {{ unit }}</span>
  </div>
  <div
    v-else
    class="ice-gauge"
    role="meter"
    :aria-valuenow="safeQty"
    aria-valuemin="0"
    :aria-valuemax="safeInit"
    :aria-label="ariaText"
  >
    <div class="ice-gauge-head">
      <span class="ice-gauge-qty num">{{ qtyText }}</span>
      <span class="t-13 num">/ {{ initText }} {{ unit }}</span>
    </div>
    <div class="ice-gauge-bar">
      <span class="ice-cells" aria-hidden="true">
        <span
          v-for="idx in 10"
          :key="idx"
          class="ice-cell"
          :class="{ on: idx <= filledCells }"
        />
      </span>
      <span class="t-12 num">
        {{ pct }}%<template v-if="pct <= 20 && safeQty > 0"> 快用完</template>
      </span>
    </div>
  </div>
</template>

<style scoped>
.ice-gauge-compact {
  display: flex;
  align-items: center;
  gap: 8px;
}

.ice-gauge {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.ice-gauge-head {
  display: flex;
  align-items: baseline;
  gap: 4px;
}

.ice-gauge-qty {
  font-size: 20px;
  font-weight: 600;
  color: var(--text-1);
}

.ice-gauge-bar {
  display: flex;
  align-items: center;
  gap: 8px;
}
</style>
