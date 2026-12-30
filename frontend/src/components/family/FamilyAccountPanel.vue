<script setup lang="ts">
import { reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import AppIcon from '@/components/AppIcon.vue'
import { changePassword, updateCurrentUser } from '@/api/auth'
import { useAuthStore } from '@/stores/auth'
import { useBasketStore } from '@/stores/basket'
import { useFamilyStore } from '@/stores/family'

const router = useRouter()
const authStore = useAuthStore()
const familyStore = useFamilyStore()
const basketStore = useBasketStore()

const nickname = ref('')
const savingProfile = ref(false)
const profileError = ref('')

const pwdForm = reactive({
  oldPassword: '',
  newPassword: '',
  confirmPassword: '',
})
const savingPwd = ref(false)
const pwdError = ref('')

watch(
  () => authStore.user,
  (u) => {
    nickname.value = u?.nickname || u?.username || ''
  },
  { immediate: true },
)

async function handleSaveNickname() {
  profileError.value = ''
  const trimmed = nickname.value.trim()
  if (!trimmed) {
    profileError.value = '请填写显示昵称'
    return
  }
  if (trimmed.length > 50) {
    profileError.value = '昵称不能超过 50 个字符'
    return
  }

  savingProfile.value = true
  try {
    const updated = await updateCurrentUser({ nickname: trimmed })
    authStore.updateUserLocal(updated)
    await familyStore.refreshMembers().catch(() => null)
    ElMessage.success('已更新个人昵称')
  } catch (err) {
    profileError.value = err instanceof Error ? err.message : '更新昵称失败'
  } finally {
    savingProfile.value = false
  }
}

async function handleChangePassword() {
  pwdError.value = ''
  if (!pwdForm.oldPassword) {
    pwdError.value = '请输入当前密码'
    return
  }
  if (pwdForm.newPassword.length < 6 || pwdForm.newPassword.length > 64) {
    pwdError.value = '新密码长度需在 6 到 64 位之间'
    return
  }
  if (pwdForm.newPassword !== pwdForm.confirmPassword) {
    pwdError.value = '两次输入的新密码不一致'
    return
  }

  savingPwd.value = true
  try {
    await changePassword({
      oldPassword: pwdForm.oldPassword,
      newPassword: pwdForm.newPassword,
    })
    pwdForm.oldPassword = ''
    pwdForm.newPassword = ''
    pwdForm.confirmPassword = ''
    ElMessage.success('登录密码已修改')
  } catch (err) {
    pwdError.value = err instanceof Error ? err.message : '修改密码失败'
  } finally {
    savingPwd.value = false
  }
}

async function handleLogout() {
  await authStore.logout()
  familyStore.reset()
  basketStore.clear()
  await router.replace('/login')
}
</script>

<template>
  <section class="account-wrap">
    <form class="card card-pad acc-card" novalidate @submit.prevent="handleSaveNickname">
      <h3 class="h-16">基础信息</h3>

      <div class="field">
        <label class="field-label" for="acc-email">登录邮箱</label>
        <input
          id="acc-email"
          class="input"
          type="text"
          :value="authStore.user?.email ?? ''"
          readonly
          disabled
        />
      </div>

      <div class="field">
        <label class="field-label" for="acc-nickname">显示昵称</label>
        <input
          id="acc-nickname"
          v-model="nickname"
          class="input"
          type="text"
          maxlength="50"
          placeholder="填写你的昵称"
          required
        />
      </div>

      <p v-if="profileError" class="field-err" role="alert">{{ profileError }}</p>

      <div class="form-ft">
        <button type="submit" class="btn btn-primary" :disabled="savingProfile">
          {{ savingProfile ? '保存中...' : '保存昵称' }}
        </button>
      </div>
    </form>

    <form class="card card-pad acc-card" novalidate @submit.prevent="handleChangePassword">
      <h3 class="h-16">修改登录密码</h3>

      <div class="field">
        <label class="field-label" for="pwd-old">当前密码</label>
        <input
          id="pwd-old"
          v-model="pwdForm.oldPassword"
          class="input"
          type="password"
          autocomplete="current-password"
          placeholder="输入当前使用的密码"
        />
      </div>

      <div class="pwd-grid">
        <div class="field">
          <label class="field-label" for="pwd-new">新密码</label>
          <input
            id="pwd-new"
            v-model="pwdForm.newPassword"
            class="input"
            type="password"
            autocomplete="new-password"
            placeholder="至少 6 位"
          />
        </div>

        <div class="field">
          <label class="field-label" for="pwd-confirm">确认新密码</label>
          <input
            id="pwd-confirm"
            v-model="pwdForm.confirmPassword"
            class="input"
            type="password"
            autocomplete="new-password"
            placeholder="再输入一遍新密码"
          />
        </div>
      </div>

      <p v-if="pwdError" class="field-err" role="alert">{{ pwdError }}</p>

      <div class="form-ft">
        <button type="submit" class="btn btn-outline" :disabled="savingPwd">
          {{ savingPwd ? '提交中...' : '修改密码' }}
        </button>
      </div>
    </form>

    <div class="card card-pad logout-card">
      <div>
        <div class="field-label">退出当前账号</div>
        <div class="t-12">退出后会清理本地登录状态，再次使用需要重新登录</div>
      </div>
      <button type="button" class="btn btn-danger" @click="handleLogout">
        <AppIcon name="logout" :size="16" /> 退出登录
      </button>
    </div>
  </section>
</template>

<style scoped>
.account-wrap {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.acc-card {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.pwd-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}

.form-ft {
  display: flex;
  justify-content: flex-end;
}

.logout-card {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}

@media (max-width: 767px) {
  .pwd-grid {
    grid-template-columns: 1fr;
  }
}
</style>
