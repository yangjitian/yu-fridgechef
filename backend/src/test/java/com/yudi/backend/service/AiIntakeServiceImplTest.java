package com.yudi.backend.service;

import com.yudi.backend.ai.IntakeAiParser;
import com.yudi.backend.ai.dto.AiIntakeParseOutput;
import com.yudi.backend.common.ErrorCode;
import com.yudi.backend.dto.inventory.AiParseConfirmRequest;
import com.yudi.backend.dto.inventory.AiParseRequest;
import com.yudi.backend.dto.inventory.BatchInboundRequest;
import com.yudi.backend.dto.inventory.InboundInventoryItemRequest;
import com.yudi.backend.entity.AiIntakeRecord;
import com.yudi.backend.entity.FridgeSpace;
import com.yudi.backend.entity.IngredientDict;
import com.yudi.backend.exception.BusinessException;
import com.yudi.backend.mapper.AiIntakeRecordMapper;
import com.yudi.backend.service.impl.AiIntakeServiceImpl;
import com.yudi.backend.util.ExpiryStatusUtil;
import com.yudi.backend.vo.inventory.AiIntakeParseVO;
import com.yudi.backend.vo.inventory.InventoryItemVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AiIntakeServiceImplTest {

    @Mock
    private AiIntakeRecordMapper aiIntakeRecordMapper;

    @Mock
    private IntakeAiParser intakeAiParser;

    @Mock
    private IngredientDictService ingredientDictService;

    @Mock
    private InventoryService inventoryService;

    @Mock
    private SpacePermissionService spacePermissionService;

    private AiIntakeServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new AiIntakeServiceImpl(
                aiIntakeRecordMapper,
                intakeAiParser,
                ingredientDictService,
                inventoryService,
                spacePermissionService
        );
        lenient().when(spacePermissionService.requireMember(10L, 1L)).thenReturn(new FridgeSpace());
        lenient().when(intakeAiParser.getModelName()).thenReturn("deepseek-chat");
    }

    @Test
    void parseIntakeShouldNormalizeMatchedAndUnmatchedItemsWithFallbacks() {
        LocalDate today = ExpiryStatusUtil.today();

        IngredientDict tomatoDict = new IngredientDict();
        tomatoDict.setId(101L);
        tomatoDict.setStandardName("西红柿");
        tomatoDict.setCategory("VEGETABLE");
        tomatoDict.setDefaultZone("FRIDGE");
        tomatoDict.setDefaultShelfLifeDays(7);
        tomatoDict.setDefaultUnit("个");

        AiIntakeParseOutput aiOutput = new AiIntakeParseOutput(List.of(
                new AiIntakeParseOutput.ParsedItem(
                        "圣女果小番茄", "西红柿", new BigDecimal("6"), null,
                        "UNKNOWN_ZONE", null, "invalid-date", 1.2, "小票识别"
                ),
                new AiIntakeParseOutput.ParsedItem(
                        "手工泡菜", "手工泡菜", BigDecimal.ZERO, "",
                        null, null, null, null, null
                ),
                new AiIntakeParseOutput.ParsedItem(
                        "鲜牛奶", "纯牛奶", new BigDecimal("500"), "ml",
                        "FRIDGE", 5, today.plusDays(4).toString(), 0.92, "后天到期"
                )
        ));

        when(intakeAiParser.parse(eq("RECEIPT_TEXT"), any(), eq(today))).thenReturn(aiOutput);
        when(ingredientDictService.matchByNameOrAlias(10L, "西红柿")).thenReturn(tomatoDict);
        when(ingredientDictService.matchByNameOrAlias(10L, "手工泡菜")).thenReturn(null);
        when(ingredientDictService.matchByNameOrAlias(10L, "纯牛奶")).thenReturn(null);
        when(aiIntakeRecordMapper.insert(any(AiIntakeRecord.class))).thenAnswer(inv -> {
            AiIntakeRecord r = inv.getArgument(0);
            r.setId(55L);
            return 1;
        });

        AiIntakeParseVO vo = service.parseIntake(10L, 1L, new AiParseRequest("RECEIPT_TEXT", "小票明细..."));

        assertEquals(55L, vo.recordId());
        assertEquals("PARSED", vo.status());
        assertEquals(3, vo.items().size());

        // 命中字典且带非法温区/非法日期/超界置信度的兜底校验
        assertTrue(vo.items().get(0).matchedFromDict());
        assertEquals(101L, vo.items().get(0).ingredientId());
        assertEquals("VEGETABLE", vo.items().get(0).category());
        assertEquals("FRIDGE", vo.items().get(0).storageZone());
        assertEquals("个", vo.items().get(0).unit());
        assertEquals(today.plusDays(7), vo.items().get(0).expiryDate());
        assertEquals(1.0, vo.items().get(0).confidence());

        // 未命中字典且数量为 0 / 单位为空的兜底校验
        assertFalse(vo.items().get(1).matchedFromDict());
        assertNull(vo.items().get(1).ingredientId());
        assertEquals("OTHER", vo.items().get(1).category());
        assertEquals("FRIDGE", vo.items().get(1).storageZone());
        assertEquals(0, vo.items().get(1).quantity().compareTo(BigDecimal.ONE));
        assertEquals("份", vo.items().get(1).unit());
        assertEquals(today.plusDays(7), vo.items().get(1).expiryDate());
        assertEquals(0.5, vo.items().get(1).confidence());

        // 合法 AI 日期保留
        assertEquals(today.plusDays(4), vo.items().get(2).expiryDate());

        ArgumentCaptor<AiIntakeRecord> recordCaptor = ArgumentCaptor.forClass(AiIntakeRecord.class);
        verify(aiIntakeRecordMapper).insert(recordCaptor.capture());
        assertEquals("PARSED", recordCaptor.getValue().getStatus());
        assertNotNull(recordCaptor.getValue().getParsedItemsJson());
    }

    @Test
    void parseIntakeShouldSaveFailedAuditAndThrowSanitizedExceptionOnAiFailureOrEmpty() {
        when(intakeAiParser.parse(any(), any(), any()))
                .thenThrow(new BusinessException(ErrorCode.AI_PARSE_FAILED, "智能入库解析失败，请稍后重试或改为手动录入"));

        BusinessException ex1 = assertThrows(BusinessException.class,
                () -> service.parseIntake(10L, 1L, new AiParseRequest("VOICE_TEXT", "买了点菜")));
        assertEquals(ErrorCode.AI_PARSE_FAILED.getCode(), ex1.getCode());

        doReturn(new AiIntakeParseOutput(List.of())).when(intakeAiParser).parse(any(), any(), any());
        BusinessException ex2 = assertThrows(BusinessException.class,
                () -> service.parseIntake(10L, 1L, new AiParseRequest("RECEIPT_TEXT", "总计 99 元")));
        assertEquals(ErrorCode.AI_PARSE_FAILED.getCode(), ex2.getCode());

        ArgumentCaptor<AiIntakeRecord> captor = ArgumentCaptor.forClass(AiIntakeRecord.class);
        verify(aiIntakeRecordMapper, org.mockito.Mockito.times(2)).insert(captor.capture());
        assertEquals("FAILED", captor.getAllValues().get(0).getStatus());
        assertEquals("FAILED", captor.getAllValues().get(1).getStatus());
    }

    @Test
    void confirmIntakeShouldReuseBatchInboundAndBlockDuplicateConfirm() {
        AiIntakeRecord parsedRecord = new AiIntakeRecord();
        parsedRecord.setId(77L);
        parsedRecord.setSpaceId(10L);
        parsedRecord.setInputType("VOICE_TEXT");
        parsedRecord.setStatus("PARSED");

        when(aiIntakeRecordMapper.selectById(77L)).thenReturn(parsedRecord);
        when(aiIntakeRecordMapper.updateById(any(AiIntakeRecord.class))).thenReturn(1);
        when(inventoryService.batchInbound(eq(10L), eq(1L), any(BatchInboundRequest.class)))
                .thenReturn(List.of(new InventoryItemVO(
                        1L, 10L, 101L, "西红柿", "VEGETABLE", "FRIDGE",
                        new BigDecimal("4"), new BigDecimal("4"), "个",
                        ExpiryStatusUtil.today(), ExpiryStatusUtil.today().plusDays(7),
                        7L, "NOTICE", "IN_STOCK", "AI_VOICE", null, null, 0, null, null
                )));

        InboundInventoryItemRequest itemReq = new InboundInventoryItemRequest(
                101L, "西红柿", "VEGETABLE", "FRIDGE", new BigDecimal("4"), "个",
                ExpiryStatusUtil.today(), ExpiryStatusUtil.today().plusDays(7), null
        );
        List<InventoryItemVO> result = service.confirmIntake(10L, 77L, 1L, new AiParseConfirmRequest(List.of(itemReq)));
        assertEquals(1, result.size());

        ArgumentCaptor<BatchInboundRequest> batchCaptor = ArgumentCaptor.forClass(BatchInboundRequest.class);
        verify(inventoryService).batchInbound(eq(10L), eq(1L), batchCaptor.capture());
        assertEquals("AI_VOICE", batchCaptor.getValue().sourceType());
        assertEquals("AI_INTAKE", batchCaptor.getValue().refType());
        assertEquals(77L, batchCaptor.getValue().refId());

        ArgumentCaptor<AiIntakeRecord> updateCaptor = ArgumentCaptor.forClass(AiIntakeRecord.class);
        verify(aiIntakeRecordMapper).updateById(updateCaptor.capture());
        assertEquals("CONFIRMED", updateCaptor.getValue().getStatus());
        assertEquals(1, updateCaptor.getValue().getConfirmedCount());

        // 拦截对已确认或已取消记录的重复确认
        parsedRecord.setStatus("CONFIRMED");
        BusinessException dupEx = assertThrows(BusinessException.class,
                () -> service.confirmIntake(10L, 77L, 1L, new AiParseConfirmRequest(List.of(itemReq))));
        assertEquals(ErrorCode.OPERATION_FAILED.getCode(), dupEx.getCode());

        parsedRecord.setStatus("CANCELLED");
        BusinessException cancelEx = assertThrows(BusinessException.class,
                () -> service.confirmIntake(10L, 77L, 1L, new AiParseConfirmRequest(List.of(itemReq))));
        assertEquals(ErrorCode.OPERATION_FAILED.getCode(), cancelEx.getCode());
    }
}
