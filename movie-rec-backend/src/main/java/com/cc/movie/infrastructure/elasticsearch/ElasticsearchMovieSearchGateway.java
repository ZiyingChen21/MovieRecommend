package com.cc.movie.infrastructure.elasticsearch;

import co.elastic.clients.elasticsearch._types.query_dsl.Operator;
import co.elastic.clients.elasticsearch._types.query_dsl.TextQueryType;
import com.cc.movie.entity.EsMovie;
import com.cc.movie.entity.Recommendation;
import com.cc.movie.search.MovieSearchCriteria;
import com.cc.movie.search.MovieSearchGateway;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.elasticsearch.client.elc.NativeQuery;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.SearchHit;
import org.springframework.data.elasticsearch.core.SearchHits;
import org.springframework.data.elasticsearch.core.document.Document;
import org.springframework.data.elasticsearch.core.mapping.IndexCoordinates;
import org.springframework.data.elasticsearch.core.query.UpdateQuery;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Component
public class ElasticsearchMovieSearchGateway implements MovieSearchGateway {

    private final ElasticsearchOperations elasticsearchOperations;
    private final MovieSearchProperties properties;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    private final String elasticsearchUri;

    public ElasticsearchMovieSearchGateway(ElasticsearchOperations elasticsearchOperations,
                                           MovieSearchProperties properties,
                                           ObjectMapper objectMapper,
                                           @Value("${spring.elasticsearch.uris:http://localhost:9200}") String elasticsearchUri) {
        this.elasticsearchOperations = elasticsearchOperations;
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.elasticsearchUri = elasticsearchUri;
        this.httpClient = HttpClient.newHttpClient();
    }

    @Override
    public List<Recommendation> search(MovieSearchCriteria criteria) {
        try {
            NativeQuery query = switch (criteria.type()) {
                case TEXT -> textQuery(criteria);
                case GENRE -> genreQuery(criteria);
            };

            SearchHits<EsMovie> hits = elasticsearchOperations.search(
                    query,
                    EsMovie.class,
                    IndexCoordinates.of(properties.getIndexName())
            );

            List<Recommendation> recommendations = new ArrayList<>();
            for (SearchHit<EsMovie> hit : hits.getSearchHits()) {
                EsMovie movie = hit.getContent();
                if (movie.getMid() != null) {
                    recommendations.add(new Recommendation(movie.getMid(), (double) hit.getScore()));
                }
            }
            log.info("{} -> hit {} records", criteria.keyword(), hits.getTotalHits());
            return recommendations;
        } catch (Exception e) {
            if (isLegacyEsCompatibilityError(e)) {
                log.warn("Spring Data Elasticsearch client is incompatible with the running Elasticsearch node, using HTTP fallback: {}", e.getMessage());
                return fallbackSearch(criteria);
            }
            log.error("Elasticsearch search failed: {}", e.getMessage());
            return new ArrayList<>();
        }
    }

    @Override
    public void appendGenreTag(Integer mid, String tagName) {
        EsMovie esMovie = elasticsearchOperations.get(
                String.valueOf(mid),
                EsMovie.class,
                IndexCoordinates.of(properties.getIndexName())
        );
        if (esMovie == null) {
            return;
        }

        String currentGenres = esMovie.getGenres();
        String updatedGenres = (currentGenres == null || currentGenres.isEmpty())
                ? tagName
                : currentGenres + "|" + tagName;

        Document document = Document.create();
        document.put(properties.getGenreField(), updatedGenres);

        UpdateQuery updateQuery = UpdateQuery.builder(String.valueOf(mid))
                .withDocument(document)
                .withDocAsUpsert(true)
                .build();

        elasticsearchOperations.update(updateQuery, IndexCoordinates.of(properties.getIndexName()));
    }

    private NativeQuery textQuery(MovieSearchCriteria criteria) {
        return NativeQuery.builder()
                .withQuery(query -> query.bool(bool -> bool
                        .should(subQuery -> subQuery.multiMatch(multiMatch -> multiMatch
                                .query(criteria.keyword())
                                .fields(properties.getTextFields())
                                .type(TextQueryType.BestFields)
                                .operator(Operator.Or)
                                .fuzziness("AUTO")
                                .prefixLength(0)
                                .maxExpansions(50)
                                .boost(2.0f)))
                        .should(subQuery -> subQuery.multiMatch(multiMatch -> multiMatch
                                .query(criteria.keyword())
                                .fields(properties.getTextFields())
                                .type(TextQueryType.PhrasePrefix)
                                .boost(1.0f)))
                        .minimumShouldMatch("1")))
                .withMaxResults(criteria.limit())
                .build();
    }

    private NativeQuery genreQuery(MovieSearchCriteria criteria) {
        return NativeQuery.builder()
                .withQuery(query -> query.fuzzy(fuzzy -> fuzzy
                        .field(properties.getGenreField())
                        .value(criteria.keyword())))
                .withMaxResults(criteria.limit())
                .build();
    }

