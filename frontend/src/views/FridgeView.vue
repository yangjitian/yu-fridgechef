<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import AddInventoryModal from '@/components/AddInventoryModal.vue'
import AppIcon from '@/components/AppIcon.vue'
import AssetThumb from '@/components/AssetThumb.vue'
import FreshBadge from '@/components/FreshBadge.vue'
import IceGauge from '@/components/IceGauge.vue'
import InventoryLogsDrawer from '@/components/InventoryLogsDrawer.vue'
import {
  consumeInventoryItem,
  discardInventoryItem,
  pageInventory,
  updateInventoryItem,
} from '@/api/inventory'
import { useAssetsStore } from '@/stores/assets'
import { useBasketStore } from '@/stores/basket'
import { useFamilyStore } from '@/stores/family'
import type {
  DiscardReason,
  ExpiryStatus,
  InventoryItemVO,
  StorageZone,
} from '@/types/domain'
import { DISCARD_REASON_OPTIONS, zoneIconOf, zoneLabel } from '@/utils/category'
import { formatDaysRemaining, formatShortDate } from '@/utils/date'

const route = useRoute()
const router = useRouter()
const familyStore = useFamilyStore()
const assetsStore = useAssetsStore()
const basketStore = useBasketStore()

const loading = ref(false)
const items = ref<InventoryItemVO[]>([])
const statusFilter = ref<'ALL' | 'USABLE' | 'URGENT' | 'EXPIRED'>('ALL')
const zoneFilter = ref<'ALL' | StorageZone>('ALL')
const keyword = ref(typeof route.query.q === 'string' ? route.query.q : '')

const addModalOpen = ref(false)
const logsDrawerOpen = ref(false)
const pickerModalOpen = ref(false)
const pickerSearch = ref('')
const pickerDraftNames = ref<string[]>([])

const activeMoreItem = ref<InventoryItemVO | null>(null)
const mobileActionOpen = ref(false)
const desktopMoreId = ref<number | null>(null)

const consumeTarget = ref<InventoryItemVO | null>(null)
const consumeQty = ref(1)
const consumeSubmitting = ref(false)

const discardTarget = ref<InventoryItemVO | null>(null)
const discardSubmitting = ref(false)

const editTarget = ref<InventoryItemVO | null>(null)
const editSubmitting = ref(false)
const editForm = reactive({
  quantity: 1,
  unit: 'g',
  storageZone: 'FRIDGE' as StorageZone,
  expiryDate: '',
})

async function loadInventory() {
  const spaceId = familyStore.spaceId
  if (!spaceId) return
  loading.value = true
  try {
    const res = await pageInventory(spaceId, {
      status: 'IN_STOCK',
      current: 1,
      size: 100,
    })
    items.value = res.records
    const usableNames = new Set(
      res.records
        .filter((item) => item.expiryStatus !== 'EXPIRED' && item.quantity > 0)
        .map((item) => item.ingredientName),
    )
    basketStore.pruneAgainstUsable(usableNames)
  } finally {
    loading.value = false
  }
}

watch(
  () => route.query.q,
  (q) => {
    if (typeof q === 'string') {
      keyword.value = q
    }
  },
)

onMounted(() => {
  void assetsStore.ensureLoaded()
  void loadInventory()
})

const urgentDaysLabel = computed(() => familyStore.currentSpace?.urgentDays ?? 3)
const noticeDaysLabel = computed(() => familyStore.currentSpace?.noticeDays ?? 7)

// 统计与"先吃这些"横幅（仅未过期临期/注意项）
const usableNameCount = computed(() => {
  return new Set(
    items.value.filter((item) => item.expiryStatus !== 'EXPIRED').map((item) => item.ingredientName),
  ).size
})

const expiringBanners = computed(() => {
  const map = new Map<string, InventoryItemVO>()
  const sorted = [...items.value]
    .filter((item) => item.expiryStatus === 'URGENT' || item.expiryStatus === 'NOTICE')
    .sort((a, b) => a.expiryDate.localeCompare(b.expiryDate))
  for (const item of sorted) {
    if (!map.has(item.ingredientName)) {
      map.set(item.ingredientName, item)
    }
  }
  return Array.from(map.values())
})

