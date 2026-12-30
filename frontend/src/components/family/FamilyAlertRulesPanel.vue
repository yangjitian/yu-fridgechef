<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { ElMessage, ElSwitch } from 'element-plus'
import { useFamilyStore } from '@/stores/family'

const familyStore = useFamilyStore()

const saving = ref(false)
const saveError = ref('')

const form = reactive({
  spaceName: '',
  noticeDays: 7,
  urgentDays: 3,
  emailAlertEnabled: true,
})

function syncFromSpace() {
  const space = familyStore.currentSpace
  if (!space) return
  form.spaceName = space.spaceName
  form.noticeDays = space.noticeDays
  form.urgentDays = space.urgentDays
  form.emailAlertEnabled = Boolean(space.emailAlertEnabled)
}

watch(
  () => familyStore.currentSpace,
  () => {
    syncFromSpace()
  },
  { immediate: true },
)

const thresholdError = computed(() => {
  const notice = Number(form.noticeDays)
  const urgent = Number(form.urgentDays)
  if (!Number.isInteger(notice) || notice < 2 || notice > 30) {
    return '一般临期提醒天数请填写 2 到 30 之间的整数'
  }
  if (!Number.isInteger(urgent) || urgent < 1 || urgent > 15) {
    return '加急临期提醒天数请填写 1 到 15 之间的整数'
  }
  if (urgent >= notice) {
    return '加急提醒天数必须严格小于一般临期提醒天数'
  }
  return ''
})

async function handleSubmit() {
  saveError.value = ''
  const spaceName = form.spaceName.trim()
  if (!spaceName) {
    saveError.value = '请填写家庭名称'
    return
  }
  if (spaceName.length > 80) {
    saveError.value = '家庭名称不能超过 80 个字符'
    return
  }
  if (thresholdError.value) {
    saveError.value = thresholdError.value
    return
  }

  saving.value = true
  try {
    await familyStore.updateSpaceSettings({
      spaceName,
      spaceType: 'FAMILY',
      noticeDays: Number(form.noticeDays),
      urgentDays: Number(form.urgentDays),
      emailAlertEnabled: Boolean(form.emailAlertEnabled),
    })
    ElMessage.success('保质期与提醒规则已保存')
  } catch (err) {
    saveError.value = err instanceof Error ? err.message : '保存设置失败，请稍后重试'
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <section class="panel-wrap">
    <form class="card card-pad rules-form" novalidate @submit.prevent="handleSubmit">
      <div>
        <h3 class="h-16">保质期与临期提醒规则</h3>
        <p class="t-12">修改提醒天数后，冰箱列表与倒计时标签会立即按新阈值计算。</p>
      </div>

      <div class="field">
        <label class="field-label" for="rule-space-name">家庭名称</label>
        <input
          id="rule-space-name"
          v-model="form.spaceName"
          class="input"
          type="text"
          maxlength="80"
          placeholder="例如：林家小厨房"
          required
        />
      </div>

      <div class="days-grid">
        <div class="field">
          <label class="field-label" for="rule-notice-days">
            临期提醒天数（2 到 30 天）
          </label>
          <input
            id="rule-notice-days"
            v-model.number="form.noticeDays"
            class="input num"
            type="number"
            min="2"
            max="30"
            step="1"
          />
          <span class="t-12">距离过期在此天数内时，标记为「临期提醒」。</span>
        </div>

        <div class="field">
          <label class="field-label" for="rule-urgent-days">
            加急提醒天数（1 到 15 天）
          </label>
          <input
            id="rule-urgent-days"
            v-model.number="form.urgentDays"
            class="input num"
            type="number"
            min="1"
            max="15"
            step="1"
          />
          <span class="t-12">必须小于临期提醒天数，进入后标为「抓紧吃」。</span>
        </div>
      </div>

      <p v-if="thresholdError" class="field-err" role="alert">{{ thresholdError }}</p>

      <div class="switch-row">
        <div>
          <div class="field-label">每日邮件汇总提醒</div>
          <div class="t-12">开启后每天定时把即将过期与已过期食材发送到账号邮箱</div>
        </div>
        <ElSwitch v-model="form.emailAlertEnabled" aria-label="每日邮件汇总提醒" />
      </div>

      <p v-if="saveError && saveError !== thresholdError" class="field-err" role="alert">
        {{ saveError }}
      </p>

      <div class="form-ft">
        <button
          type="submit"
          class="btn btn-primary"
          :disabled="saving || Boolean(thresholdError)"
        >
          {{ saving ? '保存中...' : '保存设置' }}
        </button>
      </div>
    </form>
  </section>
</template>

<style scoped>
.panel-wrap {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.rules-form {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.days-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 14px;
}

.switch-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 12px 14px;
  border-radius: var(--radius-m);
  background: var(--bg-canvas);
  border: 1px solid var(--border-subtle);
}

.form-ft {
  display: flex;
  justify-content: flex-end;
}

@media (max-width: 767px) {
  .days-grid {
    grid-template-columns: 1fr;
  }
}
</style>
