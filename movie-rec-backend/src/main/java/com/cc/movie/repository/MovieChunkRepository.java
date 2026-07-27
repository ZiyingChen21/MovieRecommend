package com.cc.movie.repository;

import com.cc.movie.entity.MovieChunkDocument;

import java.util.List;

/**
 * 电影分片索引仓储接口。
 *
 * <p>该接口统一抽象 Elasticsearch 中的分片索引管理、批量写入以及混合召回能力，
 * 业务层不得直接依赖具体的 ES HTTP 调用细节。</p>
 */
public interface MovieChunkRepository {

    /**
     * 重建电影分片索引。
     */
    void recreateIndex();

    /**
     * 批量写入电影分片。
     *
     * @param chunkDocuments 分片文档列表
     */
    void saveBatch(List<MovieChunkDocument> chunkDocuments);

    /**
     * 执行混合检索。
     *
     * @param queryText     改写后的检索文本
     * @param queryVector   查询向量
     * @param size          返回条数
     * @param numCandidates 向量候选池大小
     * @return 命中的分片文档及其得分
     */
    List<MovieChunkSearchHit> hybridSearch(String queryText, float[] queryVector, int size, int numCandidates);

    /**
     * 检索命中结果。
     *
     * @param document 分片文档
     * @param score    ES 召回得分
     */
    record MovieChunkSearchHit(MovieChunkDocument document, double score) {
    }
}
