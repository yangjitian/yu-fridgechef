<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElDialog, ElMessage, ElSkeleton } from 'element-plus'
import AppIcon from '@/components/AppIcon.vue'
import AssetThumb from '@/components/AssetThumb.vue'
import {
  createSpaceIngredient,
  pageIngredients,
  updateSpaceIngredient,
  updateSpaceIngredientStatus,
} from '@/api/ingredient'
import { useAssetsStore } from '@/stores/assets'
import { useFamilyStore } from '@/stores/family'
import type { CategoryKey, IngredientDictVO, StorageZone } from '@/types/domain'
import { CATEGORY_OPTIONS, categoryLabel, ZONE_META, zoneLabel } from '@/utils/category'

type SourceFilter = 'ALL' | 'BUILTIN' | 'CUSTOM'

const familyStore = useFamilyStore()
const assetsStore = useAssetsStore()

const loading = ref(false)
const loadError = ref('')
const items = ref<IngredientDictVO[]>([])

const sourceFilter = ref<SourceFilter>('ALL')
const categoryFilter = ref<CategoryKey | ''>('')
const keyword = ref('')

const modalOpen = ref(false)
const editingItem = ref<IngredientDictVO | null>(null)
const saving = ref(false)
const formError = ref('')
const togglingId = ref<number | null>(null)

const ZONE_OPTIONS: StorageZone[] = ['FRIDGE', 'FREEZER', 'PANTRY']

const form = reactive<{
  standardName: string
  category: CategoryKey
  defaultZone: StorageZone
  defaultShelfLifeDays: number
  defaultUnit: string
}>({
  standardName: '',
  category: 'VEGETABLE',
  defaultZone: 'FRIDGE',
  defaultShelfLifeDays: 7,
  defaultUnit: 'g',
})

const filteredItems = computed(() => {
  const kw = keyword.value.trim().toLowerCase()
  return items.value.filter((item) => {
    if (sourceFilter.value === 'BUILTIN' && item.spaceId !== null) return false
    if (sourceFilter.value === 'CUSTOM' && item.spaceId === null) return false
    if (categoryFilter.value && item.category !== categoryFilter.value) return false
    if (kw && !item.standardName.toLowerCase().includes(kw)) return false
    return true
  })
})

async function loadDictList() {
  const spaceId = familyStore.spaceId
  if (!spaceId) return
  loading.value = true
  loadError.value = ''
  try {
    const res = await pageIngredients({
      spaceId,
      current: 1,
      size: 100,
    })
    items.value = res.records
  } catch (err) {
    loadError.value = err instanceof Error ? err.message : '加载食材库失败'
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  void assetsStore.ensureLoaded()
  void loadDictList()
})

function openCreateModal() {
  editingItem.value = null
  form.standardName = ''
  form.category = 'VEGETABLE'
  form.defaultZone = 'FRIDGE'
  form.defaultShelfLifeDays = 7
  form.defaultUnit = 'g'
  formError.value = ''
  modalOpen.value = true
}

function openEditModal(item: IngredientDictVO) {
  editingItem.value = item
  form.standardName = item.standardName
  form.category = item.category
  form.defaultZone = item.defaultZone
  form.defaultShelfLifeDays = item.defaultShelfLifeDays
  form.defaultUnit = item.defaultUnit
  formError.value = ''
  modalOpen.value = true
}

async function handleSave() {
  const spaceId = familyStore.spaceId
  if (!spaceId) return

  formError.value = ''
  const standardName = form.standardName.trim()
  const defaultUnit = form.defaultUnit.trim()
  const shelfDays = Number(form.defaultShelfLifeDays)

  if (!standardName) {
    formError.value = '请填写食材名称'
    return
  }
  if (standardName.length > 50) {
    formError.value = '食材名称不能超过 50 个字符'
    return
  }
  if (!defaultUnit || defaultUnit.length > 20) {
    formError.value = '默认单位请填写 1 到 20 个字符'
    return
  }
  if (!Number.isInteger(shelfDays) || shelfDays < 1 || shelfDays > 1095) {
    formError.value = '默认保质天数需在 1 到 1095 天之间'
    return
  }

  const duplicated = items.value.some(
    (item) =>
      item.spaceId !== null &&
      item.id !== editingItem.value?.id &&
      item.standardName.trim().toLowerCase() === standardName.toLowerCase(),
  )
  if (duplicated) {
    formError.value = `家庭自建食材里已有「${standardName}」`
    return
  }

  saving.value = true
  try {
    const payload = {
      standardName,
      category: form.category,
      defaultZone: form.defaultZone,
      defaultShelfLifeDays: shelfDays,
      defaultUnit,
    }
    if (editingItem.value) {
      await updateSpaceIngredient(spaceId, editingItem.value.id, payload)
      ElMessage.success('已更新自建食材')
    } else {
      await createSpaceIngredient(spaceId, payload)
      ElMessage.success('已新增家庭自建食材')
    }
    modalOpen.value = false
    await Promise.all([loadDictList(), familyStore.refreshIngredients()])
  } catch (err) {
    formError.value = err instanceof Error ? err.message : '保存自建食材失败'
  } finally {
    saving.value = false
  }
}

