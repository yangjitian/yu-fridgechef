<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox, ElSkeleton } from 'element-plus'
import AppIcon from '@/components/AppIcon.vue'
import AssetThumb from '@/components/AssetThumb.vue'
import CookingModeModal from '@/components/CookingModeModal.vue'
import RecipeDetailDrawer from '@/components/RecipeDetailDrawer.vue'
import { pageInventory } from '@/api/inventory'
import {
  deleteFavoriteRecipe,
  pageCookingRecords,
  pageFavoriteRecipes,
  rateCookingRecord,
} from '@/api/mealPlan'
import { useAssetsStore } from '@/stores/assets'
import { useFamilyStore } from '@/stores/family'
import type {
  CookingRecordVO,
  DishIngredientUsage,
  FavoriteRecipeVO,
  InventoryItemVO,
  MealPlanDishVO,
} from '@/types/domain'
import { difficultyLabel } from '@/utils/category'
import { formatDateTime } from '@/utils/date'

type ActiveTab = 'cooked' | 'favorites'

const route = useRoute()
const router = useRouter()
const familyStore = useFamilyStore()
const assetsStore = useAssetsStore()

const activeTab = ref<ActiveTab>(route.query.tab === 'favorites' ? 'favorites' : 'cooked')
const loading = ref(false)
const loadError = ref('')

const cookingRecords = ref<CookingRecordVO[]>([])
const favorites = ref<FavoriteRecipeVO[]>([])
const usableInventory = ref<InventoryItemVO[]>([])

const draftRatings = reactive<Record<number, number>>({})
const draftNotes = reactive<Record<number, string>>({})
const savingRecordId = ref<number | null>(null)

const favKeyword = ref('')
const detailDrawerOpen = ref(false)
const activeFav = ref<FavoriteRecipeVO | null>(null)

const cookModalOpen = ref(false)
const cookFavoriteId = ref<number | null>(null)
const cookDish = ref<MealPlanDishVO | null>(null)
const cookServings = ref(2)

watch(
  () => route.query.tab,
  (tab) => {
    if (tab === 'favorites') activeTab.value = 'favorites'
    else if (tab === 'cooked') activeTab.value = 'cooked'
  },
)

function switchTab(tab: ActiveTab) {
  activeTab.value = tab
  void router.replace({
    path: '/records',
    query: tab === 'favorites' ? { tab: 'favorites' } : undefined,
  })
}

function normalizeFoodName(raw: string): string {
  return raw
    .trim()
    .toLowerCase()
    .replace(/（[^）]*）|\([^)]*\)/g, '')
    .replace(/\s+/g, '')
}

function resolveIngredientMatchStatus(
  ing: DishIngredientUsage,
  items: InventoryItemVO[],
): DishIngredientUsage['matchStatus'] {
  const target = normalizeFoodName(ing.name)
  if (!target) return 'MISSING'

  const matched = items.filter((item) => {
    const cur = normalizeFoodName(item.ingredientName)
    return cur === target || cur.includes(target) || target.includes(cur)
  })
  if (matched.length === 0) return 'MISSING'

  const sameUnitItems = matched.filter((item) => item.unit.trim() === ing.unit.trim())
  if (sameUnitItems.length === 0) return 'SUFFICIENT'

  const totalQty = sameUnitItems.reduce((sum, item) => sum + Number(item.quantity || 0), 0)
  return totalQty >= Number(ing.quantity || 0) ? 'SUFFICIENT' : 'PARTIAL'
}

function countAvailableIngredients(fav: FavoriteRecipeVO): { matched: number; total: number } {
  const total = fav.ingredients.length
  if (total === 0) return { matched: 0, total: 0 }
  let matched = 0
  for (const ing of fav.ingredients) {
    if (resolveIngredientMatchStatus(ing, usableInventory.value) !== 'MISSING') {
      matched += 1
    }
  }
  return { matched, total }
}

