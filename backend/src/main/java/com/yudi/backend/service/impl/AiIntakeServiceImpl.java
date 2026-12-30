package com.yudi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yudi.backend.ai.IntakeAiParser;
import com.yudi.backend.ai.dto.AiIntakeParseOutput;
import com.yudi.backend.common.ErrorCode;
import com.yudi.backend.common.PageResult;
import com.yudi.backend.dto.inventory.AiParseConfirmRequest;
import com.yudi.backend.dto.inventory.AiParseRequest;
import com.yudi.backend.dto.inventory.BatchInboundRequest;
import com.yudi.backend.entity.AiIntakeRecord;
import com.yudi.backend.entity.IngredientDict;
import com.yudi.backend.exception.BusinessException;
import com.yudi.backend.exception.ThrowUtils;
import com.yudi.backend.mapper.AiIntakeRecordMapper;
import com.yudi.backend.service.AiIntakeService;
import com.yudi.backend.service.AssetCatalogService;
import com.yudi.backend.service.IngredientDictService;
import com.yudi.backend.service.InventoryService;
import com.yudi.backend.service.SpacePermissionService;
import com.yudi.backend.util.ExpiryStatusUtil;
import com.yudi.backend.util.JsonUtils;
import com.yudi.backend.vo.inventory.AiIntakeParseVO;
import com.yudi.backend.vo.inventory.AiIntakeRecordVO;
import com.yudi.backend.vo.inventory.AiParsedDraftItemVO;
import com.yudi.backend.vo.inventory.InventoryItemVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Spring AI 智能入库解析、字典归一化与确认入库服务实现。
 */
@Service
public class AiIntakeServiceImpl implements AiIntakeService {

    private static final String INPUT_RECEIPT_TEXT = "RECEIPT_TEXT";
    private static final String INPUT_VOICE_TEXT = "VOICE_TEXT";
    private static final Set<String> VALID_INPUT_TYPES = Set.of(INPUT_RECEIPT_TEXT, INPUT_VOICE_TEXT);
    private static final String STATUS_PARSED = "PARSED";
    private static final String STATUS_CONFIRMED = "CONFIRMED";
    private static final String STATUS_CANCELLED = "CANCELLED";
    private static final String STATUS_FAILED = "FAILED";
    private static final int DEFAULT_SHELF_LIFE_DAYS = 7;

    private final AiIntakeRecordMapper aiIntakeRecordMapper;
    private final IntakeAiParser intakeAiParser;
    private final IngredientDictService ingredientDictService;
    private final InventoryService inventoryService;
    private final SpacePermissionService spacePermissionService;
    private final AssetCatalogService assetCatalogService;

    public AiIntakeServiceImpl(
            AiIntakeRecordMapper aiIntakeRecordMapper,
            IntakeAiParser intakeAiParser,
            IngredientDictService ingredientDictService,
            InventoryService inventoryService,
            SpacePermissionService spacePermissionService) {
        this(aiIntakeRecordMapper, intakeAiParser, ingredientDictService,
                inventoryService, spacePermissionService, null);
    }

    @Autowired
    public AiIntakeServiceImpl(
            AiIntakeRecordMapper aiIntakeRecordMapper,
            IntakeAiParser intakeAiParser,
            IngredientDictService ingredientDictService,
            InventoryService inventoryService,
            SpacePermissionService spacePermissionService,
            AssetCatalogService assetCatalogService) {
        this.aiIntakeRecordMapper = aiIntakeRecordMapper;
        this.intakeAiParser = intakeAiParser;
        this.ingredientDictService = ingredientDictService;
        this.inventoryService = inventoryService;
        this.spacePermissionService = spacePermissionService;
        this.assetCatalogService = assetCatalogService;
    }

