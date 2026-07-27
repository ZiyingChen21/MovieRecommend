package com.cc.movie.service;

/**
 * DeepSeek 对话网关接口。
 *
 * <p>该接口是系统访问外部大模型服务的统一抽象，业务层不得直接依赖
 * LangChain4j 或具体云厂商 SDK，从而保证后续模型切换、Mock 测试
 * 与降级策略实现的可维护性。</p>
 */
public interface DeepSeekChatGateway {

    /**
     * 调用 DeepSeek 云端大模型执行单轮问答。
     *
     * @param systemPrompt 系统提示词，用于约束模型角色和回答风格
     * @param userMessage 用户输入问题
     * @return 模型生成的文本内容
     */
    String chat(String systemPrompt, String userMessage);
}