function toDishPreview(fav: FavoriteRecipeVO): MealPlanDishVO {
  const liveIngredients: DishIngredientUsage[] = fav.ingredients.map((ing) => ({
    ...ing,
    matchStatus: resolveIngredientMatchStatus(ing, usableInventory.value),
  }))
  return {
    id: fav.id,
    mealPlanId: fav.sourceMealPlanId ?? 0,
    dishName: fav.dishName,
    cookMinutes: fav.cookMinutes,
    difficulty: fav.difficulty,
    servings: 2,
    ingredients: liveIngredients,
    expiringUsed: [],
    shortages: [],
    steps: fav.steps,
    calories: Number(fav.nutrition?.calories ?? 0),
    proteinG: Number(fav.nutrition?.proteinG ?? 0),
    fatG: Number(fav.nutrition?.fatG ?? 0),
    carbsG: Number(fav.nutrition?.carbsG ?? 0),
    selectedForCook: true,
    imageKey: fav.imageKey,
    imageUrl: fav.imageUrl,
  }
}

const favMatchLabels = computed(() => {
  const map = new Map<number, string>()
  for (const fav of favorites.value) {
    const { matched, total } = countAvailableIngredients(fav)
    map.set(fav.id, `已有 ${matched}/${total} 样配料`)
  }
  return map
})

const filteredFavorites = computed(() => {
  const kw = favKeyword.value.trim().toLowerCase()
  if (!kw) return favorites.value
  return favorites.value.filter((item) => item.dishName.toLowerCase().includes(kw))
})

const mergedAvoidance = computed(() => {
  const allergens = new Set<string>()
  const dislikes = new Set<string>()
  for (const m of familyStore.members) {
    for (const a of m.allergens) allergens.add(a)
    for (const d of m.dislikedIngredients) dislikes.add(d)
  }
  return {
    allergens: Array.from(allergens),
    dislikedIngredients: Array.from(dislikes),
  }
})

const activeDishPreview = computed(() => (activeFav.value ? toDishPreview(activeFav.value) : null))

function syncRecordDrafts(records: CookingRecordVO[]) {
  for (const rec of records) {
    draftRatings[rec.id] = rec.rating ?? 0
    draftNotes[rec.id] = rec.notes ?? ''
  }
}

async function loadAllData() {
  const spaceId = familyStore.spaceId
  if (!spaceId) return

  loading.value = true
  loadError.value = ''
  try {
    if (familyStore.members.length === 0) {
      await familyStore.refreshMembers().catch(() => null)
    }
    const [recPage, favPage, invPage] = await Promise.all([
      pageCookingRecords(spaceId, 1, 50),
      pageFavoriteRecipes(spaceId, undefined, 1, 100),
      pageInventory(spaceId, { status: 'IN_STOCK', current: 1, size: 100 }),
    ])
    cookingRecords.value = recPage.records
    syncRecordDrafts(recPage.records)
    favorites.value = favPage.records
    usableInventory.value = invPage.records.filter(
      (item) => item.expiryStatus !== 'EXPIRED' && Number(item.quantity) > 0,
    )
  } catch (err) {
    loadError.value = err instanceof Error ? err.message : '加载菜谱与做菜记录失败'
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  void assetsStore.ensureLoaded()
  void loadAllData()
})

function formatDeductedSummary(rec: CookingRecordVO): string {
  if (!rec.deductedItems || rec.deductedItems.length === 0) {
    return '本次未扣减在库食材'
  }
  const summary = rec.deductedItems
    .map((item) => `${item.ingredientName} ${item.deductedQuantity}${item.unit}`)
    .join('、')
  return `已扣减：${summary}`
}

async function handleSaveRating(rec: CookingRecordVO) {
  const spaceId = familyStore.spaceId
  if (!spaceId) return

  const score = draftRatings[rec.id] ?? 0
  if (score < 1 || score > 5) {
    ElMessage.warning('请先点击星星选择 1 到 5 分')
    return
  }

  savingRecordId.value = rec.id
  try {
    const note = (draftNotes[rec.id] ?? '').trim() || undefined
    await rateCookingRecord(spaceId, rec.id, score, note)
    rec.rating = score
    rec.notes = note ?? null
    ElMessage.success('已保存评分与心得')
  } finally {
    savingRecordId.value = null
  }
}

