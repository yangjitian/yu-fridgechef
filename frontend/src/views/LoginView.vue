<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import AppIcon from '@/components/AppIcon.vue'
import { sendAuthCode } from '@/api/auth'
import { useAssetsStore } from '@/stores/assets'
import { useAuthStore } from '@/stores/auth'
import { useFamilyStore } from '@/stores/family'

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()
const familyStore = useFamilyStore()
const assetsStore = useAssetsStore()

const isRegister = ref(false)
const loginMode = ref<'PASSWORD' | 'EMAIL_CODE'>('PASSWORD')
const submitting = ref(false)
const sendingCode = ref(false)
const heroFailed = ref(false)
const errorText = ref('')
const countdown = ref(0)
let timer: number | null = null

// 登录字段
const account = ref('')
const password = ref('')
const loginEmail = ref('')
const loginCode = ref('')

// 注册字段
const regUsername = ref('')
const regEmail = ref('')
const regCode = ref('')
const regPassword = ref('')
const regNickname = ref('')

const heroUrl = computed(() => assetsStore.loginHeroUrl)

onMounted(() => {
  void assetsStore.ensureLoaded()
})

onBeforeUnmount(() => {
  if (timer !== null) {
    window.clearInterval(timer)
    timer = null
  }
})

function startCountdown() {
  if (timer !== null) {
    window.clearInterval(timer)
  }
  countdown.value = 60
  timer = window.setInterval(() => {
    if (countdown.value <= 1) {
      countdown.value = 0
      if (timer !== null) {
        window.clearInterval(timer)
        timer = null
      }
      return
    }
    countdown.value -= 1
  }, 1000)
}

function isValidEmail(val: string): boolean {
  return /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(val.trim())
}

async function handleSendCode(targetEmail: string, scene: 'LOGIN' | 'REGISTER') {
  errorText.value = ''
  const trimmed = targetEmail.trim()
  if (!isValidEmail(trimmed)) {
    errorText.value = '请先输入格式正确的邮箱地址'
    return
  }
  sendingCode.value = true
  try {
    await sendAuthCode(trimmed, scene)
    ElMessage.success('验证码已发送，请查收邮箱')
    startCountdown()
  } catch (err) {
    errorText.value = err instanceof Error ? err.message : '发送验证码失败'
  } finally {
    sendingCode.value = false
  }
}

async function afterAuthenticated() {
  await assetsStore.ensureLoaded()
  const space = await familyStore.bootstrapSpace(true)
  if (!space) {
    await router.replace('/onboarding')
    return
  }
  const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : ''
  const safeTarget =
    redirect.startsWith('/') && redirect !== '/login' && redirect !== '/onboarding'
      ? redirect
      : '/fridge'
  await router.replace(safeTarget)
}

async function handleSubmit() {
  errorText.value = ''

  if (isRegister.value) {
    const username = regUsername.value.trim()
    const email = regEmail.value.trim()
    const code = regCode.value.trim()
    const pwd = regPassword.value
    const nickname = regNickname.value.trim()

    if (username.length < 3 || username.length > 50) {
      errorText.value = '用户名长度须为 3 到 50 个字符'
      return
    }
    if (!isValidEmail(email)) {
      errorText.value = '请输入格式正确的邮箱地址'
      return
    }
    if (!code) {
      errorText.value = '请输入邮箱验证码'
      return
    }
    if (pwd.length < 6 || pwd.length > 64) {
      errorText.value = '密码长度须为 6 到 64 个字符'
      return
    }

    submitting.value = true
    try {
      await authStore.register({
        username,
        email,
        password: pwd,
        nickname: nickname || undefined,
        code,
      })
      ElMessage.success('注册成功，正在进入冰箱')
      try {
        await authStore.login({
          loginType: 'PASSWORD',
          account: username,
          password: pwd,
        })
        await afterAuthenticated()
      } catch {
        isRegister.value = false
        loginMode.value = 'PASSWORD'
        account.value = username
        password.value = ''
      }
    } catch (err) {
      errorText.value = err instanceof Error ? err.message : '注册失败，请检查输入'
    } finally {
      submitting.value = false
    }
    return
  }

  if (loginMode.value === 'PASSWORD') {
    const acc = account.value.trim()
    if (!acc || !password.value) {
      errorText.value = '请输入账号和密码'
      return
    }
    submitting.value = true
    try {
      await authStore.login({
        loginType: 'PASSWORD',
        account: acc,
        password: password.value,
      })
      await afterAuthenticated()
    } catch (err) {
      errorText.value = err instanceof Error ? err.message : '登录失败，请检查账号或密码'
    } finally {
      submitting.value = false
    }
    return
  }

  const email = loginEmail.value.trim()
  const code = loginCode.value.trim()
  if (!isValidEmail(email) || !code) {
    errorText.value = '请输入有效邮箱和验证码'
    return
  }
  submitting.value = true
  try {
    await authStore.login({
      loginType: 'EMAIL_CODE',
      email,
      code,
    })
    await afterAuthenticated()
  } catch (err) {
    errorText.value = err instanceof Error ? err.message : '验证码登录失败'
  } finally {
    submitting.value = false
  }
}

