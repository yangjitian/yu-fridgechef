package com.yudi.backend.controller;

import com.yudi.backend.common.BaseResponse;
import com.yudi.backend.common.PageResult;
import com.yudi.backend.common.UserContext;
import com.yudi.backend.dto.expiry.HandleExpiryAlertRequest;
import com.yudi.backend.service.ExpiryAlertService;
import com.yudi.backend.vo.expiry.ExpiryAlertVO;
import com.yudi.backend.vo.expiry.ExpiryBoardVO;
import com.yudi.backend.vo.expiry.ExpiryScanResultVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/**
 * 保质期倒计时看板与临期分级预警接口控制器。
 */
@RestController
@RequestMapping("/api/v1/spaces/{spaceId}")
@RequiredArgsConstructor
public class ExpiryController {

    private final ExpiryAlertService expiryAlertService;

    @GetMapping("/expiry/board")
    public BaseResponse<ExpiryBoardVO> getExpiryBoard(
            @PathVariable Long spaceId,
            @RequestParam(required = false) String storageZone) {
        return BaseResponse.success(
                expiryAlertService.getExpiryBoard(spaceId, UserContext.getUserId(), storageZone));
    }

    @GetMapping("/alerts")
    public BaseResponse<PageResult<ExpiryAlertVO>> pageAlerts(
            @PathVariable Long spaceId,
            @RequestParam(required = false) String alertLevel,
            @RequestParam(required = false) Boolean isRead,
            @RequestParam(required = false) String handledAction,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate alertDate,
            @RequestParam(defaultValue = "1") long current,
            @RequestParam(defaultValue = "20") long size) {
        return BaseResponse.success(expiryAlertService.pageAlerts(
                spaceId, UserContext.getUserId(), alertLevel, isRead, handledAction, alertDate, current, size));
    }

    @PatchMapping("/alerts/{alertId}/read")
    public BaseResponse<ExpiryAlertVO> markRead(
            @PathVariable Long spaceId,
            @PathVariable Long alertId) {
        return BaseResponse.success(expiryAlertService.markRead(spaceId, alertId, UserContext.getUserId()));
    }

    @PatchMapping("/alerts/read-all")
    public BaseResponse<Void> markAllRead(@PathVariable Long spaceId) {
        expiryAlertService.markAllRead(spaceId, UserContext.getUserId());
        return BaseResponse.success();
    }

    @PatchMapping("/alerts/{alertId}/handle")
    public BaseResponse<ExpiryAlertVO> handleAlert(
            @PathVariable Long spaceId,
            @PathVariable Long alertId,
            @Valid @RequestBody HandleExpiryAlertRequest request) {
        return BaseResponse.success(
                expiryAlertService.handleAlert(spaceId, alertId, UserContext.getUserId(), request));
    }

    @PostMapping("/alerts/scan")
    public BaseResponse<ExpiryScanResultVO> scanSpace(@PathVariable Long spaceId) {
        return BaseResponse.success(expiryAlertService.scanSpaceManual(spaceId, UserContext.getUserId()));
    }
}
