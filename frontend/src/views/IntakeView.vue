<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import AppIcon from '@/components/AppIcon.vue'
import AssetThumb from '@/components/AssetThumb.vue'
import { aiParseIntake, cancelAiIntake, confirmAiIntake } from '@/api/inventory'
import { useAssetsStore } from '@/stores/assets'
import { useFamilyStore } from '@/stores/family'
import type { CategoryKey, StorageZone } from '@/types/domain'
import { apiPost } from '@/utils/request'
import { addDaysDateStr, todayDateStr } from '@/utils/date'

interface DraftRow {
  localId: string
  ingredientId: number | null
  ingredientName: string
  category: CategoryKey
  storageZone: StorageZone
  quantity: number
  unit: string
  expiryDate: string
  imageUrl: string | null
}

interface SpeechRecognitionAlternativeLike {
  transcript: string
}

interface SpeechRecognitionResultLike {
  0: SpeechRecognitionAlternativeLike
  isFinal: boolean
}

interface SpeechRecognitionEventLike {
  resultIndex: number
  results: ArrayLike<SpeechRecognitionResultLike>
}

interface SpeechRecognitionInstance {
  lang: string
  continuous: boolean
  interimResults: boolean
  onresult: ((ev: SpeechRecognitionEventLike) => void) | null
  onerror: (() => void) | null
  onend: (() => void) | null
  start: () => void
  stop: () => void
}

const router = useRouter()
const familyStore = useFamilyStore()
const assetsStore = useAssetsStore()

const inputType = ref<'RECEIPT_TEXT' | 'VOICE_TEXT'>('RECEIPT_TEXT')
const rawText = ref('')
const parsing = ref(false)
const confirming = ref(false)
const parseError = ref('')
const recordId = ref<number | null>(null)
const drafts = ref<DraftRow[]>([])

const listening = ref(false)
const speechSupported = ref(false)
let recognition: SpeechRecognitionInstance | null = null

const SAMPLES = {
  RECEIPT_TEXT: '鲜鲜生鲜超市\n红富士西红柿 600g 8.50\n纯牛奶 950ml 14.90\n鸡胸肉 400g 13.80\n娃娃菜 2颗 6.00',
  VOICE_TEXT: '今天买了土鸡蛋12个、肥牛卷500g、金针菇200g，还有一瓶生抽',
}

function getSpeechCtor(): (new () => SpeechRecognitionInstance) | null {
  const win = window as unknown as {
    SpeechRecognition?: new () => SpeechRecognitionInstance
    webkitSpeechRecognition?: new () => SpeechRecognitionInstance
  }
  return win.SpeechRecognition || win.webkitSpeechRecognition || null
}

onMounted(() => {
  void assetsStore.ensureLoaded()
  speechSupported.value = getSpeechCtor() !== null
})

onBeforeUnmount(() => {
  stopSpeech()
})

function stopSpeech() {
  if (recognition) {
    try {
      recognition.stop()
    } catch {
      // 忽略停止识别时的状态异常
    }
    recognition = null
  }
  listening.value = false
}

function toggleMic() {
  if (listening.value) {
    stopSpeech()
    return
  }
  const Ctor = getSpeechCtor()
  if (!Ctor) return

  try {
    const rec = new Ctor()
    rec.lang = 'zh-CN'
    rec.continuous = false
    rec.interimResults = false
    rec.onresult = (ev: SpeechRecognitionEventLike) => {
      const chunks: string[] = []
      for (let i = ev.resultIndex; i < ev.results.length; i += 1) {
        const res = ev.results[i]
        if (res && res[0]?.transcript) {
          chunks.push(res[0].transcript)
        }
      }
      const spoken = chunks.join('').trim()
      if (spoken) {
        rawText.value = rawText.value.trim() ? `${rawText.value.trim()}，${spoken}` : spoken
      }
    }
    rec.onerror = () => {
      listening.value = false
      ElMessage.warning('未能识别语音，可直接输入文字')
    }
    rec.onend = () => {
      listening.value = false
      recognition = null
    }
    recognition = rec
    listening.value = true
    rec.start()
  } catch {
    listening.value = false
  }
}

function applySample(type: 'RECEIPT_TEXT' | 'VOICE_TEXT') {
  inputType.value = type
  rawText.value = SAMPLES[type]
  parseError.value = ''
}

function newLocalId(): string {
  return `dr_${Date.now()}_${Math.random().toString(36).slice(2, 7)}`
}