    @Override
    public AiIntakeParseVO parseIntake(Long spaceId, Long userId, AiParseRequest request) {
        spacePermissionService.requireMember(spaceId, userId);
        ThrowUtils.throwIf(request == null || !StringUtils.hasText(request.rawText()), ErrorCode.PARAMETER_NULL);

        String inputType = normalizeInputType(request.inputType());
        String rawText = request.rawText().trim();
        LocalDate today = ExpiryStatusUtil.today();
        long startNs = System.nanoTime();

        AiIntakeParseOutput output;
        try {
            output = intakeAiParser.parse(inputType, rawText, today);
        } catch (BusinessException e) {
            saveFailedRecord(spaceId, userId, inputType, rawText, elapsedMs(startNs), "大模型解析失败或超时");
            throw e;
        } catch (Exception e) {
            saveFailedRecord(spaceId, userId, inputType, rawText, elapsedMs(startNs), "大模型解析服务异常");
            throw new BusinessException(ErrorCode.AI_PARSE_FAILED,
                    "智能入库解析失败，请稍后重试或改为手动录入", e);
        }

        int latencyMs = elapsedMs(startNs);
        if (output == null || output.items() == null || output.items().isEmpty()) {
            saveFailedRecord(spaceId, userId, inputType, rawText, latencyMs, "未识别出有效食材明细");
            throw new BusinessException(ErrorCode.AI_PARSE_FAILED,
                    "未从文本中识别出有效食材，请补充描述或改为手动录入");
        }

        List<AiParsedDraftItemVO> drafts = new ArrayList<>(output.items().size());
        for (AiIntakeParseOutput.ParsedItem item : output.items()) {
            if (item == null) {
                continue;
            }
            drafts.add(normalizeDraftItem(spaceId, item, today));
        }

        if (drafts.isEmpty()) {
            saveFailedRecord(spaceId, userId, inputType, rawText, latencyMs, "未识别出有效食材明细");
            throw new BusinessException(ErrorCode.AI_PARSE_FAILED,
                    "未从文本中识别出有效食材，请补充描述或改为手动录入");
        }

        AiIntakeRecord record = new AiIntakeRecord();
        record.setSpaceId(spaceId);
        record.setUserId(userId);
        record.setInputType(inputType);
        record.setRawText(rawText);
        record.setParsedItemsJson(JsonUtils.toJson(drafts));
        record.setStatus(STATUS_PARSED);
        record.setConfirmedCount(0);
        record.setModelName(intakeAiParser.getModelName());
        record.setLatencyMs(latencyMs);

        int inserted = aiIntakeRecordMapper.insert(record);
        ThrowUtils.throwIf(inserted <= 0, ErrorCode.OPERATION_FAILED, "保存 AI 解析草稿失败");

        return new AiIntakeParseVO(
                record.getId(),
                spaceId,
                inputType,
                STATUS_PARSED,
                record.getModelName(),
                latencyMs,
                drafts
        );
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public List<InventoryItemVO> confirmIntake(
            Long spaceId, Long recordId, Long userId, AiParseConfirmRequest request) {
        spacePermissionService.requireMember(spaceId, userId);
        ThrowUtils.throwIf(request == null || request.items() == null || request.items().isEmpty(),
                ErrorCode.PARAMETER_NULL, "确认入库明细不能为空");

        AiIntakeRecord record = requireSpaceRecord(spaceId, recordId);
        ThrowUtils.throwIf(!STATUS_PARSED.equals(record.getStatus()),
                ErrorCode.OPERATION_FAILED, "该解析记录已处理，请勿重复确认");

        String sourceType = INPUT_RECEIPT_TEXT.equals(record.getInputType()) ? "AI_RECEIPT" : "AI_VOICE";
        List<InventoryItemVO> createdItems = inventoryService.batchInbound(
                spaceId,
                userId,
                new BatchInboundRequest(request.items(), sourceType, "AI_INTAKE", recordId)
        );

        AiIntakeRecord toUpdate = new AiIntakeRecord();
        toUpdate.setId(recordId);
        toUpdate.setStatus(STATUS_CONFIRMED);
        toUpdate.setConfirmedCount(request.items().size());
        int updated = aiIntakeRecordMapper.updateById(toUpdate);
        ThrowUtils.throwIf(updated <= 0, ErrorCode.OPERATION_FAILED, "更新 AI 解析记录状态失败");

        return createdItems;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelIntake(Long spaceId, Long recordId, Long userId) {
        spacePermissionService.requireMember(spaceId, userId);
        AiIntakeRecord record = requireSpaceRecord(spaceId, recordId);
        ThrowUtils.throwIf(!STATUS_PARSED.equals(record.getStatus()),
                ErrorCode.OPERATION_FAILED, "仅待确认状态的解析记录可取消");

        AiIntakeRecord toUpdate = new AiIntakeRecord();
        toUpdate.setId(recordId);
        toUpdate.setStatus(STATUS_CANCELLED);
        int updated = aiIntakeRecordMapper.updateById(toUpdate);
        ThrowUtils.throwIf(updated <= 0, ErrorCode.OPERATION_FAILED, "取消 AI 解析记录失败");
    }

    @Override
    public PageResult<AiIntakeRecordVO> pageRecords(Long spaceId, Long userId, long current, long size) {
        spacePermissionService.requireMember(spaceId, userId);

        long safeCurrent = Math.max(current, 1L);
        long safeSize = Math.min(Math.max(size, 1L), 100L);

        Page<AiIntakeRecord> page = aiIntakeRecordMapper.selectPage(
                new Page<>(safeCurrent, safeSize),
                new LambdaQueryWrapper<AiIntakeRecord>()
                        .eq(AiIntakeRecord::getSpaceId, spaceId)
                        .orderByDesc(AiIntakeRecord::getCreatedAt)
                        .orderByDesc(AiIntakeRecord::getId)
        );
        List<AiIntakeRecordVO> records = page.getRecords().stream().map(AiIntakeRecordVO::from).toList();
        return PageResult.of(records, page.getTotal(), page.getCurrent(), page.getSize());
    }

    private AiParsedDraftItemVO normalizeDraftItem(
            Long spaceId, AiIntakeParseOutput.ParsedItem item, LocalDate today) {
        String rawName = StringUtils.hasText(item.rawName())
                ? item.rawName().trim()
                : (StringUtils.hasText(item.normalizedName()) ? item.normalizedName().trim() : "未命名食材");

        IngredientDict dict = null;
        if (StringUtils.hasText(item.normalizedName())) {
            dict = ingredientDictService.matchByNameOrAlias(spaceId, item.normalizedName());
        }
        if (dict == null && StringUtils.hasText(item.rawName())) {
            dict = ingredientDictService.matchByNameOrAlias(spaceId, item.rawName());
        }

        boolean matchedFromDict = dict != null;
        Long ingredientId = matchedFromDict ? dict.getId() : null;
        String ingredientName = matchedFromDict
                ? dict.getStandardName()
                : (StringUtils.hasText(item.normalizedName()) ? item.normalizedName().trim() : rawName);
        String category = matchedFromDict ? dict.getCategory() : "OTHER";

        String validAiZone = parseValidZoneOrNull(item.storageZone());
        String storageZone = validAiZone != null
                ? validAiZone
                : (matchedFromDict ? dict.getDefaultZone() : "FRIDGE");

        BigDecimal quantity = (item.quantity() == null || item.quantity().compareTo(BigDecimal.ZERO) <= 0)
                ? BigDecimal.ONE
                : item.quantity();

        String unit = StringUtils.hasText(item.unit())
                ? item.unit().trim()
                : (matchedFromDict ? dict.getDefaultUnit() : "份");

        LocalDate expiryDate = parseExpiryDateSafe(item.expiryDate());
        if (expiryDate == null) {
            if (item.shelfLifeDays() != null && item.shelfLifeDays() > 0) {
                expiryDate = today.plusDays(item.shelfLifeDays());
            } else if (matchedFromDict && dict.getDefaultShelfLifeDays() != null) {
                expiryDate = today.plusDays(dict.getDefaultShelfLifeDays());
            } else {
                expiryDate = today.plusDays(DEFAULT_SHELF_LIFE_DAYS);
            }
        }

        double confidence = item.confidence() == null
                ? 0.5
                : Math.max(0.0, Math.min(1.0, item.confidence()));
        String note = StringUtils.hasText(item.note()) ? item.note().trim() : null;

        List<String> aliasCandidates = new ArrayList<>();
        if (dict != null && dict.getAliases() != null) {
            aliasCandidates.addAll(dict.getAliases());
        }
        if (StringUtils.hasText(rawName)) {
            aliasCandidates.add(rawName);
        }
        AssetCatalogService.AssetMatch assetMatch = AssetCatalogService.orDefault(assetCatalogService)
                .resolveIngredient(ingredientName, aliasCandidates);

        return new AiParsedDraftItemVO(
                ingredientId,
                rawName,
                ingredientName,
                category,
                storageZone,
                quantity,
                unit,
                today,
                expiryDate,
                confidence,
                matchedFromDict,
                note,
                assetMatch.imageKey(),
                assetMatch.imageUrl()
        );
    }

    private void saveFailedRecord(
            Long spaceId, Long userId, String inputType, String rawText, int latencyMs, String errorMessage) {
        AiIntakeRecord failed = new AiIntakeRecord();
        failed.setSpaceId(spaceId);
        failed.setUserId(userId);
        failed.setInputType(inputType);
        failed.setRawText(rawText);
        failed.setParsedItemsJson("[]");
        failed.setStatus(STATUS_FAILED);
        failed.setConfirmedCount(0);
        failed.setModelName(intakeAiParser.getModelName());
        failed.setLatencyMs(latencyMs);
        failed.setErrorMessage(errorMessage);
        aiIntakeRecordMapper.insert(failed);
    }

    private AiIntakeRecord requireSpaceRecord(Long spaceId, Long recordId) {
        ThrowUtils.throwIf(recordId == null, ErrorCode.PARAMETER_NULL, "解析记录 ID 不能为空");
        AiIntakeRecord record = aiIntakeRecordMapper.selectById(recordId);
        ThrowUtils.throwIf(record == null, ErrorCode.NOT_FOUND, "AI 解析记录不存在");
        ThrowUtils.throwIf(!spaceId.equals(record.getSpaceId()), ErrorCode.SPACE_NO_PERMISSION);
        return record;
    }

    private static String normalizeInputType(String rawInputType) {
        ThrowUtils.throwIf(!StringUtils.hasText(rawInputType), ErrorCode.PARAMETER_NULL, "输入类型不能为空");
        String normalized = rawInputType.trim().toUpperCase(Locale.ROOT);
        ThrowUtils.throwIf(!VALID_INPUT_TYPES.contains(normalized),
                ErrorCode.PARAMETER_INVALID, "输入类型仅支持 RECEIPT_TEXT 或 VOICE_TEXT");
        return normalized;
    }

    private static String parseValidZoneOrNull(String rawZone) {
        if (!StringUtils.hasText(rawZone)) {
            return null;
        }
        String normalized = rawZone.trim().toUpperCase(Locale.ROOT);
        return IngredientDictServiceImpl.VALID_ZONES.contains(normalized) ? normalized : null;
    }

    private static LocalDate parseExpiryDateSafe(String rawDate) {
        if (!StringUtils.hasText(rawDate)) {
            return null;
        }
        try {
            return LocalDate.parse(rawDate.trim());
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static int elapsedMs(long startNs) {
        return (int) Math.min(Integer.MAX_VALUE, Math.max(0L, (System.nanoTime() - startNs) / 1_000_000L));
    }
}
