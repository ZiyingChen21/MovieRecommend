package com.cc.movie.entity.request;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * RAG 问答请求体。
 */
@Data
public class RagChatRequest {

    /**
     * 用户问题。
     */
    @NotBlank(message = "问题内容不能为空")
    private String question;
}
