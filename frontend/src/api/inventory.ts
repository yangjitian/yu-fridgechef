import { apiGet, apiPatch, apiPost, apiPut } from '@/utils/request'
import type { PageResult } from '@/types/api'
import type {
  AiIntakeParseVO,
  CategoryKey,
  DiscardReason,
  ExpiryAlertVO,
  ExpiryStatus,
  InboundInventoryItemRequest,
  InventoryItemVO,
  InventoryLogVO,
  LogChangeType,
  StorageZone,
  UpdateInventoryItemRequest,
} from '@/types/domain'

export interface QueryInventoryParams {
  status?: 'IN_STOCK' | 'CONSUMED' | 'DISCARDED' | 'ALL'
  storageZone?: StorageZone
  category?: CategoryKey
  expiryStatus?: ExpiryStatus
  keyword?: string
  current?: number
  size?: number
}

export function pageInventory(spaceId: number, params: QueryInventoryParams = {}) {
  return apiGet<PageResult<InventoryItemVO>>(`/v1/spaces/${spaceId}/inventory`, {
    params: {
      status: 'IN_STOCK',
      current: 1,
      size: 100,
      ...params,
    },
  })
}

export function inboundInventorySingle(spaceId: number, payload: InboundInventoryItemRequest) {
  return apiPost<InventoryItemVO>(`/v1/spaces/${spaceId}/inventory`, payload)
}

export function updateInventoryItem(
  spaceId: number,
  itemId: number,
  payload: UpdateInventoryItemRequest,
) {
  return apiPut<InventoryItemVO>(`/v1/spaces/${spaceId}/inventory/${itemId}`, payload)
}

export function consumeInventoryItem(
  spaceId: number,
  itemId: number,
  quantity: number,
  remark?: string,
) {
  return apiPost<InventoryItemVO>(`/v1/spaces/${spaceId}/inventory/${itemId}/consume`, {
    quantity,
    remark,
  })
}

export function discardInventoryItem(
  spaceId: number,
  itemId: number,
  discardReason: DiscardReason,
  remark?: string,
) {
  return apiPost<InventoryItemVO>(`/v1/spaces/${spaceId}/inventory/${itemId}/discard`, {
    discardReason,
    remark,
  })
}

export function pageInventoryLogs(
  spaceId: number,
  params: { changeType?: LogChangeType | ''; current?: number; size?: number } = {},
) {
  return apiGet<PageResult<InventoryLogVO>>(`/v1/spaces/${spaceId}/inventory/logs`, {
    params: {
      current: 1,
      size: 30,
      ...params,
      changeType: params.changeType || undefined,
    },
  })
}

export function pageExpiryAlerts(
  spaceId: number,
  params: { current?: number; size?: number } = {},
) {
  return apiGet<PageResult<ExpiryAlertVO>>(`/v1/spaces/${spaceId}/alerts`, {
    params: {
      current: 1,
      size: 50,
      ...params,
    },
  })
}

export function markAlertRead(spaceId: number, alertId: number) {
  return apiPatch<ExpiryAlertVO>(`/v1/spaces/${spaceId}/alerts/${alertId}/read`)
}

export function markAllAlertsRead(spaceId: number) {
  return apiPatch<void>(`/v1/spaces/${spaceId}/alerts/read-all`)
}

export function aiParseIntake(
  spaceId: number,
  inputType: 'RECEIPT_TEXT' | 'VOICE_TEXT',
  rawText: string,
) {
  return apiPost<AiIntakeParseVO>(
    `/v1/spaces/${spaceId}/inventory/ai-parse`,
    { inputType, rawText },
    { timeout: 60000 },
  )
}

export function confirmAiIntake(
  spaceId: number,
  recordId: number,
  items: InboundInventoryItemRequest[],
) {
  return apiPost<InventoryItemVO[]>(
    `/v1/spaces/${spaceId}/inventory/ai-parse/${recordId}/confirm`,
    { items },
  )
}

export function cancelAiIntake(spaceId: number, recordId: number) {
  return apiPost<void>(
    `/v1/spaces/${spaceId}/inventory/ai-parse/${recordId}/cancel`,
    undefined,
    { silentError: true },
  )
}
