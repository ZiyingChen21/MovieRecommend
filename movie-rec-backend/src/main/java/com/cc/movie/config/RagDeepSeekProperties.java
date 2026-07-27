package com.cc.movie.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * DeepSeek 大模型接入配置。
 *
 * <p>该配置用于承载电影 RAG 场景下的业务级参数，而非底层 HTTP 调用参数。
 * LangChain4j/OpenAI 兼容协议相关的连接配置由 {@code langchain4j.open-ai.chat-model.*}
 * 统一管理；本配置仅补充系统提示词、开关以及异步线程池参数，便于后续
 * 文档解析、向量化和问答任务复用。</p>
 */
@Data
@Component
@ConfigurationProperties(prefix = "movie.rag.deepseek")
public class RagDeepSeekProperties {

    /**
     * 是否启用 DeepSeek RAG 能力。
     */
    private boolean enabled = true;

    /**
     * DeepSeek API Key。
     */
    private String apiKey;

    /**
     * DeepSeek OpenAI 兼容接口地址。
     */
    private String baseUrl = "https://api.deepseek.com";

    /**
     * DeepSeek 模型名称。
     */
    private String modelName = "deepseek-v4-flash";

    /**
     * 请求超时时间，单位为秒。
     */
    private long timeoutSeconds = 60L;

    /**
     * 模型温度参数。
     */
    private Double temperature = 0.3D;

    /**
     * 是否打印请求日志。
     */
    private boolean logRequests = true;

    /**
     * 是否打印响应日志。
     */
    private boolean logResponses = true;

    /**
     * 对话系统提示词。
     */
    private String systemPrompt;

    /**
     * 文档处理异步线程池配置。
     */
    private Async async = new Async();

    @Data
    public static class Async {

        /**
         * 核心线程数。
         */
        private int corePoolSize = 4;

        /**
         * 最大线程数。
         */
        private int maxPoolSize = 8;

        /**
         * 队列容量。
         */
        private int queueCapacity = 200;

        /**
         * 空闲线程存活时间，单位为秒。
         */
        private int keepAliveSeconds = 60;

        /**
         * 线程名前缀。
         */
        private String threadNamePrefix = "rag-async-";
    }
}