function toggleMode(registerMode: boolean) {
  isRegister.value = registerMode
  errorText.value = ''
}
</script>

<template>
  <main class="login-wrap">
    <div class="card login-grid">
      <section class="login-hero-box" aria-label="产品简介">
        <img
          v-if="!heroFailed"
          :src="heroUrl"
          alt="明亮厨房台面与新鲜蔬果"
          @error="heroFailed = true"
        />
        <div class="hero-top">
          <span class="badge hero-tag">鲜厨冰箱</span>
          <h2 class="h-32 hero-title">打理冰箱库存，<br />把临期菜先变热饭</h2>
        </div>
        <p class="hero-desc">
          速录入库、保质期分级提醒、按全家人忌口自动避坑推荐菜谱，做完顺手扣减库存。
        </p>
      </section>

      <section class="login-form-panel">
        <div class="brand-head">
          <span class="brand-mark">
            <AppIcon name="fridge" :size="18" />
          </span>
          <span class="h-16">鲜厨冰箱</span>
        </div>

        <h1 class="h-26">{{ isRegister ? '注册新账号' : '登录你的家庭冰箱' }}</h1>

        <div v-if="!isRegister" class="seg login-seg" role="tablist" aria-label="登录方式">
          <button
            type="button"
            role="tab"
            :aria-selected="loginMode === 'PASSWORD'"
            class="seg-btn"
            :class="{ active: loginMode === 'PASSWORD' }"
            @click="loginMode = 'PASSWORD'; errorText = ''"
          >
            密码登录
          </button>
          <button
            type="button"
            role="tab"
            :aria-selected="loginMode === 'EMAIL_CODE'"
            class="seg-btn"
            :class="{ active: loginMode === 'EMAIL_CODE' }"
            @click="loginMode = 'EMAIL_CODE'; errorText = ''"
          >
            验证码登录
          </button>
        </div>

        <form class="auth-form" novalidate @submit.prevent="handleSubmit">
          <template v-if="isRegister">
            <div class="field">
              <label class="field-label" for="reg-username">用户名</label>
              <input
                id="reg-username"
                v-model="regUsername"
                class="input"
                type="text"
                autocomplete="username"
                maxlength="50"
                placeholder="3 到 50 个字符"
                required
              />
            </div>

            <div class="field">
              <label class="field-label" for="reg-email">邮箱</label>
              <input
                id="reg-email"
                v-model="regEmail"
                class="input"
                type="email"
                autocomplete="email"
                placeholder="输入常用邮箱"
                required
              />
            </div>

            <div class="field">
              <label class="field-label" for="reg-code">验证码</label>
              <div class="code-row">
                <input
                  id="reg-code"
                  v-model="regCode"
                  class="input num"
                  type="text"
                  inputmode="numeric"
                  autocomplete="one-time-code"
                  maxlength="16"
                  placeholder="输入邮箱验证码"
                  required
                />
                <button
                  type="button"
                  class="btn btn-outline code-btn"
                  :disabled="sendingCode || countdown > 0"
                  @click="handleSendCode(regEmail, 'REGISTER')"
                >
                  {{ countdown > 0 ? `${countdown} 秒后重发` : sendingCode ? '发送中' : '获取验证码' }}
                </button>
              </div>
            </div>

            <div class="field">
              <label class="field-label" for="reg-pw">设置密码</label>
              <input
                id="reg-pw"
                v-model="regPassword"
                class="input"
                type="password"
                autocomplete="new-password"
                maxlength="64"
                placeholder="6 到 64 位密码"
                required
              />
            </div>

            <div class="field">
              <label class="field-label" for="reg-nick">昵称（选填）</label>
              <input
                id="reg-nick"
                v-model="regNickname"
                class="input"
                type="text"
                autocomplete="nickname"
                maxlength="50"
                placeholder="不填则默认使用用户名"
              />
            </div>
          </template>

          <template v-else-if="loginMode === 'PASSWORD'">
            <div class="field">
              <label class="field-label" for="lg-account">用户名或邮箱</label>
              <input
                id="lg-account"
                v-model="account"
                class="input"
                type="text"
                autocomplete="username"
                placeholder="输入用户名或绑定邮箱"
                required
              />
            </div>
            <div class="field">
              <label class="field-label" for="lg-pw">密码</label>
              <input
                id="lg-pw"
                v-model="password"
                class="input"
                type="password"
                autocomplete="current-password"
                placeholder="输入登录密码"
                required
              />
            </div>
          </template>

          <template v-else>
            <div class="field">
              <label class="field-label" for="lg-otp-email">邮箱</label>
              <input
                id="lg-otp-email"
                v-model="loginEmail"
                class="input"
                type="email"
                autocomplete="email"
                placeholder="输入绑定邮箱"
                required
              />
            </div>
            <div class="field">
              <label class="field-label" for="lg-otp-code">验证码</label>
              <div class="code-row">
                <input
                  id="lg-otp-code"
                  v-model="loginCode"
                  class="input num"
                  type="text"
                  inputmode="numeric"
                  autocomplete="one-time-code"
                  maxlength="16"
                  placeholder="输入邮箱验证码"
                  required
                />
                <button
                  type="button"
                  class="btn btn-outline code-btn"
                  :disabled="sendingCode || countdown > 0"
                  @click="handleSendCode(loginEmail, 'LOGIN')"
                >
                  {{ countdown > 0 ? `${countdown} 秒后重发` : sendingCode ? '发送中' : '获取验证码' }}
                </button>
              </div>
            </div>
          </template>

          <p v-if="errorText" class="field-err" role="alert">{{ errorText }}</p>

          <button type="submit" class="btn btn-primary btn-lg submit-btn" :disabled="submitting">
            {{ submitting ? '处理中...' : isRegister ? '注册并继续' : '登录' }}
          </button>
        </form>

        <div class="t-13 switch-row">
          <template v-if="isRegister">
            已有账号？
            <button type="button" class="link-btn" @click="toggleMode(false)">返回登录</button>
          </template>
          <template v-else>
            还没有账号？
            <button type="button" class="link-btn" @click="toggleMode(true)">注册新账号</button>
          </template>
        </div>
      </section>
    </div>
  </main>