function openFavDetail(fav: FavoriteRecipeVO) {
  activeFav.value = fav
  detailDrawerOpen.value = true
}

function startCookFavorite(fav: FavoriteRecipeVO, servings = 2) {
  detailDrawerOpen.value = false
  cookFavoriteId.value = fav.id
  cookDish.value = toDishPreview(fav)
  cookServings.value = servings > 0 ? servings : 2
  cookModalOpen.value = true
}

function handleDrawerStartCook(dish: MealPlanDishVO, servings: number) {
  const matchedFav = favorites.value.find((f) => f.id === dish.id) ?? activeFav.value
  if (!matchedFav) return
  startCookFavorite(matchedFav, servings)
}

async function handleRemoveFavorite(fav: FavoriteRecipeVO) {
  const spaceId = familyStore.spaceId
  if (!spaceId) return
  try {
    await ElMessageBox.confirm(`确定不再收藏「${fav.dishName}」吗？`, '取消收藏', {
      confirmButtonText: '确定取消',
      cancelButtonText: '再留着',
      type: 'warning',
    })
  } catch {
    return
  }

  await deleteFavoriteRecipe(spaceId, fav.id)
  favorites.value = favorites.value.filter((item) => item.id !== fav.id)
  if (activeFav.value?.id === fav.id) {
    detailDrawerOpen.value = false
    activeFav.value = null
  }
  ElMessage.success('已取消收藏')
}

async function handleDrawerToggleFavorite(dish: MealPlanDishVO) {
  const matchedFav = favorites.value.find((f) => f.id === dish.id || f.dishName === dish.dishName)
  if (!matchedFav) return
  await handleRemoveFavorite(matchedFav)
}

function handleFavoriteCooked() {
  void loadAllData()
}

function handleModalRated(payload: { recordId: number; rating: number; notes: string | null }) {
  const found = cookingRecords.value.find((item) => item.id === payload.recordId)
  if (found) {
    found.rating = payload.rating
    found.notes = payload.notes
    draftRatings[found.id] = payload.rating
    draftNotes[found.id] = payload.notes ?? ''
  } else {
    void loadAllData()
  }
}
</script>