const urgentNameCount = computed(() => {
  return new Set(
    items.value.filter((item) => item.expiryStatus === 'URGENT').map((item) => item.ingredientName),
  ).size
})

const expiredNameCount = computed(() => {
  return new Set(
    items.value.filter((item) => item.expiryStatus === 'EXPIRED').map((item) => item.ingredientName),
  ).size
})

// 同食材多批次序号映射
const batchSeqMap = computed(() => {
  const counts = new Map<string, number>()
  const seq = new Map<number, number>()
  const ordered = [...items.value].sort(
    (a, b) => a.expiryDate.localeCompare(b.expiryDate) || a.id - b.id,
  )
  for (const item of ordered) {
    const nextIdx = (counts.get(item.ingredientName) ?? 0) + 1
    counts.set(item.ingredientName, nextIdx)
    seq.set(item.id, nextIdx)
  }
  return seq
})

const filteredItems = computed(() => {
  const kw = keyword.value.trim().toLowerCase()
  return items.value
    .filter((item) => {
      if (zoneFilter.value !== 'ALL' && item.storageZone !== zoneFilter.value) return false
      if (statusFilter.value === 'USABLE' && item.expiryStatus === 'EXPIRED') return false
      if (statusFilter.value === 'URGENT' && item.expiryStatus !== 'URGENT') return false
      if (statusFilter.value === 'EXPIRED' && item.expiryStatus !== 'EXPIRED') return false
      if (kw && !item.ingredientName.toLowerCase().includes(kw)) return false
      return true
    })
    .sort((a, b) => a.expiryDate.localeCompare(b.expiryDate) || a.id - b.id)
})

const groupedSections = computed(() => {
  const specs: Array<{ status: ExpiryStatus; title: string; list: InventoryItemVO[] }> = [
    { status: 'EXPIRED', title: '待处理 · 已过期', list: [] },
    { status: 'URGENT', title: `${urgentDaysLabel.value} 天内到期`, list: [] },
    { status: 'NOTICE', title: `${noticeDaysLabel.value} 天内到期`, list: [] },
    { status: 'FRESH', title: '还新鲜', list: [] },
  ]
  for (const item of filteredItems.value) {
    const target = specs.find((s) => s.status === item.expiryStatus)
    if (target) target.list.push(item)
  }
  return specs.filter((s) => s.list.length > 0)
})

// "从冰箱里挑食材"分组数据
const usableByZone = computed(() => {
  const kw = pickerSearch.value.trim().toLowerCase()
  const zones: Array<{ zone: StorageZone; label: string; items: Array<{ name: string; total: number; unit: string }> }> = [
    { zone: 'FRIDGE', label: '冷藏室', items: [] },
    { zone: 'FREEZER', label: '冷冻室', items: [] },
    { zone: 'PANTRY', label: '常温柜', items: [] },
  ]
  for (const z of zones) {
    const map = new Map<string, { name: string; total: number; unit: string }>()
    for (const item of items.value) {
      if (item.expiryStatus === 'EXPIRED' || item.storageZone !== z.zone) continue
      if (kw && !item.ingredientName.toLowerCase().includes(kw)) continue
      const existing = map.get(item.ingredientName)
      if (existing) {
        existing.total = Math.round((existing.total + item.quantity) * 1000) / 1000
      } else {
        map.set(item.ingredientName, {
          name: item.ingredientName,
          total: item.quantity,
          unit: item.unit,
        })
      }
    }
    z.items = Array.from(map.values())
  }
  return zones.filter((z) => z.items.length > 0)
})

function toggleStatusFilter(next: 'USABLE' | 'URGENT' | 'EXPIRED') {
  statusFilter.value = statusFilter.value === next ? 'ALL' : next
}

function clearFilters() {
  statusFilter.value = 'ALL'
  zoneFilter.value = 'ALL'
  keyword.value = ''
}

function openPickerModal() {
  pickerDraftNames.value = [...basketStore.pinnedNames]
  pickerSearch.value = ''
  pickerModalOpen.value = true
}