async function handleToggleStatus(item: IngredientDictVO) {
  const spaceId = familyStore.spaceId
  if (!spaceId || item.spaceId === null) return

  const nextEnabled = !item.enabled
  togglingId.value = item.id
  try {
    await updateSpaceIngredientStatus(spaceId, item.id, nextEnabled)
    ElMessage.success(nextEnabled ? `已启用「${item.standardName}」` : `已停用「${item.standardName}」`)
    await Promise.all([loadDictList(), familyStore.refreshIngredients()])
  } finally {
    togglingId.value = null
  }
}
</script>

<template>
  <section class="panel-wrap">
    <div class="panel-head">
      <div>
        <h3 class="h-16">家庭食材库</h3>
        <p class="t-12">内置食材可直接查看，也可以给家里常备的食材建个快捷条目。</p>
      </div>
      <button type="button" class="btn btn-primary btn-sm" @click="openCreateModal">
        <AppIcon name="plus" :size="15" /> 新增自建食材
      </button>
    </div>

    <!-- 筛选条（保持稳定挂载不失焦） -->
    <div class="dict-filters">
      <div class="seg" role="group" aria-label="食材来源筛选">
        <button
          type="button"
          class="seg-btn"
          :class="{ active: sourceFilter === 'ALL' }"
          @click="sourceFilter = 'ALL'"
        >
          全部
        </button>
        <button
          type="button"
          class="seg-btn"
          :class="{ active: sourceFilter === 'BUILTIN' }"
          @click="sourceFilter = 'BUILTIN'"
        >
          内置
        </button>
        <button
          type="button"
          class="seg-btn"
          :class="{ active: sourceFilter === 'CUSTOM' }"
          @click="sourceFilter = 'CUSTOM'"
        >
          家庭自建
        </button>
      </div>

      <div class="filter-inputs">
        <select v-model="categoryFilter" class="select select-sm cat-select" aria-label="按品类筛选">
          <option value="">全部品类</option>
          <option v-for="opt in CATEGORY_OPTIONS" :key="opt.value" :value="opt.value">
            {{ opt.label }}
          </option>
        </select>

        <div class="kw-wrap">
          <AppIcon name="search" :size="14" />
          <input
            v-model="keyword"
            class="input input-sm kw-input"
            type="search"
            aria-label="搜索食材名称"
            placeholder="搜食材名称"
          />
        </div>
      </div>
    </div>

    <div v-if="loadError" class="card card-pad err-card">
      <span class="t-13">{{ loadError }}</span>
      <button type="button" class="btn btn-primary btn-sm" @click="loadDictList">重试</button>
    </div>

    <div v-if="loading && items.length === 0" class="card card-pad">
      <ElSkeleton :rows="5" animated />
    </div>

    <div v-else-if="filteredItems.length === 0" class="card empty-state">
      <AppIcon name="leaf" :size="26" />
      <div class="h-16">没有匹配的食材</div>
      <div class="t-13">可以清空筛选条件，或者点右上角新增自建食材</div>
    </div>

    <div v-else class="card dict-list">
      <div v-for="item in filteredItems" :key="item.id" class="dict-row">
        <div class="dict-main">
          <AssetThumb
            kind="ingredient"
            :url="item.imageUrl"
            :name="item.standardName"
            :category="item.category"
            size="32"
            :alt="item.standardName"
          />
          <div class="dict-info">
            <div class="dict-name-line">
              <strong class="truncate">{{ item.standardName }}</strong>
              <span class="badge" :class="item.spaceId !== null ? 'badge-ice' : 'badge-neutral'">
                {{ item.spaceId !== null ? '家庭自建' : '内置' }}
              </span>
              <span v-if="!item.enabled" class="badge badge-expired">已停用</span>
            </div>
            <div class="t-12 num dict-meta">
              <span>{{ categoryLabel(item.category) }}</span>
              <span>{{ zoneLabel(item.defaultZone) }}</span>
              <span>保质 {{ item.defaultShelfLifeDays }} 天</span>
              <span>默认单位 {{ item.defaultUnit }}</span>
            </div>
          </div>
        </div>

        <div class="dict-actions">
          <template v-if="item.spaceId !== null">
            <button type="button" class="btn btn-outline btn-sm" @click="openEditModal(item)">
              编辑
            </button>
            <button
              type="button"
              class="btn btn-ghost btn-sm"
              :class="{ 'danger-text': item.enabled }"
              :disabled="togglingId === item.id"
              @click="handleToggleStatus(item)"
            >
              {{ item.enabled ? '停用' : '启用' }}
            </button>
          </template>
          <span v-else class="t-12">只读</span>
        </div>
      </div>
    </div>

    <ElDialog
      v-model="modalOpen"
      :title="editingItem ? '编辑自建食材' : '新增自建食材'"
      width="min(480px, 94vw)"
      destroy-on-close
    >
      <form class="dict-form" novalidate @submit.prevent="handleSave">
        <div class="preview-card">
          <AssetThumb
            kind="ingredient"
            :name="form.standardName"
            :category="form.category"
            size="48"
            :alt="form.standardName || '食材预览'"
          />
          <div>
            <div class="field-label">{{ form.standardName.trim() || '食材图片预览' }}</div>
            <div class="t-12">
              填好名称后会自动匹配食材图，没有匹配图片时显示对应品类图标。
            </div>
          </div>
        </div>

        <div class="field">
          <label class="field-label" for="dict-name">食材名称</label>
          <input
            id="dict-name"
            v-model="form.standardName"
            class="input"
            type="text"
            maxlength="50"
            placeholder="例如：黑木耳、紫薯、贝贝南瓜"
            required
          />
        </div>

        <div class="form-grid-2">
          <div class="field">
            <label class="field-label" for="dict-cat">所属品类</label>
            <select id="dict-cat" v-model="form.category" class="select">
              <option v-for="opt in CATEGORY_OPTIONS" :key="opt.value" :value="opt.value">
                {{ opt.label }}
              </option>
            </select>
          </div>

          <div class="field">
            <label class="field-label" for="dict-zone">默认存放位置</label>
            <select id="dict-zone" v-model="form.defaultZone" class="select">
              <option v-for="z in ZONE_OPTIONS" :key="z" :value="z">
                {{ ZONE_META[z].label }}
              </option>
            </select>
          </div>
        </div>

        <div class="form-grid-2">
          <div class="field">
            <label class="field-label" for="dict-days">默认保质天数</label>
            <input
              id="dict-days"
              v-model.number="form.defaultShelfLifeDays"
              class="input num"
              type="number"
              min="1"
              max="1095"
              step="1"
            />
          </div>

          <div class="field">
            <label class="field-label" for="dict-unit">默认单位</label>
            <input
              id="dict-unit"
              v-model="form.defaultUnit"
              class="input"
              type="text"
              maxlength="20"
              placeholder="例如：g、个、盒"
            />
          </div>
        </div>

        <p v-if="formError" class="field-err" role="alert">{{ formError }}</p>

        <div class="modal-ft">
          <button type="button" class="btn btn-outline" @click="modalOpen = false">取消</button>
          <button type="submit" class="btn btn-primary" :disabled="saving">
            {{ saving ? '保存中...' : '保存食材' }}
          </button>
        </div>
      </form>
    </ElDialog>
  </section>
