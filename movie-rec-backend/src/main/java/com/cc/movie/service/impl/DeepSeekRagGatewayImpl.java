package com.cc.movie.service.impl;

import com.cc.movie.service.DeepSeekChatGateway;
import com.cc.movie.service.DeepSeekRagGateway;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 基于 DeepSeek 的电影 RAG 语义网关实现。
 *
 * <p>该实现统一负责调用 DeepSeek 完成查询改写、分片增强、结果重排和最终答案生成，
 * 并将结果转换为结构化 Java 对象供业务层使用。</p>
 */
@Slf4j
@Service
public class DeepSeekRagGatewayImpl implements DeepSeekRagGateway {

    private static final String JSON_SYSTEM_PROMPT = "你是一个严格输出 JSON 的电影知识检索助手，除 JSON 以外不要输出任何解释。";

    private final DeepSeekChatGateway deepSeekChatGateway;

    private final ObjectMapper objectMapper;

    public DeepSeekRagGatewayImpl(DeepSeekChatGateway deepSeekChatGateway, ObjectMapper objectMapper) {
        this.deepSeekChatGateway = deepSeekChatGateway;
        this.objectMapper = objectMapper;
    }

    /**
     * 使用 DeepSeek 对分片做摘要与关键词增强。
     *
     * @param movieName 电影名称
     * @param chunkType 分片类型
     * @param chunkText 分片原文
     * @return 结构化语义增强结果
     */
    @Override
    public ChunkSemanticResult enrichChunk(String movieName, String chunkType, String chunkText) {
        String userPrompt = """
                请为电影知识库分片生成结构化语义增强结果。
                电影名: %s
                分片类型: %s
                分片内容:
                %s

                请输出 JSON:
                {
                  "summary": "不超过80字的摘要",
                  "keywords": ["关键词1","关键词2"],
                  "questionHints": ["该分片可回答的问题1","问题2"]
                }
                """.formatted(movieName, chunkType, chunkText);

        try {
            JsonNode root = extractJsonNode(deepSeekChatGateway.chat(JSON_SYSTEM_PROMPT, userPrompt));
            return new ChunkSemanticResult(
                    root.path("summary").asText(""),
                    readStringList(root.path("keywords")),
                    readStringList(root.path("questionHints"))
            );
        } catch (Exception e) {
            log.warn("DeepSeek 分片增强失败，使用本地降级结果: {}", e.getMessage());
            return new ChunkSemanticResult(
                    abbreviate(chunkText, 80),
                    extractKeywordsFallback(movieName + " " + chunkText),
                    new ArrayList<>()
            );
        }
    }

    /**
     * 使用 DeepSeek 对用户问题进行检索改写。
     *
     * @param question 用户问题
     * @return 检索改写结果
     */
    @Override
    public QueryRewriteResult rewriteQuery(String question) {
        String userPrompt = """
                请将用户问题改写为适合电影知识库检索的表达，并尽量补充英文电影名、导演、演员、题材等关键词。
                用户问题: %s

                输出 JSON:
                {
                  "rewrittenQuery": "适合检索的中英混合查询串",
                  "keywords": ["关键词1","关键词2","关键词3"]
                }
                """.formatted(question);

        try {
            JsonNode root = extractJsonNode(deepSeekChatGateway.chat(JSON_SYSTEM_PROMPT, userPrompt));
            String rewrittenQuery = root.path("rewrittenQuery").asText(question);
            List<String> keywords = readStringList(root.path("keywords"));
            if (!StringUtils.hasText(rewrittenQuery)) {
                rewrittenQuery = question;
            }
            return new QueryRewriteResult(rewrittenQuery, keywords);
        } catch (Exception e) {
            log.warn("DeepSeek 查询改写失败，使用原始问题: {}", e.getMessage());
            return new QueryRewriteResult(question, extractKeywordsFallback(question));
        }
    }

