import type {
  CategoryKey,
  DiscardReason,
  HealthGoal,
  LogChangeType,
  MealType,
  StorageZone,
} from '@/types/domain'

export type IconName =
  | 'fridge'
  | 'snow'
  | 'box'
  | 'chef'
  | 'receipt'
  | 'book'
  | 'chart'
  | 'sliders'
  | 'user'
  | 'bell'
  | 'plus'
  | 'search'
  | 'clock'
  | 'alert'
  | 'xcircle'
  | 'checkCircle'
  | 'star'
  | 'mic'
  | 'history'
  | 'trash'
  | 'edit'
  | 'close'
  | 'chevLeft'
  | 'chevRight'
  | 'chevDown'
  | 'refresh'
  | 'more'
  | 'leaf'
  | 'flame'
  | 'check'
  | 'logout'

export const CATEGORY_OPTIONS: Array<{ value: CategoryKey; label: string }> = [
  { value: 'VEGETABLE', label: '蔬菜菌菇' },
  { value: 'FRUIT', label: '新鲜水果' },
  { value: 'MEAT', label: '肉禽蛋奶' },
  { value: 'SEAFOOD', label: '水产海鲜' },
  { value: 'DAIRY', label: '乳制品' },
  { value: 'EGG_BEAN', label: '蛋与豆制品' },
  { value: 'GRAIN', label: '主食谷物' },
  { value: 'SEASONING', label: '粮油调味' },
  { value: 'FROZEN_PROCESSED', label: '速冻半成品' },
  { value: 'BEVERAGE', label: '饮品' },
  { value: 'OTHER', label: '其他' },
]

export const ZONE_META: Record<StorageZone, { label: string; icon: IconName }> = {
  FRIDGE: { label: '冷藏', icon: 'fridge' },
  FREEZER: { label: '冷冻', icon: 'snow' },
  PANTRY: { label: '常温', icon: 'box' },
}

export const HEALTH_GOAL_META: Record<HealthGoal, { label: string; defaultCalories: number }> = {
  BALANCED: { label: '日常均衡', defaultCalories: 2000 },
  FAT_LOSS: { label: '轻盈减脂', defaultCalories: 1650 },
  MUSCLE_GAIN: { label: '增肌高蛋白', defaultCalories: 2400 },
  LOW_SUGAR: { label: '低糖控糖', defaultCalories: 1800 },
  LIGHT: { label: '温和清淡', defaultCalories: 1850 },
}

export const DISCARD_REASON_OPTIONS: Array<{ value: DiscardReason; label: string }> = [
  { value: 'EXPIRED', label: '过期了' },
  { value: 'SPOILED', label: '变质了' },
  { value: 'FORGOTTEN', label: '忘了吃' },
  { value: 'OVERBOUGHT', label: '买多了' },
  { value: 'OTHER', label: '其他原因' },
]

export const LOG_CHANGE_LABELS: Record<LogChangeType, string> = {
  INBOUND: '入库',
  COOKING_DEDUCT: '做菜扣减',
  MANUAL_CONSUME: '吃掉',
  DISCARD: '扔掉',
  ADJUST: '调整数量',
}

export const MEAL_TYPE_OPTIONS: Array<{ value: MealType; label: string }> = [
  { value: 'BREAKFAST', label: '早餐' },
  { value: 'LUNCH', label: '午餐' },
  { value: 'DINNER', label: '晚餐' },
  { value: 'SNACK', label: '加餐' },
]

export function categoryLabel(cat?: CategoryKey | string | null): string {
  const found = CATEGORY_OPTIONS.find((c) => c.value === cat)
  return found ? found.label : '其他'
}

export function categoryIconOf(cat?: CategoryKey | string | null): IconName {
  if (cat === 'MEAT' || cat === 'SEAFOOD') return 'flame'
  if (cat === 'DAIRY' || cat === 'BEVERAGE') return 'fridge'
  if (cat === 'FROZEN_PROCESSED') return 'snow'
  if (cat === 'GRAIN' || cat === 'SEASONING') return 'box'
  return 'leaf'
}

export function difficultyLabel(diff?: string | null): string {
  if (diff === 'EASY') return '新手友好'
  if (diff === 'MEDIUM') return '家常进阶'
  if (diff === 'HARD') return '精细料理'
  return '家常快手'
}

export function zoneLabel(zone?: StorageZone | string | null): string {
  if (zone === 'FRIDGE' || zone === 'FREEZER' || zone === 'PANTRY') {
    return ZONE_META[zone].label
  }
  return '冷藏'
}

export function zoneIconOf(zone?: StorageZone | string | null): IconName {
  if (zone === 'FRIDGE' || zone === 'FREEZER' || zone === 'PANTRY') {
    return ZONE_META[zone].icon
  }
  return 'fridge'
}
