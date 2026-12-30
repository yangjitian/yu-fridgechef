package com.yudi.backend.util;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.util.Collections;
import java.util.List;

/**
 * 基于 Jackson 3 {@link ObjectMapper} 的 JSON 序列化与反序列化工具。
 */
public final class JsonUtils {

    private static final ObjectMapper OBJECT_MAPPER = JsonMapper.builder().build();

    private JsonUtils() {
    }

    public static String toJson(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return OBJECT_MAPPER.writeValueAsString(value);
        } catch (JacksonException e) {
            throw new IllegalStateException("JSON 序列化失败", e);
        }
    }

    public static <T> T fromJson(String json, Class<T> clazz) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return OBJECT_MAPPER.readValue(json, clazz);
        } catch (JacksonException e) {
            throw new IllegalStateException("JSON 反序列化失败", e);
        }
    }

    public static <T> List<T> fromJsonList(String json, Class<T> elementType) {
        if (json == null || json.isBlank()) {
            return Collections.emptyList();
        }
        try {
            JavaType listType = OBJECT_MAPPER.getTypeFactory()
                    .constructCollectionType(List.class, elementType);
            List<T> result = OBJECT_MAPPER.readValue(json, listType);
            return result == null ? Collections.emptyList() : result;
        } catch (JacksonException e) {
            throw new IllegalStateException("JSON 列表反序列化失败", e);
        }
    }
}