    /**
     * 使用 DeepSeek 对候选片段进行重排。
     *
     * @param question   用户问题
     * @param candidates 候选片段
     * @param topK       保留条数
     * @return 重排结果
     */
    @Override
    public List<RerankResult> rerank(String question, List<RagCandidate> candidates, int topK) {
        if (candidates.isEmpty()) {
            return new ArrayList<>();
        }

        String candidateText = candidates.stream()
                .limit(Math.min(12, candidates.size()))
                .map(candidate -> """
                        {
                          "chunkId": "%s",
                          "movieName": "%s",
                          "chunkType": "%s",
                          "summary": "%s",
                          "content": "%s",
                          "recallScore": %.4f
                        }
                        """.formatted(
                        candidate.chunkId(),
                        candidate.movieName(),
                        candidate.chunkType(),
                        safeText(candidate.summary()),
                        safeText(abbreviate(candidate.content(), 280)),
                        candidate.recallScore()
                ))
                .collect(Collectors.joining(",\n"));

        String userPrompt = """
                请基于用户问题对候选电影知识片段做相关性重排，分值范围 0 到 1。
                用户问题: %s
                候选片段:
                [%s]

                输出 JSON:
                {
                  "rankedChunks": [
                    {"chunkId":"xxx","score":0.93,"reason":"与问题直接相关"}
                  ]
                }
                只保留最相关的前 %d 个。
                """.formatted(question, candidateText, topK);

        try {
            JsonNode root = extractJsonNode(deepSeekChatGateway.chat(JSON_SYSTEM_PROMPT, userPrompt));
            List<RerankResult> results = new ArrayList<>();
            for (JsonNode node : root.path("rankedChunks")) {
                String chunkId = node.path("chunkId").asText();
                if (!StringUtils.hasText(chunkId)) {
                    continue;
                }
                results.add(new RerankResult(
                        chunkId,
                        node.path("score").asDouble(0.0D),
                        node.path("reason").asText("")
                ));
            }
            if (!results.isEmpty()) {
                return results;
            }
        } catch (Exception e) {
            log.warn("DeepSeek 重排失败，回退为召回排序: {}", e.getMessage());
        }

        return candidates.stream()
                .sorted(Comparator.comparingDouble(RagCandidate::recallScore).reversed())
                .limit(topK)
                .map(candidate -> new RerankResult(candidate.chunkId(), candidate.recallScore(), "按召回得分降级排序"))
                .toList();
    }

    /**
     * 使用最终证据片段生成答案。
     *
     * @param question   用户问题
     * @param candidates 最终证据
     * @return 回答文本
     */
    @Override
    public String answer(String question, List<RagCandidate> candidates) {
        String context = candidates.stream()
                .map(candidate -> """
                        电影ID: %d
                        电影名: %s
                        分片类型: %s
                        摘要: %s
                        原文: %s
                        """.formatted(
                        candidate.mid(),
                        candidate.movieName(),
                        candidate.chunkType(),
                        safeText(candidate.summary()),
                        safeText(abbreviate(candidate.content(), 320))
                ))
                .collect(Collectors.joining("\n---\n"));

        String userPrompt = """
                请仅根据给定电影证据回答问题。如果证据不足，请明确说明“当前召回证据不足”。
                问题: %s

                证据片段:
                %s

                回答要求:
                1. 回答准确、简洁。
                2. 优先直接回答，再补充原因。
                3. 如果涉及推荐，请说明推荐依据。
                """.formatted(question, context);

        return deepSeekChatGateway.chat("你是一名严谨的电影 RAG 问答助手，只能依据提供证据作答。", userPrompt);
    }

    private JsonNode extractJsonNode(String rawText) throws Exception {
        String trimmed = rawText == null ? "" : rawText.trim();
        int objectStart = trimmed.indexOf('{');
        int objectEnd = trimmed.lastIndexOf('}');
        if (objectStart >= 0 && objectEnd > objectStart) {
            return objectMapper.readTree(trimmed.substring(objectStart, objectEnd + 1));
        }
        int arrayStart = trimmed.indexOf('[');
        int arrayEnd = trimmed.lastIndexOf(']');
        if (arrayStart >= 0 && arrayEnd > arrayStart) {
            Map<String, Object> wrapper = new LinkedHashMap<>();
            wrapper.put("rankedChunks", objectMapper.readTree(trimmed.substring(arrayStart, arrayEnd + 1)));
            return objectMapper.valueToTree(wrapper);
        }
        throw new IllegalArgumentException("未能解析模型输出 JSON");
    }

    private List<String> readStringList(JsonNode jsonNode) {
        List<String> results = new ArrayList<>();
        if (jsonNode == null || !jsonNode.isArray()) {
            return results;
        }
        for (JsonNode node : jsonNode) {
            String value = node.asText();
            if (StringUtils.hasText(value)) {
                results.add(value.trim());
            }
        }
        return results;
    }

    private List<String> extractKeywordsFallback(String text) {
        if (!StringUtils.hasText(text)) {
            return new ArrayList<>();
        }
        return List.of(text.split("[^\\p{L}\\p{N}]+")).stream()
                .filter(StringUtils::hasText)
                .map(String::trim)
                .distinct()
                .limit(8)
                .toList();
    }

    private String abbreviate(String text, int maxLength) {
        if (!StringUtils.hasText(text) || text.length() <= maxLength) {
            return safeText(text);
        }
        return text.substring(0, maxLength) + "...";
    }

    private String safeText(String text) {
        return text == null ? "" : text.replace("\"", "'");
    }
}
