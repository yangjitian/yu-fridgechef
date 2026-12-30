package com.yudi.backend.config;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Spring AI 客户端配置：基于自动装配的 {@link ChatClient.Builder} 构建共享 {@link ChatClient}。
 */
@Configuration
public class SpringAiConfig {

    @Bean
    public ChatClient chatClient(ObjectProvider<ChatClient.Builder> builderProvider) {
        ChatClient.Builder builder = builderProvider.getIfAvailable();
        return builder == null ? null : builder.build();
    }
}
