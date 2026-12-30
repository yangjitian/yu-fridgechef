import { apiGet } from '@/utils/request'
import type { AssetManifestVO, AssetMatchVO } from '@/types/domain'

export function getAssetManifest() {
  return apiGet<AssetManifestVO>('/v1/assets/manifest', { silentError: true })
}

export function resolveAssetUrl(kind: 'ingredient' | 'recipe', name: string) {
  return apiGet<AssetMatchVO>('/v1/assets/resolve', {
    params: { kind, name },
    silentError: true,
  })
}
