import { apiGet, apiPatch, apiPost, apiPut } from '@/utils/request'
import type { PageResult } from '@/types/api'
import type { CategoryKey, IngredientDictVO, StorageZone } from '@/types/domain'

export interface QueryIngredientsParams {
  spaceId?: number
  keyword?: string
  category?: CategoryKey
  enabledOnly?: boolean
  current?: number
  size?: number
}

export interface SaveSpaceIngredientPayload {
  standardName: string
  category: CategoryKey
  defaultZone: StorageZone
  defaultShelfLifeDays: number
  defaultUnit: string
}

export function pageIngredients(params: QueryIngredientsParams = {}) {
  return apiGet<PageResult<IngredientDictVO>>('/v1/ingredients', {
    params: {
      current: 1,
      size: 100,
      ...params,
    },
  })
}

export function createSpaceIngredient(spaceId: number, payload: SaveSpaceIngredientPayload) {
  return apiPost<IngredientDictVO>(`/v1/spaces/${spaceId}/ingredients`, payload)
}

export function updateSpaceIngredient(
  spaceId: number,
  id: number,
  payload: SaveSpaceIngredientPayload,
) {
  return apiPut<IngredientDictVO>(`/v1/spaces/${spaceId}/ingredients/${id}`, payload)
}

export function updateSpaceIngredientStatus(spaceId: number, id: number, enabled: boolean) {
  return apiPatch<IngredientDictVO>(`/v1/spaces/${spaceId}/ingredients/${id}/status`, { enabled })
}
