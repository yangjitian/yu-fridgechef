<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import AppIcon from '@/components/AppIcon.vue'
import AssetThumb from '@/components/AssetThumb.vue'
import type { DishIngredientUsage, MealPlanDishVO } from '@/types/domain'
import { difficultyLabel } from '@/utils/category'

const props = defineProps<{
  modelValue: boolean
  dish: MealPlanDishVO | null
  allergens: string[]
  dislikedIngredients: string[]
  isFavorite: boolean
}>()

const emit = defineEmits<{
  'update:modelValue': [val: boolean]
  toggleFavorite: [dish: MealPlanDishVO]
  startCook: [dish: MealPlanDishVO, servings: number]
}>()

const servings = ref(2)

watch(
  () => props.dish,
  (next) => {
    servings.value = next?.servings && next.servings > 0 ? next.servings : 2
  },
  { immediate: true },
)

const scaleRatio = computed(() => {
  const base = props.dish?.servings && props.dish.servings > 0 ? props.dish.servings : 2
  return servings.value / base
})

function scaleNum(val: number): number {
  const raw = Number(val) || 0
  return Math.round(raw * scaleRatio.value * 10) / 10
}

const scaledCalories = computed(() => Math.round(scaleNum(props.dish?.calories ?? 0)))
const scaledProtein = computed(() => scaleNum(props.dish?.proteinG ?? 0))
const scaledFat = computed(() => scaleNum(props.dish?.fatG ?? 0))
const scaledCarbs = computed(() => scaleNum(props.dish?.carbsG ?? 0))

function statusMeta(status: DishIngredientUsage['matchStatus']) {
  if (status === 'SUFFICIENT') return { cls: 'badge-fresh', label: '冰箱够用' }
  if (status === 'PARTIAL') return { cls: 'badge-urgent', label: '部分可用' }
  return { cls: 'badge-neutral', label: '冰箱没有' }
}
</script>

