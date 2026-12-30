<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import AppIcon from '@/components/AppIcon.vue'
import AlertsDrawer from '@/components/AlertsDrawer.vue'
import { pageExpiryAlerts } from '@/api/inventory'
import { useAuthStore } from '@/stores/auth'
import { useBasketStore } from '@/stores/basket'
import { useFamilyStore } from '@/stores/family'
import type { IconName } from '@/utils/category'

interface NavItem {
  path: string
  label: string
  icon: IconName
}

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()
const familyStore = useFamilyStore()
const basketStore = useBasketStore()

const searchKeyword = ref('')
const alertsOpen = ref(false)
const unreadAlerts = ref(0)
const userMenuOpen = ref(false)
const userMenuRef = ref<HTMLElement | null>(null)

const DESKTOP_NAV: NavItem[] = [
  { path: '/fridge', label: '冰箱', icon: 'fridge' },
  { path: '/intake', label: '速录入库', icon: 'receipt' },
  { path: '/plan', label: '今天吃什么', icon: 'chef' },
  { path: '/records', label: '菜谱与记录', icon: 'book' },
  { path: '/summary', label: '本周小结', icon: 'chart' },
  { path: '/family', label: '家庭设置', icon: 'sliders' },
]

const PAGE_TITLES: Record<string, string> = {
  '/fridge': '冰箱',
  '/intake': '速录入库',
  '/plan': '今天吃什么',
  '/records': '菜谱与记录',
  '/summary': '本周小结',
  '/family': '家庭设置',
  '/me': '我的',
}

const ME_SUB_TITLES: Record<string, string> = {
  summary: '本周小结',
  members: '家庭成员',
  rules: '保质期与提醒',
  dict: '自建食材库',
  account: '账号与安全',
}

const currentTitle = computed(() => {
  if (route.path === '/me' && typeof route.query.sub === 'string') {
    return ME_SUB_TITLES[route.query.sub] ?? '我的'
  }
  return PAGE_TITLES[route.path] ?? '鲜厨冰箱'
})
const userInitial = computed(() => {
  const name = authStore.user?.nickname || authStore.user?.username || '我'
  return name.slice(0, 1)
})

async function refreshUnreadAlerts() {
  const spaceId = familyStore.spaceId
  if (!spaceId) {
    unreadAlerts.value = 0
    return
  }
  try {
    const res = await pageExpiryAlerts(spaceId, { current: 1, size: 50 })
    unreadAlerts.value = res.records.filter((a) => !a.isRead).length
  } catch {
    // 忽略未读角标轮询失败
  }
}

watch(
  () => familyStore.spaceId,
  () => {
    void refreshUnreadAlerts()
  },
)

function handleDocClick(e: MouseEvent) {
  if (!userMenuOpen.value || !userMenuRef.value) return
  if (!userMenuRef.value.contains(e.target as Node)) {
    userMenuOpen.value = false
  }
}

function handleEscKey(e: KeyboardEvent) {
  if (e.key === 'Escape' && userMenuOpen.value) {
    userMenuOpen.value = false
  }
}

onMounted(() => {
  void refreshUnreadAlerts()
  document.addEventListener('click', handleDocClick)
  document.addEventListener('keydown', handleEscKey)
})

onBeforeUnmount(() => {
  document.removeEventListener('click', handleDocClick)
  document.removeEventListener('keydown', handleEscKey)
})

function submitTopSearch() {
  const q = searchKeyword.value.trim()
  void router.push({ path: '/fridge', query: q ? { q } : undefined })
}

async function handleLogout() {
  userMenuOpen.value = false
  await authStore.logout()
  familyStore.reset()
  basketStore.clear()
  await router.replace('/login')
}
</script>

