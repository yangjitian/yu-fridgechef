<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import AppIcon from '@/components/AppIcon.vue'
import { confirmCookMealPlan, cookFavoriteRecipe, rateCookingRecord } from '@/api/mealPlan'
import { useFamilyStore } from '@/stores/family'
import type {
  ConfirmCookResultVO,
  DirectCookResultVO,
  FifoDeductedBatchVO,
  MealPlanDishVO,
} from '@/types/domain'
import { formatShortDate } from '@/utils/date'

interface CookDoneSummary {
  aiSummary: string
  deductedBatches: FifoDeductedBatchVO[]
  recordId: number | null
}

const props = withDefaults(
  defineProps<{
    modelValue: boolean
    mode?: 'plan' | 'favorite'
    planId?: number | null
    favoriteId?: number | null
    dish: MealPlanDishVO | null
    servings: number
  }>(),
  {
    mode: 'plan',
    planId: null,
    favoriteId: null,
  },
)

const emit = defineEmits<{
  'update:modelValue': [val: boolean]
  cooked: [result: ConfirmCookResultVO | DirectCookResultVO]
  rated: [payload: { recordId: number; rating: number; notes: string | null }]
}>()

const router = useRouter()
const familyStore = useFamilyStore()

const phase = ref<'steps' | 'confirm' | 'done'>('steps')
const stepIdx = ref(0)
const timerSec = ref(180)
const timerRunning = ref(false)
let intervalId: number | null = null

const cookNotes = ref('')
const confirming = ref(false)
const cookResult = ref<CookDoneSummary | null>(null)
const rating = ref(0)
const recordNote = ref('')
const ratingSaving = ref(false)

const totalSteps = computed(() => props.dish?.steps.length ?? 0)
const currentStepText = computed(() => props.dish?.steps[stepIdx.value] ?? '按步骤准备与烹饪')

function clearTimer() {
  if (intervalId !== null) {
    window.clearInterval(intervalId)
    intervalId = null
  }
  timerRunning.value = false
}

function extractDefaultSeconds(stepText?: string): number {
  if (!stepText) return 180
  const matched = stepText.match(/(\d+)\s*分钟/)
  if (matched && matched[1]) {
    const mins = Math.min(60, Math.max(1, Number(matched[1])))
    return mins * 60
  }
  return 180
}

function resetTimerForStep() {
  clearTimer()
  timerSec.value = extractDefaultSeconds(currentStepText.value)
}

function initCookSession() {
  phase.value = 'steps'
  stepIdx.value = 0
  cookNotes.value = ''
  cookResult.value = null
  rating.value = 0
  recordNote.value = ''
  resetTimerForStep()
}

watch(
  () => [props.modelValue, props.dish?.id, props.favoriteId, props.mode] as const,
  ([open]) => {
    if (open) {
      initCookSession()
    } else {
      clearTimer()
    }
  },
)

function setQuickTimer(minutes: number) {
  clearTimer()
  timerSec.value = minutes * 60
}

function toggleTimer() {
  if (timerRunning.value) {
    clearTimer()
    return
  }
  if (timerSec.value <= 0) {
    timerSec.value = extractDefaultSeconds(currentStepText.value)
  }
  timerRunning.value = true
  intervalId = window.setInterval(() => {
    if (!timerRunning.value || phase.value !== 'steps' || !props.modelValue) {
      clearTimer()
      return
    }
    if (timerSec.value > 0) {
      timerSec.value -= 1
      if (timerSec.value === 0) {
        clearTimer()
        ElMessage.success('当前步骤计时完成')
      }
    }
  }, 1000)
}

function formatClock(sec: number): string {
  const m = Math.floor(sec / 60)
  const s = sec % 60
  return `${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`
}

function moveStep(delta: number) {
  const next = stepIdx.value + delta
  if (next < 0) return
  if (next >= totalSteps.value) {
    clearTimer()
    phase.value = 'confirm'
    return
  }
  stepIdx.value = next
  resetTimerForStep()
}

function handleKeydown(e: KeyboardEvent) {
  if (!props.modelValue || phase.value !== 'steps') return
  const tag = (e.target as HTMLElement | null)?.tagName
  if (tag === 'INPUT' || tag === 'TEXTAREA' || tag === 'SELECT') return
  if (e.key === 'ArrowLeft') {
    e.preventDefault()
    moveStep(-1)
  } else if (e.key === 'ArrowRight') {
    e.preventDefault()
    moveStep(1)
  }
}

watch(
  () => props.modelValue,
  (open) => {
    if (open) {
      window.addEventListener('keydown', handleKeydown)
    } else {
      window.removeEventListener('keydown', handleKeydown)
    }
  },
)

onBeforeUnmount(() => {
  clearTimer()
  window.removeEventListener('keydown', handleKeydown)
})