function togglePickerName(name: string) {
  if (pickerDraftNames.value.includes(name)) {
    pickerDraftNames.value = pickerDraftNames.value.filter((n) => n !== name)
  } else {
    pickerDraftNames.value = [...pickerDraftNames.value, name]
  }
}

function confirmPicker() {
  basketStore.setNames(pickerDraftNames.value)
  pickerModalOpen.value = false
}

function openMobileSheet(item: InventoryItemVO) {
  activeMoreItem.value = item
  mobileActionOpen.value = true
}

function openConsume(item: InventoryItemVO) {
  mobileActionOpen.value = false
  desktopMoreId.value = null
  consumeTarget.value = item
  const half = Math.round(item.quantity * 0.5 * 100) / 100
  consumeQty.value = half > 0 ? half : item.quantity
}

function quickConsumeRatio(ratio: number) {
  if (!consumeTarget.value) return
  if (ratio >= 1) {
    consumeQty.value = consumeTarget.value.quantity
    return
  }
  const calc = Math.round(consumeTarget.value.quantity * ratio * 100) / 100
  consumeQty.value = calc > 0 ? calc : consumeTarget.value.quantity
}

async function submitConsume() {
  const spaceId = familyStore.spaceId
  const target = consumeTarget.value
  if (!spaceId || !target) return

  const qty = Number(consumeQty.value)
  if (!(qty > 0) || qty > target.quantity) {
    ElMessage.warning(`吃掉数量需大于 0 且不超过 ${target.quantity} ${target.unit}`)
    return
  }

  consumeSubmitting.value = true
  try {
    await consumeInventoryItem(spaceId, target.id, qty)
    ElMessage.success(`已记录吃掉 ${qty} ${target.unit} ${target.ingredientName}`)
    consumeTarget.value = null
    await loadInventory()
  } finally {
    consumeSubmitting.value = false
  }
}

function openDiscard(item: InventoryItemVO) {
  mobileActionOpen.value = false
  desktopMoreId.value = null
  discardTarget.value = item
}

async function submitDiscard(reason: DiscardReason) {
  const spaceId = familyStore.spaceId
  const target = discardTarget.value
  if (!spaceId || !target) return
  discardSubmitting.value = true
  try {
    await discardInventoryItem(spaceId, target.id, reason)
    ElMessage.success(`已清理「${target.ingredientName}」`)
    discardTarget.value = null
    await loadInventory()
  } finally {
    discardSubmitting.value = false
  }
}

function openEdit(item: InventoryItemVO) {
  mobileActionOpen.value = false
  desktopMoreId.value = null
  editTarget.value = item
  editForm.quantity = item.quantity
  editForm.unit = item.unit
  editForm.storageZone = item.storageZone
  editForm.expiryDate = item.expiryDate
}

async function submitEdit() {
  const spaceId = familyStore.spaceId
  const target = editTarget.value
  if (!spaceId || !target) return

  if (Number(editForm.quantity) < 0 || !editForm.unit.trim() || !editForm.expiryDate) {
    ElMessage.warning('请完整填写有效数量、单位和到期日期')
    return
  }

  editSubmitting.value = true
  try {
    await updateInventoryItem(spaceId, target.id, {
      quantity: Number(editForm.quantity),
      unit: editForm.unit.trim(),
      storageZone: editForm.storageZone,
      expiryDate: editForm.expiryDate,
    })
    ElMessage.success('批次信息已更新')
    editTarget.value = null
    await loadInventory()
  } finally {
    editSubmitting.value = false
  }
}

function goPlanWithBasket() {
  void router.push('/plan')
}
</script>

