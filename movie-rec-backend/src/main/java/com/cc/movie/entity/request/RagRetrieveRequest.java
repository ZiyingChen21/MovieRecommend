package com.cc.movie.entity.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * RAG 检索问答请求。
 */
@Data
public class RagRetrieveRequest {

    /**
     * 用户问题。
     */
    @NotBlank(message = "问题内容不能为空")
    private String question;

    /**
     * 最终返回引用片段数量。
     */
    @Min(value = 1, message = "topK 不能小于 1")
    @Max(value = 10, message = "topK 不能大于 10")
    private Integer topK = 5;
}