<template>
  <div class="app-shell">
    <!-- 桌面端左侧固定导航 -->
    <aside class="d-side" aria-label="主导航">
      <div class="d-brand">
        <span class="d-brand-mark">
          <AppIcon name="fridge" :size="20" />
        </span>
        <div>
          <div class="h-16">鲜厨冰箱</div>
          <div v-if="familyStore.currentSpace" class="t-12 truncate family-sub">
            {{ familyStore.currentSpace.spaceName }}
          </div>
        </div>
      </div>

      <nav class="d-nav" aria-label="桌面功能导航">
        <RouterLink
          v-for="item in DESKTOP_NAV"
          :key="item.path"
          :to="item.path"
          class="d-nav-item"
          :class="{ active: route.path === item.path }"
        >
          <AppIcon :name="item.icon" :size="18" />
          <span>{{ item.label }}</span>
        </RouterLink>
      </nav>
    </aside>

    <!-- 主容器（桌面顶栏 + 移动端应用栏 + 内容区） -->
    <div class="main-wrap">
      <!-- 桌面顶栏 -->
      <header class="d-topbar">
        <h1 class="h-20">{{ currentTitle }}</h1>

        <div class="d-topbar-right">
          <form class="top-search" role="search" @submit.prevent="submitTopSearch">
            <span class="top-search-icon">
              <AppIcon name="search" :size="15" />
            </span>
            <input
              v-model="searchKeyword"
              class="input input-sm top-search-input"
              type="search"
              aria-label="在冰箱里搜索食材"
              placeholder="搜冰箱里的食材，回车跳转"
            />
          </form>

          <button
            type="button"
            class="btn btn-ghost btn-icon rel"
            aria-label="临期提醒"
            @click="alertsOpen = true"
          >
            <AppIcon name="bell" :size="19" />
            <span v-if="unreadAlerts > 0" class="bell-dot num">{{
              unreadAlerts > 99 ? '99+' : unreadAlerts
            }}</span>
          </button>

          <div ref="userMenuRef" class="rel">
            <button
              type="button"
              class="user-pill"
              :aria-expanded="userMenuOpen"
              aria-label="账号菜单"
              @click="userMenuOpen = !userMenuOpen"
            >
              <span class="user-avatar">{{ userInitial }}</span>
              <span class="t-13 truncate user-name">{{
                authStore.user?.nickname || authStore.user?.username || '家庭用户'
              }}</span>
              <AppIcon name="chevDown" :size="14" />
            </button>

            <div v-if="userMenuOpen" class="dropdown" role="menu">
              <RouterLink
                to="/family"
                class="dropdown-item"
                role="menuitem"
                @click="userMenuOpen = false"
              >
                <AppIcon name="sliders" :size="15" />
                <span>家庭设置</span>
              </RouterLink>
              <button
                type="button"
                class="dropdown-item danger-item"
                role="menuitem"
                @click="handleLogout"
              >
                <AppIcon name="logout" :size="15" />
                <span>退出登录</span>
              </button>
            </div>
          </div>
        </div>
      </header>

      <!-- 移动端顶栏 -->
      <header class="m-appbar">
        <div class="m-appbar-left">
          <span class="d-brand-mark m-brand-mark">
            <AppIcon name="fridge" :size="17" />
          </span>
          <h1 class="h-16">{{ currentTitle }}</h1>
        </div>
        <button
          type="button"
          class="btn btn-ghost btn-icon rel m-touch-btn"
          aria-label="临期提醒"
          @click="alertsOpen = true"
        >
          <AppIcon name="bell" :size="20" />
          <span v-if="unreadAlerts > 0" class="bell-dot num">{{
            unreadAlerts > 99 ? '99+' : unreadAlerts
          }}</span>
        </button>
      </header>

      <main class="page-content">
        <slot />
      </main>
    </div>

    <!-- 移动端底部 5 格导航栏 -->
    <nav class="m-tabbar" aria-label="移动底部导航">
      <RouterLink to="/fridge" class="m-tab" :class="{ active: route.path === '/fridge' }">
        <AppIcon name="fridge" :size="20" />
        <span>冰箱</span>
      </RouterLink>
      <RouterLink to="/plan" class="m-tab" :class="{ active: route.path === '/plan' }">
        <AppIcon name="chef" :size="20" />
        <span>推荐</span>
      </RouterLink>
      <RouterLink to="/intake" class="m-tab" aria-label="速录入库">
        <span class="m-tab-plus">
          <AppIcon name="plus" :size="22" />
        </span>
      </RouterLink>
      <RouterLink to="/records" class="m-tab" :class="{ active: route.path === '/records' }">
        <AppIcon name="book" :size="20" />
        <span>记录</span>
      </RouterLink>
      <RouterLink to="/me" class="m-tab" :class="{ active: route.path === '/me' }">
        <AppIcon name="user" :size="20" />
        <span>我的</span>
      </RouterLink>
    </nav>

    <AlertsDrawer v-model="alertsOpen" @updated="unreadAlerts = $event" />
  </div>
</template>

<style scoped>
.app-shell {
  min-height: 100vh;
  display: grid;
  grid-template-columns: 224px minmax(0, 1fr);
}

