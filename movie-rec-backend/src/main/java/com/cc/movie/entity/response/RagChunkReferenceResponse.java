package com.cc.movie.entity.response;

import lombok.Data;

/**
 * RAG 引用片段响应。
 */
@Data
public class RagChunkReferenceResponse {

    /**
     * 电影 ID。
     */
    private Integer mid;

    /**
     * 电影名称。
     */
    private String movieName;

    /**
     * 分片类型。
     */
    private String chunkType;

    /**
     * 片段内容摘录。
     */
    private String snippet;

    /**
     * ES 初始召回得分。
     */
    private Double recallScore;

    /**
     * DeepSeek 重排得分。
     */
    private Double rerankScore;

    /**
     * 重排原因。
     */
    private String reason;
}
