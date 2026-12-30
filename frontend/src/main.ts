import { createApp } from 'vue'
import { createPinia } from 'pinia'
import ElementPlus from 'element-plus'
import 'element-plus/dist/index.css'
import './styles/tokens.css'
import './styles/base.css'

import App from './App.vue'
import router from './router'
import { useAuthStore } from './stores/auth'
import { useBasketStore } from './stores/basket'
import { useFamilyStore } from './stores/family'
import { setUnauthorizedHandler } from './utils/request'

const app = createApp(App)
const pinia = createPinia()

app.use(pinia)
app.use(router)
app.use(ElementPlus)

setUnauthorizedHandler(() => {
  const authStore = useAuthStore(pinia)
  const familyStore = useFamilyStore(pinia)
  const basketStore = useBasketStore(pinia)
  authStore.clearAuth()
  familyStore.reset()
  basketStore.clear()

  const current = router.currentRoute.value.fullPath
  if (router.currentRoute.value.path !== '/login') {
    void router.replace({
      path: '/login',
      query: current && current !== '/' ? { redirect: current } : undefined,
    })
  }
})

app.mount('#app')
