package com.cc.movie.service;

import com.cc.movie.entity.response.RagRetrieveResponse;

/**
 * 电影 RAG 检索问答服务接口。
 */
public interface MovieRagService {

    /**
     * 执行电影 RAG 检索问答。
     *
     * @param question 用户问题
     * @param topK     返回引用条数
     * @return 检索问答结果
     */
    RagRetrieveResponse retrieve(String question, int topK);
}
