package com.yudi.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yudi.backend.common.ErrorCode;
import com.yudi.backend.common.PageResult;
import com.yudi.backend.dto.expiry.HandleExpiryAlertRequest;
import com.yudi.backend.entity.ExpiryAlert;
import com.yudi.backend.entity.FridgeSpace;
import com.yudi.backend.entity.InventoryItem;
import com.yudi.backend.entity.SpaceMember;
import com.yudi.backend.entity.SysUser;
import com.yudi.backend.exception.ThrowUtils;
import com.yudi.backend.mapper.ExpiryAlertMapper;
import com.yudi.backend.mapper.FridgeSpaceMapper;
import com.yudi.backend.mapper.InventoryItemMapper;
import com.yudi.backend.mapper.SpaceMemberMapper;
import com.yudi.backend.mapper.SysUserMapper;
import com.yudi.backend.service.ExpiryAlertService;
import com.yudi.backend.service.MailSenderService;
import com.yudi.backend.service.SpacePermissionService;
import com.yudi.backend.util.ExpiryStatusUtil;
import com.yudi.backend.vo.expiry.ExpiryAlertVO;
import com.yudi.backend.vo.expiry.ExpiryBoardItemVO;
import com.yudi.backend.vo.expiry.ExpiryBoardVO;
import com.yudi.backend.vo.expiry.ExpiryScanResultVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 保质期倒计时看板与多级临期分级预警服务实现。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ExpiryAlertServiceImpl implements ExpiryAlertService {

    private static final int SPACE_STATUS_ACTIVE = 1;
    private static final int USER_STATUS_ACTIVE = 1;
    private static final String INVENTORY_IN_STOCK = "IN_STOCK";
    private static final String HANDLED_NONE = "NONE";
    private static final Set<String> VALID_ALERT_LEVELS = Set.of(
            ExpiryStatusUtil.STATUS_EXPIRED,
            ExpiryStatusUtil.STATUS_URGENT,
            ExpiryStatusUtil.STATUS_NOTICE
    );
    private static final Set<String> VALID_HANDLED_ACTIONS = Set.of("PLANNED", "DISCARDED", "IGNORED");
    private static final Set<String> VALID_QUERY_HANDLED_ACTIONS = Set.of("NONE", "PLANNED", "DISCARDED", "IGNORED");

    private final ExpiryAlertMapper expiryAlertMapper;
    private final InventoryItemMapper inventoryItemMapper;
    private final FridgeSpaceMapper fridgeSpaceMapper;
    private final SpaceMemberMapper spaceMemberMapper;
    private final SysUserMapper sysUserMapper;
    private final SpacePermissionService spacePermissionService;
    private final MailSenderService mailSenderService;

    @Override
    public ExpiryBoardVO getExpiryBoard(Long spaceId, Long userId, String storageZone) {
        FridgeSpace space = spacePermissionService.requireMember(spaceId, userId);

        LambdaQueryWrapper<InventoryItem> wrapper = new LambdaQueryWrapper<InventoryItem>()
                .eq(InventoryItem::getSpaceId, spaceId)
                .eq(InventoryItem::getStatus, INVENTORY_IN_STOCK)
                .gt(InventoryItem::getQuantity, BigDecimal.ZERO)
                .orderByAsc(InventoryItem::getExpiryDate)
                .orderByAsc(InventoryItem::getId);

        if (StringUtils.hasText(storageZone)) {
            String normalizedZone = storageZone.trim().toUpperCase(Locale.ROOT);
            ThrowUtils.throwIf(!IngredientDictServiceImpl.VALID_ZONES.contains(normalizedZone),
                    ErrorCode.PARAMETER_INVALID, "存储温区仅支持 FRIDGE / FREEZER / PANTRY");
            wrapper.eq(InventoryItem::getStorageZone, normalizedZone);
        }

        List<InventoryItem> items = inventoryItemMapper.selectList(wrapper);
        Long unreadCount = expiryAlertMapper.selectCount(
                new LambdaQueryWrapper<ExpiryAlert>()
                        .eq(ExpiryAlert::getSpaceId, spaceId)
                        .eq(ExpiryAlert::getIsRead, false)
        );

        LocalDate today = ExpiryStatusUtil.today();
        List<ExpiryBoardItemVO> expiredItems = new ArrayList<>();
        List<ExpiryBoardItemVO> urgentItems = new ArrayList<>();
        List<ExpiryBoardItemVO> noticeItems = new ArrayList<>();
        List<ExpiryBoardItemVO> freshItems = new ArrayList<>();

        for (InventoryItem item : items) {
            ExpiryBoardItemVO vo = ExpiryBoardItemVO.from(item, space, today);
            switch (vo.expiryStatus()) {
                case ExpiryStatusUtil.STATUS_EXPIRED -> expiredItems.add(vo);
                case ExpiryStatusUtil.STATUS_URGENT -> urgentItems.add(vo);
                case ExpiryStatusUtil.STATUS_NOTICE -> noticeItems.add(vo);
                case ExpiryStatusUtil.STATUS_FRESH -> freshItems.add(vo);
                default -> throw new IllegalStateException("未处理的新鲜度等级: " + vo.expiryStatus());
            }
        }

        return new ExpiryBoardVO(
                items.size(),
                expiredItems.size(),
                urgentItems.size(),
                noticeItems.size(),
                freshItems.size(),
                unreadCount == null ? 0L : unreadCount,
                space.getUrgentDays(),
                space.getNoticeDays(),
                space.getEmailAlertEnabled(),
                expiredItems,
                urgentItems,
                noticeItems,
                freshItems
        );
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ExpiryScanResultVO scanSpace(Long spaceId, LocalDate alertDate) {
        ThrowUtils.throwIf(spaceId == null, ErrorCode.PARAMETER_NULL, "空间 ID 不能为空");
        FridgeSpace space = fridgeSpaceMapper.selectById(spaceId);
        ThrowUtils.throwIf(space == null || space.getStatus() == null || space.getStatus() != SPACE_STATUS_ACTIVE,
                ErrorCode.SPACE_NOT_FOUND);

        LocalDate targetDate = alertDate == null ? ExpiryStatusUtil.today() : alertDate;
        List<InventoryItem> items = inventoryItemMapper.selectList(
                new LambdaQueryWrapper<InventoryItem>()
                        .eq(InventoryItem::getSpaceId, spaceId)
                        .eq(InventoryItem::getStatus, INVENTORY_IN_STOCK)
                        .gt(InventoryItem::getQuantity, BigDecimal.ZERO)
                        .orderByAsc(InventoryItem::getExpiryDate)
                        .orderByAsc(InventoryItem::getId)
        );

        Set<String> existingKeys = new HashSet<>();
        List<ExpiryAlert> existingAlerts = expiryAlertMapper.selectList(
                new LambdaQueryWrapper<ExpiryAlert>()
                        .eq(ExpiryAlert::getSpaceId, spaceId)
                        .eq(ExpiryAlert::getAlertDate, targetDate)
        );
        for (ExpiryAlert existing : existingAlerts) {
            existingKeys.add(alertKey(existing.getInventoryItemId(), existing.getAlertLevel()));
        }

        int newAlertCount = 0;
        int expiredCount = 0;
        int urgentCount = 0;
        int noticeCount = 0;

        for (InventoryItem item : items) {
            String level = ExpiryStatusUtil.resolveStatus(
                    item.getExpiryDate(), targetDate, space.getUrgentDays(), space.getNoticeDays());
            if (ExpiryStatusUtil.STATUS_FRESH.equals(level)) {
                continue;
            }
            switch (level) {
                case ExpiryStatusUtil.STATUS_EXPIRED -> expiredCount++;
                case ExpiryStatusUtil.STATUS_URGENT -> urgentCount++;
                case ExpiryStatusUtil.STATUS_NOTICE -> noticeCount++;
                default -> throw new IllegalStateException("未处理的预警等级: " + level);
            }

            String key = alertKey(item.getId(), level);
            if (existingKeys.contains(key)) {
                continue;
            }

            ExpiryAlert alert = new ExpiryAlert();
            alert.setSpaceId(spaceId);
            alert.setInventoryItemId(item.getId());
            alert.setIngredientName(item.getIngredientName());
            alert.setAlertLevel(level);
            alert.setAlertDate(targetDate);
            alert.setDaysRemaining((int) ExpiryStatusUtil.calculateDaysRemaining(item.getExpiryDate(), targetDate));
            alert.setIsRead(false);
            alert.setEmailSent(false);
            alert.setHandledAction(HANDLED_NONE);

            try {
                expiryAlertMapper.insert(alert);
                existingKeys.add(key);
                newAlertCount++;
            } catch (DuplicateKeyException ignored) {
                // 并发扫描命中唯一索引时幂等跳过
                existingKeys.add(key);
            }
        }

        boolean emailTriggered = sendDigestEmailIfEnabled(space, targetDate);
        return new ExpiryScanResultVO(
                spaceId,
                targetDate,
                items.size(),
                newAlertCount,
                expiredCount,
                urgentCount,
                noticeCount,
                emailTriggered
        );
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ExpiryScanResultVO scanSpaceManual(Long spaceId, Long userId) {
        spacePermissionService.requireMember(spaceId, userId);
        return scanSpace(spaceId, ExpiryStatusUtil.today());
    }

    @Override
    public void scanAllActiveSpaces() {
        List<FridgeSpace> activeSpaces = fridgeSpaceMapper.selectList(
                new LambdaQueryWrapper<FridgeSpace>().eq(FridgeSpace::getStatus, SPACE_STATUS_ACTIVE)
        );
        if (activeSpaces.isEmpty()) {
            return;
        }
        LocalDate today = ExpiryStatusUtil.today();
        for (FridgeSpace space : activeSpaces) {
            try {
                scanSpace(space.getId(), today);
            } catch (Exception e) {
                log.error("定时扫描空间临期预警失败（单空间已隔离）：spaceId={}", space.getId(), e);
            }
        }
    }

    @Override
    public PageResult<ExpiryAlertVO> pageAlerts(
            Long spaceId, Long userId, String alertLevel, Boolean isRead,
            String handledAction, LocalDate alertDate, long current, long size) {
        spacePermissionService.requireMember(spaceId, userId);

        long safeCurrent = Math.max(current, 1L);
        long safeSize = Math.min(Math.max(size, 1L), 100L);

        LambdaQueryWrapper<ExpiryAlert> wrapper = new LambdaQueryWrapper<ExpiryAlert>()
                .eq(ExpiryAlert::getSpaceId, spaceId);
        if (StringUtils.hasText(alertLevel)) {
            String level = alertLevel.trim().toUpperCase(Locale.ROOT);
            ThrowUtils.throwIf(!VALID_ALERT_LEVELS.contains(level),
                    ErrorCode.PARAMETER_INVALID, "不支持的预警等级：" + alertLevel);
            wrapper.eq(ExpiryAlert::getAlertLevel, level);
        }
        if (isRead != null) {
            wrapper.eq(ExpiryAlert::getIsRead, isRead);
        }
        if (StringUtils.hasText(handledAction)) {
            String action = handledAction.trim().toUpperCase(Locale.ROOT);
            ThrowUtils.throwIf(!VALID_QUERY_HANDLED_ACTIONS.contains(action),
                    ErrorCode.PARAMETER_INVALID, "不支持的处置状态：" + handledAction);
            wrapper.eq(ExpiryAlert::getHandledAction, action);
        }
        if (alertDate != null) {
            wrapper.eq(ExpiryAlert::getAlertDate, alertDate);
        }
        wrapper.orderByDesc(ExpiryAlert::getAlertDate).orderByDesc(ExpiryAlert::getId);

        Page<ExpiryAlert> page = expiryAlertMapper.selectPage(new Page<>(safeCurrent, safeSize), wrapper);
        List<ExpiryAlertVO> records = page.getRecords().stream().map(ExpiryAlertVO::from).toList();
        return PageResult.of(records, page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ExpiryAlertVO markRead(Long spaceId, Long alertId, Long userId) {
        spacePermissionService.requireMember(spaceId, userId);
        ExpiryAlert alert = requireSpaceAlert(spaceId, alertId);

        if (!Boolean.TRUE.equals(alert.getIsRead())) {
            alert.setIsRead(true);
            int updated = expiryAlertMapper.updateById(alert);
            ThrowUtils.throwIf(updated <= 0, ErrorCode.OPERATION_FAILED, "标记预警已读失败");
        }
        ExpiryAlert latest = expiryAlertMapper.selectById(alertId);
        return ExpiryAlertVO.from(latest == null ? alert : latest);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void markAllRead(Long spaceId, Long userId) {
        spacePermissionService.requireMember(spaceId, userId);
        ExpiryAlert updateEntity = new ExpiryAlert();
        updateEntity.setIsRead(true);
        expiryAlertMapper.update(
                updateEntity,
                new LambdaQueryWrapper<ExpiryAlert>()
                        .eq(ExpiryAlert::getSpaceId, spaceId)
                        .eq(ExpiryAlert::getIsRead, false)
        );
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ExpiryAlertVO handleAlert(Long spaceId, Long alertId, Long userId, HandleExpiryAlertRequest request) {
        ThrowUtils.throwIf(request == null || !StringUtils.hasText(request.handledAction()), ErrorCode.PARAMETER_NULL);
        String action = request.handledAction().trim().toUpperCase(Locale.ROOT);
        ThrowUtils.throwIf(!VALID_HANDLED_ACTIONS.contains(action),
                ErrorCode.PARAMETER_INVALID, "处置动作仅支持 PLANNED / DISCARDED / IGNORED");

        spacePermissionService.requireMember(spaceId, userId);
        ExpiryAlert alert = requireSpaceAlert(spaceId, alertId);

        alert.setHandledAction(action);
        alert.setIsRead(true);
        int updated = expiryAlertMapper.updateById(alert);
        ThrowUtils.throwIf(updated <= 0, ErrorCode.OPERATION_FAILED, "更新预警处置状态失败");

        ExpiryAlert latest = expiryAlertMapper.selectById(alertId);
        return ExpiryAlertVO.from(latest == null ? alert : latest);
    }

    private boolean sendDigestEmailIfEnabled(FridgeSpace space, LocalDate targetDate) {
        if (!Boolean.TRUE.equals(space.getEmailAlertEnabled())) {
            return false;
        }
        List<ExpiryAlert> pendingAlerts = expiryAlertMapper.selectList(
                new LambdaQueryWrapper<ExpiryAlert>()
                        .eq(ExpiryAlert::getSpaceId, space.getId())
                        .eq(ExpiryAlert::getAlertDate, targetDate)
                        .eq(ExpiryAlert::getEmailSent, false)
                        .in(ExpiryAlert::getAlertLevel,
                                ExpiryStatusUtil.STATUS_EXPIRED, ExpiryStatusUtil.STATUS_URGENT)
                        .orderByAsc(ExpiryAlert::getDaysRemaining)
                        .orderByAsc(ExpiryAlert::getId)
        );
        if (pendingAlerts.isEmpty()) {
            return false;
        }

        List<SpaceMember> members = spaceMemberMapper.selectList(
                new LambdaQueryWrapper<SpaceMember>().eq(SpaceMember::getSpaceId, space.getId())
        );
        if (members.isEmpty()) {
            return false;
        }
        List<Long> memberUserIds = members.stream().map(SpaceMember::getUserId).distinct().toList();
        List<String> recipientEmails = sysUserMapper.selectList(
                        new LambdaQueryWrapper<SysUser>()
                                .in(SysUser::getId, memberUserIds)
                                .eq(SysUser::getStatus, USER_STATUS_ACTIVE)
                ).stream()
                .map(SysUser::getEmail)
                .filter(StringUtils::hasText)
                .toList();
        if (recipientEmails.isEmpty()) {
            return false;
        }

        String subject = "【Yu-FridgeChef】" + space.getSpaceName() + " 今日临期与过期食材提醒（" + targetDate + "）";
        String body = buildDigestContent(space, targetDate, pendingAlerts);

        boolean anySent = mailSenderService.sendBatchBestEffort(recipientEmails, subject, body);
        if (!anySent) {
            return false;
        }

        List<Long> alertIds = pendingAlerts.stream().map(ExpiryAlert::getId).toList();
        ExpiryAlert updateEntity = new ExpiryAlert();
        updateEntity.setEmailSent(true);
        expiryAlertMapper.update(
                updateEntity,
                new LambdaQueryWrapper<ExpiryAlert>().in(ExpiryAlert::getId, alertIds)
        );
        return true;
    }

    private static String buildDigestContent(
            FridgeSpace space, LocalDate targetDate, List<ExpiryAlert> alerts) {
        StringBuilder sb = new StringBuilder();
        sb.append("您好，空间「").append(space.getSpaceName()).append("」截至 ").append(targetDate)
                .append(" 有以下食材处于已过期或紧急临期状态（共 ").append(alerts.size()).append(" 项）：\n\n");
        for (ExpiryAlert alert : alerts) {
            sb.append("- ").append(alert.getIngredientName()).append("：");
            if (ExpiryStatusUtil.STATUS_EXPIRED.equals(alert.getAlertLevel())) {
                sb.append("已过期 ").append(Math.abs(alert.getDaysRemaining())).append(" 天");
            } else if (alert.getDaysRemaining() != null && alert.getDaysRemaining() == 0) {
                sb.append("今日到期（紧急临期）");
            } else {
                sb.append("剩余 ").append(alert.getDaysRemaining()).append(" 天（紧急临期）");
            }
            sb.append('\n');
        }
        sb.append("\n建议尽快前往 Yu-FridgeChef 发起优先消化配餐，或登记报损清理库存。");
        return sb.toString();
    }

    private ExpiryAlert requireSpaceAlert(Long spaceId, Long alertId) {
        ThrowUtils.throwIf(alertId == null, ErrorCode.PARAMETER_NULL, "预警 ID 不能为空");
        ExpiryAlert alert = expiryAlertMapper.selectById(alertId);
        ThrowUtils.throwIf(alert == null, ErrorCode.NOT_FOUND, "预警记录不存在");
        ThrowUtils.throwIf(!spaceId.equals(alert.getSpaceId()), ErrorCode.SPACE_NO_PERMISSION);
        return alert;
    }

    private static String alertKey(Long inventoryItemId, String alertLevel) {
        return inventoryItemId + ":" + alertLevel;
    }
}
