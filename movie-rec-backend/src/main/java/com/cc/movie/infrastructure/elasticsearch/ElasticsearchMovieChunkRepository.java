package com.cc.movie.infrastructure.elasticsearch;

import com.cc.movie.config.MovieRagProperties;
import com.cc.movie.entity.MovieChunkDocument;
import com.cc.movie.execption.LlmInvokeException;
import com.cc.movie.repository.MovieChunkRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Repository;
import org.springframework.util.CollectionUtils;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * 基于 Elasticsearch HTTP API 的电影分片仓储实现。
 *
 * <p>该实现独立维护电影 RAG 分片索引，避免影响现有推荐系统使用的主电影索引。
 * 仓储负责索引重建、批量写入以及 dense_vector + 文本混合召回。</p>
 */
@Slf4j
@Repository
public class ElasticsearchMovieChunkRepository implements MovieChunkRepository {

    private final ObjectMapper objectMapper;

    private final HttpClient httpClient;

    private final MovieRagProperties movieRagProperties;

    private final String elasticsearchUri;

    public ElasticsearchMovieChunkRepository(ObjectMapper objectMapper,
                                             MovieRagProperties movieRagProperties,
                                             @Value("${spring.elasticsearch.uris:http://localhost:9200}") String elasticsearchUri) {
        this.objectMapper = objectMapper;
        this.movieRagProperties = movieRagProperties;
        this.elasticsearchUri = elasticsearchUri;
        this.httpClient = HttpClient.newHttpClient();
    }