    private boolean isLegacyEsCompatibilityError(Exception exception) {
        return exception.getMessage() != null && exception.getMessage().contains("Missing [X-Elastic-Product] header");
    }

    private List<Recommendation> fallbackSearch(MovieSearchCriteria criteria) {
        try {
            String requestBody = objectMapper.writeValueAsString(buildFallbackQuery(criteria));
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(resolveSearchEndpoint()))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(requestBody))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.error("Elasticsearch fallback search failed with status {}: {}", response.statusCode(), response.body());
                return new ArrayList<>();
            }

            List<Recommendation> recommendations = parseFallbackSearchResponse(response.body());
            log.info("{} -> fallback hit {} records", criteria.keyword(), recommendations.size());
            return recommendations;
        } catch (Exception fallbackException) {
            log.error("Elasticsearch fallback search failed: {}", fallbackException.getMessage());
            return new ArrayList<>();
        }
    }

    private ObjectNode buildFallbackQuery(MovieSearchCriteria criteria) {
        ObjectNode root = objectMapper.createObjectNode();
        root.put("size", criteria.limit());

        switch (criteria.type()) {
            case TEXT -> root.set("query", buildTextFallbackQuery(criteria.keyword()));
            case GENRE -> root.set("query", buildGenreFallbackQuery(criteria.keyword()));
        }
        return root;
    }

    private ObjectNode buildTextFallbackQuery(String keyword) {
        ObjectNode boolQuery = objectMapper.createObjectNode();
        ArrayNode shouldArray = objectMapper.createArrayNode();

        ObjectNode fuzzyMatch = objectMapper.createObjectNode();
        ObjectNode fuzzyMultiMatch = objectMapper.createObjectNode();
        fuzzyMultiMatch.put("query", keyword);
        ArrayNode fuzzyFields = fuzzyMultiMatch.putArray("fields");
        for (String field : properties.getTextFields()) {
            fuzzyFields.add(field);
        }
        fuzzyMultiMatch.put("type", "best_fields");
        fuzzyMultiMatch.put("operator", "or");
        fuzzyMultiMatch.put("fuzziness", "AUTO");
        fuzzyMultiMatch.put("prefix_length", 0);
        fuzzyMultiMatch.put("max_expansions", 50);
        fuzzyMultiMatch.put("boost", 2.0);
        fuzzyMatch.set("multi_match", fuzzyMultiMatch);
        shouldArray.add(fuzzyMatch);

        ObjectNode prefixMatch = objectMapper.createObjectNode();
        ObjectNode prefixMultiMatch = objectMapper.createObjectNode();
        prefixMultiMatch.put("query", keyword);
        ArrayNode prefixFields = prefixMultiMatch.putArray("fields");
        for (String field : properties.getTextFields()) {
            prefixFields.add(field);
        }
        prefixMultiMatch.put("type", "phrase_prefix");
        prefixMultiMatch.put("boost", 1.0);
        prefixMatch.set("multi_match", prefixMultiMatch);
        shouldArray.add(prefixMatch);

        boolQuery.set("should", shouldArray);
        boolQuery.put("minimum_should_match", 1);

        ObjectNode query = objectMapper.createObjectNode();
        query.set("bool", boolQuery);
        return query;
    }

    private ObjectNode buildGenreFallbackQuery(String keyword) {
        ObjectNode fuzzy = objectMapper.createObjectNode();
        ObjectNode fieldNode = objectMapper.createObjectNode();
        fieldNode.put("value", keyword);
        fuzzy.set(properties.getGenreField(), fieldNode);

        ObjectNode query = objectMapper.createObjectNode();
        query.set("fuzzy", fuzzy);
        return query;
    }

    private List<Recommendation> parseFallbackSearchResponse(String responseBody) throws IOException {
        JsonNode root = objectMapper.readTree(responseBody);
        JsonNode hitNodes = root.path("hits").path("hits");
        List<Recommendation> recommendations = new ArrayList<>();

        if (!hitNodes.isArray()) {
            return recommendations;
        }

        for (JsonNode hitNode : hitNodes) {
            JsonNode sourceNode = hitNode.path("_source");
            JsonNode midNode = sourceNode.path("mid");
            if (!midNode.canConvertToInt()) {
                continue;
            }

            double score = hitNode.path("_score").asDouble(0.0);
            recommendations.add(new Recommendation(midNode.asInt(), score));
        }
        return recommendations;
    }

    private String resolveSearchEndpoint() {
        String[] uris = elasticsearchUri.split(",");
        String baseUri = uris[0].trim();
        if (baseUri.endsWith("/")) {
            baseUri = baseUri.substring(0, baseUri.length() - 1);
        }
        return baseUri + "/" + properties.getIndexName() + "/_search";
    }
}
