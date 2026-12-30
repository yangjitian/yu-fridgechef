<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import { ElConfigProvider } from 'element-plus'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import AppShell from '@/components/AppShell.vue'

const route = useRoute()
const showShell = computed(() => route.meta.shell !== false)
</script>

<template>
  <ElConfigProvider :locale="zhCn">
    <AppShell v-if="showShell">
      <RouterView />
    </AppShell>
    <RouterView v-else />
  </ElConfigProvider>
</template>