    /**
     * 删除并重建 RAG 分片索引。
     */
    @Override
    public void recreateIndex() {
        try {
            deleteIndexIfExists();
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(resolveIndexEndpoint()))
                    .header("Content-Type", "application/json")
                    .PUT(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(buildCreateIndexRequest())))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IOException("创建电影 RAG 分片索引失败: " + response.body());
            }
            log.info("电影 RAG 分片索引创建完成: {}", movieRagProperties.getChunkIndexName());
        } catch (Exception e) {
            throw new IllegalStateException("重建电影 RAG 分片索引失败", e);
        }
    }

    /**
     * 批量写入分片文档。
     *
     * @param chunkDocuments 分片文档
     */
    @Override
    public void saveBatch(List<MovieChunkDocument> chunkDocuments) {
        if (CollectionUtils.isEmpty(chunkDocuments)) {
            return;
        }

        try {
            StringBuilder ndjson = new StringBuilder();
            for (MovieChunkDocument chunkDocument : chunkDocuments) {
                ndjson.append(objectMapper.writeValueAsString(buildBulkAction(chunkDocument.getId()))).append('\n');
                ndjson.append(objectMapper.writeValueAsString(chunkDocument)).append('\n');
            }

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(resolveBulkEndpoint()))
                    .header("Content-Type", "application/x-ndjson")
                    .POST(HttpRequest.BodyPublishers.ofString(ndjson.toString(), StandardCharsets.UTF_8))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IOException("批量写入电影分片失败: " + response.body());
            }

            JsonNode root = objectMapper.readTree(response.body());
            if (root.path("errors").asBoolean(false)) {
                throw new IOException("批量写入电影分片出现错误: " + response.body());
            }
        } catch (Exception e) {
            throw new IllegalStateException("批量写入电影分片失败", e);
        }
    }

    /**
     * 执行 dense_vector + 文本混合召回。
     *
     * @param queryText     改写后的检索文本
     * @param queryVector   查询向量
     * @param size          返回条数
     * @param numCandidates 向量候选池大小
     * @return 命中结果
     */
    @Override
    public List<MovieChunkSearchHit> hybridSearch(String queryText, float[] queryVector, int size, int numCandidates) {
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(resolveSearchEndpoint()))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(
                            buildHybridSearchRequest(queryText, queryVector, size, numCandidates)
                    )))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IOException("电影分片召回失败: " + response.body());
            }
            return parseSearchHits(response.body());
        } catch (Exception e) {
            throw new LlmInvokeException("电影分片召回失败", e);
        }
    }

    private void deleteIndexIfExists() throws IOException, InterruptedException {
        HttpRequest deleteRequest = HttpRequest.newBuilder()
                .uri(URI.create(resolveIndexEndpoint()))
                .DELETE()
                .build();
        HttpResponse<String> response = httpClient.send(deleteRequest, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200 && response.statusCode() != 404) {
            throw new IOException("删除旧分片索引失败: " + response.body());
        }
    }

    private ObjectNode buildCreateIndexRequest() {
        ObjectNode root = objectMapper.createObjectNode();

        ObjectNode settings = root.putObject("settings");
        ObjectNode analysis = settings.putObject("analysis");
        analysis.putObject("normalizer").putObject("keyword_lowercase")
                .put("type", "custom")
                .putArray("filter").add("lowercase");

        ObjectNode mappings = root.putObject("mappings");
        ObjectNode properties = mappings.putObject("properties");
        properties.putObject("id").put("type", "keyword");
        properties.putObject("mid").put("type", "integer");
        properties.putObject("movieName").put("type", "text");
        properties.putObject("chunkType").put("type", "keyword");
        properties.putObject("content").put("type", "text");
        properties.putObject("summary").put("type", "text");
        properties.putObject("searchableText").put("type", "text");
        properties.putObject("tagText").put("type", "text");
        properties.putObject("questionHints").put("type", "text");
        properties.putObject("keywords").put("type", "keyword").put("normalizer", "keyword_lowercase");

        ObjectNode vector = properties.putObject("vector");
        vector.put("type", "dense_vector");
        vector.put("dims", movieRagProperties.getVectorDimensions());
        vector.put("index", true);
        vector.put("similarity", "cosine");

        return root;
    }

    private ObjectNode buildBulkAction(String id) {
        ObjectNode action = objectMapper.createObjectNode();
        action.putObject("index")
                .put("_index", movieRagProperties.getChunkIndexName())
                .put("_id", id);
        return action;
    }

    private ObjectNode buildHybridSearchRequest(String queryText, float[] queryVector, int size, int numCandidates) {
        ObjectNode root = objectMapper.createObjectNode();
        root.put("size", size);

        ObjectNode query = root.putObject("query");
        ObjectNode multiMatch = query.putObject("multi_match");
        multiMatch.put("query", queryText);
        ArrayNode fields = multiMatch.putArray("fields");
        fields.add("movieName^5");
        fields.add("searchableText^4");
        fields.add("summary^3");
        fields.add("tagText^3");
        fields.add("content^2");
        multiMatch.put("operator", "or");

        ObjectNode knn = root.putObject("knn");
        knn.put("field", "vector");
        ArrayNode queryVectorArray = knn.putArray("query_vector");
        for (float value : queryVector) {
            queryVectorArray.add(value);
        }
        knn.put("k", size);
        knn.put("num_candidates", numCandidates);
        knn.put("boost", 0.35D);

        return root;
    }

    private List<MovieChunkSearchHit> parseSearchHits(String responseBody) throws IOException {
        JsonNode hitNodes = objectMapper.readTree(responseBody).path("hits").path("hits");
        List<MovieChunkSearchHit> hits = new ArrayList<>();
        if (!hitNodes.isArray()) {
            return hits;
        }

        for (JsonNode hitNode : hitNodes) {
            JsonNode sourceNode = hitNode.path("_source");
            MovieChunkDocument document = objectMapper.treeToValue(sourceNode, MovieChunkDocument.class);
            if (document.getId() == null) {
                document.setId(hitNode.path("_id").asText());
            }
            hits.add(new MovieChunkSearchHit(document, hitNode.path("_score").asDouble(0D)));
        }
        return hits;
    }

    private String resolveIndexEndpoint() {
        return trimBaseUri() + "/" + movieRagProperties.getChunkIndexName();
    }

    private String resolveBulkEndpoint() {
        return trimBaseUri() + "/_bulk";
    }

    private String resolveSearchEndpoint() {
        return resolveIndexEndpoint() + "/_search";
    }

    private String trimBaseUri() {
        String[] uris = elasticsearchUri.split(",");
        String baseUri = uris[0].trim();
        if (baseUri.endsWith("/")) {
            return baseUri.substring(0, baseUri.length() - 1);
        }
        return baseUri;
    }
}
