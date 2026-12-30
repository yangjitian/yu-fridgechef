package com.yudi.backend.ai;

import com.yudi.backend.ai.dto.AiMealPlanOutput;
import com.yudi.backend.common.ErrorCode;
import com.yudi.backend.exception.BusinessException;
import com.yudi.backend.vo.dietary.MergedDietaryConstraintsVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Spring AI 动态配餐方案生成器（Structured Output）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MealPlanAiGenerator {

    private final ObjectProvider<ChatClient> chatClientProvider;

    public record InventoryContextItem(
            String ingredientName,
            BigDecimal quantity,
            String unit,
            LocalDate expiryDate,
            long daysRemaining,
            String expiryStatus
    ) {
    }

    /**
     * 基于有效在库批次与合并后的多人忌口约束生成结构化配餐方案。
     */
    public AiMealPlanOutput generate(
            String mealType,
            int dishCount,
            Integer maxCookMinutes,
            boolean preferExpiring,
            String extraRequirement,
            MergedDietaryConstraintsVO constraints,
            List<InventoryContextItem> availableInventory) {
        ChatClient chatClient = chatClientProvider.getIfAvailable();
        if (chatClient == null) {
            log.error("Spring AI ChatClient 未就绪，无法执行动态配餐生成");
            throw new BusinessException(ErrorCode.AI_MEAL_PLAN_FAILED, "智能配餐服务暂不可用，请稍后重试");
        }

        String systemPrompt = buildSystemPrompt(mealType, dishCount, maxCookMinutes, preferExpiring);
        String userPrompt = buildUserPrompt(extraRequirement, constraints, availableInventory);
        try {
            return chatClient.prompt()
                    .system(systemPrompt)
                    .user(userPrompt)
                    .call()
                    .entity(AiMealPlanOutput.class);
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("Spring AI 动态配餐生成失败：mealType={}, dishCount={}, reason={}",
                    mealType, dishCount, e.getMessage(), e);
            throw new BusinessException(ErrorCode.AI_MEAL_PLAN_FAILED,
                    "智能配餐服务暂不可用，请稍后重试", e);
        }
    }

    private static String buildSystemPrompt(
            String mealType, int dishCount, Integer maxCookMinutes, boolean preferExpiring) {
        String timeLimit = maxCookMinutes == null ? "无严格上限" : (maxCookMinutes + " 分钟内");
        String expiringRule = preferExpiring
                ? "优先消化标注为 URGENT（紧急临期）和 NOTICE（关注临期）的食材，减少浪费。"
                : "均衡搭配现有食材即可。";
        return """
                你是智能冰箱配餐营养师，负责根据用户现有冰箱库存与多人饮食约束定制可落地的中文家常配餐方案。
                本次配餐要求：
                1. 餐次：%s，推荐菜品数量：%d 道，单菜/整体烹饪耗时参考：%s。
                2. 临期策略：%s
                3. 安全红线：严禁使用任何“过敏原”“绝对忌口食材”或违背“饮食限制”的食材（包括同源衍生品与隐含调味料），并在 safetyNotes 中明确说明避开了哪些成员忌口与原因。
                4. 菜品 difficulty 必须严格为 EASY / MEDIUM / HARD 之一；ingredients 中 matchStatus 必须为 SUFFICIENT（库存充足）/ PARTIAL（部分缺口）/ MISSING（完全缺失）；shortages 列出相比当前库存缺少的食材名称、缺口数量与单位。
                5. 每道菜提供清晰分步烹饪 steps 与估算营养素（calories、proteinG、fatG、carbsG），并在 totalCalories 汇总总热量。
                """.formatted(mealType, dishCount, timeLimit, expiringRule);
    }

    private static String buildUserPrompt(
            String extraRequirement,
            MergedDietaryConstraintsVO constraints,
            List<InventoryContextItem> availableInventory) {
        StringBuilder sb = new StringBuilder();
        sb.append("【硬约束并集（绝不可违背）】\n");
        sb.append("- 过敏原：").append(constraints.allergens()).append('\n');
        sb.append("- 绝对忌口：").append(constraints.dislikedIngredients()).append('\n');
        sb.append("- 饮食限制：").append(constraints.dietaryRestrictions()).append("\n\n");

        sb.append("【软偏好与营养参考】\n");
        sb.append("- 口味偏好：").append(constraints.tastePreferences()).append('\n');
        sb.append("- 避免烹饪方式：").append(constraints.avoidedCookingMethods()).append('\n');
        sb.append("- 健康目标分布：").append(constraints.healthGoalDistribution()).append('\n');
        sb.append("- 平均每日热量目标：").append(constraints.averageCalorieTarget()).append(" kcal\n\n");

        if (StringUtils.hasText(extraRequirement)) {
            sb.append("【临时额外要求】\n").append(extraRequirement.trim()).append("\n\n");
        }

        sb.append("【当前有效在库食材（已过滤过期食材，按过期时间升序）】\n");
        if (availableInventory.isEmpty()) {
            sb.append("- 当前冰箱暂无有效在库食材，请给出易采购的家常方案并在 shortages 中列出所需采购项。\n");
        } else {
            for (InventoryContextItem item : availableInventory) {
                sb.append("- ").append(item.ingredientName())
                        .append("：").append(item.quantity()).append(' ').append(item.unit())
                        .append("（过期日 ").append(item.expiryDate())
                        .append("，剩余 ").append(item.daysRemaining()).append(" 天，等级 ")
                        .append(item.expiryStatus()).append("）\n");
            }
        }
        return sb.toString();
    }
}