async function requestClose(done?: () => void) {
  if (phase.value === 'done') {
    clearTimer()
    if (done) done()
    else emit('update:modelValue', false)
    return
  }
  try {
    await ElMessageBox.confirm('菜还没做完，确定现在退出烹饪模式吗？', '退出烹饪模式', {
      confirmButtonText: '退出',
      cancelButtonText: '继续做菜',
      type: 'warning',
    })
    clearTimer()
    if (done) done()
    else emit('update:modelValue', false)
  } catch {
    // 取消退出
  }
}

async function handleConfirmDeduct() {
  const spaceId = familyStore.spaceId
  if (!spaceId || !props.dish) return

  confirming.value = true
  try {
    const notes = cookNotes.value.trim() || undefined
    if (props.mode === 'favorite') {
      if (!props.favoriteId) return
      const res = await cookFavoriteRecipe(spaceId, props.favoriteId, {
        servings: props.servings,
        notes,
      })
      cookResult.value = {
        aiSummary: '',
        deductedBatches: res.deductedBatches,
        recordId: res.cookingRecord.id,
      }
      phase.value = 'done'
      ElMessage.success('库存已扣减并记录本次烹饪')
      emit('cooked', res)
      return
    }

    if (!props.planId) return
    const res = await confirmCookMealPlan(spaceId, props.planId, {
      dishIds: [props.dish.id],
      notes,
      skipShoppingList: true,
    })
    cookResult.value = {
      aiSummary: res.aiSummary ?? '',
      deductedBatches: res.deductedBatches,
      recordId: res.cookingRecords[0]?.id ?? null,
    }
    phase.value = 'done'
    ElMessage.success('库存已扣减并记录本次烹饪')
    emit('cooked', res)
  } finally {
    confirming.value = false
  }
}

const primaryRecordId = computed(() => cookResult.value?.recordId ?? null)

