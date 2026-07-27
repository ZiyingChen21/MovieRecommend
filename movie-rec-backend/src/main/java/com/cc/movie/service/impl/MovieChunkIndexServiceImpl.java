package com.cc.movie.service.impl;

import com.cc.movie.config.MovieRagProperties;
import com.cc.movie.entity.MovieChunkDocument;
import com.cc.movie.service.DeepSeekRagGateway;
import com.cc.movie.service.MovieChunkEmbeddingService;
import com.cc.movie.service.MovieChunkIndexService;
import com.cc.movie.repository.MovieChunkRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

/**
 * 电影分片索引构建服务实现。
 *
 * <p>该实现会基于 movies.csv 与 tags.csv 构建逻辑分片，使用 DeepSeek 生成
 * 语义摘要与关键词，然后再生成向量并写入 Elasticsearch RAG 分片索引。</p>
 */
@Slf4j
@Service
public class MovieChunkIndexServiceImpl implements MovieChunkIndexService {

    private final MovieRagProperties movieRagProperties;

    private final MovieChunkRepository movieChunkRepository;

    private final MovieChunkEmbeddingService movieChunkEmbeddingService;

    private final DeepSeekRagGateway deepSeekRagGateway;

    public MovieChunkIndexServiceImpl(MovieRagProperties movieRagProperties,
                                      MovieChunkRepository movieChunkRepository,
                                      MovieChunkEmbeddingService movieChunkEmbeddingService,
                                      DeepSeekRagGateway deepSeekRagGateway) {
        this.movieRagProperties = movieRagProperties;
        this.movieChunkRepository = movieChunkRepository;
        this.movieChunkEmbeddingService = movieChunkEmbeddingService;
        this.deepSeekRagGateway = deepSeekRagGateway;
    }

    /**
     * 异步重建电影分片索引。
     *
     * @return 构建完成后的分片数
     */
    @Override
    @Async("ragTaskExecutor")
    public CompletableFuture<Integer> rebuildChunkIndexAsync() {
        return CompletableFuture.completedFuture(rebuildChunkIndex());
    }

    /**
     * 同步重建电影分片索引。
     *
     * @return 写入 ES 的分片数量
     */
    @Override
    public Integer rebuildChunkIndex() {
        Map<Integer, List<String>> movieTags = loadTags();
        List<MovieCsvRecord> movies = loadMovies();
        movieChunkRepository.recreateIndex();

        int batchSize = movieRagProperties.getBatchSize();
        List<MovieChunkDocument> batch = new ArrayList<>();
        int totalChunks = 0;

        for (MovieCsvRecord movie : movies) {
            List<MovieChunkDocument> chunks = buildChunks(movie, movieTags.getOrDefault(movie.mid(), List.of()));
            for (MovieChunkDocument chunk : chunks) {
                batch.add(chunk);
                totalChunks++;
                if (batch.size() >= batchSize) {
                    movieChunkRepository.saveBatch(batch);
                    batch.clear();
                }
            }
        }

        if (!batch.isEmpty()) {
            movieChunkRepository.saveBatch(batch);
        }

        log.info("电影 RAG 分片索引构建完成，共写入 {} 个分片", totalChunks);
        return totalChunks;
    }

    private List<MovieChunkDocument> buildChunks(MovieCsvRecord movie, List<String> tags) {
        List<MovieChunkDocument> chunks = new ArrayList<>();

        String overview = """
                电影名称: %s
                剧情简介: %s
                """.formatted(movie.name(), defaultText(movie.descri()));
        if (movieRagProperties.getChunk().isIncludeEmptyDescription() || StringUtils.hasText(movie.descri())) {
            chunks.add(createChunk(movie, "overview", overview, tags));
        }

        String metadata = """
                电影名称: %s
                类型: %s
                语言: %s
                时长: %s
                发行时间: %s
                拍摄时间: %s
                """.formatted(
                movie.name(),
                defaultText(movie.genres()),
                defaultText(movie.language()),
                defaultText(movie.timelong()),
                defaultText(movie.issue()),
                defaultText(movie.shoot())
        );
        chunks.add(createChunk(movie, "metadata", metadata, tags));

        String credits = """
                电影名称: %s
                导演: %s
                演员: %s
                """.formatted(movie.name(), defaultText(movie.directors()), defaultText(movie.actors()));
        chunks.add(createChunk(movie, "credits", credits, tags));

        if (!tags.isEmpty()) {
            String tagChunk = """
                    电影名称: %s
                    用户标签: %s
                    官方类型: %s
                    """.formatted(movie.name(), String.join(" | ", tags), defaultText(movie.genres()));
            chunks.add(createChunk(movie, "tags", tagChunk, tags));
        }

        return chunks;
    }

