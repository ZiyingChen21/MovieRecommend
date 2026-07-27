package com.cc.movie.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;

/**
 * RAG 异步执行器配置。
 *
 * <p>电影文档清洗、切片、向量化等任务通常较重，后续接入时应通过
 * {@code @Async("ragTaskExecutor")} 异步执行，避免阻塞 Web 请求线程。</p>
 */
@Configuration
public class AsyncExecutorConfig {

    /**
     * 创建 RAG 专用线程池。
     *
     * @param properties RAG 配置
     * @return RAG 异步任务执行器
     */
    @Bean("ragTaskExecutor")
    public Executor ragTaskExecutor(RagDeepSeekProperties properties) {
        RagDeepSeekProperties.Async async = properties.getAsync();
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(async.getCorePoolSize());
        executor.setMaxPoolSize(async.getMaxPoolSize());
        executor.setQueueCapacity(async.getQueueCapacity());
        executor.setKeepAliveSeconds(async.getKeepAliveSeconds());
        executor.setThreadNamePrefix(async.getThreadNamePrefix());
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);
        executor.initialize();
        return executor;
    }
}
