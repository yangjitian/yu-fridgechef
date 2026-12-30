<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElDialog, ElMessage, ElMessageBox } from 'element-plus'
import AppIcon from '@/components/AppIcon.vue'
import { useFamilyStore } from '@/stores/family'
import type { FamilyMemberProfileVO, HealthGoal } from '@/types/domain'
import { HEALTH_GOAL_META } from '@/utils/category'

const ALLERGEN_PRESETS = ['花生', '海鲜', '牛奶', '鸡蛋', '麸质', '大豆', '坚果']
const DISLIKE_PRESETS = ['香菜', '葱姜蒜', '洋葱', '胡萝卜', '苦瓜', '肥肉', '内脏', '重辣']

const HEALTH_GOAL_OPTIONS = (Object.keys(HEALTH_GOAL_META) as HealthGoal[]).map((key) => ({
  value: key,
  label: HEALTH_GOAL_META[key].label,
  defaultCalories: HEALTH_GOAL_META[key].defaultCalories,
}))

const familyStore = useFamilyStore()

const modalOpen = ref(false)
const editingMember = ref<FamilyMemberProfileVO | null>(null)
const saving = ref(false)
const formError = ref('')

const customAllergen = ref('')
const customDislike = ref('')

const form = reactive<{
  nickname: string
  allergens: string[]
  dislikedIngredients: string[]
  healthGoal: HealthGoal
  dailyCalorieTarget: number
}>({
  nickname: '',
  allergens: [],
  dislikedIngredients: [],
  healthGoal: 'BALANCED',
  dailyCalorieTarget: 2000,
})

const extraAllergens = computed(() =>
  form.allergens.filter((item) => !ALLERGEN_PRESETS.includes(item)),
)

const extraDislikes = computed(() =>
  form.dislikedIngredients.filter((item) => !DISLIKE_PRESETS.includes(item)),
)

onMounted(() => {
  if (familyStore.members.length === 0 && familyStore.spaceId) {
    void familyStore.refreshMembers()
  }
})

function openCreateModal() {
  editingMember.value = null
  form.nickname = ''
  form.allergens = []
  form.dislikedIngredients = []
  form.healthGoal = 'BALANCED'
  form.dailyCalorieTarget = HEALTH_GOAL_META.BALANCED.defaultCalories
  customAllergen.value = ''
  customDislike.value = ''
  formError.value = ''
  modalOpen.value = true
}

function openEditModal(member: FamilyMemberProfileVO) {
  editingMember.value = member
  form.nickname = member.nickname
  form.allergens = [...member.allergens]
  form.dislikedIngredients = [...member.dislikedIngredients]
  form.healthGoal = member.healthGoal
  form.dailyCalorieTarget =
    member.dailyCalorieTarget || HEALTH_GOAL_META[member.healthGoal]?.defaultCalories || 2000
  customAllergen.value = ''
  customDislike.value = ''
  formError.value = ''
  modalOpen.value = true
}

function toggleTag(list: string[], tag: string) {
  const idx = list.indexOf(tag)
  if (idx >= 0) {
    list.splice(idx, 1)
  } else {
    list.push(tag)
  }
}

function appendCustomTag(list: string[], raw: string, clearFn: () => void) {
  const cleaned = raw.trim()
  if (!cleaned) return
  if (cleaned.length > 20) {
    ElMessage.warning('标签长度不能超过 20 个字')
    return
  }
  if (!list.includes(cleaned)) {
    list.push(cleaned)
  }
  clearFn()
}

function selectHealthGoal(goal: HealthGoal) {
  form.healthGoal = goal
  form.dailyCalorieTarget = HEALTH_GOAL_META[goal].defaultCalories
}

