import { computed, ref } from 'vue'
import { defineStore } from 'pinia'

export const useBasketStore = defineStore('basket', () => {
  const pinnedNames = ref<string[]>([])

  const count = computed(() => pinnedNames.value.length)

  function has(name: string): boolean {
    return pinnedNames.value.includes(name)
  }

  function add(name: string) {
    const trimmed = name.trim()
    if (!trimmed || has(trimmed)) return
    pinnedNames.value = [...pinnedNames.value, trimmed]
  }

  function remove(name: string) {
    pinnedNames.value = pinnedNames.value.filter((item) => item !== name)
  }

  function toggle(name: string) {
    const trimmed = name.trim()
    if (!trimmed) return
    if (has(trimmed)) {
      remove(trimmed)
    } else {
      add(trimmed)
    }
  }

  function clear() {
    pinnedNames.value = []
  }

  function setNames(names: string[]) {
    const next: string[] = []
    for (const raw of names) {
      const trimmed = raw.trim()
      if (trimmed && !next.includes(trimmed)) {
        next.push(trimmed)
      }
    }
    pinnedNames.value = next
  }

  function pruneAgainstUsable(usableNames: Set<string>) {
    pinnedNames.value = pinnedNames.value.filter((name) => usableNames.has(name))
  }

  return {
    pinnedNames,
    count,
    has,
    add,
    remove,
    toggle,
    clear,
    setNames,
    pruneAgainstUsable,
  }
})
