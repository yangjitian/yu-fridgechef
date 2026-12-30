<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import AppIcon from '@/components/AppIcon.vue'
import AssetThumb from '@/components/AssetThumb.vue'
import CookingModeModal from '@/components/CookingModeModal.vue'
import RecipeDetailDrawer from '@/components/RecipeDetailDrawer.vue'
import {
  deleteFavoriteRecipe,
  generateMealPlan,
  getMealPlanDetail,
  pageFavoriteRecipes,
  pageMealPlans,
  saveFavoriteFromDish,
} from '@/api/mealPlan'
import { useAssetsStore } from '@/stores/assets'
import { useBasketStore } from '@/stores/basket'
import { useFamilyStore } from '@/stores/family'
import type {
  DishIngredientUsage,
  FavoriteRecipeVO,
  MealPlanDetailVO,
  MealPlanDishVO,
  MealType,
} from '@/types/domain'
import { difficultyLabel, MEAL_TYPE_OPTIONS } from '@/utils/category'

const familyStore = useFamilyStore()
const assetsStore = useAssetsStore()
const basketStore = useBasketStore()

function defaultMealTypeByHour(): MealType {
  const hour = new Date().getHours()
  if (hour < 10) return 'BREAKFAST'
  if (hour < 14) return 'LUNCH'
  if (hour < 17) return 'SNACK'
  return 'DINNER'
}

const selectedMemberIds = ref<number[]>([])
const mealType = ref<MealType>(defaultMealTypeByHour())
const maxCookMinutes = ref<number | null>(30)
const preferExpiring = ref(true)
const cravingChips = ref<string[]>([])
const extraNote = ref('')

const loadingPlan = ref(false)
const generateError = ref('')
const currentPlan = ref<MealPlanDetailVO | null>(null)
const favorites = ref<FavoriteRecipeVO[]>([])

const detailDrawerOpen = ref(false)
const activeDish = ref<MealPlanDishVO | null>(null)

const cookModalOpen = ref(false)
const cookDish = ref<MealPlanDishVO | null>(null)
const cookServings = ref(2)

const CRAVING_OPTIONS = ['热汤', '高蛋白', '清淡', '一锅出']
const TIME_OPTIONS: Array<{ label: string; value: number | null }> = [
  { label: '15 分钟内', value: 15 },
  { label: '30 分钟内', value: 30 },
  { label: '45 分钟内', value: 45 },
  { label: '不限', value: null },
]

const mergedAvoidance = computed(() => {
  const allergens = new Set<string>()
  const dislikes = new Set<string>()
  const selectedSet = new Set(selectedMemberIds.value)
  for (const m of familyStore.members) {
    if (!selectedSet.has(m.id)) continue
    for (const a of m.allergens) allergens.add(a)
    for (const d of m.dislikedIngredients) dislikes.add(d)
  }
  return {
    allergens: Array.from(allergens),
    dislikedIngredients: Array.from(dislikes),
  }
})

const favoriteByDishName = computed(() => {
  const map = new Map<string, FavoriteRecipeVO>()
  for (const fav of favorites.value) {
    map.set(fav.dishName, fav)
  }
  return map
})

function isFavoriteDish(dishName: string): boolean {
  return favoriteByDishName.value.has(dishName)
}

function toggleMember(id: number) {
  if (selectedMemberIds.value.includes(id)) {
    if (selectedMemberIds.value.length <= 1) {
      ElMessage.warning('至少保留一位共同用餐成员')
      return
    }
    selectedMemberIds.value = selectedMemberIds.value.filter((x) => x !== id)
  } else {
    selectedMemberIds.value = [...selectedMemberIds.value, id]
  }
}

function toggleCraving(tag: string) {
  if (cravingChips.value.includes(tag)) {
    cravingChips.value = cravingChips.value.filter((t) => t !== tag)
  } else {
    cravingChips.value = [...cravingChips.value, tag]
  }
}

function buildExtraRequirement(): string | undefined {
  const parts: string[] = []
  if (cravingChips.value.length > 0) {
    parts.push(`偏好：${cravingChips.value.join('、')}`)
  }
  if (extraNote.value.trim()) {
    parts.push(extraNote.value.trim())
  }
  return parts.length > 0 ? parts.join('；') : undefined
}

async function loadInitialData() {
  const spaceId = familyStore.spaceId
  if (!spaceId) return

  if (familyStore.members.length === 0) {
    await familyStore.refreshMembers()
  }
  selectedMemberIds.value = familyStore.members.map((m) => m.id)

  const [favRes, plansRes] = await Promise.all([
    pageFavoriteRecipes(spaceId, undefined, 1, 100).catch(() => null),
    pageMealPlans(spaceId, 1, 1).catch(() => null),
  ])
  if (favRes) {
    favorites.value = favRes.records
  }
  const latest = plansRes?.records[0]
  if (latest && latest.status === 'DRAFT') {
    currentPlan.value = await getMealPlanDetail(spaceId, latest.id).catch(() => null)
  }
}