async function handleSave() {
  formError.value = ''
  const nickname = form.nickname.trim()
  if (!nickname) {
    formError.value = '请填写成员昵称'
    return
  }
  if (nickname.length > 12) {
    formError.value = '成员昵称不能超过 12 个字'
    return
  }

  const cal = Number(form.dailyCalorieTarget)
  if (!Number.isFinite(cal) || cal < 500 || cal > 6000) {
    formError.value = '每日参考热量需在 500 到 6000 千卡之间'
    return
  }

  saving.value = true
  try {
    const payload = {
      nickname,
      allergens: [...form.allergens],
      dislikedIngredients: [...form.dislikedIngredients],
      healthGoal: form.healthGoal,
      dailyCalorieTarget: Math.round(cal),
    }
    if (editingMember.value) {
      await familyStore.editMember(editingMember.value.id, payload)
      ElMessage.success('已更新成员饮食档案')
    } else {
      await familyStore.addMember(payload)
      ElMessage.success('已添加共同用餐成员')
    }
    modalOpen.value = false
  } catch (err) {
    formError.value = err instanceof Error ? err.message : '保存成员档案失败'
  } finally {
    saving.value = false
  }
}

async function handleDelete(member: FamilyMemberProfileVO) {
  if (member.isMe) return
  try {
    await ElMessageBox.confirm(`确定移除成员「${member.nickname}」吗？`, '移除共同用餐成员', {
      confirmButtonText: '确定移除',
      cancelButtonText: '取消',
      type: 'warning',
    })
  } catch {
    return
  }
  await familyStore.removeMember(member.id)
  ElMessage.success('已移除该成员')
}
</script>

