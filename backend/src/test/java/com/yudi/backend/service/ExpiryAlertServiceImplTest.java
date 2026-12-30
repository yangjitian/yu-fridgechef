package com.yudi.backend.service;

import com.yudi.backend.common.ErrorCode;
import com.yudi.backend.dto.expiry.HandleExpiryAlertRequest;
import com.yudi.backend.entity.ExpiryAlert;
import com.yudi.backend.entity.FridgeSpace;
import com.yudi.backend.entity.InventoryItem;
import com.yudi.backend.entity.SpaceMember;
import com.yudi.backend.entity.SysUser;
import com.yudi.backend.exception.BusinessException;
import com.yudi.backend.mapper.ExpiryAlertMapper;
import com.yudi.backend.mapper.FridgeSpaceMapper;
import com.yudi.backend.mapper.InventoryItemMapper;
import com.yudi.backend.mapper.SpaceMemberMapper;
import com.yudi.backend.mapper.SysUserMapper;
import com.yudi.backend.service.impl.ExpiryAlertServiceImpl;
import com.yudi.backend.util.ExpiryStatusUtil;
import com.yudi.backend.vo.expiry.ExpiryAlertVO;
import com.yudi.backend.vo.expiry.ExpiryBoardVO;
import com.yudi.backend.vo.expiry.ExpiryScanResultVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ExpiryAlertServiceImplTest {

    @Mock
    private ExpiryAlertMapper expiryAlertMapper;

    @Mock
    private InventoryItemMapper inventoryItemMapper;

    @Mock
    private FridgeSpaceMapper fridgeSpaceMapper;

    @Mock
    private SpaceMemberMapper spaceMemberMapper;

    @Mock
    private SysUserMapper sysUserMapper;

    @Mock
    private SpacePermissionService spacePermissionService;

    @Mock
    private MailSenderService mailSenderService;

    private ExpiryAlertServiceImpl service;
    private FridgeSpace space;

    @BeforeEach
    void setUp() {
        service = new ExpiryAlertServiceImpl(
                expiryAlertMapper,
                inventoryItemMapper,
                fridgeSpaceMapper,
                spaceMemberMapper,
                sysUserMapper,
                spacePermissionService,
                mailSenderService
        );
        space = new FridgeSpace();
        space.setId(10L);
        space.setSpaceName("302宿舍");
        space.setUrgentDays(3);
        space.setNoticeDays(7);
        space.setEmailAlertEnabled(true);
        space.setStatus(1);
        lenient().when(spacePermissionService.requireMember(10L, 1L)).thenReturn(space);
    }

    @Test
    void getExpiryBoardShouldGroupCountsAndComputeProgress() {
        LocalDate today = ExpiryStatusUtil.today();
        List<InventoryItem> items = List.of(
                item(1L, "草莓", today.minusDays(4), today.minusDays(1)),
                item(2L, "鸡胸肉", today.minusDays(2), today.plusDays(2)),
                item(3L, "西红柿", today.minusDays(2), today.plusDays(5)),
                item(4L, "土豆", today.minusDays(5), today.plusDays(20))
        );
        when(inventoryItemMapper.selectList(any())).thenReturn(items);
        when(expiryAlertMapper.selectCount(any())).thenReturn(2L);

        ExpiryBoardVO board = service.getExpiryBoard(10L, 1L, null);
        assertEquals(4, board.totalInStock());
        assertEquals(1, board.expiredCount());
        assertEquals(1, board.urgentCount());
        assertEquals(1, board.noticeCount());
        assertEquals(1, board.freshCount());
        assertEquals(2L, board.unreadAlertCount());
        assertEquals(100, board.expiredItems().get(0).shelfLifeProgress());
        assertEquals(50, board.urgentItems().get(0).shelfLifeProgress());
    }

    @Test
    void scanSpaceShouldBeIdempotentAndSendSingleDigestForExpiredAndUrgentOnly() {
        LocalDate today = ExpiryStatusUtil.today();
        when(fridgeSpaceMapper.selectById(10L)).thenReturn(space);

        List<InventoryItem> items = List.of(
                item(1L, "草莓", today.minusDays(4), today.minusDays(1)),
                item(2L, "鸡胸肉", today.minusDays(2), today.plusDays(1)),
                item(3L, "西红柿", today.minusDays(2), today.plusDays(6)),
                item(4L, "大米", today.minusDays(5), today.plusDays(90))
        );
        when(inventoryItemMapper.selectList(any())).thenReturn(items);

        // 预设第 1 条 EXPIRED 当日已生成过预警，应幂等跳过；仅第 2、3 条新增
        ExpiryAlert existingExpired = new ExpiryAlert();
        existingExpired.setId(900L);
        existingExpired.setInventoryItemId(1L);
        existingExpired.setAlertLevel("EXPIRED");

        ExpiryAlert urgentAlert = new ExpiryAlert();
        urgentAlert.setId(901L);
        urgentAlert.setInventoryItemId(2L);
        urgentAlert.setIngredientName("鸡胸肉");
        urgentAlert.setAlertLevel("URGENT");
        urgentAlert.setDaysRemaining(1);

        when(expiryAlertMapper.selectList(any()))
                .thenReturn(List.of(existingExpired))
                .thenReturn(List.of(urgentAlert));

        AtomicLong idGen = new AtomicLong(900L);
        when(expiryAlertMapper.insert(any(ExpiryAlert.class))).thenAnswer(inv -> {
            ExpiryAlert a = inv.getArgument(0);
            a.setId(idGen.incrementAndGet());
            return 1;
        });

        SpaceMember member = new SpaceMember();
        member.setUserId(1L);
        when(spaceMemberMapper.selectList(any())).thenReturn(List.of(member));

        SysUser user = new SysUser();
        user.setId(1L);
        user.setEmail("chef@fridgechef.local");
        user.setStatus(1);
        when(sysUserMapper.selectList(any())).thenReturn(List.of(user));
        when(mailSenderService.sendBatchBestEffort(any(), anyString(), anyString())).thenReturn(true);

        ExpiryScanResultVO result = service.scanSpace(10L, today);

        assertEquals(4, result.scannedItemCount());
        assertEquals(2, result.newAlertCount());
        assertEquals(1, result.expiredCount());
        assertEquals(1, result.urgentCount());
        assertEquals(1, result.noticeCount());
        assertTrue(result.emailTriggered());

        ArgumentCaptor<ExpiryAlert> alertCaptor = ArgumentCaptor.forClass(ExpiryAlert.class);
        verify(expiryAlertMapper, times(2)).insert(alertCaptor.capture());
        assertEquals("URGENT", alertCaptor.getAllValues().get(0).getAlertLevel());
        assertEquals("NOTICE", alertCaptor.getAllValues().get(1).getAlertLevel());

        verify(mailSenderService, times(1))
                .sendBatchBestEffort(eq(List.of("chef@fridgechef.local")), anyString(), anyString());
        verify(expiryAlertMapper, times(1)).update(any(ExpiryAlert.class), any());
    }

    @Test
    void scanAllActiveSpacesShouldIsolateSingleSpaceFailure() {
        FridgeSpace badSpace = new FridgeSpace();
        badSpace.setId(1L);
        badSpace.setStatus(1);
        FridgeSpace goodSpace = new FridgeSpace();
        goodSpace.setId(2L);
        goodSpace.setSpaceName("正常空间");
        goodSpace.setUrgentDays(3);
        goodSpace.setNoticeDays(7);
        goodSpace.setEmailAlertEnabled(false);
        goodSpace.setStatus(1);

        when(fridgeSpaceMapper.selectList(any())).thenReturn(List.of(badSpace, goodSpace));
        when(fridgeSpaceMapper.selectById(1L)).thenThrow(new RuntimeException("simulated db error"));
        when(fridgeSpaceMapper.selectById(2L)).thenReturn(goodSpace);
        when(inventoryItemMapper.selectList(any())).thenReturn(List.of());
        when(expiryAlertMapper.selectList(any())).thenReturn(List.of());

        service.scanAllActiveSpaces();

        verify(fridgeSpaceMapper).selectById(1L);
        verify(fridgeSpaceMapper).selectById(2L);
        assertFalse(goodSpace.getEmailAlertEnabled());
    }

    @Test
    void handleAlertShouldValidateEnumAndAutoMarkRead() {
        BusinessException badAction = assertThrows(BusinessException.class,
                () -> service.handleAlert(10L, 5L, 1L, new HandleExpiryAlertRequest("UNKNOWN")));
        assertEquals(ErrorCode.PARAMETER_INVALID.getCode(), badAction.getCode());

        ExpiryAlert alert = new ExpiryAlert();
        alert.setId(5L);
        alert.setSpaceId(10L);
        alert.setIsRead(false);
        alert.setHandledAction("NONE");
        when(expiryAlertMapper.selectById(5L)).thenReturn(alert);
        when(expiryAlertMapper.updateById(any(ExpiryAlert.class))).thenReturn(1);

        ExpiryAlertVO vo = service.handleAlert(10L, 5L, 1L, new HandleExpiryAlertRequest("planned"));
        assertTrue(vo.isRead());
        assertEquals("PLANNED", vo.handledAction());
    }

    private static InventoryItem item(Long id, String name, LocalDate purchaseDate, LocalDate expiryDate) {
        InventoryItem item = new InventoryItem();
        item.setId(id);
        item.setSpaceId(10L);
        item.setIngredientName(name);
        item.setCategory("VEGETABLE");
        item.setStorageZone("FRIDGE");
        item.setQuantity(BigDecimal.ONE);
        item.setInitialQuantity(BigDecimal.ONE);
        item.setUnit("份");
        item.setPurchaseDate(purchaseDate);
        item.setExpiryDate(expiryDate);
        item.setStatus("IN_STOCK");
        return item;
    }
}
