<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import AssetThumb from '@/components/AssetThumb.vue'
import { inboundInventorySingle } from '@/api/inventory'
import { useAssetsStore } from '@/stores/assets'
import { useFamilyStore } from '@/stores/family'
import type { CategoryKey, InventoryItemVO, StorageZone } from '@/types/domain'
import { CATEGORY_OPTIONS } from '@/utils/category'
import { addDaysDateStr, todayDateStr } from '@/utils/date'

const props = defineProps<{
  modelValue: boolean
}>()

const emit = defineEmits<{
  'update:modelValue': [val: boolean]
  added: [item: InventoryItemVO]
}>()

const familyStore = useFamilyStore()
const assetsStore = useAssetsStore()

const submitting = ref(false)
const selectedDictId = ref<number | undefined>(undefined)

const form = reactive({
  ingredientName: '',
  category: 'VEGETABLE' as CategoryKey,
  storageZone: 'FRIDGE' as StorageZone,
  quantity: 300,
  unit: 'g',
  expiryDate: addDaysDateStr(7),
  remark: '',
})

const selectedDict = computed(() => familyStore.findIngredientById(selectedDictId.value))

const liveAssetMatch = computed(() => {
  const dict = selectedDict.value
  if (dict && form.ingredientName.trim() === dict.standardName) {
    if (dict.imageUrl) {
      return { imageKey: dict.imageKey, imageUrl: dict.imageUrl }
    }
    return assetsStore.matchIngredientAsset(dict.standardName, dict.aliases)
  }
  return assetsStore.matchIngredientAsset(form.ingredientName.trim())
})

const previewUrl = computed(() => liveAssetMatch.value?.imageUrl ?? null)

watch(
  () => props.modelValue,
  (open) => {
    if (open) {
      void assetsStore.ensureLoaded()
      resetForm()
    }
  },
)

function resetForm() {
  selectedDictId.value = undefined
  form.ingredientName = ''
  form.category = 'VEGETABLE'
  form.storageZone = 'FRIDGE'
  form.quantity = 1
  form.unit = '份'
  form.expiryDate = addDaysDateStr(7)
  form.remark = ''
}

function handleDictSelect(dictId?: number) {
  selectedDictId.value = dictId
  const dict = familyStore.findIngredientById(dictId)
  if (!dict) return
  form.ingredientName = dict.standardName
  form.category = dict.category
  form.storageZone = dict.defaultZone
  form.unit = dict.defaultUnit
  form.quantity = dict.defaultUnit === 'g' || dict.defaultUnit === 'ml' ? 300 : 1
  form.expiryDate = addDaysDateStr(dict.defaultShelfLifeDays || 7)
}

