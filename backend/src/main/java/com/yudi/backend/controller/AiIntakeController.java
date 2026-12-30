package com.yudi.backend.controller;

import com.yudi.backend.common.BaseResponse;
import com.yudi.backend.common.PageResult;
import com.yudi.backend.common.UserContext;
import com.yudi.backend.dto.inventory.AiParseConfirmRequest;
import com.yudi.backend.dto.inventory.AiParseRequest;
import com.yudi.backend.service.AiIntakeService;
import com.yudi.backend.vo.inventory.AiIntakeParseVO;
import com.yudi.backend.vo.inventory.AiIntakeRecordVO;
import com.yudi.backend.vo.inventory.InventoryItemVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Spring AI 智能入库解析与草稿确认接口控制器。
 */
@RestController
@RequestMapping("/api/v1/spaces/{spaceId}/inventory/ai-parse")
@RequiredArgsConstructor
public class AiIntakeController {

    private final AiIntakeService aiIntakeService;

    @PostMapping
    public BaseResponse<AiIntakeParseVO> parseIntake(
            @PathVariable Long spaceId,
            @Valid @RequestBody AiParseRequest request) {
        return BaseResponse.success(aiIntakeService.parseIntake(spaceId, UserContext.getUserId(), request));
    }

    @PostMapping("/{recordId}/confirm")
    public BaseResponse<List<InventoryItemVO>> confirmIntake(
            @PathVariable Long spaceId,
            @PathVariable Long recordId,
            @Valid @RequestBody AiParseConfirmRequest request) {
        return BaseResponse.success(
                aiIntakeService.confirmIntake(spaceId, recordId, UserContext.getUserId(), request));
    }

    @PostMapping("/{recordId}/cancel")
    public BaseResponse<Void> cancelIntake(
            @PathVariable Long spaceId,
            @PathVariable Long recordId) {
        aiIntakeService.cancelIntake(spaceId, recordId, UserContext.getUserId());
        return BaseResponse.success();
    }

    @GetMapping("/records")
    public BaseResponse<PageResult<AiIntakeRecordVO>> pageRecords(
            @PathVariable Long spaceId,
            @RequestParam(defaultValue = "1") long current,
            @RequestParam(defaultValue = "20") long size) {
        return BaseResponse.success(
                aiIntakeService.pageRecords(spaceId, UserContext.getUserId(), current, size));
    }
}
