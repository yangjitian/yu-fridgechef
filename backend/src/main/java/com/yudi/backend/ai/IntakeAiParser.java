package com.yudi.backend.ai;

import com.yudi.backend.ai.dto.AiIntakeParseOutput;
import com.yudi.backend.common.ErrorCode;
import com.yudi.backend.exception.BusinessException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/**
 * Spring AI 智能入库解析器（通过 Structured Output 将小票/口语文本抽取为结构化食材列表）。
 */
@Slf4j
@Component
public class IntakeAiParser {

    private final ObjectProvider<ChatClient> chatClientProvider;
    private final String modelName;

    public IntakeAiParser(
            ObjectProvider<ChatClient> chatClientProvider,
            @Value("${spring.ai.openai.chat.options.model:openai-compatible}") String modelName) {
        this.chatClientProvider = chatClientProvider;
        this.modelName = modelName;
    }

    public String getModelName() {
        return modelName;
    }

    /**
     * 调用大模型解析小票文本或口语描述文本。
     */
    public AiIntakeParseOutput parse(String inputType, String rawText, LocalDate today) {
        ChatClient chatClient = chatClientProvider.getIfAvailable();
        if (chatClient == null) {
            log.error("Spring AI ChatClient 未就绪，无法执行智能入库解析");
            throw new BusinessException(ErrorCode.AI_PARSE_FAILED, "智能入库解析服务暂不可用，请稍后重试或改为手动录入");
        }

        String systemPrompt = buildSystemPrompt(inputType, today);
        try {
            return chatClient.prompt()
                    .system(systemPrompt)
                    .user(rawText)
                    .call()
                    .entity(AiIntakeParseOutput.class);
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("Spring AI 智能入库解析失败：inputType={}, textLength={}, reason={}",
                    inputType, rawText == null ? 0 : rawText.length(), e.getMessage(), e);
            throw new BusinessException(ErrorCode.AI_PARSE_FAILED,
                    "智能入库解析失败，请稍后重试或改为手动录入", e);
        }
    }

    private static String buildSystemPrompt(String inputType, LocalDate today) {
        String sceneLabel = "RECEIPT_TEXT".equals(inputType) ? "购物小票文本" : "口语描述文本";
        return """
                你是智能冰箱库存系统的食材入库解析助手，负责从用户的【%s】中提取可入库食材清单。
                当前日期（Asia/Shanghai）：%s

                严格遵守以下规则：
                1. 仅提取可食用的食材、饮品、调味品或半成品；自动过滤小票中的总金额、找零、满减优惠、运费、塑料袋、餐具、纸巾等非食品条目。
                2. rawName 保留原文品名，normalizedName 归一化为简洁规范的中文食材名（如“圣女果小番茄500g”→“西红柿”）。
                3. quantity 提取正数数量（无法判断时填 1），unit 提取常见计量单位（如 g、ml、个、盒、袋、瓶、根、颗、份）。
                4. storageZone 必须严格使用枚举值之一：FRIDGE（冷藏）、FREEZER（冷冻）、PANTRY（常温）。
                5. 若文本出现“后天过期”“保质期3天”“刚买”“下周三到期”等相对时间，请基于当前日期 %s 换算为具体的 expiryDate（格式 YYYY-MM-DD）或填写 shelfLifeDays（正整数天数）；若未提及保质期，可留空由字典默认值补全。
                6. confidence 填写 0.0~1.0 之间的解析置信度，note 可填写规格或保质期推算说明。
                """.formatted(sceneLabel, today, today);
    }
}
