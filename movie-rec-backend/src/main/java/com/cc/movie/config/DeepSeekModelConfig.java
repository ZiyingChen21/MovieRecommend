package com.cc.movie.config;

import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.openai.OpenAiChatModel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/**
 * DeepSeek 模型 Bean 配置。
 *
 * <p>DeepSeek 提供 OpenAI 兼容接口，因此此处通过
 * {@link OpenAiChatModel} 完成接入，避免直接依赖不兼容当前
 * Spring Boot 版本的 Starter 自动装配。</p>
 */
@Slf4j
@Configuration
public class DeepSeekModelConfig {

    /**
     * 创建 DeepSeek 对话模型 Bean。
     *
     * @param properties DeepSeek 配置
     * @return LangChain4j ChatModel
     */
    @Bean
    @ConditionalOnExpression(
            "'${movie.rag.deepseek.enabled:true}' == 'true' and '${movie.rag.deepseek.api-key:}' != ''"
    )
    public ChatModel deepSeekChatModel(RagDeepSeekProperties properties) {
        log.info("初始化 DeepSeek ChatModel, modelName={}", properties.getModelName());

        return OpenAiChatModel.builder()
                .apiKey(properties.getApiKey())
                .baseUrl(properties.getBaseUrl())
                .modelName(properties.getModelName())
                .temperature(properties.getTemperature())
                .timeout(Duration.ofSeconds(properties.getTimeoutSeconds()))
                .logRequests(properties.isLogRequests())
                .logResponses(properties.isLogResponses())
                .build();
    }
}