.d-side {
  position: sticky;
  top: 0;
  height: 100vh;
  background: var(--bg-surface);
  border-right: 1px solid var(--border-subtle);
  padding: 20px 12px;
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.d-brand {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 0 8px;
}

.family-sub {
  max-width: 140px;
}

.d-brand-mark {
  width: 36px;
  height: 36px;
  border-radius: var(--radius-m);
  background: var(--glacier);
  color: var(--bg-surface);
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.d-nav {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.d-nav-item {
  display: flex;
  align-items: center;
  gap: 10px;
  width: 100%;
  height: 40px;
  padding: 0 12px;
  border-radius: var(--radius-m);
  font-size: 14px;
  font-weight: 500;
  color: var(--text-2);
  text-decoration: none;
  transition:
    background-color var(--t-fast) var(--ease),
    color var(--t-fast) var(--ease);
}

.d-nav-item:hover {
  background: var(--bg-canvas);
  color: var(--text-1);
}

.d-nav-item.active {
  background: var(--bg-ice);
  color: var(--brand);
  font-weight: 600;
}

.main-wrap {
  display: flex;
  flex-direction: column;
  min-width: 0;
}

.d-topbar {
  position: sticky;
  top: 0;
  z-index: 30;
  height: 64px;
  background: var(--bg-surface);
  border-bottom: 1px solid var(--border-subtle);
  padding: 0 24px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}

.d-topbar-right {
  display: flex;
  align-items: center;
  gap: 12px;
}

.top-search {
  position: relative;
  width: 240px;
}

.top-search-icon {
  position: absolute;
  left: 10px;
  top: 9px;
  color: var(--text-3);
  pointer-events: none;
}

.top-search-input {
  padding-left: 32px;
}

.rel {
  position: relative;
}

.bell-dot {
  position: absolute;
  top: 2px;
  right: 2px;
  min-width: 16px;
  height: 16px;
  padding: 0 4px;
  border-radius: 999px;
  background: var(--exp-expired);
  color: var(--bg-surface);
  font-size: 11px;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
  border: 2px solid var(--bg-surface);
}

.user-pill {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  height: 36px;
  padding: 0 10px 0 4px;
  border-radius: var(--radius-xl);
  border: 1px solid var(--border-subtle);
  background: var(--bg-surface);
}

.user-pill:hover {
  border-color: var(--brand);
  background: var(--bg-canvas);
}

.user-avatar {
  width: 28px;
  height: 28px;
  border-radius: 50%;
  background: var(--glacier);
  color: var(--bg-surface);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
  font-weight: 700;
}

.user-name {
  max-width: 96px;
  color: var(--text-1);
  font-weight: 500;
}

.dropdown {
  position: absolute;
  top: calc(100% + 6px);
  right: 0;
  min-width: 168px;
  z-index: 60;
  background: var(--bg-surface);
  border: 1px solid var(--border-subtle);
  border-radius: var(--radius-m);
  box-shadow: var(--shadow-2);
  padding: 6px;
}

.dropdown-item {
  width: 100%;
  padding: 8px 10px;
  border-radius: var(--radius-s);
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
  color: var(--text-1);
  text-decoration: none;
  text-align: left;
}

.dropdown-item:hover {
  background: var(--bg-ice);
}

.danger-item {
  color: var(--exp-expired);
}

.page-content {
  width: 100%;
  max-width: 1180px;
  margin: 0 auto;
  padding: 24px 24px 56px;
}

.m-appbar,
.m-tabbar {
  display: none;
}

@media (max-width: 767px) {
  .app-shell {
    display: flex;
    flex-direction: column;
    min-height: 100vh;
  }

  .d-side,
  .d-topbar {
    display: none;
  }

  .m-appbar {
    position: sticky;
    top: 0;
    z-index: 30;
    height: 56px;
    padding: 0 16px;
    background: var(--bg-surface);
    border-bottom: 1px solid var(--border-subtle);
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 12px;
  }

  .m-appbar-left {
    display: flex;
    align-items: center;
    gap: 10px;
  }

  .m-brand-mark {
    width: 30px;
    height: 30px;
  }

  .m-touch-btn {
    width: 44px;
    height: 44px;
  }

  .page-content {
    padding: 14px 16px 88px;
  }

  .m-tabbar {
    position: fixed;
    left: 0;
    right: 0;
    bottom: 0;
    z-index: 40;
    height: 64px;
    background: var(--bg-surface);
    border-top: 1px solid var(--border-subtle);
    display: grid;
    grid-template-columns: repeat(5, 1fr);
    align-items: center;
    padding: 0 4px;
  }

  .m-tab {
    display: flex;
    flex-direction: column;
    align-items: center;
    justify-content: center;
    gap: 3px;
    min-height: 48px;
    font-size: 12px;
    color: var(--text-3);
    font-weight: 500;
    text-decoration: none;
  }

  .m-tab.active {
    color: var(--brand);
    font-weight: 600;
  }

  .m-tab-plus {
    width: 44px;
    height: 44px;
    border-radius: 50%;
    margin: -14px auto 0;
    background: var(--brand);
    color: var(--bg-surface);
    display: flex;
    align-items: center;
    justify-content: center;
    box-shadow: var(--shadow-2);
  }
}
</style>