onMounted(() => {
  void assetsStore.ensureLoaded()
  void loadInitialData()
})

async function handleGeneratePlan() {
  const spaceId = familyStore.spaceId
  if (!spaceId) return
  if (selectedMemberIds.value.length === 0) {
    ElMessage.warning('请至少选择一位用餐成员')
    return
  }

  generateError.value = ''
  loadingPlan.value = true
  try {
    currentPlan.value = await generateMealPlan(spaceId, {
      mealType: mealType.value,
      memberProfileIds: selectedMemberIds.value,
      dishCount: 3,
      maxCookMinutes: maxCookMinutes.value,
      preferExpiring: preferExpiring.value,
      extraRequirement: buildExtraRequirement(),
      pinnedIngredients:
        basketStore.pinnedNames.length > 0 ? [...basketStore.pinnedNames] : undefined,
    })
  } catch (err) {
    generateError.value = err instanceof Error ? err.message : '配餐生成失败，请稍后重试'
  } finally {
    loadingPlan.value = false
  }
}

async function handleToggleFavorite(dish: MealPlanDishVO) {
  const spaceId = familyStore.spaceId
  if (!spaceId) return
  const existing = favoriteByDishName.value.get(dish.dishName)
  if (existing) {
    await deleteFavoriteRecipe(spaceId, existing.id)
    favorites.value = favorites.value.filter((f) => f.id !== existing.id)
    ElMessage.success('已取消收藏')
  } else {
    const created = await saveFavoriteFromDish(spaceId, dish.id)
    favorites.value = [created, ...favorites.value]
    ElMessage.success('已收藏菜谱')
  }
}

function openDetail(dish: MealPlanDishVO) {
  activeDish.value = dish
  detailDrawerOpen.value = true
}

function startCooking(dish: MealPlanDishVO, servings?: number) {
  detailDrawerOpen.value = false
  cookDish.value = dish
  cookServings.value = servings ?? (dish.servings > 0 ? dish.servings : 2)
  cookModalOpen.value = true
}

function handleCooked() {
  if (currentPlan.value) {
    currentPlan.value = { ...currentPlan.value, status: 'COOKED' }
  }
}

function ingChipClass(ing: DishIngredientUsage): string {
  const pinned = basketStore.has(ing.name) ? 'ing-chip-pinned' : ''
  if (ing.matchStatus === 'SUFFICIENT') return `ing-chip-ok ${pinned}`
  if (ing.matchStatus === 'PARTIAL') return `ing-chip-low ${pinned}`
  return `ing-chip-none ${pinned}`
}
</script>

