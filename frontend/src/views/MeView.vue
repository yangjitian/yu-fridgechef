<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import AppIcon from '@/components/AppIcon.vue'
import FamilyAccountPanel from '@/components/family/FamilyAccountPanel.vue'
import FamilyAlertRulesPanel from '@/components/family/FamilyAlertRulesPanel.vue'
import FamilyDictPanel from '@/components/family/FamilyDictPanel.vue'
import FamilyMembersPanel from '@/components/family/FamilyMembersPanel.vue'
import { useAuthStore } from '@/stores/auth'
import { useBasketStore } from '@/stores/basket'
import { useFamilyStore } from '@/stores/family'
import type { IconName } from '@/utils/category'
import SummaryView from '@/views/SummaryView.vue'

type MeSubKey = 'summary' | 'members' | 'rules' | 'dict' | 'account'

interface MenuEntry {
  key: MeSubKey
  label: string
  desc: string
  icon: IconName
}

const MENU_ENTRIES: MenuEntry[] = [
  { key: 'summary', label: '本周小结', desc: '做饭次数与临期节省趋势', icon: 'chart' },
  { key: 'members', label: '家庭成员', desc: '过敏原、忌口与饮食目标', icon: 'user' },
  { key: 'rules', label: '保质期与提醒', desc: '临期天数与邮件提醒开关', icon: 'bell' },
  { key: 'dict', label: '自建食材库', desc: '查看内置或新增常用食材', icon: 'leaf' },
  { key: 'account', label: '账号与安全', desc: '修改昵称与登录密码', icon: 'sliders' },
]

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()
const familyStore = useFamilyStore()
const basketStore = useBasketStore()

const activeSub = computed<MeSubKey | null>(() => {
  const raw = route.query.sub
  if (typeof raw === 'string' && MENU_ENTRIES.some((entry) => entry.key === raw)) {
    return raw as MeSubKey
  }
  return null
})

const activeTitle = computed(() => {
  if (!activeSub.value) return '我的'
  return MENU_ENTRIES.find((item) => item.key === activeSub.value)?.label ?? '我的'
})

const userInitial = computed(() => {
  const name = authStore.user?.nickname || authStore.user?.username || '我'
  return name.slice(0, 1)
})

let desktopMq: MediaQueryList | null = null

function redirectDesktopToFamily() {
  if (!desktopMq?.matches) return
  if (activeSub.value === 'summary') {
    void router.replace('/summary')
    return
  }
  const tab = activeSub.value && activeSub.value !== 'members' ? activeSub.value : undefined
  void router.replace({
    path: '/family',
    query: tab ? { tab } : undefined,
  })
}

onMounted(() => {
  desktopMq = window.matchMedia('(min-width: 768px)')
  redirectDesktopToFamily()
  desktopMq.addEventListener('change', redirectDesktopToFamily)
})

onBeforeUnmount(() => {
  desktopMq?.removeEventListener('change', redirectDesktopToFamily)
  desktopMq = null
})

function openSub(key: MeSubKey) {
  void router.push({ path: '/me', query: { sub: key } })
}

function goBack() {
  void router.push('/me')
}

async function handleLogout() {
  await authStore.logout()
  familyStore.reset()
  basketStore.clear()
  await router.replace('/login')
}
</script>

<template>
  <div class="me-page">
    <!-- 主入口视图 -->
    <template v-if="!activeSub">
      <section class="card card-pad profile-card">
        <span class="profile-avatar h-20">{{ userInitial }}</span>
        <div class="profile-info">
          <div class="profile-name-row">
            <strong class="h-16 truncate">
              {{ authStore.user?.nickname || authStore.user?.username || '家庭用户' }}
            </strong>
            <span v-if="familyStore.currentSpace" class="badge badge-ice">
              {{ familyStore.currentSpace.spaceName }}
            </span>
          </div>
          <div class="t-12 truncate">{{ authStore.user?.email }}</div>
          <div class="t-12 num">
            已配置 {{ familyStore.members.length }} 位共同用餐成员
          </div>
        </div>
      </section>

      <nav class="card menu-card" aria-label="个人与家庭功能入口">
        <button
          v-for="entry in MENU_ENTRIES"
          :key="entry.key"
          type="button"
          class="menu-row"
          @click="openSub(entry.key)"
        >
          <span class="menu-icon">
            <AppIcon :name="entry.icon" :size="18" />
          </span>
          <span class="menu-text">
            <strong class="menu-label">{{ entry.label }}</strong>
            <span class="t-12">{{ entry.desc }}</span>
          </span>
          <AppIcon name="chevRight" :size="17" />
        </button>
      </nav>

      <button type="button" class="btn btn-outline btn-lg logout-btn" @click="handleLogout">
        <AppIcon name="logout" :size="17" /> 退出登录
      </button>
    </template>

    <!-- 子页面视图 -->
    <template v-else>
      <div class="sub-bar">
        <button type="button" class="btn btn-ghost btn-sm back-btn" @click="goBack">
          <AppIcon name="chevLeft" :size="17" /> 返回
        </button>
        <h2 class="h-16">{{ activeTitle }}</h2>
      </div>

      <SummaryView v-if="activeSub === 'summary'" embedded />
      <FamilyMembersPanel v-else-if="activeSub === 'members'" />
      <FamilyAlertRulesPanel v-else-if="activeSub === 'rules'" />
      <FamilyDictPanel v-else-if="activeSub === 'dict'" />
      <FamilyAccountPanel v-else />
    </template>
  </div>
</template>

<style scoped>
.me-page {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.profile-card {
  display: flex;
  align-items: center;
  gap: 14px;
}

.profile-avatar {
  width: 52px;
  height: 52px;
  border-radius: 999px;
  background: var(--glacier);
  color: var(--bg-surface);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.profile-info {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.profile-name-row {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.menu-card {
  overflow: hidden;
  display: flex;
  flex-direction: column;
}

.menu-row {
  display: flex;
  align-items: center;
  gap: 12px;
  width: 100%;
  min-height: 60px;
  padding: 12px 16px;
  text-align: left;
  border-bottom: 1px solid var(--border-subtle);
  color: var(--text-2);
  transition: background-color var(--t-fast) var(--ease);
}

.menu-row:last-child {
  border-bottom: none;
}

.menu-row:active {
  background: var(--bg-ice);
}

.menu-icon {
  width: 34px;
  height: 34px;
  border-radius: var(--radius-m);
  background: var(--bg-ice);
  color: var(--brand);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.menu-text {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.menu-label {
  font-size: 15px;
  font-weight: 600;
  color: var(--text-1);
}

.logout-btn {
  width: 100%;
  color: var(--exp-expired);
  border-color: var(--border-strong);
}

.sub-bar {
  display: flex;
  align-items: center;
  gap: 8px;
  padding-bottom: 4px;
}

.back-btn {
  min-height: 40px;
  padding: 0 10px 0 4px;
  color: var(--brand);
}
</style>