async function runParse() {
  const spaceId = familyStore.spaceId
  if (!spaceId) return
  const text = rawText.value.trim()
  if (!text) {
    ElMessage.warning('请先粘贴小票文字或输入购买的食材')
    return
  }

  parseError.value = ''
  parsing.value = true
  try {
    const res = await aiParseIntake(spaceId, inputType.value, text)
    recordId.value = res.recordId
    drafts.value = res.items.map((item) => ({
      localId: newLocalId(),
      ingredientId: item.ingredientId,
      ingredientName: item.ingredientName,
      category: item.category || 'OTHER',
      storageZone: item.storageZone || 'FRIDGE',
      quantity: Number(item.quantity) > 0 ? Number(item.quantity) : 1,
      unit: item.unit || '份',
      expiryDate: item.expiryDate || addDaysDateStr(7),
      imageUrl: item.imageUrl,
    }))
    ElMessage.success(`已整理出 ${drafts.value.length} 样食材，请核对后入库`)
  } catch (err) {
    parseError.value =
      err instanceof Error ? `${err.message}，可手动添加行继续入库` : '智能解析暂不可用，可手动添加行入库'
  } finally {
    parsing.value = false
  }
}

function addEmptyRow() {
  drafts.value = [
    ...drafts.value,
    {
      localId: newLocalId(),
      ingredientId: null,
      ingredientName: '',
      category: 'OTHER',
      storageZone: 'FRIDGE',
      quantity: 1,
      unit: '份',
      expiryDate: addDaysDateStr(7),
      imageUrl: null,
    },
  ]
}

function handleRowDictSelect(row: DraftRow, dictId?: number) {
  if (!dictId) {
    row.ingredientId = null
    return
  }
  const dict = familyStore.findIngredientById(dictId)
  if (!dict) return
  row.ingredientId = dict.id
  row.ingredientName = dict.standardName
  row.category = dict.category
  row.storageZone = dict.defaultZone
  row.unit = dict.defaultUnit
  row.expiryDate = addDaysDateStr(dict.defaultShelfLifeDays || 7)
  row.imageUrl = dict.imageUrl ?? assetsStore.matchIngredientAsset(dict.standardName, dict.aliases)?.imageUrl ?? null
}

function handleRowNameInput(row: DraftRow) {
  const dict = familyStore.findIngredientById(row.ingredientId)
  if (dict && dict.standardName !== row.ingredientName.trim()) {
    row.ingredientId = null
  }
  row.imageUrl = null
}

function removeRow(localId: string) {
  drafts.value = drafts.value.filter((item) => item.localId !== localId)
}

async function handleDiscardDrafts() {
  const spaceId = familyStore.spaceId
  if (spaceId && recordId.value) {
    await cancelAiIntake(spaceId, recordId.value).catch(() => undefined)
  }
  recordId.value = null
  drafts.value = []
}

async function handleConfirmInbound() {
  const spaceId = familyStore.spaceId
  if (!spaceId || drafts.value.length === 0) return

  for (const row of drafts.value) {
    if (!row.ingredientName.trim()) {
      ElMessage.warning('请填写所有行的食材名称')
      return
    }
    if (!(Number(row.quantity) > 0)) {
      ElMessage.warning(`「${row.ingredientName}」的数量必须大于 0`)
      return
    }
    if (!row.unit.trim() || !row.expiryDate) {
      ElMessage.warning(`请补充「${row.ingredientName}」的单位与到期日`)
      return
    }
  }

  const today = todayDateStr()
  const payloadItems = drafts.value.map((row) => ({
    ingredientId: row.ingredientId ?? undefined,
    ingredientName: row.ingredientName.trim(),
    category: row.category || 'OTHER',
    storageZone: row.storageZone,
    quantity: Number(row.quantity),
    unit: row.unit.trim(),
    purchaseDate: today,
    expiryDate: row.expiryDate,
  }))

  confirming.value = true
  try {
    if (recordId.value !== null) {
      await confirmAiIntake(spaceId, recordId.value, payloadItems)
    } else {
      await apiPost(`/v1/spaces/${spaceId}/inventory/batch`, {
        sourceType: 'MANUAL',
        items: payloadItems,
      })
    }
    ElMessage.success(`已将 ${payloadItems.length} 样食材放进冰箱`)
    recordId.value = null
    drafts.value = []
    rawText.value = ''
    await router.push('/fridge')
  } finally {
    confirming.value = false
  }
}
</script>

