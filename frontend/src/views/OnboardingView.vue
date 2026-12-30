<script setup lang="ts">
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import AppIcon from '@/components/AppIcon.vue'
import { useAuthStore } from '@/stores/auth'
import { useFamilyStore } from '@/stores/family'

const router = useRouter()
const authStore = useAuthStore()
const familyStore = useFamilyStore()

const spaceName = ref('')
const showMemberInput = ref(false)
const memberNickname = ref('')
const submitting = ref(false)
const errorText = ref('')

async function handleSubmit() {
  errorText.value = ''
  const trimmedName = spaceName.value.trim()
  if (!trimmedName) {
    errorText.value = '请输入家庭名称'
    return
  }
  if (trimmedName.length > 80) {
    errorText.value = '家庭名称不能超过 80 个字符'
    return
  }

  submitting.value = true
  try {
    await familyStore.createSpace(trimmedName, memberNickname.value)
    ElMessage.success('家庭冰箱已创建')
    await router.replace('/fridge')
  } catch (err) {
    errorText.value = err instanceof Error ? err.message : '创建家庭失败，请稍后重试'
  } finally {
    submitting.value = false
  }
}

async function handleSwitchAccount() {
  await authStore.logout()
  familyStore.reset()
  await router.replace('/login')
}
</script>

<template>
  <main class="onboard-wrap">
    <form class="card card-pad onboard-card" novalidate @submit.prevent="handleSubmit">
      <div class="onboard-brand">
        <span class="onboard-mark">
          <AppIcon name="fridge" :size="20" />
        </span>
        <span class="h-16">鲜厨冰箱</span>
      </div>

      <h1 class="h-26">设置你的家庭冰箱</h1>
      <p class="t-13">填好家庭名称即可开始整理食材库存，也可以顺手添加一位共同用餐的家人。</p>

      <div class="field">
        <label class="field-label" for="ob-family-name">家庭名称</label>
        <input
          id="ob-family-name"
          v-model="spaceName"
          class="input"
          type="text"
          maxlength="80"
          placeholder="例如：林家小厨房"
          required
        />
      </div>

      <div v-if="showMemberInput" class="field">
        <label class="field-label" for="ob-member-name">共同用餐成员昵称（选填）</label>
        <input
          id="ob-member-name"
          v-model="memberNickname"
          class="input"
          type="text"
          maxlength="12"
          placeholder="例如：妈妈、陈默（1 到 12 字）"
        />
      </div>
      <button
        v-else
        type="button"
        class="btn btn-outline add-member-btn"
        @click="showMemberInput = true"
      >
        <AppIcon name="plus" :size="16" /> 添加一位共同用餐成员
      </button>

      <p v-if="errorText" class="field-err" role="alert">{{ errorText }}</p>

      <div class="onboard-actions">
        <button type="button" class="btn btn-ghost" @click="handleSwitchAccount">切换账号</button>
        <button type="submit" class="btn btn-primary" :disabled="submitting">
          {{ submitting ? '创建中...' : '创建并进入冰箱' }}
        </button>
      </div>
    </form>
  </main>
</template>

<style scoped>
.onboard-wrap {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 24px;
  background: var(--bg-canvas);
}

.onboard-card {
  width: 100%;
  max-width: 440px;
  padding: 28px;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.onboard-brand {
  display: flex;
  align-items: center;
  gap: 10px;
}

.onboard-mark {
  width: 34px;
  height: 34px;
  border-radius: var(--radius-m);
  background: var(--glacier);
  color: var(--bg-surface);
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.add-member-btn {
  align-self: flex-start;
}

.onboard-actions {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin-top: 6px;
}
</style>
