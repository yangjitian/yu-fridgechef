import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router'
import { useAssetsStore } from '@/stores/assets'
import { useAuthStore } from '@/stores/auth'
import { useFamilyStore } from '@/stores/family'

const routes: RouteRecordRaw[] = [
  {
    path: '/',
    redirect: '/fridge',
  },
  {
    path: '/login',
    name: 'login',
    component: () => import('@/views/LoginView.vue'),
    meta: { title: '登录 · 鲜厨冰箱', public: true, shell: false },
  },
  {
    path: '/onboarding',
    name: 'onboarding',
    component: () => import('@/views/OnboardingView.vue'),
    meta: { title: '设置家庭 · 鲜厨冰箱', shell: false },
  },
  {
    path: '/fridge',
    name: 'fridge',
    component: () => import('@/views/FridgeView.vue'),
    meta: { title: '冰箱 · 鲜厨冰箱' },
  },
  {
    path: '/intake',
    name: 'intake',
    component: () => import('@/views/IntakeView.vue'),
    meta: { title: '速录入库 · 鲜厨冰箱' },
  },
  {
    path: '/plan',
    name: 'plan',
    component: () => import('@/views/PlanView.vue'),
    meta: { title: '今天吃什么 · 鲜厨冰箱' },
  },
  {
    path: '/records',
    name: 'records',
    component: () => import('@/views/RecordsView.vue'),
    meta: { title: '菜谱与记录 · 鲜厨冰箱' },
  },
  {
    path: '/summary',
    name: 'summary',
    component: () => import('@/views/SummaryView.vue'),
    meta: { title: '本周小结 · 鲜厨冰箱' },
  },
  {
    path: '/family',
    name: 'family',
    component: () => import('@/views/FamilyView.vue'),
    meta: { title: '家庭设置 · 鲜厨冰箱' },
  },
  {
    path: '/me',
    name: 'me',
    component: () => import('@/views/MeView.vue'),
    meta: { title: '我的 · 鲜厨冰箱' },
  },
  {
    path: '/:pathMatch(.*)*',
    redirect: '/fridge',
  },
]

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes,
})

router.beforeEach(async (to) => {
  const authStore = useAuthStore()
  const familyStore = useFamilyStore()
  const assetsStore = useAssetsStore()

  // 启动即预拉取一次静态资产清单（公共接口，不阻塞错误）
  void assetsStore.ensureLoaded()

  if (to.meta.public) {
    if (authStore.isAuthenticated) {
      const ok = await authStore.ensureSession()
      if (ok) {
        const space = await familyStore.bootstrapSpace()
        return space ? '/fridge' : '/onboarding'
      }
    }
    return true
  }

  const authenticated = await authStore.ensureSession()
  if (!authenticated) {
    return {
      path: '/login',
      query: to.fullPath && to.fullPath !== '/' ? { redirect: to.fullPath } : undefined,
    }
  }

  const space = await familyStore.bootstrapSpace()
  if (!space && to.path !== '/onboarding') {
    return '/onboarding'
  }
  if (space && to.path === '/onboarding') {
    return '/fridge'
  }
  if (to.path === '/me' && window.matchMedia('(min-width: 768px)').matches) {
    const sub = typeof to.query.sub === 'string' ? to.query.sub : ''
    if (sub === 'summary') {
      return '/summary'
    }
    const validTab = sub === 'rules' || sub === 'dict' || sub === 'account' ? sub : undefined
    return {
      path: '/family',
      query: validTab ? { tab: validTab } : undefined,
    }
  }
  return true
})

router.afterEach((to) => {
  if (typeof to.meta.title === 'string') {
    document.title = to.meta.title
  }
})

export default router