<template>
  <div class="intake-page">
    <!-- 输入卡片 -->
    <section class="card card-pad intake-card">
      <div class="intake-top">
        <div class="seg" role="tablist" aria-label="输入方式">
          <button
            type="button"
            role="tab"
            :aria-selected="inputType === 'RECEIPT_TEXT'"
            class="seg-btn"
            :class="{ active: inputType === 'RECEIPT_TEXT' }"
            @click="inputType = 'RECEIPT_TEXT'; stopSpeech()"
          >
            贴小票文字
          </button>
          <button
            type="button"
            role="tab"
            :aria-selected="inputType === 'VOICE_TEXT'"
            class="seg-btn"
            :class="{ active: inputType === 'VOICE_TEXT' }"
            @click="inputType = 'VOICE_TEXT'"
          >
            说一句话
          </button>
        </div>

        <button
          v-if="inputType === 'VOICE_TEXT' && speechSupported"
          type="button"
          class="btn btn-ice btn-sm"
          @click="toggleMic"
        >
          <AppIcon name="mic" :size="15" />
          {{ listening ? '说完了，停止录音' : '开始说话' }}
        </button>
      </div>

      <p v-if="inputType === 'VOICE_TEXT' && !speechSupported" class="t-12">
        当前浏览器不支持语音录入，可以直接输入买菜口述文字。
      </p>

      <label class="visually-hidden" for="intake-raw-input">小票或买菜文字</label>
      <textarea
        id="intake-raw-input"
        v-model="rawText"
        class="textarea"
        maxlength="4000"
        placeholder="粘贴超市小票文字，或输入买回来的食材和数量，例如：西红柿 600g，纯牛奶 950ml，鸡胸肉 400g"
      />

      <div class="intake-bottom">
        <div class="sample-row">
          <span class="t-12">快捷示例：</span>
          <button type="button" class="chip" @click="applySample('RECEIPT_TEXT')">超市小票</button>
          <button type="button" class="chip" @click="applySample('VOICE_TEXT')">菜市场口述</button>
          <button type="button" class="btn btn-ghost btn-sm" @click="addEmptyRow">
            <AppIcon name="plus" :size="14" /> 手动加一行
          </button>
        </div>

        <button type="button" class="btn btn-primary" :disabled="parsing" @click="runParse">
          {{ parsing ? '识别中...' : '识别食材' }}
        </button>
      </div>

      <p v-if="parseError" class="field-err" role="alert">{{ parseError }}</p>
    </section>

    <!-- 可编辑草稿区域 -->
    <section v-if="drafts.length > 0" class="card card-pad draft-card">
      <div class="draft-head">
        <div>
          <h2 class="h-16">核对入库清单</h2>
          <span class="t-12">修改食材名会自动匹配配图，可微调数量、存放温区和到期日期</span>
        </div>
        <button type="button" class="btn btn-outline btn-sm" @click="addEmptyRow">
          <AppIcon name="plus" :size="14" /> 手动加一行
        </button>
      </div>

      <!-- 桌面表格 -->
      <div class="desktop-draft-table">
        <table class="tbl">
          <thead>
            <tr>
              <th>食材</th>
              <th>快速关联食材库</th>
              <th>数量</th>
              <th>单位</th>
              <th>温区</th>
              <th>到期日</th>
              <th aria-label="操作" />
            </tr>
          </thead>
          <tbody>
            <tr v-for="row in drafts" :key="row.localId">
              <td>
                <div class="name-cell">
                  <AssetThumb
                    kind="ingredient"
                    :url="row.imageUrl"
                    :name="row.ingredientName"
                    :category="row.category"
                    size="32"
                  />
                  <input
                    v-model="row.ingredientName"
                    class="input input-sm"
                    type="text"
                    maxlength="80"
                    placeholder="食材名"
                    @input="handleRowNameInput(row)"
                  />
                </div>
              </td>
              <td>
                <ElSelect
                  :model-value="row.ingredientId ?? undefined"
                  filterable
                  clearable
                  size="small"
                  placeholder="可选匹配标准库"
                  style="width: 124px"
                  @update:model-value="handleRowDictSelect(row, $event)"
                >
                  <ElOption
                    v-for="dict in familyStore.ingredients"
                    :key="dict.id"
                    :label="dict.standardName"
                    :value="dict.id"
                  />
                </ElSelect>
              </td>
              <td class="num-col">
                <input
                  v-model.number="row.quantity"
                  class="input input-sm num"
                  type="number"
                  step="any"
                  min="0.001"
                />
              </td>
              <td class="unit-col">
                <input v-model="row.unit" class="input input-sm" type="text" maxlength="20" />
              </td>
              <td class="zone-col">
                <select v-model="row.storageZone" class="select select-sm">
                  <option value="FRIDGE">冷藏</option>
                  <option value="FREEZER">冷冻</option>
                  <option value="PANTRY">常温</option>
                </select>
              </td>
              <td class="date-col">
                <input v-model="row.expiryDate" class="input input-sm num" type="date" />
              </td>
              <td>
                <button
                  type="button"
                  class="btn btn-ghost btn-icon"
                  aria-label="删除行"
                  @click="removeRow(row.localId)"
                >
                  <AppIcon name="trash" :size="15" />
                </button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>

      <!-- 移动端堆叠卡片 -->
      <div class="mobile-draft-list">
        <div v-for="row in drafts" :key="row.localId" class="m-draft-item">
          <div class="m-draft-top">
            <AssetThumb
              kind="ingredient"
              :url="row.imageUrl"
              :name="row.ingredientName"
              :category="row.category"
              size="32"
            />
            <input
              v-model="row.ingredientName"
              class="input input-sm"
              type="text"
              placeholder="食材名"
              @input="handleRowNameInput(row)"
            />
            <button
              type="button"
              class="btn btn-ghost btn-icon"
              aria-label="删除行"
              @click="removeRow(row.localId)"
            >
              <AppIcon name="trash" :size="15" />
            </button>
          </div>

          <ElSelect
            :model-value="row.ingredientId ?? undefined"
            filterable
            clearable
            size="small"
            placeholder="可选匹配标准食材"
            style="width: 100%"
            @update:model-value="handleRowDictSelect(row, $event)"
          >
            <ElOption
              v-for="dict in familyStore.ingredients"
              :key="dict.id"
              :label="dict.standardName"
              :value="dict.id"
            />
          </ElSelect>

          <div class="m-draft-grid">
            <input
              v-model.number="row.quantity"
              class="input input-sm num"
              type="number"
              step="any"
              min="0.001"
              placeholder="数量"
            />
            <input v-model="row.unit" class="input input-sm" type="text" placeholder="单位" />
            <select v-model="row.storageZone" class="select select-sm">
              <option value="FRIDGE">冷藏</option>
              <option value="FREEZER">冷冻</option>
              <option value="PANTRY">常温</option>
            </select>
          </div>

          <input v-model="row.expiryDate" class="input input-sm num" type="date" />
        </div>
      </div>

      <div class="draft-ft">
        <button type="button" class="btn btn-outline" @click="handleDiscardDrafts">放弃</button>
        <button
          type="button"
          class="btn btn-primary"
          :disabled="confirming"
          @click="handleConfirmInbound"
        >
          {{ confirming ? '入库中...' : `放进冰箱（${drafts.length} 样）` }}
        </button>
      </div>
    </section>
  </div>
