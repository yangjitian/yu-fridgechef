import { apiDelete, apiGet, apiPatch, apiPost } from '@/utils/request'
import type { PageResult } from '@/types/api'
import type {
  ConfirmCookResultVO,
  CookingRecordVO,
  DirectCookResultVO,
  FavoriteRecipeVO,
  MealPlanDetailVO,
  MealPlanSummaryVO,
  MealType,
} from '@/types/domain'

export interface GenerateMealPlanPayload {
  mealType: MealType
  memberProfileIds?: number[]
  dishCount?: number
  maxCookMinutes?: number | null
  preferExpiring?: boolean
  extraRequirement?: string
  pinnedIngredients?: string[]
}

export interface ConfirmCookPayload {
  dishIds?: number[]
  notes?: string
  skipShoppingList?: boolean
}

export interface DirectCookPayload {
  servings?: number
  notes?: string
}

export function generateMealPlan(spaceId: number, payload: GenerateMealPlanPayload) {
  return apiPost<MealPlanDetailVO>(`/v1/spaces/${spaceId}/meal-plans/generate`, payload, {
    timeout: 60000,
  })
}

export function pageMealPlans(spaceId: number, current = 1, size = 10) {
  return apiGet<PageResult<MealPlanSummaryVO>>(`/v1/spaces/${spaceId}/meal-plans`, {
    params: { current, size },
  })
}

export function getMealPlanDetail(spaceId: number, planId: number) {
  return apiGet<MealPlanDetailVO>(`/v1/spaces/${spaceId}/meal-plans/${planId}`)
}

export function confirmCookMealPlan(
  spaceId: number,
  planId: number,
  payload: ConfirmCookPayload,
) {
  return apiPost<ConfirmCookResultVO>(
    `/v1/spaces/${spaceId}/meal-plans/${planId}/confirm-cook`,
    {
      skipShoppingList: true,
      ...payload,
    },
    { timeout: 60000 },
  )
}

export function pageCookingRecords(spaceId: number, current = 1, size = 30) {
  return apiGet<PageResult<CookingRecordVO>>(`/v1/spaces/${spaceId}/cooking-records`, {
    params: { current, size },
  })
}

export function rateCookingRecord(
  spaceId: number,
  recordId: number,
  rating: number,
  notes?: string,
) {
  return apiPatch<CookingRecordVO>(`/v1/spaces/${spaceId}/cooking-records/${recordId}/rating`, {
    rating,
    notes,
  })
}

export function pageFavoriteRecipes(spaceId: number, keyword?: string, current = 1, size = 100) {
  return apiGet<PageResult<FavoriteRecipeVO>>(`/v1/spaces/${spaceId}/favorite-recipes`, {
    params: { keyword: keyword || undefined, current, size },
  })
}

export function saveFavoriteFromDish(spaceId: number, mealPlanDishId: number) {
  return apiPost<FavoriteRecipeVO>(`/v1/spaces/${spaceId}/favorite-recipes`, { mealPlanDishId })
}

export function deleteFavoriteRecipe(spaceId: number, id: number) {
  return apiDelete<void>(`/v1/spaces/${spaceId}/favorite-recipes/${id}`)
}

export function cookFavoriteRecipe(spaceId: number, id: number, payload: DirectCookPayload = {}) {
  return apiPost<DirectCookResultVO>(`/v1/spaces/${spaceId}/favorite-recipes/${id}/cook`, payload)
}
