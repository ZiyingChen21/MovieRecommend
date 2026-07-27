package com.cc.movie.entity.response;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * RAG 检索问答响应。
 */
@Data
public class RagRetrieveResponse {

    /**
     * 改写后的检索表达。
     */
    private String rewrittenQuery;

    /**
     * 最终回答。
     */
    private String answer;

    /**
     * 引用片段列表。
     */
    private List<RagChunkReferenceResponse> references = new ArrayList<>();
}