</template>

<style scoped>
.panel-wrap {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.panel-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}

.dict-filters {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  flex-wrap: wrap;
}

.filter-inputs {
  display: flex;
  align-items: center;
  gap: 8px;
  flex: 1;
  justify-content: flex-end;
  min-width: 240px;
}

.cat-select {
  width: 132px;
  flex-shrink: 0;
}

.kw-wrap {
  position: relative;
  width: 100%;
  max-width: 220px;
  display: flex;
  align-items: center;
  color: var(--text-3);
}

.kw-wrap :deep(svg) {
  position: absolute;
  left: 10px;
  pointer-events: none;
}

.kw-input {
  padding-left: 30px;
}

.err-card {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  border-color: var(--exp-expired);
}

.dict-list {
  overflow: hidden;
}

.dict-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 12px 16px;
  border-bottom: 1px solid var(--border-subtle);
}

.dict-row:last-child {
  border-bottom: none;
}

.dict-main {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
  flex: 1;
}

.dict-info {
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.dict-name-line {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}

.dict-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}

.dict-actions {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-shrink: 0;
}

.danger-text {
  color: var(--exp-expired);
}

.dict-form {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.preview-card {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px;
  border-radius: var(--radius-m);
  background: var(--bg-ice);
  border: 1px solid var(--border-subtle);
}

.form-grid-2 {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}

.modal-ft {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
  padding-top: 4px;
}

@media (max-width: 767px) {
  .dict-filters {
    flex-direction: column;
    align-items: stretch;
  }

  .filter-inputs {
    flex: none;
    width: 100%;
    min-width: 0;
    justify-content: space-between;
  }

  .cat-select {
    width: 124px;
  }

  .kw-wrap {
    max-width: none;
    flex: 1;
    min-width: 0;
  }

  .kw-input {
    width: 100%;
    min-width: 0;
  }

  .dict-row {
    align-items: flex-start;
    flex-direction: column;
  }

  .dict-actions {
    width: 100%;
    justify-content: flex-end;
  }

  .form-grid-2 {
    grid-template-columns: 1fr;
  }
}
</style>