    private MovieChunkDocument createChunk(MovieCsvRecord movie, String chunkType, String content, List<String> tags) {
        DeepSeekRagGateway.ChunkSemanticResult semanticResult =
                deepSeekRagGateway.enrichChunk(movie.name(), chunkType, content);

        MovieChunkDocument document = new MovieChunkDocument();
        document.setId(movie.mid() + "_" + chunkType);
        document.setMid(movie.mid());
        document.setMovieName(movie.name());
        document.setChunkType(chunkType);
        document.setContent(content);
        document.setSummary(semanticResult.summary());
        document.setKeywords(semanticResult.keywords());
        document.setQuestionHints(semanticResult.questionHints());
        document.setTagText(String.join(" ", tags));

        String searchableText = buildSearchableText(movie.name(), content, semanticResult, tags);
        document.setSearchableText(searchableText);
        document.setVector(movieChunkEmbeddingService.embed(searchableText));
        return document;
    }

    private String buildSearchableText(String movieName,
                                       String content,
                                       DeepSeekRagGateway.ChunkSemanticResult semanticResult,
                                       List<String> tags) {
        StringBuilder builder = new StringBuilder();
        builder.append(defaultText(movieName)).append('\n');
        builder.append(defaultText(content)).append('\n');
        builder.append(defaultText(semanticResult.summary())).append('\n');
        if (!semanticResult.keywords().isEmpty()) {
            builder.append(String.join(" ", semanticResult.keywords())).append('\n');
        }
        if (!semanticResult.questionHints().isEmpty()) {
            builder.append(String.join(" ", semanticResult.questionHints())).append('\n');
        }
        if (!tags.isEmpty()) {
            builder.append(String.join(" ", tags));
        }
        return builder.toString().trim();
    }

    private List<MovieCsvRecord> loadMovies() {
        Path path = Path.of(movieRagProperties.getMoviesCsvPath());
        try {
            return Files.readAllLines(path, StandardCharsets.UTF_8).stream()
                    .filter(StringUtils::hasText)
                    .map(this::parseMovie)
                    .toList();
        } catch (IOException e) {
            throw new IllegalStateException("读取 movies.csv 失败: " + path, e);
        }
    }

    private Map<Integer, List<String>> loadTags() {
        Path path = Path.of(movieRagProperties.getTagsCsvPath());
        Map<Integer, Map<String, Long>> frequencyMap = new HashMap<>();
        try {
            for (String line : Files.readAllLines(path, StandardCharsets.UTF_8)) {
                if (!StringUtils.hasText(line)) {
                    continue;
                }
                String[] fields = line.split(",", 4);
                if (fields.length < 3) {
                    continue;
                }
                Integer mid = Integer.parseInt(fields[1].trim());
                String tag = fields[2].trim();
                if (!StringUtils.hasText(tag)) {
                    continue;
                }
                frequencyMap.computeIfAbsent(mid, key -> new HashMap<>())
                        .merge(tag, 1L, Long::sum);
            }
        } catch (IOException e) {
            throw new IllegalStateException("读取 tags.csv 失败: " + path, e);
        }

        int limit = movieRagProperties.getChunk().getMaxTagsPerMovie();
        Map<Integer, List<String>> tagsByMovie = new LinkedHashMap<>();
        for (Map.Entry<Integer, Map<String, Long>> entry : frequencyMap.entrySet()) {
            List<String> tags = entry.getValue().entrySet().stream()
                    .sorted(Map.Entry.<String, Long>comparingByValue(Comparator.reverseOrder()))
                    .map(Map.Entry::getKey)
                    .limit(limit)
                    .collect(Collectors.toList());
            tagsByMovie.put(entry.getKey(), tags);
        }
        return tagsByMovie;
    }

    private MovieCsvRecord parseMovie(String line) {
        String[] fields = line.split("\\^", -1);
        if (fields.length < 10) {
            throw new IllegalArgumentException("movies.csv 行字段数量不足: " + line);
        }
        return new MovieCsvRecord(
                Integer.parseInt(fields[0].trim()),
                fields[1].trim(),
                fields[2].trim(),
                fields[3].trim(),
                fields[4].trim(),
                fields[5].trim(),
                fields[6].trim(),
                fields[7].trim(),
                fields[8].trim(),
                fields[9].trim()
        );
    }

    private String defaultText(String value) {
        return StringUtils.hasText(value) ? value.trim() : "暂无";
    }

    /**
     * 电影 CSV 原始记录。
     */
    private record MovieCsvRecord(Integer mid,
                                  String name,
                                  String descri,
                                  String timelong,
                                  String issue,
                                  String shoot,
                                  String language,
                                  String genres,
                                  String actors,
                                  String directors) {
    }
}
