import { apiDelete, apiGet, apiPost, apiPut } from '@/utils/request'
import type { FamilyMemberProfileVO, SaveFamilyMemberRequest, SpaceVO } from '@/types/domain'

export interface CreateFamilySpacePayload {
  spaceName: string
  spaceType?: 'FAMILY'
  noticeDays?: number
  urgentDays?: number
  emailAlertEnabled?: boolean
}

export interface UpdateFamilySpacePayload {
  spaceName: string
  spaceType?: 'FAMILY'
  noticeDays: number
  urgentDays: number
  emailAlertEnabled: boolean
}

export function listMySpaces() {
  return apiGet<SpaceVO[]>('/v1/spaces')
}

export function createFamilySpace(payload: CreateFamilySpacePayload) {
  return apiPost<SpaceVO>('/v1/spaces', {
    spaceType: 'FAMILY',
    noticeDays: 7,
    urgentDays: 3,
    emailAlertEnabled: true,
    ...payload,
  })
}

export function updateFamilySpace(spaceId: number, payload: UpdateFamilySpacePayload) {
  return apiPut<SpaceVO>(`/v1/spaces/${spaceId}`, {
    spaceType: 'FAMILY',
    ...payload,
  })
}

export function listFamilyMembers(spaceId: number) {
  return apiGet<FamilyMemberProfileVO[]>(`/v1/spaces/${spaceId}/family-members`)
}

export function createFamilyMember(spaceId: number, payload: SaveFamilyMemberRequest) {
  return apiPost<FamilyMemberProfileVO>(`/v1/spaces/${spaceId}/family-members`, payload)
}

export function updateFamilyMember(
  spaceId: number,
  memberId: number,
  payload: SaveFamilyMemberRequest,
) {
  return apiPut<FamilyMemberProfileVO>(
    `/v1/spaces/${spaceId}/family-members/${memberId}`,
    payload,
  )
}

export function deleteFamilyMember(spaceId: number, memberId: number) {
  return apiDelete<void>(`/v1/spaces/${spaceId}/family-members/${memberId}`)
}
