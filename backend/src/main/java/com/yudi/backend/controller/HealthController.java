package com.yudi.backend.controller;

import com.yudi.backend.common.BaseResponse;
import com.yudi.backend.common.PublicEndpoint;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 服务健康检查接口。
 */
@RestController
@RequestMapping("/api/v1")
public class HealthController {

    @PublicEndpoint
    @GetMapping("/health")
    public BaseResponse<Map<String, String>> health() {
        return BaseResponse.success(Map.of(
                "status", "UP",
                "service", "yu-fridgechef-backend"
        ));
    }
}