</template>

<style scoped>
.login-wrap {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 24px;
  background: var(--bg-canvas);
}

.login-grid {
  width: 100%;
  max-width: 880px;
  display: grid;
  grid-template-columns: 1fr 1fr;
  overflow: hidden;
}

.login-hero-box {
  position: relative;
  background: var(--glacier);
  color: var(--bg-surface);
  padding: 36px 32px;
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  min-height: 480px;
}

.login-hero-box img {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  object-fit: cover;
  opacity: 0.28;
}

.hero-top,
.hero-desc {
  position: relative;
  z-index: 1;
}

.hero-tag {
  background: rgba(255, 255, 255, 0.16);
  color: var(--bg-surface);
}

.hero-title {
  margin-top: 16px;
}

.hero-desc {
  color: rgba(255, 255, 255, 0.86);
  line-height: 1.6;
}

.login-form-panel {
  padding: 32px;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.brand-head {
  display: flex;
  align-items: center;
  gap: 10px;
}

.brand-mark {
  width: 32px;
  height: 32px;
  border-radius: var(--radius-m);
  background: var(--glacier);
  color: var(--bg-surface);
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.login-seg {
  width: 100%;
  display: grid;
  grid-template-columns: 1fr 1fr;
}

.auth-form {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.code-row {
  display: flex;
  gap: 8px;
}

.code-btn {
  flex-shrink: 0;
}

.submit-btn {
  width: 100%;
  margin-top: 2px;
}

.switch-row {
  text-align: center;
}

.link-btn {
  color: var(--brand);
  font-weight: 600;
}

@media (max-width: 767px) {
  .login-wrap {
    padding: 16px;
  }

  .login-grid {
    grid-template-columns: 1fr;
    max-width: 440px;
  }

  .login-hero-box {
    display: none;
  }

  .login-form-panel {
    padding: 24px 20px;
  }
}
</style>
