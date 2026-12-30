<script setup lang="ts">
import { ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import FamilyAccountPanel from '@/components/family/FamilyAccountPanel.vue'
import FamilyAlertRulesPanel from '@/components/family/FamilyAlertRulesPanel.vue'
import FamilyDictPanel from '@/components/family/FamilyDictPanel.vue'
import FamilyMembersPanel from '@/components/family/FamilyMembersPanel.vue'

type FamilyTab = 'members' | 'rules' | 'dict' | 'account'

const TABS: Array<{ key: FamilyTab; label: string }> = [
  { key: 'members', label: '家庭成员' },
  { key: 'rules', label: '保质期与提醒' },
  { key: 'dict', label: '自建食材库' },
  { key: 'account', label: '账号与安全' },
]

const route = useRoute()
const router = useRouter()

function parseTab(raw: unknown): FamilyTab {
  if (typeof raw === 'string' && TABS.some((t) => t.key === raw)) {
    return raw as FamilyTab
  }
  return 'members'
}

const activeTab = ref<FamilyTab>(parseTab(route.query.tab))

watch(
  () => route.query.tab,
  (nextTab) => {
    activeTab.value = parseTab(nextTab)
  },
)

function selectTab(tab: FamilyTab) {
  activeTab.value = tab
  void router.replace({
    path: '/family',
    query: tab === 'members' ? undefined : { tab },
  })
}
</script>

<template>
  <div class="family-page">
    <div class="family-tabs-bar">
      <div class="seg family-seg" role="tablist" aria-label="家庭设置分类">
        <button
          v-for="tab in TABS"
          :id="`family-tab-${tab.key}`"
          :key="tab.key"
          type="button"
          class="seg-btn"
          :class="{ active: activeTab === tab.key }"
          role="tab"
          :aria-selected="activeTab === tab.key"
          :aria-controls="`family-panel-${tab.key}`"
          @click="selectTab(tab.key)"
        >
          {{ tab.label }}
        </button>
      </div>
    </div>

    <div
      v-if="activeTab === 'members'"
      id="family-panel-members"
      role="tabpanel"
      aria-labelledby="family-tab-members"
    >
      <FamilyMembersPanel />
    </div>

    <div
      v-else-if="activeTab === 'rules'"
      id="family-panel-rules"
      role="tabpanel"
      aria-labelledby="family-tab-rules"
    >
      <FamilyAlertRulesPanel />
    </div>

    <div
      v-else-if="activeTab === 'dict'"
      id="family-panel-dict"
      role="tabpanel"
      aria-labelledby="family-tab-dict"
    >
      <FamilyDictPanel />
    </div>

    <div
      v-else
      id="family-panel-account"
      role="tabpanel"
      aria-labelledby="family-tab-account"
    >
      <FamilyAccountPanel />
    </div>
  </div>
</template>

<style scoped>
.family-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.family-tabs-bar {
  display: flex;
  align-items: center;
  overflow-x: auto;
}

.family-seg {
  flex-wrap: wrap;
}
</style>
