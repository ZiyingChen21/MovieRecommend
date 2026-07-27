package com.cc.movie.entity;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 电影 RAG 分片文档。
 *
 * <p>每个电影会被拆分为多个语义片段，并在 Elasticsearch 中保存原文、
 * 标签、LLM 增强摘要、关键词以及向量数据，供后续混合检索与重排使用。</p>
 */
@Data
public class MovieChunkDocument {

    /**
     * 分片文档主键。
     */
    private String id;

    /**
     * 电影 ID。
     */
    private Integer mid;

    /**
     * 电影名称。
     */
    private String movieName;

    /**
     * 分片类型，例如 overview、metadata、credits、tags。
     */
    private String chunkType;

    /**
     * 原始分片正文。
     */
    private String content;

    /**
     * DeepSeek 生成的摘要。
     */
    private String summary;

    /**
     * DeepSeek 提取的语义关键词。
     */
    private List<String> keywords = new ArrayList<>();

    /**
     * DeepSeek 生成的可回答问题提示。
     */
    private List<String> questionHints = new ArrayList<>();

    /**
     * 拼接后的综合检索文本。
     */
    private String searchableText;

    /**
     * 标签文本。
     */
    private String tagText;

    /**
     * 向量数据。
     */
    private float[] vector;
}