<template>
  <section class="panel-wrap">
    <div class="panel-head">
      <div>
        <h3 class="h-16">共同用餐成员</h3>
        <p class="t-12">配餐勾选成员时，会自动并集避开所有人的过敏原与忌口。</p>
      </div>
      <button type="button" class="btn btn-primary btn-sm" @click="openCreateModal">
        <AppIcon name="plus" :size="15" /> 添加成员
      </button>
    </div>

    <div v-if="familyStore.members.length === 0" class="card empty-state">
      <AppIcon name="user" :size="26" />
      <div class="h-16">还没有共同用餐成员</div>
      <div class="t-13">先添加家人的忌口与饮食目标，配餐时直接勾选</div>
    </div>

    <div v-else class="member-list">
      <article v-for="m in familyStore.members" :key="m.id" class="card card-pad member-card">
        <div class="member-top">
          <div class="member-title-row">
            <strong class="h-16">{{ m.nickname }}</strong>
            <span v-if="m.isMe" class="badge badge-ice">我自己</span>
            <span class="badge badge-fresh">
              {{ HEALTH_GOAL_META[m.healthGoal]?.label ?? '日常均衡' }}
            </span>
            <span class="t-12 num">{{ m.dailyCalorieTarget }} 千卡</span>
          </div>

          <div class="member-actions">
            <button type="button" class="btn btn-outline btn-sm" @click="openEditModal(m)">
              编辑
            </button>
            <button
              v-if="!m.isMe"
              type="button"
              class="btn btn-ghost btn-sm danger-text"
              @click="handleDelete(m)"
            >
              删除
            </button>
          </div>
        </div>

        <div class="tags-summary">
          <span
            v-if="m.allergens.length === 0 && m.dislikedIngredients.length === 0"
            class="t-12"
          >
            没有设置过敏原或忌口食材
          </span>
          <template v-else>
            <span v-for="a in m.allergens" :key="`a-${a}`" class="badge badge-expired">
              过敏：{{ a }}
            </span>
            <span v-for="d in m.dislikedIngredients" :key="`d-${d}`" class="badge badge-urgent">
              不吃：{{ d }}
            </span>
          </template>
        </div>
      </article>
    </div>

    <ElDialog
      v-model="modalOpen"
      :title="editingMember ? `编辑成员：${editingMember.nickname}` : '添加共同用餐成员'"
      width="min(560px, 94vw)"
      destroy-on-close
    >
      <form class="member-form" novalidate @submit.prevent="handleSave">
        <div class="field">
          <label class="field-label" for="fm-nickname">成员昵称（1 到 12 字）</label>
          <input
            id="fm-nickname"
            v-model="form.nickname"
            class="input"
            type="text"
            maxlength="12"
            placeholder="例如：妈妈、小朋友、室友"
            required
          />
        </div>

        <div class="field">
          <span class="field-label">过敏原</span>
          <div class="chips-wrap">
            <button
              v-for="item in ALLERGEN_PRESETS"
              :key="item"
              type="button"
              class="chip"
              :class="{ active: form.allergens.includes(item) }"
              @click="toggleTag(form.allergens, item)"
            >
              {{ item }}
            </button>
            <button
              v-for="item in extraAllergens"
              :key="`ex-a-${item}`"
              type="button"
              class="chip active"
              @click="toggleTag(form.allergens, item)"
            >
              {{ item }} ×
            </button>
          </div>
          <div class="custom-tag-row">
            <input
              v-model="customAllergen"
              class="input input-sm"
              type="text"
              maxlength="20"
              placeholder="输入其他过敏原后点击添加"
              @keydown.enter.prevent="
                appendCustomTag(form.allergens, customAllergen, () => (customAllergen = ''))
              "
            />
            <button
              type="button"
              class="btn btn-outline btn-sm"
              @click="
                appendCustomTag(form.allergens, customAllergen, () => (customAllergen = ''))
              "
            >
              添加
            </button>
          </div>
        </div>

        <div class="field">
          <span class="field-label">不吃 / 忌口食材</span>
          <div class="chips-wrap">
            <button
              v-for="item in DISLIKE_PRESETS"
              :key="item"
              type="button"
              class="chip"
              :class="{ active: form.dislikedIngredients.includes(item) }"
              @click="toggleTag(form.dislikedIngredients, item)"
            >
              {{ item }}
            </button>
            <button
              v-for="item in extraDislikes"
              :key="`ex-d-${item}`"
              type="button"
              class="chip active"
              @click="toggleTag(form.dislikedIngredients, item)"
            >
              {{ item }} ×
            </button>
          </div>
          <div class="custom-tag-row">
            <input
              v-model="customDislike"
              class="input input-sm"
              type="text"
              maxlength="20"
              placeholder="输入其他不吃的食材后点击添加"
              @keydown.enter.prevent="
                appendCustomTag(
                  form.dislikedIngredients,
                  customDislike,
                  () => (customDislike = ''),
                )
              "
            />
            <button
              type="button"
              class="btn btn-outline btn-sm"
              @click="
                appendCustomTag(
                  form.dislikedIngredients,
                  customDislike,
                  () => (customDislike = ''),
                )
              "
            >
              添加
            </button>
          </div>
        </div>

        <div class="field">
          <span class="field-label">饮食目标</span>
          <div class="chips-wrap">
            <button
              v-for="goal in HEALTH_GOAL_OPTIONS"
              :key="goal.value"
              type="button"
              class="chip"
              :class="{ active: form.healthGoal === goal.value }"
              @click="selectHealthGoal(goal.value)"
            >
              {{ goal.label }}
            </button>
          </div>
        </div>

        <div class="field">
          <label class="field-label" for="fm-cal">每日参考热量（千卡）</label>
          <input
            id="fm-cal"
            v-model.number="form.dailyCalorieTarget"
            class="input input-sm"
            type="number"
            min="500"
            max="6000"
            step="50"
          />
        </div>

        <p v-if="formError" class="field-err" role="alert">{{ formError }}</p>

        <div class="modal-ft">
          <button type="button" class="btn btn-outline" @click="modalOpen = false">取消</button>
          <button type="submit" class="btn btn-primary" :disabled="saving">
            {{ saving ? '保存中...' : '保存成员' }}
          </button>
        </div>
      </form>
    </ElDialog>
  </section>
</template>

<style scoped>
.panel-wrap {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.panel-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}

.member-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.member-card {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.member-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  flex-wrap: wrap;
}

.member-title-row {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.member-actions {
  display: flex;
  align-items: center;
  gap: 6px;
}

.danger-text {
  color: var(--exp-expired);
}

.tags-summary {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.member-form {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.chips-wrap {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.custom-tag-row {
  display: flex;
  gap: 8px;
}

.modal-ft {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
  padding-top: 4px;
}
</style>
