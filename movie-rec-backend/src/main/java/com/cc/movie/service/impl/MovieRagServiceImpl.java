package com.cc.movie.service.impl;

import com.cc.movie.config.MovieRagProperties;
import com.cc.movie.entity.MovieChunkDocument;
import com.cc.movie.entity.response.RagChunkReferenceResponse;
import com.cc.movie.entity.response.RagRetrieveResponse;
import com.cc.movie.repository.MovieChunkRepository;
import com.cc.movie.service.DeepSeekRagGateway;
import com.cc.movie.service.MovieChunkEmbeddingService;
import com.cc.movie.service.MovieRagService;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 电影 RAG 检索问答服务实现。
 *
 * <p>查询链路为：DeepSeek 查询改写 -> ES 混合召回 -> DeepSeek 重排 -> DeepSeek 基于证据作答。</p>
 */
@Service
public class MovieRagServiceImpl implements MovieRagService {

    private final MovieRagProperties movieRagProperties;

    private final MovieChunkRepository movieChunkRepository;

    private final MovieChunkEmbeddingService movieChunkEmbeddingService;

    private final DeepSeekRagGateway deepSeekRagGateway;

    public MovieRagServiceImpl(MovieRagProperties movieRagProperties,
                               MovieChunkRepository movieChunkRepository,
                               MovieChunkEmbeddingService movieChunkEmbeddingService,
                               DeepSeekRagGateway deepSeekRagGateway) {
        this.movieRagProperties = movieRagProperties;
        this.movieChunkRepository = movieChunkRepository;
        this.movieChunkEmbeddingService = movieChunkEmbeddingService;
        this.deepSeekRagGateway = deepSeekRagGateway;
    }

    /**
     * 执行电影 RAG 检索问答。
     *
     * @param question 用户问题
     * @param topK     返回引用条数
     * @return 检索结果与最终答案
     */
    @Override
    public RagRetrieveResponse retrieve(String question, int topK) {
        DeepSeekRagGateway.QueryRewriteResult rewriteResult = deepSeekRagGateway.rewriteQuery(question);
        String searchText = rewriteResult.rewrittenQuery();
        if (!rewriteResult.keywords().isEmpty()) {
            searchText = searchText + " " + String.join(" ", rewriteResult.keywords());
        }

        float[] queryVector = movieChunkEmbeddingService.embed(searchText);
        List<MovieChunkRepository.MovieChunkSearchHit> recallHits = movieChunkRepository.hybridSearch(
                searchText,
                queryVector,
                movieRagProperties.getRecallSize(),
                movieRagProperties.getNumCandidates()
        );

        List<DeepSeekRagGateway.RagCandidate> candidates = recallHits.stream()
                .map(hit -> mapCandidate(hit.document(), hit.score()))
                .toList();

        int rerankTopK = Math.min(topK, movieRagProperties.getRerankSize());
        List<DeepSeekRagGateway.RerankResult> rerankResults = deepSeekRagGateway.rerank(question, candidates, rerankTopK);
        Map<String, DeepSeekRagGateway.RerankResult> rerankMap = new HashMap<>();
        for (DeepSeekRagGateway.RerankResult rerankResult : rerankResults) {
            rerankMap.put(rerankResult.chunkId(), rerankResult);
        }

        List<RankedCandidate> rankedCandidates = new ArrayList<>();
        for (DeepSeekRagGateway.RagCandidate candidate : candidates) {
            DeepSeekRagGateway.RerankResult rerankResult = rerankMap.get(candidate.chunkId());
            if (rerankResult != null) {
                rankedCandidates.add(new RankedCandidate(candidate, rerankResult));
            }
        }

        rankedCandidates.sort(Comparator.comparingDouble((RankedCandidate item) -> item.rerankResult().score()).reversed());
        List<RankedCandidate> finalCandidates = rankedCandidates.stream()
                .limit(topK)
                .toList();

        List<DeepSeekRagGateway.RagCandidate> answerCandidates = finalCandidates.stream()
                .map(RankedCandidate::candidate)
                .toList();

        RagRetrieveResponse response = new RagRetrieveResponse();
        response.setRewrittenQuery(rewriteResult.rewrittenQuery());
        response.setAnswer(deepSeekRagGateway.answer(question, answerCandidates));
        response.setReferences(finalCandidates.stream().map(this::mapReference).toList());
        return response;
    }

    private DeepSeekRagGateway.RagCandidate mapCandidate(MovieChunkDocument document, double score) {
        return new DeepSeekRagGateway.RagCandidate(
                document.getId(),
                document.getMid(),
                document.getMovieName(),
                document.getChunkType(),
                document.getContent(),
                document.getSummary(),
                score
        );
    }

    private RagChunkReferenceResponse mapReference(RankedCandidate rankedCandidate) {
        RagChunkReferenceResponse response = new RagChunkReferenceResponse();
        response.setMid(rankedCandidate.candidate().mid());
        response.setMovieName(rankedCandidate.candidate().movieName());
        response.setChunkType(rankedCandidate.candidate().chunkType());
        response.setSnippet(abbreviate(rankedCandidate.candidate().content(), 180));
        response.setRecallScore(rankedCandidate.candidate().recallScore());
        response.setRerankScore(rankedCandidate.rerankResult().score());
        response.setReason(rankedCandidate.rerankResult().reason());
        return response;
    }

    private String abbreviate(String text, int maxLength) {
        if (text == null || text.length() <= maxLength) {
            return text;
        }
        return text.substring(0, maxLength) + "...";
    }

    /**
     * 候选片段及其重排结果。
     */
    private record RankedCandidate(DeepSeekRagGateway.RagCandidate candidate,
                                   DeepSeekRagGateway.RerankResult rerankResult) {
    }
}
