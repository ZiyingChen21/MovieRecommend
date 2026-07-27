package com.cc.movie.controller;

import com.cc.movie.common.R;
import com.cc.movie.entity.request.RagChatRequest;
import com.cc.movie.entity.request.RagRetrieveRequest;
import com.cc.movie.entity.response.RagRetrieveResponse;
import com.cc.movie.service.MovieChunkIndexService;
import com.cc.movie.service.MovieRagService;
import com.cc.movie.service.RagChatService;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 电影 RAG 控制器。
 *
 * <p>当前控制器提供三类能力：
 * 1. 最小对话验通接口；
 * 2. 基于电影分片索引的检索增强问答；
 * 3. 基于 movies.csv 与 tags.csv 的异步分片索引重建能力。</p>
 */
@Slf4j
@RestController
@ConditionalOnExpression(
        "'${movie.rag.deepseek.enabled:true}' == 'true' and '${movie.rag.deepseek.api-key:}' != ''"
)
@RequestMapping("/rag")
public class RagController {

    private final RagChatService ragChatService;

    private final MovieRagService movieRagService;

    private final MovieChunkIndexService movieChunkIndexService;

    public RagController(RagChatService ragChatService,
                         MovieRagService movieRagService,
                         MovieChunkIndexService movieChunkIndexService) {
        this.ragChatService = ragChatService;
        this.movieRagService = movieRagService;
        this.movieChunkIndexService = movieChunkIndexService;
    }

    /**
     * 最小可用模型对话接口。
     *
     * @param request 对话请求
     * @return 模型回答
     */
    @PostMapping("/chat")
    public R<String> chat(@Valid @RequestBody RagChatRequest request) {
        log.info("收到 RAG 对话请求");
        return R.success(ragChatService.chat(request.getQuestion()));
    }

    /**
     * 触发电影 RAG 分片索引异步重建。
     *
     * @return 已提交任务提示
     */
    @PostMapping("/index/rebuild")
    public R<String> rebuildIndex() {
        movieChunkIndexService.rebuildChunkIndexAsync();
        return R.success("电影 RAG 分片索引重建任务已提交");
    }

    /**
     * 执行基于分片召回与重排的电影 RAG 检索问答。
     *
     * @param request 检索问答请求
     * @return 检索结果、引用片段和最终答案
     */
    @PostMapping("/retrieve")
    public R<RagRetrieveResponse> retrieve(@Valid @RequestBody RagRetrieveRequest request) {
        log.info("收到电影 RAG 检索请求");
        return R.success(movieRagService.retrieve(request.getQuestion(), request.getTopK()));
    }
}