<template>
  <div class="plan-layout">
    <!-- 左侧/顶部配餐条件面板 -->
    <aside class="card card-pad plan-filters" aria-label="配餐条件">
      <h2 class="h-16">这顿饭怎么配</h2>

      <!-- 共同用餐成员 -->
      <div class="filter-block">
        <span class="field-label">谁一起吃</span>
        <div class="chips-wrap">
          <button
            v-for="m in familyStore.members"
            :key="m.id"
            type="button"
            class="chip"
            :class="{ active: selectedMemberIds.includes(m.id) }"
            :aria-pressed="selectedMemberIds.includes(m.id)"
            @click="toggleMember(m.id)"
          >
            {{ m.nickname }}
          </button>
        </div>
      </div>

      <!-- 已避开 -->
      <div class="avoid-box">
        <span class="t-13 avoid-title">已避开：</span>
        <template
          v-if="
            mergedAvoidance.allergens.length > 0 || mergedAvoidance.dislikedIngredients.length > 0
          "
        >
          <span
            v-for="a in mergedAvoidance.allergens"
            :key="`pa-${a}`"
            class="badge badge-expired"
          >
            {{ a }}
          </span>
          <span
            v-for="d in mergedAvoidance.dislikedIngredients"
            :key="`pd-${d}`"
            class="badge badge-urgent"
          >
            {{ d }}
          </span>
        </template>
        <span v-else class="t-12">所选成员没有过敏原或忌口</span>
      </div>

      <!-- 餐次 -->
      <div class="filter-block">
        <span class="field-label">餐次</span>
        <div class="chips-wrap">
          <button
            v-for="opt in MEAL_TYPE_OPTIONS"
            :key="opt.value"
            type="button"
            class="chip"
            :class="{ active: mealType === opt.value }"
            @click="mealType = opt.value"
          >
            {{ opt.label }}
          </button>
        </div>
      </div>

      <!-- 耗时上限 -->
      <div class="filter-block">
        <span class="field-label">耗时上限</span>
        <div class="chips-wrap">
          <button
            v-for="opt in TIME_OPTIONS"
            :key="opt.label"
            type="button"
            class="chip"
            :class="{ active: maxCookMinutes === opt.value }"
            @click="maxCookMinutes = opt.value"
          >
            {{ opt.label }}
          </button>
        </div>
      </div>

      <!-- 优先临期开关 -->
      <div class="switch-row">
        <div>
          <div class="field-label">优先消耗临期食材</div>
          <div class="t-12">优先搭配快到期的食材减少浪费</div>
        </div>
        <ElSwitch v-model="preferExpiring" />
      </div>

      <!-- 想吃偏好 -->
      <div class="filter-block">
        <span class="field-label">想吃偏好</span>
        <div class="chips-wrap">
          <button
            v-for="tag in CRAVING_OPTIONS"
            :key="tag"
            type="button"
            class="chip"
            :class="{ active: cravingChips.includes(tag) }"
            @click="toggleCraving(tag)"
          >
            {{ tag }}
          </button>
        </div>
        <input
          v-model="extraNote"
          class="input input-sm"
          type="text"
          maxlength="200"
          placeholder="补充需求，例如：不想太辣"
        />
      </div>

      <!-- 来自冰箱的做饭篮指定食材 -->
      <div class="filter-block">
        <div class="pinned-head">
          <span class="field-label">指定先吃这些</span>
          <button
            v-if="basketStore.count > 0"
            type="button"
            class="t-12 link-clear"
            @click="basketStore.clear()"
          >
            清空
          </button>
        </div>
        <div v-if="basketStore.count > 0" class="chips-wrap">
          <button
            v-for="name in basketStore.pinnedNames"
            :key="name"
            type="button"
            class="chip active"
            @click="basketStore.remove(name)"
          >
            <span>{{ name }}</span>
            <AppIcon name="close" :size="12" />
          </button>
        </div>
        <div v-else class="t-12">
          未指定食材，可在
          <RouterLink to="/fridge" class="fridge-link">冰箱列表</RouterLink>
          挑选加入做饭篮
        </div>
      </div>

      <button
        type="button"
        class="btn btn-primary btn-lg generate-btn"
        :disabled="loadingPlan"
        @click="handleGeneratePlan"
      >
        {{ loadingPlan ? '正在搭配菜单...' : '生成今日菜单' }}
      </button>
    </aside>

    <!-- 右侧推荐菜谱列表 -->
    <section class="plan-results" aria-label="推荐结果">
      <!-- 骨架加载 -->
      <div v-if="loadingPlan" class="skeleton-list">
        <div v-for="n in 3" :key="n" class="card card-pad">
          <ElSkeleton :rows="4" animated />
        </div>
      </div>

      <!-- 失败提示与重试 -->
      <div v-else-if="generateError && !currentPlan" class="card empty-state">
        <div class="h-16">菜单生成暂未成功</div>
        <p class="t-13">{{ generateError }}</p>
        <button type="button" class="btn btn-primary" @click="handleGeneratePlan">重试生成</button>
      </div>

      <!-- 未生成过方案时的空状态引导 -->
      <div v-else-if="!currentPlan" class="card empty-state">
        <div class="h-20">挑好想吃的人和条件，生成今天菜单</div>
        <p class="t-13">
          会根据冰箱现有库存和所选家人的过敏原、忌口自动搭配，优先帮您吃掉快到期的食材。
        </p>
        <button type="button" class="btn btn-primary" @click="handleGeneratePlan">
          生成今日菜单
        </button>
      </div>

      <!-- 菜单结果列表 -->
      <template v-else>
        <div v-if="generateError" class="card card-pad retry-banner">
          <span class="t-13">{{ generateError }}</span>
          <button type="button" class="btn btn-outline btn-sm" @click="handleGeneratePlan">
            重试
          </button>
        </div>

        <div class="card card-pad plan-summary-card">
          <div class="summary-top">
            <div class="summary-title-group">
              <h2 class="h-20">今日推荐菜单</h2>
              <span v-if="currentPlan.status === 'COOKED'" class="badge badge-fresh">
                已完成烹饪
              </span>
            </div>
            <button
              type="button"
              class="btn btn-outline btn-sm"
              :disabled="loadingPlan"
              @click="handleGeneratePlan"
            >
              <AppIcon name="refresh" :size="14" /> 换一批
            </button>
          </div>
          <p v-if="currentPlan.planSummary" class="t-13 summary-text">
            {{ currentPlan.planSummary }}
          </p>
          <p v-if="currentPlan.safetyNotes" class="t-12 safety-text">
            {{ currentPlan.safetyNotes }}
          </p>
        </div>

        <div class="dish-list">
          <article v-for="dish in currentPlan.dishes" :key="dish.id" class="card rec-card">
            <div class="rec-thumb-desktop">
              <AssetThumb
                kind="recipe"
                :url="dish.imageUrl"
                :name="dish.dishName"
                size="rec-d"
                :alt="dish.dishName"
              />
            </div>
            <div class="rec-thumb-mobile">
              <AssetThumb
                kind="recipe"
                :url="dish.imageUrl"
                :name="dish.dishName"
                size="rec-m"
                :alt="dish.dishName"
              />
            </div>

            <div class="rec-main">
              <div class="rec-head">
                <div class="rec-title-wrap">
                  <h3 class="h-16">{{ dish.dishName }}</h3>
                  <span class="t-12 num">
                    {{ dish.cookMinutes }} 分钟 · {{ difficultyLabel(dish.difficulty) }} ·
                    {{ dish.calories }} 千卡
                  </span>
                </div>
                <button
                  type="button"
                  class="btn btn-ghost btn-icon"
                  :style="{ color: isFavoriteDish(dish.dishName) ? 'var(--brand)' : 'var(--text-3)' }"
                  :aria-label="isFavoriteDish(dish.dishName) ? '取消收藏' : '收藏菜谱'"
                  @click="handleToggleFavorite(dish)"
                >
                  <AppIcon
                    name="star"
                    :size="18"
                    :fill="isFavoriteDish(dish.dishName) ? 'currentColor' : 'none'"
                  />
                </button>
              </div>

              <div v-if="dish.expiringUsed.length > 0" class="exp-used-row">
                <span
                  v-for="expName in dish.expiringUsed"
                  :key="expName"
                  class="badge badge-urgent"
                >
                  消化临期：{{ expName }}
                </span>
              </div>

              <div class="chips-wrap">
                <span
                  v-for="ing in dish.ingredients"
                  :key="ing.name"
                  class="ing-chip num"
                  :class="ingChipClass(ing)"
                >
                  {{ ing.name }} {{ ing.quantity }}{{ ing.unit }}
                </span>
              </div>

              <div class="rec-actions">
                <button type="button" class="btn btn-outline btn-sm" @click="openDetail(dish)">
                  看做法
                </button>
                <button
                  type="button"
                  class="btn btn-primary btn-sm"
                  :disabled="currentPlan.status !== 'DRAFT'"
                  @click="startCooking(dish)"
                >
                  {{ currentPlan.status === 'DRAFT' ? '开始做' : '已完成烹饪' }}
                </button>
              </div>
            </div>
          </article>
        </div>
      </template>
    </section>

    <RecipeDetailDrawer
      v-model="detailDrawerOpen"
      :dish="activeDish"
      :allergens="mergedAvoidance.allergens"
      :disliked-ingredients="mergedAvoidance.dislikedIngredients"
      :is-favorite="activeDish ? isFavoriteDish(activeDish.dishName) : false"
      @toggle-favorite="handleToggleFavorite"
      @start-cook="startCooking"
    />

    <CookingModeModal
      v-model="cookModalOpen"
      :plan-id="currentPlan?.id ?? null"
      :dish="cookDish"
      :servings="cookServings"
      @cooked="handleCooked"
    />
  </div>
