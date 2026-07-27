package com.cc.movie.service.impl;

import com.cc.movie.config.MovieRagProperties;
import com.cc.movie.service.MovieChunkEmbeddingService;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.Locale;

/**
 * 基于哈希技巧的轻量向量化实现。
 *
 * <p>由于当前 DeepSeek 官方公开接口主要提供对话能力，未提供稳定的公开
 * Embedding 接口文档，因此该实现先通过本地哈希向量完成 ES dense_vector 存储，
 * 再结合 DeepSeek 的查询改写、分片增强与重排来提升召回质量。</p>
 */
@Service
public class HashingMovieChunkEmbeddingService implements MovieChunkEmbeddingService {

    private final MovieRagProperties movieRagProperties;

    public HashingMovieChunkEmbeddingService(MovieRagProperties movieRagProperties) {
        this.movieRagProperties = movieRagProperties;
    }

    /**
     * 将文本转为定长归一化向量。
     *
     * @param text 输入文本
     * @return 归一化向量
     */
    @Override
    public float[] embed(String text) {
        int dimensions = movieRagProperties.getVectorDimensions();
        float[] vector = new float[dimensions];
        if (!StringUtils.hasText(text)) {
            return vector;
        }

        String normalized = text.toLowerCase(Locale.ROOT)
                .replace('|', ' ')
                .replace('^', ' ')
                .replace('\n', ' ');

        String[] tokens = normalized.split("[^\\p{L}\\p{N}]+");
        for (String token : tokens) {
            if (!StringUtils.hasText(token)) {
                continue;
            }

            int hash = token.hashCode();
            int index = Math.floorMod(hash, dimensions);
            int sign = ((hash >>> 1) & 1) == 0 ? 1 : -1;
            vector[index] += sign * Math.min(3.0f, 1.0f + token.length() * 0.1f);

            if (token.length() >= 4) {
                for (int i = 0; i <= token.length() - 3; i++) {
                    String gram = token.substring(i, i + 3);
                    int gramHash = gram.hashCode();
                    int gramIndex = Math.floorMod(gramHash, dimensions);
                    int gramSign = ((gramHash >>> 1) & 1) == 0 ? 1 : -1;
                    vector[gramIndex] += gramSign * 0.35f;
                }
            }
        }

        normalize(vector);
        return vector;
    }

    private void normalize(float[] vector) {
        double sum = 0D;
        for (float value : vector) {
            sum += value * value;
        }
        if (sum == 0D) {
            return;
        }

        float norm = (float) Math.sqrt(sum);
        for (int i = 0; i < vector.length; i++) {
            vector[i] = vector[i] / norm;
        }
    }
}