</template>

<style scoped>
.intake-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.intake-card,
.draft-card {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.intake-top,
.intake-bottom,
.draft-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 10px;
}

.sample-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}

.desktop-draft-table {
  overflow-x: auto;
}

.desktop-draft-table :deep(.tbl th),
.desktop-draft-table :deep(.tbl td) {
  padding: 10px 8px;
}

.name-cell {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 128px;
}

.num-col {
  width: 80px;
}

.unit-col {
  width: 64px;
}

.zone-col {
  width: 84px;
}

.date-col {
  width: 128px;
}

.mobile-draft-list {
  display: none;
}

.draft-ft {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
  padding-top: 10px;
  border-top: 1px solid var(--border-subtle);
}

@media (max-width: 767px) {
  .desktop-draft-table {
    display: none;
  }

  .mobile-draft-list {
    display: flex;
    flex-direction: column;
    gap: 10px;
  }

  .m-draft-item {
    padding: 12px;
    border-radius: var(--radius-m);
    background: var(--bg-canvas);
    border: 1px solid var(--border-subtle);
    display: flex;
    flex-direction: column;
    gap: 8px;
  }

  .m-draft-top {
    display: flex;
    align-items: center;
    gap: 8px;
  }

  .m-draft-grid {
    display: grid;
    grid-template-columns: 1fr 72px 92px;
    gap: 8px;
  }
}
</style>