<template>
  <div class="records-page">
    <div class="records-head">
      <div class="seg" role="tablist" aria-label="菜谱与记录分类">
        <button
          id="tab-cooked"
          type="button"
          class="seg-btn"
          :class="{ active: activeTab === 'cooked' }"
          role="tab"
          :aria-selected="activeTab === 'cooked'"
          aria-controls="panel-cooked"
          @click="switchTab('cooked')"
        >
          做过（<span class="num">{{ cookingRecords.length }}</span>）
        </button>
        <button
          id="tab-favorites"
          type="button"
          class="seg-btn"
          :class="{ active: activeTab === 'favorites' }"
          role="tab"
          :aria-selected="activeTab === 'favorites'"
          aria-controls="panel-favorites"
          @click="switchTab('favorites')"
        >
          收藏（<span class="num">{{ favorites.length }}</span>）
        </button>
      </div>

      <button
        type="button"
        class="btn btn-outline btn-sm"
        :disabled="loading"
        @click="loadAllData"
      >
        <AppIcon name="refresh" :size="15" /> 刷新
      </button>
    </div>

    <div v-if="loadError" class="card card-pad err-card">
      <span class="t-13">{{ loadError }}</span>
      <button type="button" class="btn btn-primary btn-sm" @click="loadAllData">重试</button>
    </div>

    <!-- 页签 1：做过 -->
    <section
      v-show="activeTab === 'cooked'"
      id="panel-cooked"
      role="tabpanel"
      aria-labelledby="tab-cooked"
    >
      <div v-if="loading && cookingRecords.length === 0" class="card card-pad">
        <ElSkeleton :rows="4" animated />
      </div>

      <div v-else-if="cookingRecords.length === 0" class="card empty-state">
        <AppIcon name="book" :size="28" />
        <div class="h-16">还没有做菜记录</div>
        <div class="t-13">去看看今天能做什么菜，做好后会自动保存扣减明细和心得</div>
        <RouterLink to="/plan" class="btn btn-primary">去推荐做菜</RouterLink>
      </div>

      <div v-else class="records-list">
        <article v-for="rec in cookingRecords" :key="rec.id" class="card card-pad rec-item">
          <div class="rec-top">
            <AssetThumb
              kind="recipe"
              :url="rec.imageUrl"
              :name="rec.dishName"
              size="48"
              :alt="rec.dishName"
            />
            <div class="rec-main">
              <div class="rec-title-line">
                <strong class="h-16">{{ rec.dishName }}</strong>
                <span class="t-12 num">{{ formatDateTime(rec.cookedAt) }}</span>
              </div>
              <div class="t-13 num rec-meta">
                <span>{{ rec.servings }} 人份</span>
                <span>约 {{ Math.round(rec.calories) }} 千卡</span>
              </div>
              <div class="t-13 rec-deduct">{{ formatDeductedSummary(rec) }}</div>
            </div>
          </div>

          <div class="rec-rating-bar">
            <div class="stars" role="group" :aria-label="`${rec.dishName} 评分`">
              <button
                v-for="star in 5"
                :key="star"
                type="button"
                class="star-btn"
                :style="{
                  color: star <= (draftRatings[rec.id] ?? 0) ? 'var(--brand)' : 'var(--border-strong)',
                }"
                :aria-label="`${star} 星`"
                @click="draftRatings[rec.id] = star"
              >
                <AppIcon
                  name="star"
                  :size="20"
                  :fill="star <= (draftRatings[rec.id] ?? 0) ? 'currentColor' : 'none'"
                />
              </button>
            </div>

            <div class="note-save-wrap">
              <input
                v-model="draftNotes[rec.id]"
                class="input input-sm note-input"
                type="text"
                maxlength="500"
                :aria-label="`${rec.dishName} 做菜心得`"
                placeholder="写一句做菜心得"
              />
              <button
                type="button"
                class="btn btn-outline btn-sm"
                :disabled="savingRecordId === rec.id || (draftRatings[rec.id] ?? 0) < 1"
                @click="handleSaveRating(rec)"
              >
                {{ savingRecordId === rec.id ? '保存中...' : '保存评分' }}
              </button>
            </div>
          </div>
        </article>
      </div>
    </section>

    <!-- 页签 2：收藏 -->
    <section
      v-show="activeTab === 'favorites'"
      id="panel-favorites"
      role="tabpanel"
      aria-labelledby="tab-favorites"
      class="fav-section"
    >
      <div class="fav-search-bar">
        <div class="fav-search-wrap">
          <AppIcon name="search" :size="15" />
          <input
            v-model="favKeyword"
            class="input input-sm fav-search-input"
            type="search"
            aria-label="搜索收藏菜谱"
            placeholder="搜收藏菜名"
          />
        </div>
      </div>

      <div v-if="loading && favorites.length === 0" class="card card-pad">
        <ElSkeleton :rows="4" animated />
      </div>

      <div v-else-if="favorites.length === 0" class="card empty-state">
        <AppIcon name="star" :size="28" />
        <div class="h-16">还没有收藏菜谱</div>
        <div class="t-13">在推荐结果里点一下星标，喜欢的菜就会存在这里</div>
        <RouterLink to="/plan" class="btn btn-primary">去逛推荐菜谱</RouterLink>
      </div>

      <div v-else-if="filteredFavorites.length === 0" class="card empty-state">
        <div class="h-16">没有找到「{{ favKeyword.trim() }}」</div>
        <button type="button" class="btn btn-outline btn-sm" @click="favKeyword = ''">
          清空筛选
        </button>
      </div>

      <div v-else class="records-list">
        <article v-for="fav in filteredFavorites" :key="fav.id" class="card card-pad fav-item">
          <div class="fav-left">
            <AssetThumb
              kind="recipe"
              :url="fav.imageUrl"
              :name="fav.dishName"
              size="48"
              :alt="fav.dishName"
            />
            <div class="fav-info">
              <div class="fav-title-row">
                <strong class="h-16">{{ fav.dishName }}</strong>
                <span class="badge badge-ice num">
                  {{ favMatchLabels.get(fav.id) ?? '已有 0/0 样配料' }}
                </span>
              </div>
              <div class="t-13 num fav-meta">
                <span>{{ fav.cookMinutes }} 分钟</span>
                <span>{{ difficultyLabel(fav.difficulty) }}</span>
                <span v-if="fav.nutrition?.calories">
                  约 {{ Math.round(fav.nutrition.calories) }} 千卡
                </span>
              </div>
            </div>
          </div>

          <div class="fav-actions">
            <button type="button" class="btn btn-outline btn-sm" @click="openFavDetail(fav)">
              看做法
            </button>
            <button type="button" class="btn btn-primary btn-sm" @click="startCookFavorite(fav)">
              开始做
            </button>
            <button
              type="button"
              class="btn btn-ghost btn-sm danger-text"
              @click="handleRemoveFavorite(fav)"
            >
              取消收藏
            </button>
          </div>
        </article>
      </div>
    </section>

    <RecipeDetailDrawer
      v-model="detailDrawerOpen"
      :dish="activeDishPreview"
      :allergens="mergedAvoidance.allergens"
      :disliked-ingredients="mergedAvoidance.dislikedIngredients"
      :is-favorite="Boolean(activeFav)"
      @toggle-favorite="handleDrawerToggleFavorite"
      @start-cook="handleDrawerStartCook"
    />

    <CookingModeModal
      v-model="cookModalOpen"
      mode="favorite"
      :favorite-id="cookFavoriteId"
      :dish="cookDish"
      :servings="cookServings"
      @cooked="handleFavoriteCooked"
      @rated="handleModalRated"
    />
  </div>
