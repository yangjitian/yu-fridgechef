import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { pageIngredients } from '@/api/ingredient'
import {
  createFamilyMember,
  createFamilySpace,
  deleteFamilyMember,
  listFamilyMembers,
  listMySpaces,
  updateFamilyMember,
  updateFamilySpace,
  type UpdateFamilySpacePayload,
} from '@/api/space'
import { SPACE_ID_STORAGE_KEY } from '@/utils/request'
import type {
  FamilyMemberProfileVO,
  IngredientDictVO,
  SaveFamilyMemberRequest,
  SpaceVO,
} from '@/types/domain'

export const useFamilyStore = defineStore('family', () => {
  const currentSpace = ref<SpaceVO | null>(null)
  const members = ref<FamilyMemberProfileVO[]>([])
  const ingredients = ref<IngredientDictVO[]>([])
  const loaded = ref(false)
  const loading = ref(false)

  const spaceId = computed(() => currentSpace.value?.id ?? null)

  function setSpace(space: SpaceVO | null) {
    currentSpace.value = space
    if (space) {
      localStorage.setItem(SPACE_ID_STORAGE_KEY, String(space.id))
    } else {
      localStorage.removeItem(SPACE_ID_STORAGE_KEY)
    }
  }

  async function refreshMembers() {
    if (!currentSpace.value) {
      members.value = []
      return
    }
    members.value = await listFamilyMembers(currentSpace.value.id)
  }

  async function refreshIngredients() {
    const res = await pageIngredients({
      spaceId: currentSpace.value?.id,
      current: 1,
      size: 100,
    })
    ingredients.value = res.records
  }

  async function bootstrapSpace(force = false): Promise<SpaceVO | null> {
    if (loaded.value && !force && currentSpace.value) {
      return currentSpace.value
    }
    loading.value = true
    try {
      const spaces = await listMySpaces()
      const firstSpace = spaces[0] ?? null
      setSpace(firstSpace)
      if (!firstSpace) {
        members.value = []
        ingredients.value = []
        loaded.value = true
        return null
      }
      await Promise.all([refreshMembers(), refreshIngredients()])
      loaded.value = true
      return firstSpace
    } finally {
      loading.value = false
    }
  }

  async function createSpace(spaceName: string, firstMemberNickname?: string) {
    const created = await createFamilySpace({
      spaceName: spaceName.trim(),
      spaceType: 'FAMILY',
      noticeDays: 7,
      urgentDays: 3,
      emailAlertEnabled: true,
    })
    setSpace(created)
    await refreshMembers()
    if (firstMemberNickname && firstMemberNickname.trim()) {
      await createFamilyMember(created.id, {
        nickname: firstMemberNickname.trim().slice(0, 12),
        allergens: [],
        dislikedIngredients: [],
        healthGoal: 'BALANCED',
      })
      await refreshMembers()
    }
    await refreshIngredients()
    loaded.value = true
    return created
  }

  async function addMember(payload: SaveFamilyMemberRequest) {
    if (!currentSpace.value) return null
    const saved = await createFamilyMember(currentSpace.value.id, payload)
    await refreshMembers()
    return saved
  }

  async function editMember(memberId: number, payload: SaveFamilyMemberRequest) {
    if (!currentSpace.value) return null
    const saved = await updateFamilyMember(currentSpace.value.id, memberId, payload)
    await refreshMembers()
    return saved
  }

  async function removeMember(memberId: number) {
    if (!currentSpace.value) return
    await deleteFamilyMember(currentSpace.value.id, memberId)
    await refreshMembers()
  }

  async function updateSpaceSettings(payload: UpdateFamilySpacePayload) {
    if (!currentSpace.value) return null
    const updated = await updateFamilySpace(currentSpace.value.id, payload)
    setSpace(updated)
    return updated
  }

  function findIngredientById(id?: number | null): IngredientDictVO | undefined {
    if (id == null) return undefined
    return ingredients.value.find((item) => item.id === id)
  }

  function reset() {
    setSpace(null)
    members.value = []
    ingredients.value = []
    loaded.value = false
  }

  return {
    currentSpace,
    spaceId,
    members,
    ingredients,
    loaded,
    loading,
    bootstrapSpace,
    createSpace,
    refreshMembers,
    refreshIngredients,
    addMember,
    editMember,
    removeMember,
    updateSpaceSettings,
    findIngredientById,
    reset,
  }
})
