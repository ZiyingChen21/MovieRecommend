package com.cc.movie.service;

/**
 * 文本向量化服务接口。
 */
public interface MovieChunkEmbeddingService {

    /**
     * 将文本转换为向量。
     *
     * @param text 输入文本
     * @return 标准化后的浮点向量
     */
    float[] embed(String text);
}
