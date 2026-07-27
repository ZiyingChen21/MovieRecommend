package com.cc.movie.service;

/**
 * RAG 对话服务接口。
 *
 * <p>当前阶段先完成 LangChain4j + DeepSeek 的环境搭建与连通性验证，
 * 后续可在该接口实现中继续注入检索器、重排器、会话记忆与提示词模板。</p>
 */
public interface RagChatService {

    /**
     * 执行电影问答。
     *
     * @param question 用户输入的问题
     * @return 大模型生成的回答
     */
    String chat(String question);
}