<template>
  <ElDrawer
    :model-value="modelValue"
    size="min(560px, 100vw)"
    :with-header="false"
    @update:model-value="emit('update:modelValue', $event)"
  >
    <div v-if="dish" class="drawer-wrap">
      <div class="hd-sticky">
        <div class="hd-left">
          <button
            type="button"
            class="btn btn-ghost btn-icon mobile-back"
            aria-label="返回"
            @click="emit('update:modelValue', false)"
          >
            <AppIcon name="chevLeft" :size="20" />
          </button>
          <h2 class="h-20 truncate">{{ dish.dishName }}</h2>
        </div>

        <div class="hd-right">
          <button
            type="button"
            class="btn btn-ghost btn-icon"
            :style="{ color: isFavorite ? 'var(--brand)' : 'var(--text-3)' }"
            :aria-label="isFavorite ? '取消收藏' : '收藏菜谱'"
            @click="emit('toggleFavorite', dish)"
          >
            <AppIcon name="star" :size="18" :fill="isFavorite ? 'currentColor' : 'none'" />
          </button>
          <button
            type="button"
            class="btn btn-ghost btn-icon desktop-close"
            aria-label="关闭"
            @click="emit('update:modelValue', false)"
          >
            <AppIcon name="close" :size="18" />
          </button>
        </div>
      </div>

      <div class="drawer-body">
        <AssetThumb
          kind="recipe"
          :url="dish.imageUrl"
          :name="dish.dishName"
          size="hero"
          :alt="dish.dishName"
        />

        <div class="meta-row">
          <span class="t-13 num">
            {{ dish.cookMinutes }} 分钟 · {{ difficultyLabel(dish.difficulty) }}
          </span>
          <div class="servings-stepper">
            <span class="t-13">份数</span>
            <button
              type="button"
              class="btn btn-outline btn-sm"
              aria-label="减少份数"
              :disabled="servings <= 1"
              @click="servings = Math.max(1, servings - 1)"
            >
              -
            </button>
            <span class="num servings-val">{{ servings }} 份</span>
            <button
              type="button"
              class="btn btn-outline btn-sm"
              aria-label="增加份数"
              :disabled="servings >= 8"
              @click="servings = Math.min(8, servings + 1)"
            >
              +
            </button>
          </div>
        </div>

        <!-- 已避开提示 -->
        <div class="avoid-box">
          <span class="t-13 avoid-title">已避开：</span>
          <template v-if="allergens.length > 0 || dislikedIngredients.length > 0">
            <span v-for="a in allergens" :key="`a-${a}`" class="badge badge-expired">{{ a }}</span>
            <span v-for="d in dislikedIngredients" :key="`d-${d}`" class="badge badge-urgent">{{
              d
            }}</span>
          </template>
          <span v-else class="t-12">所选成员没有过敏原或忌口</span>
        </div>

        <!-- 配料对照表（无采购按钮） -->
        <div class="card tbl-card">
          <table class="tbl">
            <thead>
              <tr>
                <th scope="col">所需配料</th>
                <th scope="col">建议用量</th>
                <th scope="col">冰箱余量</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="ing in dish.ingredients" :key="ing.name">
                <td>
                  <strong>{{ ing.name }}</strong>
                  <span v-if="dish.expiringUsed.includes(ing.name)" class="badge badge-urgent exp-tag">
                    临期优先
                  </span>
                </td>
                <td class="num">{{ scaleNum(ing.quantity) }} {{ ing.unit }}</td>
                <td>
                  <span class="badge" :class="statusMeta(ing.matchStatus).cls">
                    {{ statusMeta(ing.matchStatus).label }}
                  </span>
                </td>
              </tr>
            </tbody>
          </table>
        </div>

        <!-- 营养素一行 -->
        <div class="card card-pad nutrition-bar">
          <span class="t-13">本份数参考营养</span>
          <span class="t-13 num nutrition-nums">
            热量 {{ scaledCalories }} 千卡 · 蛋白 {{ scaledProtein }}g · 脂肪 {{ scaledFat }}g ·
            碳水 {{ scaledCarbs }}g
          </span>
        </div>

        <!-- 烹饪步骤预览 -->
        <div class="steps-section">
          <h3 class="h-16">做法步骤</h3>
          <ol class="steps-list">
            <li v-for="(step, idx) in dish.steps" :key="idx" class="card card-pad step-item">
              <strong class="num step-num">{{ idx + 1 }}.</strong>
              <span>{{ step }}</span>
            </li>
          </ol>
        </div>
      </div>

      <div class="ft-sticky">
        <button
          type="button"
          class="btn btn-primary btn-lg cook-start-btn"
          @click="emit('startCook', dish, servings)"
        >
          开始做（{{ dish.steps.length }} 步）
        </button>
      </div>
    </div>
  </ElDrawer>
</template>

<style scoped>
.drawer-wrap {
  display: flex;
  flex-direction: column;
  min-height: 100%;
}

.hd-sticky {
  position: sticky;
  top: 0;
  z-index: 3;
  background: var(--bg-surface);
  padding: 16px 20px;
  border-bottom: 1px solid var(--border-subtle);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.hd-left,
.hd-right {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.mobile-back {
  display: none;
}

.drawer-body {
  padding: 16px 20px;
  display: flex;
  flex-direction: column;
  gap: 16px;
  flex: 1;
}

.meta-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 10px;
}

.servings-stepper {
  display: flex;
  align-items: center;
  gap: 8px;
}

.servings-val {
  min-width: 38px;
  text-align: center;
  font-weight: 600;
}

.avoid-box {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
  padding: 10px 12px;
  border-radius: var(--radius-m);
  background: var(--bg-canvas);
  border: 1px solid var(--border-subtle);
}

.avoid-title {
  font-weight: 600;
  color: var(--text-1);
}

.tbl-card {
  overflow: hidden;
}

.exp-tag {
  margin-left: 6px;
}

.nutrition-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 8px;
  background: var(--bg-canvas);
}

.nutrition-nums {
  color: var(--text-1);
}

.steps-section {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.steps-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.step-item {
  color: var(--text-1);
  line-height: 1.6;
}

.step-num {
  margin-right: 6px;
  color: var(--brand);
}

.ft-sticky {
  position: sticky;
  bottom: 0;
  z-index: 3;
  background: var(--bg-surface);
  padding: 12px 20px;
  border-top: 1px solid var(--border-subtle);
}

.cook-start-btn {
  width: 100%;
}

@media (max-width: 767px) {
  .mobile-back {
    display: inline-flex;
  }

  .desktop-close {
    display: none;
  }
}
</style>
