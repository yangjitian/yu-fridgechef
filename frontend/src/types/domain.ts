export type CategoryKey =
  | 'VEGETABLE'
  | 'FRUIT'
  | 'MEAT'
  | 'SEAFOOD'
  | 'DAIRY'
  | 'EGG_BEAN'
  | 'GRAIN'
  | 'SEASONING'
  | 'FROZEN_PROCESSED'
  | 'BEVERAGE'
  | 'OTHER'

export type StorageZone = 'FRIDGE' | 'FREEZER' | 'PANTRY'

export type ExpiryStatus = 'EXPIRED' | 'URGENT' | 'NOTICE' | 'FRESH'

export type HealthGoal = 'BALANCED' | 'FAT_LOSS' | 'MUSCLE_GAIN' | 'LOW_SUGAR' | 'LIGHT'

export type MealType = 'BREAKFAST' | 'LUNCH' | 'DINNER' | 'SNACK'

export type DiscardReason = 'EXPIRED' | 'SPOILED' | 'FORGOTTEN' | 'OVERBOUGHT' | 'OTHER'

export type LogChangeType =
  | 'INBOUND'
  | 'COOKING_DEDUCT'
  | 'MANUAL_CONSUME'
  | 'DISCARD'
  | 'ADJUST'

export interface UserVO {
  id: number
  username: string
  email: string
  nickname: string
  avatarUrl: string | null
  role: string
  status: number
  createdAt: string
}

export interface LoginVO {
  token: string
  expireSeconds: number
  user: UserVO
}

export interface SpaceVO {
  id: number
  spaceName: string
  spaceType: 'FAMILY' | 'DORM'
  ownerId: number
  zones: string[]
  noticeDays: number
  urgentDays: number
  emailAlertEnabled: boolean
  myRole: string
  memberCount: number
  createdAt: string
}

export interface FamilyMemberProfileVO {
  id: number
  spaceId: number
  linkedUserId: number | null
  nickname: string
  isMe: boolean
  allergens: string[]
  dislikedIngredients: string[]
  healthGoal: HealthGoal
  dailyCalorieTarget: number
  createdAt: string
  updatedAt: string
}

export interface SaveFamilyMemberRequest {
  nickname: string
  allergens: string[]
  dislikedIngredients: string[]
  healthGoal: HealthGoal
  dailyCalorieTarget?: number
}

export interface AssetEntryVO {
  key: string
  url: string
  keywords: string[]
}

export interface AssetManifestVO {
  baseUrl: string
  loginHeroUrl: string
  ingredients: AssetEntryVO[]
  recipes: AssetEntryVO[]
}

export interface AssetMatchVO {
  imageKey: string | null
  imageUrl: string | null
}

export interface IngredientDictVO {
  id: number
  spaceId: number | null
  standardName: string
  aliases: string[]
  category: CategoryKey
  defaultZone: StorageZone
  defaultShelfLifeDays: number
  defaultUnit: string
  unitGramRatio: number
  caloriesPer100g: number
  proteinPer100g: number
  fatPer100g: number
  carbsPer100g: number
  enabled: boolean
  createdAt: string
  updatedAt: string
  imageKey: string | null
  imageUrl: string | null
}

export interface InventoryItemVO {
  id: number
  spaceId: number
  ingredientId: number | null
  ingredientName: string
  category: CategoryKey
  storageZone: StorageZone
  quantity: number
  initialQuantity: number
  unit: string
  purchaseDate: string
  expiryDate: string
  daysRemaining: number
  expiryStatus: ExpiryStatus
  status: 'IN_STOCK' | 'CONSUMED' | 'DISCARDED'
  sourceType: 'MANUAL' | 'AI_RECEIPT' | 'AI_VOICE' | 'SHOPPING_IMPORT'
  discardReason: DiscardReason | null
  remark: string | null
  version: number
  createdAt: string
  updatedAt: string
  imageKey: string | null
  imageUrl: string | null
}

export interface InboundInventoryItemRequest {
  ingredientId?: number | null
  ingredientName?: string
  category?: CategoryKey
  storageZone: StorageZone
  quantity: number
  unit?: string
  purchaseDate?: string
  expiryDate?: string
  remark?: string
}

export interface UpdateInventoryItemRequest {
  storageZone?: StorageZone
  expiryDate?: string
  quantity?: number
  unit?: string
  remark?: string
}

export interface InventoryLogVO {
  id: number
  spaceId: number
  inventoryItemId: number
  ingredientName: string
  changeType: LogChangeType
  quantityDelta: number
  quantityAfter: number
  unit: string
  expiryStatusAtAction: ExpiryStatus
  refType: string | null
  refId: number | null
  operatorId: number
  remark: string | null
  createdAt: string
}

export interface ExpiryAlertVO {
  id: number
  spaceId: number
  inventoryItemId: number
  ingredientName: string
  alertLevel: 'EXPIRED' | 'URGENT' | 'NOTICE'
  alertDate: string
  daysRemaining: number
  isRead: boolean
  emailSent: boolean
  handledAction: 'NONE' | 'PLANNED' | 'DISCARDED' | 'IGNORED'
  createdAt: string
}

export interface AiParsedDraftItemVO {
  ingredientId: number | null
  rawName: string
  ingredientName: string
  category: CategoryKey
  storageZone: StorageZone
  quantity: number
  unit: string
  purchaseDate: string
  expiryDate: string
  confidence: number
  matchedFromDict: boolean
  note: string | null
  imageKey: string | null
  imageUrl: string | null
}

