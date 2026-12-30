package com.yudi.backend.service;

import com.yudi.backend.common.PageResult;
import com.yudi.backend.dto.inventory.AiParseConfirmRequest;
import com.yudi.backend.dto.inventory.AiParseRequest;
import com.yudi.backend.vo.inventory.AiIntakeParseVO;
import com.yudi.backend.vo.inventory.AiIntakeRecordVO;
import com.yudi.backend.vo.inventory.InventoryItemVO;

import java.util.List;

/**
 * Spring AI 智能入库解析与确认服务。
 */
public interface AiIntakeService {

    AiIntakeParseVO parseIntake(Long spaceId, Long userId, AiParseRequest request);

    List<InventoryItemVO> confirmIntake(Long spaceId, Long recordId, Long userId, AiParseConfirmRequest request);

    void cancelIntake(Long spaceId, Long recordId, Long userId);

    PageResult<AiIntakeRecordVO> pageRecords(Long spaceId, Long userId, long current, long size);
}
