import { apiGet } from '@/utils/request'
import type {
  ConsumptionTrendVO,
  RecipePreferenceVO,
  WasteAnalysisVO,
} from '@/types/domain'

export function getConsumptionTrend(spaceId: number, days: 7 | 30 = 7) {
  return apiGet<ConsumptionTrendVO>(`/v1/spaces/${spaceId}/analytics/consumption-trend`, {
    params: { days },
  })
}

export function getWasteAnalysis(spaceId: number, days: 7 | 30 = 7) {
  return apiGet<WasteAnalysisVO>(`/v1/spaces/${spaceId}/analytics/waste-analysis`, {
    params: { days },
  })
}

export function getRecipePreference(spaceId: number, days: 7 | 30 = 7) {
  return apiGet<RecipePreferenceVO>(`/v1/spaces/${spaceId}/analytics/recipe-preference`, {
    params: { days },
  })
}