async function handleSubmit() {
  const spaceId = familyStore.spaceId
  if (!spaceId) return

  const trimmedName = form.ingredientName.trim()
  if (!trimmedName) {
    ElMessage.warning('请输入或选择食材名称')
    return
  }
  if (!(Number(form.quantity) > 0)) {
    ElMessage.warning('入库数量必须大于 0')
    return
  }
  if (!form.unit.trim()) {
    ElMessage.warning('请填写计量单位')
    return
  }
  if (!form.expiryDate) {
    ElMessage.warning('请选择到期日期')
    return
  }

  const keepDictId =
    selectedDict.value && selectedDict.value.standardName === trimmedName
      ? selectedDict.value.id
      : undefined

  submitting.value = true
  try {
    const created = await inboundInventorySingle(spaceId, {
      ingredientId: keepDictId,
      ingredientName: trimmedName,
      category: form.category,
      storageZone: form.storageZone,
      quantity: Number(form.quantity),
      unit: form.unit.trim(),
      purchaseDate: todayDateStr(),
      expiryDate: form.expiryDate,
      remark: form.remark.trim() || undefined,
    })
    ElMessage.success(`已将「${created.ingredientName}」放进冰箱`)
    emit('added', created)
    emit('update:modelValue', false)
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <ElDialog
    :model-value="modelValue"
    title="手动添加食材"
    width="min(500px, 94vw)"
    @update:model-value="emit('update:modelValue', $event)"
  >
    <form class="add-form" @submit.prevent="handleSubmit">
      <!-- 实时自动配图预览卡 -->
      <div class="preview-card">
        <AssetThumb
          kind="ingredient"
          :url="previewUrl"
          :name="form.ingredientName"
          :category="form.category"
          size="64"
        />
        <div class="preview-meta">
          <div class="h-16 truncate">
            {{ form.ingredientName.trim() || '等待输入食材名称' }}
          </div>
          <div class="t-12">
            {{
              previewUrl
                ? '已自动匹配食材配图'
                : '未命中标准图，将使用品类默认图标'
            }}
          </div>
        </div>
      </div>

      <div class="field">
        <label class="field-label" for="add-dict-select">从标准食材库快选（可选）</label>
        <ElSelect
          id="add-dict-select"
          :model-value="selectedDictId"
          filterable
          clearable
          placeholder="搜索食材名自动填充温区和保质期"
          style="width: 100%"
          @update:model-value="handleDictSelect"
        >
          <ElOption
            v-for="dict in familyStore.ingredients"
            :key="dict.id"
            :label="`${dict.standardName}（${dict.defaultUnit}）`"
            :value="dict.id"
          />
        </ElSelect>
      </div>

      <div class="two-cols">
        <div class="field">
          <label class="field-label" for="add-ing-name">食材名称</label>
          <input
            id="add-ing-name"
            v-model="form.ingredientName"
            class="input"
            type="text"
            maxlength="80"
            placeholder="例如：番茄、土鸡蛋、五花肉"
            required
          />
        </div>
        <div class="field">
          <label class="field-label" for="add-ing-cat">分类</label>
          <select id="add-ing-cat" v-model="form.category" class="select">
            <option v-for="cat in CATEGORY_OPTIONS" :key="cat.value" :value="cat.value">
              {{ cat.label }}
            </option>
          </select>
        </div>
      </div>

      <div class="three-cols">
        <div class="field">
          <label class="field-label" for="add-ing-qty">数量</label>
          <input
            id="add-ing-qty"
            v-model.number="form.quantity"
            class="input num"
            type="number"
            step="any"
            min="0.001"
            required
          />
        </div>
        <div class="field">
          <label class="field-label" for="add-ing-unit">单位</label>
          <input
            id="add-ing-unit"
            v-model="form.unit"
            class="input"
            type="text"
            maxlength="20"
            placeholder="g / 个 / 盒"
            required
          />
        </div>
        <div class="field">
          <label class="field-label" for="add-ing-zone">存放温区</label>
          <select id="add-ing-zone" v-model="form.storageZone" class="select">
            <option value="FRIDGE">冷藏</option>
            <option value="FREEZER">冷冻</option>
            <option value="PANTRY">常温</option>
          </select>
        </div>
      </div>

      <div class="two-cols">
        <div class="field">
          <label class="field-label" for="add-ing-exp">到期日期</label>
          <input
            id="add-ing-exp"
            v-model="form.expiryDate"
            class="input num"
            type="date"
            required
          />
        </div>
        <div class="field">
          <label class="field-label" for="add-ing-remark">备注（选填）</label>
          <input
            id="add-ing-remark"
            v-model="form.remark"
            class="input"
            type="text"
            maxlength="300"
            placeholder="例如：菜市场刚买"
          />
        </div>
      </div>

      <div class="modal-ft">
        <button type="button" class="btn btn-outline" @click="emit('update:modelValue', false)">
          取消
        </button>
        <button type="submit" class="btn btn-primary" :disabled="submitting">
          {{ submitting ? '保存中...' : '放进冰箱' }}
        </button>
      </div>
    </form>
  </ElDialog>
</template>

<style scoped>
.add-form {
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
  background: var(--bg-canvas);
  border: 1px solid var(--border-subtle);
}

.preview-meta {
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.two-cols {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
}

.three-cols {
  display: grid;
  grid-template-columns: 1fr 96px 1fr;
  gap: 10px;
}

.modal-ft {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 4px;
}

@media (max-width: 520px) {
  .two-cols,
  .three-cols {
    grid-template-columns: 1fr;
  }
}
</style>
