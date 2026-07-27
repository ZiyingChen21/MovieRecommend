package com.cc.movie.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 电影 RAG 配置。
 *
 * <p>该配置负责维护分片索引、向量召回、原始 CSV 数据路径以及
 * 分片策略等参数，便于后续根据数据规模和检索效果进行调优。</p>
 */
@Data
@Component
@ConfigurationProperties(prefix = "movie.rag")
public class MovieRagProperties {

    /**
     * 电影分片索引名称。
     */
    private String chunkIndexName = "movie_rag_chunks";

    /**
     * 向量维度。
     */
    private int vectorDimensions = 256;

    /**
     * 初始召回条数。
     */
    private int recallSize = 12;

    /**
     * 向量候选池大小。
     */
    private int numCandidates = 60;

    /**
     * 重排阶段保留条数。
     */
    private int rerankSize = 8;

    /**
     * 批量写入 ES 时的批次大小。
     */
    private int batchSize = 25;

    /**
     * 电影原始 CSV 文件路径。
     */
    private String moviesCsvPath;

    /**
     * 用户标签 CSV 文件路径。
     */
    private String tagsCsvPath;

    /**
     * 分片规则配置。
     */
    private Chunk chunk = new Chunk();

    @Data
    public static class Chunk {

        /**
         * 是否保留空简介电影的描述分片。
         */
        private boolean includeEmptyDescription = false;

        /**
         * 每部电影纳入的最多标签数。
         */
        private int maxTagsPerMovie = 12;
    }
}