</template>

<style scoped>
.plan-layout {
  display: grid;
  grid-template-columns: 320px minmax(0, 1fr);
  gap: 20px;
  align-items: start;
}

.plan-filters {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.filter-block {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.chips-wrap {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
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

.switch-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.pinned-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.link-clear,
.fridge-link {
  color: var(--brand);
  font-weight: 600;
  text-decoration: none;
}

.generate-btn {
  width: 100%;
  margin-top: 2px;
}

.plan-results {
  display: flex;
  flex-direction: column;
  gap: 14px;
  min-width: 0;
}

.skeleton-list,
.dish-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.retry-banner {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  border-color: var(--exp-expired);
  background: var(--exp-expired-bg);
}

.plan-summary-card {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.summary-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.summary-title-group {
  display: flex;
  align-items: center;
  gap: 8px;
}

.summary-text {
  color: var(--text-1);
}

.safety-text {
  color: var(--exp-fresh);
}

.rec-card {
  display: grid;
  grid-template-columns: 160px minmax(0, 1fr);
  gap: 16px;
  padding: 16px;
  align-items: start;
}

.rec-thumb-mobile {
  display: none;
}

.rec-main {
  display: flex;
  flex-direction: column;
  gap: 10px;
  min-width: 0;
}

.rec-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 8px;
}

.rec-title-wrap {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.exp-used-row {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.rec-actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 2px;
}

@media (max-width: 900px) {
  .plan-layout {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 767px) {
  .rec-card {
    grid-template-columns: 1fr;
    gap: 12px;
  }

  .rec-thumb-desktop {
    display: none;
  }

  .rec-thumb-mobile {
    display: block;
  }
}
</style>