<template>
  <div class="fridge-page" @click="desktopMoreId = null">
    <!-- 顶部汇总筛选与主操作栏 -->
    <div class="fridge-header">
      <div class="status-chips">
        <button
          type="button"
          class="chip"
          :class="{ active: statusFilter === 'USABLE' }"
          @click="toggleStatusFilter('USABLE')"
        >
          可用食材 <span class="num">{{ usableNameCount }}</span> 样
        </button>
        <button
          type="button"
          class="chip"
          :class="{ active: statusFilter === 'URGENT' }"
          @click="toggleStatusFilter('URGENT')"
        >
          临期 <span class="num">{{ urgentNameCount }}</span> 样
        </button>
        <button
          type="button"
          class="chip"
          :class="{ active: statusFilter === 'EXPIRED' }"
          @click="toggleStatusFilter('EXPIRED')"
        >
          过期 <span class="num">{{ expiredNameCount }}</span> 样
        </button>
      </div>

      <div class="header-actions">
        <button type="button" class="btn btn-outline btn-sm" @click="logsDrawerOpen = true">
          <AppIcon name="history" :size="14" /> 变动记录
        </button>
        <button type="button" class="btn btn-primary btn-sm" @click="addModalOpen = true">
          <AppIcon name="plus" :size="14" /> 手动添加
        </button>
      </div>
    </div>

    <!-- 先吃这些：临期选材条（唯一冰蓝渐变背景） -->
    <section class="eat-first-banner" aria-label="先吃这些">
      <div class="eat-first-top">
        <div class="h-16">
          <template v-if="expiringBanners.length > 0">
            先吃这些：<span class="num">{{ expiringBanners.length }}</span> 样食材即将到期
          </template>
          <template v-else>冰箱里的食材都还新鲜</template>
        </div>
        <div class="eat-first-btns">
          <button
            v-if="basketStore.count > 0"
            type="button"
            class="btn btn-outline btn-sm"
            @click="basketStore.clear()"
          >
            清空已选
          </button>
          <button
            v-if="items.length > 0"
            type="button"
            class="btn btn-ice btn-sm"
            @click="openPickerModal"
          >
            从冰箱里挑
          </button>
        </div>
      </div>

      <div v-if="expiringBanners.length > 0" class="eat-first-chips h-scroll">
        <button
          v-for="item in expiringBanners"
          :key="item.id"
          type="button"
          class="chip"
          :class="{ active: basketStore.has(item.ingredientName) }"
          :aria-pressed="basketStore.has(item.ingredientName)"
          @click="basketStore.toggle(item.ingredientName)"
        >
          <AppIcon v-if="basketStore.has(item.ingredientName)" name="check" :size="13" />
          <span>{{ item.ingredientName }}</span>
          <span class="t-12 num">{{ formatDaysRemaining(item.daysRemaining) }}</span>
        </button>
      </div>
    </section>

    <!-- 温区筛选与搜索工具条 -->
    <div class="fridge-toolbar">
      <div class="seg" role="tablist" aria-label="温区筛选">
        <button
          v-for="opt in [
            { value: 'ALL', label: '全部' },
            { value: 'FRIDGE', label: '冷藏' },
            { value: 'FREEZER', label: '冷冻' },
            { value: 'PANTRY', label: '常温' },
          ] as const"
          :key="opt.value"
          type="button"
          role="tab"
          :aria-selected="zoneFilter === opt.value"
          class="seg-btn"
          :class="{ active: zoneFilter === opt.value }"
          @click="zoneFilter = opt.value"
        >
          {{ opt.label }}
        </button>
      </div>

      <div class="search-wrap">
        <span class="search-icon">
          <AppIcon name="search" :size="15" />
        </span>
        <input
          v-model="keyword"
          class="input input-sm search-input"
          type="search"
          aria-label="按名称搜索库存食材"
          placeholder="搜索食材名"
        />
      </div>
    </div>

    <!-- 库存批次分组列表 -->
    <div v-loading="loading" class="groups-container">
      <div v-if="!loading && items.length === 0" class="card empty-state">
        <div class="h-16">冰箱空空的</div>
        <p class="t-13">买完菜贴上小票，或手动添加几样食材，就能开始推荐菜谱。</p>
        <div class="empty-actions">
          <RouterLink to="/intake" class="btn btn-primary">去速录入库</RouterLink>
          <button type="button" class="btn btn-outline" @click="addModalOpen = true">
            手动添加
          </button>
        </div>
      </div>

      <div v-else-if="!loading && filteredItems.length === 0" class="card empty-state">
        <div class="h-16">没有找到符合条件的食材</div>
        <button type="button" class="btn btn-outline" @click="clearFilters">清除筛选</button>
      </div>

      <section v-for="group in groupedSections" :key="group.status" class="inv-group">
        <div class="group-title-row">
          <h2 class="h-16">{{ group.title }}</h2>
          <span class="badge badge-neutral num">{{ group.list.length }}</span>
        </div>

        <div class="card group-card">
          <template v-for="item in group.list" :key="item.id">
            <!-- 桌面行 -->
            <div class="inv-row desktop-only-row">
              <div class="row-thumb">
                <AssetThumb
                  kind="ingredient"
                  :url="item.imageUrl"
                  :name="item.ingredientName"
                  :category="item.category"
                  size="40"
                />
              </div>

              <div class="row-info">
                <div class="h-16 truncate">
                  {{ item.ingredientName }}
                  <span v-if="(batchSeqMap.get(item.id) ?? 1) > 1" class="t-12 batch-tag">
                    第 {{ batchSeqMap.get(item.id) }} 批
                  </span>
                </div>
                <div class="t-12 row-sub">
                  <AppIcon :name="zoneIconOf(item.storageZone)" :size="13" />
                  <span>{{ zoneLabel(item.storageZone) }}</span>
                  <span class="num">· 到期 {{ formatShortDate(item.expiryDate) }}</span>
                </div>
              </div>

              <div class="row-gauge">
                <IceGauge
                  :quantity="item.quantity"
                  :initial-quantity="item.initialQuantity"
                  :unit="item.unit"
                />
              </div>

              <div class="row-badge">
                <FreshBadge :status="item.expiryStatus" :days-remaining="item.daysRemaining" />
              </div>

              <div class="row-actions">
                <template v-if="item.expiryStatus === 'EXPIRED'">
                  <button
                    type="button"
                    class="btn btn-danger btn-sm"
                    @click="openDiscard(item)"
                  >
                    扔掉
                  </button>
                  <button
                    type="button"
                    class="btn btn-outline btn-sm"
                    @click="openEdit(item)"
                  >
                    编辑
                  </button>
                </template>
                <template v-else>
                  <button
                    type="button"
                    class="btn btn-ice btn-sm"
                    @click="basketStore.toggle(item.ingredientName)"
                  >
                    {{ basketStore.has(item.ingredientName) ? '已在做饭篮' : '加入做饭篮' }}
                  </button>
                  <button
                    type="button"
                    class="btn btn-outline btn-sm"
                    @click="openConsume(item)"
                  >
                    吃掉一些
                  </button>
                  <div class="rel" @click.stop>
                    <button
                      type="button"
                      class="btn btn-ghost btn-icon"
                      aria-label="更多操作"
                      @click="desktopMoreId = desktopMoreId === item.id ? null : item.id"
                    >
                      <AppIcon name="more" :size="16" />
                    </button>
                    <div v-if="desktopMoreId === item.id" class="more-menu" role="menu">
                      <button
                        type="button"
                        class="more-menu-item"
                        role="menuitem"
                        @click="openEdit(item)"
                      >
                        <AppIcon name="edit" :size="14" /> 编辑数量与到期日
                      </button>
                      <button
                        type="button"
                        class="more-menu-item danger"
                        role="menuitem"
                        @click="openDiscard(item)"
                      >
                        <AppIcon name="trash" :size="14" /> 坏了扔掉
                      </button>
                    </div>
                  </div>
                </template>
              </div>
            </div>

            <!-- 移动端两行紧凑行 -->
            <button
              type="button"
              class="m-inv-row mobile-only-row"
              @click="openMobileSheet(item)"
            >
              <AssetThumb
                kind="ingredient"
                :url="item.imageUrl"
                :name="item.ingredientName"
                :category="item.category"
                size="44"
              />
              <div class="m-row-main">
                <div class="m-row-top">
                  <span class="h-16 truncate">
                    {{ item.ingredientName }}
                    <span v-if="(batchSeqMap.get(item.id) ?? 1) > 1" class="t-12 batch-tag">
                      第 {{ batchSeqMap.get(item.id) }} 批
                    </span>
                  </span>
                  <FreshBadge :status="item.expiryStatus" :days-remaining="item.daysRemaining" />
                </div>
                <IceGauge
                  :quantity="item.quantity"
                  :initial-quantity="item.initialQuantity"
                  :unit="item.unit"
                  compact
                />
              </div>
            </button>
          </template>
        </div>
      </section>
    </div>

    <!-- 底部悬浮做饭篮条 -->
    <aside v-if="basketStore.count > 0" class="basket-float" aria-label="做饭篮">
      <div class="basket-left">
        <span class="basket-label">做饭篮（<span class="num">{{ basketStore.count }}</span>）：</span>
        <div class="basket-tags">
          <button
            v-for="name in basketStore.pinnedNames"
            :key="name"
            type="button"
            class="basket-chip"
            @click="basketStore.remove(name)"
          >
            <span>{{ name }}</span>
            <AppIcon name="close" :size="12" />
          </button>
        </div>
      </div>
      <div class="basket-right">
        <button type="button" class="basket-clear" @click="basketStore.clear()">清空</button>
        <button type="button" class="btn btn-primary" @click="goPlanWithBasket">
          <AppIcon name="chef" :size="16" /> 去推荐做菜
        </button>
      </div>
    </aside>

    <!-- 手动添加食材弹窗（带实时自动配图） -->
    <AddInventoryModal v-model="addModalOpen" @added="loadInventory" />

    <!-- 变动记录抽屉 -->
    <InventoryLogsDrawer v-model="logsDrawerOpen" />

    <!-- 从冰箱里挑食材弹窗 -->
    <ElDialog v-model="pickerModalOpen" title="从冰箱里挑食材" width="min(520px, 94vw)">
      <div class="picker-body">
        <div class="search-wrap picker-search">
          <span class="search-icon"><AppIcon name="search" :size="15" /></span>
          <input
            v-model="pickerSearch"
            class="input input-sm search-input"
            type="search"
            placeholder="搜索可用食材"
          />
        </div>
        <div v-if="usableByZone.length === 0" class="t-13">暂无可选的未过期食材</div>
        <div v-for="z in usableByZone" :key="z.zone" class="picker-zone">
          <div class="t-13 picker-zone-title">{{ z.label }}</div>
          <div class="picker-chips">
            <button
              v-for="entry in z.items"
              :key="entry.name"
              type="button"
              class="chip"
              :class="{ active: pickerDraftNames.includes(entry.name) }"
              @click="togglePickerName(entry.name)"
            >
              <AppIcon v-if="pickerDraftNames.includes(entry.name)" name="check" :size="13" />
              <span>{{ entry.name }}</span>
              <span class="t-12 num">{{ entry.total }}{{ entry.unit }}</span>
            </button>
          </div>
        </div>
      </div>
      <template #footer>
        <button type="button" class="btn btn-outline" @click="pickerModalOpen = false">取消</button>
        <button type="button" class="btn btn-primary" @click="confirmPicker">
          确定（<span class="num">{{ pickerDraftNames.length }}</span> 样）
        </button>
      </template>
    </ElDialog>

    <!-- 吃掉一些弹窗 -->
    <ElDialog
      :model-value="Boolean(consumeTarget)"
      :title="`吃掉一些 · ${consumeTarget?.ingredientName ?? ''}`"
      width="min(420px, 94vw)"
      @update:model-value="(val: boolean) => { if (!val) consumeTarget = null }"
    >
      <form v-if="consumeTarget" class="dialog-form" @submit.prevent="submitConsume">
        <div class="t-13">
          当前剩余：<strong class="num">{{ consumeTarget.quantity }} {{ consumeTarget.unit }}</strong>
        </div>
        <div class="ratio-chips">
          <button type="button" class="chip" @click="quickConsumeRatio(0.25)">1/4</button>
          <button type="button" class="chip" @click="quickConsumeRatio(0.5)">1/2</button>
          <button type="button" class="chip" @click="quickConsumeRatio(1)">全部</button>
        </div>
        <div class="field">
          <label class="field-label" for="consume-qty-input">
            本次吃掉（{{ consumeTarget.unit }}）
          </label>
          <input
            id="consume-qty-input"
            v-model.number="consumeQty"
            class="input num"
            type="number"
            step="any"
            min="0.001"
            :max="consumeTarget.quantity"
            required
          />
        </div>
        <div class="dialog-ft">
          <button type="button" class="btn btn-outline" @click="consumeTarget = null">取消</button>
          <button type="submit" class="btn btn-primary" :disabled="consumeSubmitting">确认</button>
        </div>
      </form>
    </ElDialog>

    <!-- 扔掉弹窗 -->
    <ElDialog
      :model-value="Boolean(discardTarget)"
      :title="`扔掉 · ${discardTarget?.ingredientName ?? ''}`"
      width="min(420px, 94vw)"
      @update:model-value="(val: boolean) => { if (!val) discardTarget = null }"
    >
      <div v-if="discardTarget" class="dialog-form">
        <p class="t-13">
          请选择主要原因，确认后将从冰箱移除
          <strong class="num">{{ discardTarget.quantity }} {{ discardTarget.unit }}</strong>：
        </p>
        <div class="reason-grid">
          <button
            v-for="opt in DISCARD_REASON_OPTIONS"
            :key="opt.value"
            type="button"
            class="btn btn-danger"
            :disabled="discardSubmitting"
            @click="submitDiscard(opt.value)"
          >
            {{ opt.label }}
          </button>
        </div>
      </div>
    </ElDialog>

    <!-- 编辑批次弹窗 -->
    <ElDialog
      :model-value="Boolean(editTarget)"
      :title="`编辑 · ${editTarget?.ingredientName ?? ''}`"
      width="min(440px, 94vw)"
      @update:model-value="(val: boolean) => { if (!val) editTarget = null }"
    >
      <form v-if="editTarget" class="dialog-form" @submit.prevent="submitEdit">
        <div class="edit-two-cols">
          <div class="field">
            <label class="field-label" for="edit-qty">剩余数量</label>
            <input
              id="edit-qty"
              v-model.number="editForm.quantity"
              class="input num"
              type="number"
              step="any"
              min="0"
              required
            />
          </div>
          <div class="field">
            <label class="field-label" for="edit-unit">单位</label>
            <input id="edit-unit" v-model="editForm.unit" class="input" type="text" required />
          </div>
        </div>
        <div class="edit-two-cols">
          <div class="field">
            <label class="field-label" for="edit-zone">温区</label>
            <select id="edit-zone" v-model="editForm.storageZone" class="select">
              <option value="FRIDGE">冷藏</option>
              <option value="FREEZER">冷冻</option>
              <option value="PANTRY">常温</option>
            </select>
          </div>
          <div class="field">
            <label class="field-label" for="edit-exp">到期日</label>
            <input id="edit-exp" v-model="editForm.expiryDate" class="input num" type="date" required />
          </div>
        </div>
        <div class="dialog-ft">
          <button type="button" class="btn btn-outline" @click="editTarget = null">取消</button>
          <button type="submit" class="btn btn-primary" :disabled="editSubmitting">保存</button>
        </div>
      </form>
    </ElDialog>

    <!-- 移动端底部操作弹层 -->
    <ElDrawer
      v-model="mobileActionOpen"
      direction="btt"
      size="auto"
      :title="activeMoreItem?.ingredientName ?? '操作'"
    >
      <div v-if="activeMoreItem" class="mobile-sheet-actions">
        <button
          v-if="activeMoreItem.expiryStatus !== 'EXPIRED'"
          type="button"
          class="btn btn-primary btn-lg"
          @click="basketStore.toggle(activeMoreItem.ingredientName); mobileActionOpen = false"
        >
          {{ basketStore.has(activeMoreItem.ingredientName) ? '移出做饭篮' : '加入做饭篮' }}
        </button>
        <button
          v-if="activeMoreItem.expiryStatus !== 'EXPIRED'"
          type="button"
          class="btn btn-outline btn-lg"
          @click="openConsume(activeMoreItem)"
        >
          吃掉一些
        </button>
        <button type="button" class="btn btn-outline btn-lg" @click="openEdit(activeMoreItem)">
          编辑数量与到期日
        </button>
        <button type="button" class="btn btn-danger btn-lg" @click="openDiscard(activeMoreItem)">
          坏了扔掉
        </button>
      </div>
    </ElDrawer>
  </div>
