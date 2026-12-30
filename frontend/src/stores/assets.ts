import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { getAssetManifest } from '@/api/asset'
import type { AssetEntryVO, AssetManifestVO, AssetMatchVO } from '@/types/domain'

const PARENS_REGEX = /\([^)]*\)|（[^）]*）/g
const WHITESPACE_REGEX = /\s+/g
const MODIFIER_PREFIXES = [
  '新鲜',
  '有机',
  '精选',
  '冷冻',
  '速冻',
  '冰鲜',
  '带皮',
  '去骨',
  '散装',
  '农家',
  '鲜',
  '嫩',
  '老',
  '纯',
  '大',
  '小',
]

interface IndexedCatalog {
  exactMap: Map<string, AssetEntryVO>
  keywords: Array<{ keyword: string; entry: AssetEntryVO }>
}

function cleanToken(raw?: string | null): string {
  if (!raw) return ''
  return raw.replace(PARENS_REGEX, '').replace(WHITESPACE_REGEX, '').trim().toLowerCase()
}

function stripModifierPrefixes(cleaned: string): string {
  let current = cleaned
  let changed = true
  while (changed && current.length > 2) {
    changed = false
    for (const prefix of MODIFIER_PREFIXES) {
      if (current.startsWith(prefix) && current.length - prefix.length >= 2) {
        current = current.slice(prefix.length)
        changed = true
        break
      }
    }
  }
  return current
}

function buildIndex(entries: AssetEntryVO[]): IndexedCatalog {
  const exactMap = new Map<string, AssetEntryVO>()
  const keywords: Array<{ keyword: string; entry: AssetEntryVO }> = []
  for (const entry of entries) {
    for (const kw of entry.keywords) {
      const normalized = cleanToken(kw)
      if (!normalized) continue
      if (!exactMap.has(normalized)) {
        exactMap.set(normalized, entry)
      }
      keywords.push({ keyword: normalized, entry })
    }
  }
  return { exactMap, keywords }
}

function resolveFromIndex(index: IndexedCatalog, rawCandidates: string[]): AssetMatchVO | null {
  const cleanedList: string[] = []
  const strippedList: string[] = []
  for (const raw of rawCandidates) {
    const cleaned = cleanToken(raw)
    if (!cleaned) continue
    cleanedList.push(cleaned)
    const stripped = stripModifierPrefixes(cleaned)
    if (stripped && stripped !== cleaned) {
      strippedList.push(stripped)
    }
  }
  if (cleanedList.length === 0) return null

  for (const candidate of cleanedList) {
    const hit = index.exactMap.get(candidate)
    if (hit) return { imageKey: hit.key, imageUrl: hit.url }
  }
  for (const candidate of strippedList) {
    const hit = index.exactMap.get(candidate)
    if (hit) return { imageKey: hit.key, imageUrl: hit.url }
  }

  let bestEntry: AssetEntryVO | null = null
  let bestLen = 0
  const searchSpace = [...cleanedList, ...strippedList]
  for (const candidate of searchSpace) {
    for (const item of index.keywords) {
      if (item.keyword.length > bestLen && candidate.includes(item.keyword)) {
        bestLen = item.keyword.length
        bestEntry = item.entry
      }
    }
  }
  return bestEntry ? { imageKey: bestEntry.key, imageUrl: bestEntry.url } : null
}

export const useAssetsStore = defineStore('assets', () => {
  const manifest = ref<AssetManifestVO | null>(null)
  const loaded = ref(false)
  const loadingPromise = ref<Promise<void> | null>(null)

  const ingredientIndex = computed(() =>
    buildIndex(manifest.value?.ingredients ?? []),
  )
  const recipeIndex = computed(() => buildIndex(manifest.value?.recipes ?? []))
  const loginHeroUrl = computed(() => manifest.value?.loginHeroUrl || '/assets/login-hero.jpg')

  async function ensureLoaded(): Promise<void> {
    if (loaded.value) return
    if (loadingPromise.value) return loadingPromise.value

    loadingPromise.value = (async () => {
      try {
        manifest.value = await getAssetManifest()
        loaded.value = true
      } catch {
        // 资产清单拉取失败时不阻塞页面主流程，组件将自动回退品类线性图标
      } finally {
        loadingPromise.value = null
      }
    })()

    return loadingPromise.value
  }

  function matchIngredientAsset(name?: string | null, aliases?: string[]): AssetMatchVO | null {
    const candidates: string[] = []
    if (name) candidates.push(name)
    if (aliases?.length) candidates.push(...aliases)
    if (candidates.length === 0) return null
    return resolveFromIndex(ingredientIndex.value, candidates)
  }

  function matchRecipeAsset(dishName?: string | null): AssetMatchVO | null {
    if (!dishName) return null
    return resolveFromIndex(recipeIndex.value, [dishName])
  }

  return {
    manifest,
    loaded,
    loginHeroUrl,
    ensureLoaded,
    matchIngredientAsset,
    matchRecipeAsset,
  }
})
