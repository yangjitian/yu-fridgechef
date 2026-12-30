package com.yudi.backend.common;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class BaseResponseTest {

    @Test
    void successWithDataShouldReturnCode200() {
        Map<String, String> payload = Map.of("key", "value");
        BaseResponse<Map<String, String>> resp = BaseResponse.success(payload);

        assertEquals(200, resp.code());
        assertEquals("操作成功", resp.message());
        assertEquals(payload, resp.data());
    }

    @Test
    void successWithoutDataShouldReturnNullData() {
        BaseResponse<Void> resp = BaseResponse.success();

        assertEquals(200, resp.code());
        assertEquals("操作成功", resp.message());
        assertNull(resp.data());
    }

    @Test
    void errorShouldReturnGivenCodeAndNullData() {
        BaseResponse<Void> resp = BaseResponse.error(400, "参数错误");

        assertEquals(400, resp.code());
        assertEquals("参数错误", resp.message());
        assertNull(resp.data());
    }
}
