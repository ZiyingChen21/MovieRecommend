package com.cc.movie.service;

import java.util.List;

/**
 * DeepSeek RAG 能力网关接口。
 *
 * <p>该接口统一封装 DeepSeek 在电影 RAG 场景下的四类能力：
 * 分片增强、查询改写、结果重排和基于证据生成答案。</p>
 */
public interface DeepSeekRagGateway {

    /**
     * 对电影分片进行语义增强。
     *
     * @param movieName  电影名称
     * @param chunkType  分片类型
     * @param chunkText  分片原文
     * @return 增强后的摘要与关键词
     */
    ChunkSemanticResult enrichChunk(String movieName, String chunkType, String chunkText);

    /**
     * 对用户问题进行检索改写。
     *
     * @param question 用户问题
     * @return 检索改写结果
     */
    QueryRewriteResult rewriteQuery(String question);

    /**
     * 对召回结果进行大模型重排。
     *
     * @param question   用户问题
     * @param candidates 候选片段
     * @param topK       保留条数
     * @return 重排结果
     */
    List<RerankResult> rerank(String question, List<RagCandidate> candidates, int topK);

    /**
     * 基于最终证据片段生成回答。
     *
     * @param question   用户问题
     * @param candidates 最终证据
     * @return 生成回答
     */
    String answer(String question, List<RagCandidate> candidates);

    /**
     * 分片语义增强结果。
     *
     * @param summary       分片摘要
     * @param keywords      语义关键词
     * @param questionHints 该分片可回答的问题提示
     */
    record ChunkSemanticResult(String summary, List<String> keywords, List<String> questionHints) {
    }

    /**
     * 查询改写结果。
     *
     * @param rewrittenQuery 改写后的检索串
     * @param keywords       检索关键词
     */
    record QueryRewriteResult(String rewrittenQuery, List<String> keywords) {
    }

    /**
     * RAG 候选片段。
     *
     * @param chunkId      分片 ID
     * @param mid          电影 ID
     * @param movieName    电影名称
     * @param chunkType    分片类型
     * @param content      原始内容
     * @param summary      摘要
     * @param recallScore  召回得分
     */
    record RagCandidate(String chunkId,
                        Integer mid,
                        String movieName,
                        String chunkType,
                        String content,
                        String summary,
                        double recallScore) {
    }

    /**
     * 重排结果。
     *
     * @param chunkId 分片 ID
     * @param score   重排分数
     * @param reason  排序原因
     */
    record RerankResult(String chunkId, double score, String reason) {
    }
}
