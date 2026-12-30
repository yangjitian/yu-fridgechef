package com.yudi.backend.exception;

import com.yudi.backend.common.ErrorCode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class GlobalExceptionHandlerTest {

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new DummyController())
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void businessExceptionShouldMapHttpStatusAndCode() throws Exception {
        mockMvc.perform(get("/test/biz-404"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404))
                .andExpect(jsonPath("$.message").value(ErrorCode.SPACE_NOT_FOUND.getMessage()))
                .andExpect(jsonPath("$.data").value(nullValue()));

        mockMvc.perform(get("/test/biz-401"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401))
                .andExpect(jsonPath("$.message").value(ErrorCode.NOT_LOGIN.getMessage()));

        mockMvc.perform(get("/test/biz-403"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.message").value(ErrorCode.SPACE_NO_PERMISSION.getMessage()));
    }

    @Test
    void validationAndBadInputShouldReturn400() throws Exception {
        mockMvc.perform(post("/test/valid")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("名称不能为空"));

        mockMvc.perform(post("/test/valid")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{invalid-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("请求体格式错误，请检查 JSON 格式"));

        mockMvc.perform(get("/test/missing-param"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("缺少必要参数：spaceId"));
    }

    @Test
    void unexpectedExceptionsShouldBeSanitized() throws Exception {
        mockMvc.perform(get("/test/runtime-error"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value(500))
                .andExpect(jsonPath("$.message").value(ErrorCode.SYSTEM_ERROR.getMessage()))
                .andExpect(content().string(not(containsString("internal-secret-leak"))));

        mockMvc.perform(get("/test/checked-error"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value(500))
                .andExpect(jsonPath("$.message").value(ErrorCode.SYSTEM_ERROR.getMessage()))
                .andExpect(content().string(not(containsString("sql-internal-detail"))));
    }

    @RestController
    @RequestMapping("/test")
    static class DummyController {

        @GetMapping("/biz-404")
        public void biz404() {
            ThrowUtils.throwIf(true, ErrorCode.SPACE_NOT_FOUND);
        }

        @GetMapping("/biz-401")
        public void biz401() {
            ThrowUtils.throwIf(true, ErrorCode.NOT_LOGIN);
        }

        @GetMapping("/biz-403")
        public void biz403() {
            ThrowUtils.throwIf(true, ErrorCode.SPACE_NO_PERMISSION);
        }

        @PostMapping("/valid")
        public void valid(@Valid @RequestBody DummyRequest req) {
        }

        @GetMapping("/missing-param")
        public void missingParam(@RequestParam Long spaceId) {
        }

        @GetMapping("/runtime-error")
        public void runtimeError() {
            throw new RuntimeException("internal-secret-leak");
        }

        @GetMapping("/checked-error")
        public void checkedError() throws Exception {
            throw new Exception("sql-internal-detail");
        }
    }

    record DummyRequest(@NotBlank(message = "名称不能为空") String name) {
    }
}