</template>

<style scoped>
.records-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.records-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}

.err-card {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  border-color: var(--exp-expired);
}

.records-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.rec-item {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.rec-top {
  display: flex;
  align-items: flex-start;
  gap: 12px;
}

.rec-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.rec-title-line {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.rec-meta {
  display: flex;
  gap: 12px;
}

.rec-deduct {
  color: var(--text-1);
}

.rec-rating-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding-top: 10px;
  border-top: 1px solid var(--border-subtle);
  flex-wrap: wrap;
}

.stars {
  display: inline-flex;
  align-items: center;
  gap: 2px;
}

.star-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 36px;
  min-height: 36px;
  border-radius: var(--radius-s);
}

.note-save-wrap {
  flex: 1;
  min-width: 240px;
  display: flex;
  gap: 8px;
}

.note-input {
  flex: 1;
  min-width: 0;
}

.fav-section {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.fav-search-bar {
  display: flex;
  align-items: center;
}

.fav-search-wrap {
  position: relative;
  width: 100%;
  max-width: 340px;
  display: flex;
  align-items: center;
  color: var(--text-3);
}

.fav-search-wrap :deep(svg) {
  position: absolute;
  left: 11px;
  pointer-events: none;
}

.fav-search-input {
  padding-left: 32px;
}

.fav-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
}

.fav-left {
  display: flex;
  align-items: center;
  gap: 12px;
  min-width: 0;
  flex: 1;
}

.fav-info {
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.fav-title-row {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.fav-meta {
  display: flex;
  gap: 12px;
  flex-wrap: wrap;
}

.fav-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.danger-text {
  color: var(--exp-expired);
}

@media (max-width: 767px) {
  .rec-rating-bar {
    flex-direction: column;
    align-items: stretch;
  }

  .star-btn {
    min-width: 44px;
    min-height: 44px;
  }

  .note-save-wrap {
    flex: none;
    width: 100%;
    min-width: 0;
  }

  .note-input {
    width: 100%;
    min-width: 0;
  }

  .fav-actions {
    width: 100%;
    justify-content: flex-end;
  }

  .fav-actions .btn {
    min-height: 40px;
  }
}
</style>