export interface AiIntakeParseVO {
  recordId: number
  spaceId: number
  inputType: 'RECEIPT_TEXT' | 'VOICE_TEXT'
  status: string
  modelName: string | null
  latencyMs: number | null
  items: AiParsedDraftItemVO[]
}

export interface DishIngredientUsage {
  name: string
  quantity: number
  unit: string
  matchStatus: 'SUFFICIENT' | 'PARTIAL' | 'MISSING'
}

export interface DishShortageItem {
  name: string
  quantity: number
  unit: string
}

export interface MergedDietaryConstraintsVO {
  allergens: string[]
  dislikedIngredients: string[]
  dietaryRestrictions: string[]
  tastePreferences: string[]
  avoidedCookingMethods: string[]
  healthGoalDistribution: Record<string, number>
  averageCalorieTarget: number | null
}

export interface MealPlanDishVO {
  id: number
  mealPlanId: number
  dishName: string
  cookMinutes: number
  difficulty: 'EASY' | 'MEDIUM' | 'HARD'
  servings: number
  ingredients: DishIngredientUsage[]
  expiringUsed: string[]
  shortages: DishShortageItem[]
  steps: string[]
  calories: number
  proteinG: number
  fatG: number
  carbsG: number
  selectedForCook: boolean
  imageKey: string | null
  imageUrl: string | null
}

export interface FifoDeductedBatchVO {
  inventoryItemId: number
  ingredientName: string
  deductedQuantity: number
  quantityAfter: number
  unit: string
  expiryDate: string
}

export interface AppendedShoppingItemVO {
  id: number | null
  ingredientName: string
  quantity: number
  unit: string
  merged: boolean
}

export interface ToolExecutionSummaryVO {
  aiSummary: string
  deductedBatches: FifoDeductedBatchVO[]
  appendedShoppingItems: AppendedShoppingItemVO[]
}

export interface MealPlanDetailVO {
  id: number
  spaceId: number
  createdBy: number
  mealType: MealType
  participantUserIds: number[]
  mergedHardConstraints: MergedDietaryConstraintsVO
  preferExpiring: boolean
  maxCookMinutes: number | null
  extraRequirement: string | null
  planSummary: string | null
  safetyNotes: string | null
  totalCalories: number | null
  status: 'DRAFT' | 'COOKED' | 'CANCELLED'
  toolExecutionSummary: ToolExecutionSummaryVO | null
  dishes: MealPlanDishVO[]
  createdAt: string
}

export interface MealPlanSummaryVO {
  id: number
  spaceId: number
  createdBy: number
  mealType: MealType
  participantUserIds: number[]
  preferExpiring: boolean
  maxCookMinutes: number | null
  extraRequirement: string | null
  planSummary: string | null
  safetyNotes: string | null
  totalCalories: number | null
  status: 'DRAFT' | 'COOKED' | 'CANCELLED'
  createdAt: string
}

export interface CookingRecordVO {
  id: number
  spaceId: number
  mealPlanId: number | null
  dishName: string
  operatorId: number
  servings: number
  calories: number
  proteinG: number
  fatG: number
  carbsG: number
  deductedItems: FifoDeductedBatchVO[]
  shortageItems: AppendedShoppingItemVO[]
  rating: number | null
  notes: string | null
  cookedAt: string
  imageKey: string | null
  imageUrl: string | null
}

export interface ConfirmCookResultVO {
  planId: number
  status: string
  aiSummary: string
  deductedBatches: FifoDeductedBatchVO[]
  appendedShoppingItems: AppendedShoppingItemVO[]
  cookingRecords: CookingRecordVO[]
}

export interface RecipeNutritionVO {
  calories: number
  proteinG: number
  fatG: number
  carbsG: number
}

export interface FavoriteRecipeVO {
  id: number
  spaceId: number
  dishName: string
  cookMinutes: number
  difficulty: 'EASY' | 'MEDIUM' | 'HARD'
  ingredients: DishIngredientUsage[]
  steps: string[]
  nutrition: RecipeNutritionVO
  tags: string[]
  sourceMealPlanId: number | null
  createdBy: number
  createdAt: string
  imageKey: string | null
  imageUrl: string | null
}

export interface DirectCookResultVO {
  deductedBatches: FifoDeductedBatchVO[]
  shortageItems: AppendedShoppingItemVO[]
  cookingRecord: CookingRecordVO
  imageKey: string | null
  imageUrl: string | null
}

export interface ConsumptionTrendVO {
  days: number
  dates: string[]
  inboundCounts: number[]
  consumeCounts: number[]
  discardCounts: number[]
  totalInboundCount: number
  totalConsumeCount: number
  totalDiscardCount: number
}

export interface WasteNamedCountVO {
  name: string
  count: number
}

export interface WasteAnalysisVO {
  days: number
  consumedBatchCount: number
  discardedBatchCount: number
  wasteRate: number
  expiringRescueCount: number
  expiringRescueRate: number
  discardReasonDistribution: WasteNamedCountVO[]
  topWastedIngredients: WasteNamedCountVO[]
}

export interface RecipeRankVO {
  dishName: string
  cookCount: number
  avgRating: number | null
}

export interface RecipeCategoryShareVO {
  category: CategoryKey
  count: number
  percentage: number
}

export interface DailyNutritionTrendVO {
  dates: string[]
  calories: number[]
  proteinG: number[]
  fatG: number[]
  carbsG: number[]
}

export interface RecipePreferenceVO {
  days: number
  topRecipes: RecipeRankVO[]
  categoryConsumption: RecipeCategoryShareVO[]
  dailyNutritionTrend: DailyNutritionTrendVO
  totalCookCount: number
}
