package com.cc.movie.service.impl;

import com.cc.movie.config.RagDeepSeekProperties;
import com.cc.movie.service.DeepSeekChatGateway;
import com.cc.movie.service.RagChatService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/**
 * RAG 对话服务实现。
 *
 * <p>当前实现聚焦于大模型链路打通，暂不引入检索增强逻辑。
 * 当后续接入 ES/Mongo 检索结果后，可在此处完成 Prompt 拼装、
 * 上下文裁剪以及回答后处理。</p>
 */
@Service
@ConditionalOnExpression(
        "'${movie.rag.deepseek.enabled:true}' == 'true' and '${movie.rag.deepseek.api-key:}' != ''"
)
public class RagChatServiceImpl implements RagChatService {

    private final DeepSeekChatGateway deepSeekChatGateway;

    private final RagDeepSeekProperties ragDeepSeekProperties;

    public RagChatServiceImpl(DeepSeekChatGateway deepSeekChatGateway,
                              RagDeepSeekProperties ragDeepSeekProperties) {
        this.deepSeekChatGateway = deepSeekChatGateway;
        this.ragDeepSeekProperties = ragDeepSeekProperties;
    }

    /**
     * 执行单轮问答。
     *
     * @param question 用户问题
     * @return 模型回复
     */
    @Override
    public String chat(String question) {
        if (!ragDeepSeekProperties.isEnabled()) {
            throw new IllegalStateException("DeepSeek RAG 能力当前未启用");
        }

        String systemPrompt = ragDeepSeekProperties.getSystemPrompt();
        if (!StringUtils.hasText(systemPrompt)) {
            systemPrompt = "你是一名专业的电影推荐与问答助手，请结合电影领域知识回答问题。";
        }

        return deepSeekChatGateway.chat(systemPrompt, question);
    }
}
