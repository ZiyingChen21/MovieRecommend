package com.cc.movie.service.impl;

import com.cc.movie.execption.LlmInvokeException;
import com.cc.movie.service.DeepSeekChatGateway;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/**
 * 基于 LangChain4j 的 DeepSeek 对话网关实现。
 *
 * <p>DeepSeek 提供 OpenAI 兼容接口，本实现依赖
 * {@code langchain4j-open-ai-spring-boot-starter} 自动创建的
 * {@link ChatModel} Bean 完成调用。</p>
 */
@Slf4j
@Service
@ConditionalOnExpression(
        "'${movie.rag.deepseek.enabled:true}' == 'true' and '${movie.rag.deepseek.api-key:}' != ''"
)
public class DeepSeekChatGatewayImpl implements DeepSeekChatGateway {

    private final ChatModel chatModel;

    public DeepSeekChatGatewayImpl(ChatModel chatModel) {
        this.chatModel = chatModel;
    }

    /**
     * 调用 DeepSeek 对话模型。
     *
     * @param systemPrompt 系统提示词
     * @param userMessage 用户消息
     * @return 模型回答
     */
    @Override
    public String chat(String systemPrompt, String userMessage) {
        try {
            ChatRequest chatRequest = ChatRequest.builder()
                    .messages(
                            SystemMessage.from(systemPrompt),
                            UserMessage.from(userMessage)
                    )
                    .build();

            ChatResponse chatResponse = chatModel.chat(chatRequest);
            String answer = chatResponse.aiMessage() == null ? null : chatResponse.aiMessage().text();
            if (!StringUtils.hasText(answer)) {
                throw new LlmInvokeException("DeepSeek 返回内容为空");
            }
            return answer;
        } catch (LlmInvokeException e) {
            throw e;
        } catch (Exception e) {
            log.error("调用 DeepSeek 模型失败", e);
            throw new LlmInvokeException("调用 DeepSeek 模型失败", e);
        }
    }
}
