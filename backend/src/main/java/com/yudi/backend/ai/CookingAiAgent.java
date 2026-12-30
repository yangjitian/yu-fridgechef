package com.yudi.backend.ai;

import com.yudi.backend.common.ErrorCode;
import com.yudi.backend.entity.MealPlan;
import com.yudi.backend.entity.MealPlanDish;
import com.yudi.backend.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Spring AI Tool Calling 确认烹饪执行 Agent。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CookingAiAgent {

    private final ObjectProvider<ChatClient> chatClientProvider;

    /**
     * 驱动大模型通过已挂载的 {@link CookingTools} 完成实时核库、FIFO 扣减与缺料写入采购清单。
     */
    public String executeConfirmCook(MealPlan plan, List<MealPlanDish> selectedDishes, CookingTools tools) {
        ChatClient chatClient = chatClientProvider.getIfAvailable();
        if (chatClient == null) {
            log.error("Spring AI ChatClient 未就绪，无法执行确认烹饪 Tool Calling");
            throw new BusinessException(ErrorCode.AI_MEAL_PLAN_FAILED, "确认烹饪执行服务暂不可用，请稍后重试");
        }

        String systemPrompt = """
                你是智能冰箱烹饪执行调度助手。用户已确认开始烹饪，请严格按顺序调用提供的工具完成库存扣减与采购补货：
                1. 首先调用 querySpaceInventory 查看当前空间实时有效在库食材；
                2. 针对每道确认制作的菜品所需食材，逐项调用 deductInventoryFifo 执行先过期先扣减；
                3. 汇总所有扣减后仍存在的缺口（shortageQuantity > 0）或菜谱缺料，调用 appendShoppingListItems 写入采购清单；
                4. 全部工具调用完成后，输出一段简洁中文执行总结。
                """;

        StringBuilder userPrompt = new StringBuilder();
        userPrompt.append("配餐方案 ID=").append(plan.getId())
                .append("，餐次=").append(plan.getMealType()).append("，确认制作菜品清单：\n");
        for (MealPlanDish dish : selectedDishes) {
            userPrompt.append("- 菜名：").append(dish.getDishName())
                    .append("（").append(dish.getServings()).append(" 人份）\n")
                    .append("  所需食材 JSON：").append(dish.getIngredientsJson()).append('\n')
                    .append("  预估缺料 JSON：").append(dish.getShortagesJson()).append('\n');
        }

        try {
            return chatClient.prompt()
                    .system(systemPrompt)
                    .user(userPrompt.toString())
                    .tools(tools)
                    .call()
                    .content();
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("Spring AI Tool Calling 确认烹饪执行失败：planId={}, reason={}",
                    plan.getId(), e.getMessage(), e);
            throw new BusinessException(ErrorCode.AI_MEAL_PLAN_FAILED,
                    "确认烹饪执行失败，请稍后重试", e);
        }
    }
}