</template>

<style scoped>
.fridge-page {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.fridge-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 10px;
}

.status-chips,
.header-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.eat-first-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 8px;
}

.eat-first-btns,
.eat-first-chips {
  display: flex;
  align-items: center;
  gap: 8px;
}

.fridge-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 10px;
}

.search-wrap {
  position: relative;
  width: 240px;
}

.search-icon {
  position: absolute;
  left: 10px;
  top: 9px;
  color: var(--text-3);
  pointer-events: none;
}

.search-input {
  padding-left: 32px;
}

.groups-container {
  display: flex;
  flex-direction: column;
  gap: 16px;
  min-height: 200px;
}

.empty-actions {
  display: flex;
  gap: 10px;
  margin-top: 4px;
}

.empty-actions a {
  text-decoration: none;
}

.inv-group {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.group-title-row {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 0 4px;
}

.group-card {
  overflow: visible;
}

.row-info {
  min-width: 0;
}

.batch-tag {
  font-weight: 400;
  margin-left: 4px;
}

.row-sub {
  display: flex;
  align-items: center;
  gap: 4px;
  margin-top: 2px;
}

.row-actions {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 6px;
}

@media (min-width: 768px) and (max-width: 1099px) {
  .row-thumb {
    grid-area: thumb;
    align-self: start;
  }

  .row-info {
    grid-area: info;
  }

  .row-badge {
    grid-area: badge;
    justify-self: end;
  }

  .row-gauge {
    grid-area: gauge;
  }

  .row-actions {
    grid-area: actions;
    flex-wrap: wrap;
  }
}

.rel {
  position: relative;
}

.more-menu {
  position: absolute;
  top: calc(100% + 4px);
  right: 0;
  min-width: 164px;
  z-index: 40;
  background: var(--bg-surface);
  border: 1px solid var(--border-subtle);
  border-radius: var(--radius-m);
  box-shadow: var(--shadow-2);
  padding: 6px;
  display: flex;
  flex-direction: column;
}

.more-menu-item {
  width: 100%;
  padding: 8px 10px;
  border-radius: var(--radius-s);
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
  text-align: left;
  color: var(--text-1);
}

.more-menu-item:hover {
  background: var(--bg-ice);
}

.more-menu-item.danger {
  color: var(--exp-expired);
}

.mobile-only-row {
  display: none;
}

.m-row-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.m-row-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.basket-float {
  position: sticky;
  bottom: 16px;
  z-index: 35;
  margin-top: 4px;
  background: var(--glacier);
  color: var(--bg-surface);
  padding: 12px 18px;
  border-radius: var(--radius-l);
  box-shadow: var(--shadow-3);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}

.basket-left {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  min-width: 0;
}

.basket-label {
  font-weight: 600;
  white-space: nowrap;
}

.basket-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.basket-chip {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  height: 28px;
  padding: 0 10px;
  border-radius: var(--radius-xl);
  background: rgba(255, 255, 255, 0.16);
  color: var(--bg-surface);
  font-size: 13px;
}

.basket-chip:hover {
  background: rgba(255, 255, 255, 0.26);
}

.basket-right {
  display: flex;
  align-items: center;
  gap: 10px;
}

.basket-clear {
  color: rgba(255, 255, 255, 0.8);
  font-size: 13px;
  padding: 4px 8px;
}

.picker-body {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.picker-search {
  width: 100%;
}

.picker-zone {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.picker-zone-title {
  font-weight: 600;
}

.picker-chips {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.dialog-form {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.ratio-chips {
  display: flex;
  gap: 8px;
}

.reason-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px;
}

.edit-two-cols {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
}

.dialog-ft {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 4px;
}

.mobile-sheet-actions {
  padding: 16px;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

@media (max-width: 767px) {
  .search-wrap {
    width: 100%;
  }

  .desktop-only-row {
    display: none;
  }

  .mobile-only-row {
    display: flex;
  }

  .basket-float {
    bottom: 72px;
    padding: 10px 14px;
  }
}
</style>