const summaryLines = computed(() => {
  const raw = cookResult.value?.aiSummary ?? ''
  if (!raw.trim()) return []
  const lines: string[] = []
  for (const rawLine of raw.split(/\r?\n/)) {
    const trimmed = rawLine.trim()
    if (!trimmed) continue
    // 过滤 Markdown 表格分隔线
    if (/^\|?[\s:-]+(\|[\s:-]+)+\|?$/.test(trimmed)) continue
    let clean = trimmed
      .replace(/^#{1,6}\s*/, '')
      .replace(/^[-*]\s+/, '')
      .replace(/\*\*(.*?)\*\*/g, '$1')
      .replace(/`([^`]*)`/g, '$1')
    if (clean.startsWith('|') && clean.endsWith('|')) {
      clean = clean
        .slice(1, -1)
        .split('|')
        .map((cell) => cell.trim())
        .filter(Boolean)
        .join(' · ')
    }
    if (clean) lines.push(clean)
  }
  return lines
})

async function saveRatingAndNote() {
  const spaceId = familyStore.spaceId
  const recId = primaryRecordId.value
  if (!spaceId || !recId) return

  if (rating.value < 1 || rating.value > 5) {
    ElMessage.warning('请先点击星星选择 1 到 5 分')
    return
  }
  ratingSaving.value = true
  try {
    const note = recordNote.value.trim() || undefined
    await rateCookingRecord(spaceId, recId, rating.value, note)
    ElMessage.success('已保存评分与做菜心得')
    emit('rated', { recordId: recId, rating: rating.value, notes: note ?? null })
  } finally {
    ratingSaving.value = false
  }
}

function goFridgeAfterCook() {
  clearTimer()
  emit('update:modelValue', false)
  void router.push('/fridge')
}

function stayOnPlan() {
  clearTimer()
  emit('update:modelValue', false)
}
</script>

<template>
  <ElDialog
    :model-value="modelValue"
    :show-close="false"
    width="min(720px, 96vw)"
    class="cook-dialog"
    :before-close="requestClose"
    @update:model-value="(val: boolean) => { if (!val) emit('update:modelValue', false) }"
  >
    <div v-if="dish" class="cook-shell">
      <!-- 深冰蓝顶栏 -->
      <header class="cook-glacier-hd">
        <div>
          <div class="h-16 cook-hd-title">
            <template v-if="phase === 'steps'">{{ dish.dishName }}</template>
            <template v-else-if="phase === 'confirm'">确认扣减冰箱库存</template>
            <template v-else>做好了，已完成记录</template>
          </div>
          <div class="t-12 cook-hd-sub num">
            <template v-if="phase === 'steps'">
              第 {{ stepIdx + 1 }} / {{ Math.max(1, totalSteps) }} 步 · {{ servings }} 人份
            </template>
            <template v-else-if="phase === 'confirm'">
              按先到期先扣规则自动扣减
            </template>
            <template v-else>
              {{ dish.dishName }} · 库存已实时更新
            </template>
          </div>
        </div>

        <button
          v-if="phase === 'steps'"
          type="button"
          class="btn btn-sm cook-hd-btn"
          @click="requestClose()"
        >
          退出
        </button>
        <button
          v-else-if="phase === 'confirm'"
          type="button"
          class="btn btn-sm cook-hd-btn"
          @click="phase = 'steps'"
        >
          返回步骤
        </button>
        <button v-else type="button" class="btn btn-sm cook-hd-btn" @click="stayOnPlan">
          关闭
        </button>
      </header>

      <!-- 阶段 1：分步烹饪与计时器 -->
      <template v-if="phase === 'steps'">
        <div class="cook-body">
          <div class="step-progress" role="progressbar" :aria-valuenow="stepIdx + 1" :aria-valuemax="totalSteps">
            <span
              v-for="idx in Math.max(1, totalSteps)"
              :key="idx"
              class="step-seg"
              :class="{ active: idx - 1 <= stepIdx }"
            />
          </div>

          <p class="step-big-text">{{ currentStepText }}</p>

          <div class="card card-pad timer-card">
            <div>
              <div class="t-12">步骤计时</div>
              <div class="h-26 num">{{ formatClock(timerSec) }}</div>
              <div class="timer-presets">
                <button type="button" class="chip" @click="setQuickTimer(3)">3 分钟</button>
                <button type="button" class="chip" @click="setQuickTimer(5)">5 分钟</button>
                <button type="button" class="chip" @click="setQuickTimer(8)">8 分钟</button>
              </div>
            </div>

            <button type="button" class="btn btn-primary" @click="toggleTimer">
              {{ timerRunning ? '暂停计时' : '开始计时' }}
            </button>
          </div>

          <div class="t-12">支持键盘左右方向键切换步骤</div>
        </div>

        <footer class="cook-ft between">
          <button
            type="button"
            class="btn btn-outline"
            :disabled="stepIdx === 0"
            @click="moveStep(-1)"
          >
            <AppIcon name="chevLeft" :size="16" /> 上一步
          </button>
          <button type="button" class="btn btn-primary" @click="moveStep(1)">
            {{ stepIdx >= totalSteps - 1 ? '做好了' : '下一步' }}
          </button>
        </footer>
      </template>

      <!-- 阶段 2：确认扣库 -->
      <template v-else-if="phase === 'confirm'">
        <div class="cook-body">
          <div class="notice-banner">
            确认后将按先到期先扣规则自动扣减冰箱已有库存，冰箱没有的配料不扣减。
          </div>

          <div class="card confirm-list">
            <div v-for="ing in dish.ingredients" :key="ing.name" class="confirm-row">
              <strong>{{ ing.name }}</strong>
              <div class="confirm-row-right">
                <span class="t-13 num">{{ ing.quantity }} {{ ing.unit }}</span>
                <span
                  class="badge"
                  :class="
                    ing.matchStatus === 'SUFFICIENT'
                      ? 'badge-fresh'
                      : ing.matchStatus === 'PARTIAL'
                        ? 'badge-urgent'
                        : 'badge-neutral'
                  "
                >
                  {{
                    ing.matchStatus === 'SUFFICIENT'
                      ? '将自动扣减'
                      : ing.matchStatus === 'PARTIAL'
                        ? '尽量扣减余量'
                        : '冰箱没有，不扣减'
                  }}
                </span>
              </div>
            </div>
          </div>

          <div class="field">
            <label class="field-label" for="cook-notes-input">备注（选填）</label>
            <input
              id="cook-notes-input"
              v-model="cookNotes"
              class="input"
              type="text"
              maxlength="500"
              placeholder="例如：少放了一点盐"
            />
          </div>
        </div>

        <footer class="cook-ft">
          <button type="button" class="btn btn-outline" @click="phase = 'steps'">返回</button>
          <button
            type="button"
            class="btn btn-primary"
            :disabled="confirming"
            @click="handleConfirmDeduct"
          >
            {{ confirming ? '扣减中...' : '确认扣减库存' }}
          </button>
        </footer>
      </template>

      <!-- 阶段 3：完成回执与评分 -->
      <template v-else-if="cookResult">
        <div class="cook-body">
          <div v-if="summaryLines.length > 0" class="notice-banner summary-lines">
            <p v-for="(line, idx) in summaryLines" :key="idx">{{ line }}</p>
          </div>

          <div class="card card-pad receipt-card">
            <div class="h-16 num">已扣减 {{ cookResult.deductedBatches.length }} 批库存</div>
            <div v-if="cookResult.deductedBatches.length === 0" class="t-13">
              本次没有匹配到可扣减的在库批次。
            </div>
            <ul v-else class="batch-ul">
              <li
                v-for="b in cookResult.deductedBatches"
                :key="`${b.inventoryItemId}-${b.expiryDate}`"
                class="batch-li num"
              >
                <span>{{ b.ingredientName }}（到期 {{ formatShortDate(b.expiryDate) }}）</span>
                <span>
                  -{{ b.deductedQuantity }}{{ b.unit }}，剩余 {{ b.quantityAfter }}{{ b.unit }}
                </span>
              </li>
            </ul>
          </div>

          <div v-if="primaryRecordId" class="card card-pad rating-card">
            <div class="rating-row">
              <span class="field-label">给这道菜打个分</span>
              <div class="stars">
                <button
                  v-for="n in 5"
                  :key="n"
                  type="button"
                  class="star-btn"
                  :style="{ color: n <= rating ? 'var(--brand)' : 'var(--border-strong)' }"
                  :aria-label="`${n} 星`"
                  @click="rating = n"
                >
                  <AppIcon name="star" :size="22" :fill="n <= rating ? 'currentColor' : 'none'" />
                </button>
              </div>
            </div>

            <div class="rating-note-row">
              <input
                v-model="recordNote"
                class="input input-sm"
                type="text"
                maxlength="500"
                placeholder="写一句做菜心得"
              />
              <button
                type="button"
                class="btn btn-primary btn-sm"
                :disabled="ratingSaving || rating < 1"
                @click="saveRatingAndNote()"
              >
                {{ ratingSaving ? '保存中...' : '保存评分与心得' }}
              </button>
            </div>
          </div>
        </div>

        <footer class="cook-ft">
          <button type="button" class="btn btn-outline" @click="stayOnPlan">
            {{ mode === 'favorite' ? '留在记录页' : '留在推荐页' }}
          </button>
          <button type="button" class="btn btn-primary" @click="goFridgeAfterCook">
            回冰箱看最新余量
          </button>
        </footer>
      </template>
    </div>
  </ElDialog>
</template>

<style scoped>
:deep(.el-dialog__header) {
  display: none;
}

:deep(.el-dialog__body) {
  padding: 0;
}

.cook-shell {
  display: flex;
  flex-direction: column;
  overflow: hidden;
  border-radius: var(--radius-l);
}

.cook-glacier-hd {
  background: var(--glacier);
  color: var(--bg-surface);
  padding: 16px 20px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.cook-hd-title {
  color: var(--bg-surface);
}

.cook-hd-sub {
  color: rgba(255, 255, 255, 0.8);
}

.cook-hd-btn {
  background: rgba(255, 255, 255, 0.16);
  color: var(--bg-surface);
}

.cook-body {
  padding: 20px;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.step-progress {
  display: flex;
  gap: 6px;
}

.step-seg {
  flex: 1;
  height: 6px;
  border-radius: 999px;
  background: var(--ice-cell);
}

.step-seg.active {
  background: var(--ice-600);
}

.step-big-text {
  font-size: 20px;
  line-height: 1.65;
  color: var(--text-1);
  padding: 10px 0;
}

.timer-card {
  background: var(--bg-ice);
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 12px;
}

.timer-presets {
  display: flex;
  gap: 6px;
  margin-top: 8px;
}

.notice-banner {
  padding: 12px 14px;
  border-radius: var(--radius-m);
  background: var(--bg-ice);
  color: var(--text-1);
  font-size: 13px;
}

.summary-lines {
  display: flex;
  flex-direction: column;
  gap: 4px;
  line-height: 1.55;
}

.confirm-list {
  overflow: hidden;
}

.confirm-row {
  padding: 12px 16px;
  border-bottom: 1px solid var(--border-subtle);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.confirm-row:last-child {
  border-bottom: none;
}

.confirm-row-right {
  display: flex;
  align-items: center;
  gap: 8px;
}

.receipt-card,
.rating-card {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.batch-ul {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.batch-li {
  display: flex;
  justify-content: space-between;
  gap: 12px;
  font-size: 13px;
  color: var(--text-2);
}

.rating-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.stars {
  display: flex;
  gap: 4px;
}

.star-btn {
  padding: 2px;
}

.rating-note-row {
  display: flex;
  gap: 8px;
}

.cook-ft {
  padding: 12px 20px;
  border-top: 1px solid var(--border-subtle);
  background: var(--bg-surface);
  display: flex;
  justify-content: flex-end;
  gap: 10px;
}

.cook-ft.between {
  justify-content: space-between;
}

@media (max-width: 767px) {
  :global(.cook-dialog.el-dialog) {
    width: 100vw !important;
    max-width: 100vw !important;
    min-height: 100dvh;
    margin: 0 !important;
    border-radius: 0 !important;
  }
}
</style>
