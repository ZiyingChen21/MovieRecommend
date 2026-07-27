package com.cc.movie.service;

import java.util.concurrent.CompletableFuture;

/**
 * 电影分片索引构建服务接口。
 */
public interface MovieChunkIndexService {

    /**
     * 异步重建电影分片索引。
     *
     * @return 已提交任务的 Future
     */
    CompletableFuture<Integer> rebuildChunkIndexAsync();

    /**
     * 同步重建电影分片索引。
     *
     * @return 写入的分片数量
     */
    Integer rebuildChunkIndex();
}
