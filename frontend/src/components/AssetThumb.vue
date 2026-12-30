<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import AppIcon from '@/components/AppIcon.vue'
import { useAssetsStore } from '@/stores/assets'
import type { CategoryKey } from '@/types/domain'
import { categoryIconOf } from '@/utils/category'

const props = withDefaults(
  defineProps<{
    url?: string | null
    kind?: 'ingredient' | 'recipe'
    name?: string | null
    aliases?: string[]
    category?: CategoryKey | string | null
    size?: '32' | '40' | '44' | '48' | '64' | 'rec-d' | 'rec-m' | 'hero'
    alt?: string
  }>(),
  {
    url: null,
    kind: 'ingredient',
    name: null,
    aliases: () => [],
    category: null,
    size: '40',
    alt: '',
  },
)

const assetsStore = useAssetsStore()
const imgFailed = ref(false)

const resolvedUrl = computed(() => {
  if (props.url) return props.url
  if (!props.name) return null
  if (props.kind === 'recipe') {
    return assetsStore.matchRecipeAsset(props.name)?.imageUrl ?? null
  }
  return assetsStore.matchIngredientAsset(props.name, props.aliases)?.imageUrl ?? null
})

watch(resolvedUrl, () => {
  imgFailed.value = false
})

const fallbackIcon = computed(() => {
  if (props.kind === 'recipe') return 'chef' as const
  return categoryIconOf(props.category)
})

const iconSize = computed(() => {
  if (props.size === '32') return 16
  if (props.size === '64') return 26
  if (props.size === 'rec-d' || props.size === 'rec-m' || props.size === 'hero') return 30
  return 18
})
</script>

<template>
  <span class="thumb" :class="`thumb-${size}`">
    <AppIcon :name="fallbackIcon" :size="iconSize" />
    <img
      v-if="resolvedUrl && !imgFailed"
      :src="resolvedUrl"
      :alt="alt"
      loading="lazy"
      @error="imgFailed = true"
    />
  </span>
</template>
