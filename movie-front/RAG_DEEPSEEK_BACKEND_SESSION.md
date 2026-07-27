# RAG + DeepSeek 后端接入记录

## 文档目的

本文档用于整理本次会话中围绕 `movie-rec-backend` 所完成的 `LangChain4j + DeepSeek + Elasticsearch RAG` 接入工作，包括：

- 需求背景
- 设计决策
- 代码改动清单
- 新增接口说明
- 验证结果
- 当前限制与后续建议

## 会话背景

当前项目为一个基于 RAG 的个性化电影推荐系统，技术栈包括：

- Spring Boot 3.x
- Java 17
- Elasticsearch 8.x Java API Client
- MongoDB
- Redis

项目结构分为三层：

- `recommend`：大数据与离线/流式推荐部分
- `movie-front`：前端
- `movie-rec-backend`：后端服务

本次工作重点是为 `movie-rec-backend` 搭建并扩展：

1. `LangChain4j + DeepSeek` 基础接入环境
2. 基于 `movies.csv` 和 `tags.csv` 的电影分片索引构建
3. 使用 Elasticsearch 作为向量数据库进行召回
4. 使用 DeepSeek 完成查询改写、分片增强、重排和答案生成

## 输入数据说明

本次 RAG 构建使用的原始数据文件为：

- `D:\gitClone\MovieRecommend\recommend\DataLoader\src\main\resources\movies.csv`
- `D:\gitClone\MovieRecommend\recommend\DataLoader\src\main\resources\tags.csv`

### movies.csv 字段

`Movie` 共 10 个字段，使用 `^` 分割：

1. `mid`：电影 ID
2. `name`：电影名称
3. `descri`：详情描述
4. `timelong`：时长
5. `issue`：发行时间
6. `shoot`：拍摄时间
7. `Language`：语言
8. `genres`：类型
9. `actors`：演员表
10. `directors`：导演

### tags.csv 字段

`Tag` 使用 `,` 分割：

1. `uid`：用户 ID
2. `mid`：电影 ID
3. `tag`：标签
4. `timestamp`：时间戳

## 设计决策

## 1. DeepSeek 接入方式

没有继续使用 `langchain4j-open-ai-spring-boot-starter`，原因是它和当前项目的 `Spring Boot 3.2.12` 存在兼容性问题。实际验证时出现了 `ClientHttpRequestFactorySettings` 缺失错误。

最终方案改为：

- 引入 `langchain4j` 与 `langchain4j-open-ai`
- 手工注册 `OpenAiChatModel`
- 使用 DeepSeek 的 OpenAI 兼容接口进行调用

这样做的优点：

- 与当前 Spring Boot 版本兼容
- 配置和装配可控
- 更适合后续做条件注册和灰度降级

## 2. 分片索引与现有推荐索引隔离

没有直接改动现有 `recommend` 电影索引，而是新增独立的 RAG 分片索引：

- `movie_rag_chunks`

这样可以避免：

- 干扰现有推荐检索逻辑
- 给主索引增加不必要的字段和 mapping 风险
- 影响现有前端搜索和推荐接口

## 3. Elasticsearch 作为向量数据库

采用 Elasticsearch `dense_vector` 保存向量，同时结合文本检索做混合召回。

召回过程为：

1. DeepSeek 改写用户问题
2. 服务端生成查询向量
3. ES 执行 `multi_match + knn` 混合召回
4. DeepSeek 对召回结果做重排
5. DeepSeek 基于最终证据片段生成回答

## 4. 关于向量生成的实现取舍

本次实现中，DeepSeek 用于：

- 分片语义增强
- 查询改写
- 重排
- 最终答案生成

向量本身没有直接走 DeepSeek Embedding API，而是先使用本地哈希向量方案生成并写入 ES。

原因：

- 本次确认到 DeepSeek 官方公开文档明确支持 OpenAI 兼容对话接口
- 但未基于当前项目上下文确认到稳定可直接接入的公开 Embedding 文档路径
- 因此采取更稳妥的工程方案，先保证链路可运行，再为后续替换为真实 embedding 模型预留接口

这意味着当前方案已经具备完整 RAG 检索链路，但后续仍可继续升级向量质量。

## 已完成的代码改动

以下改动均在 `movie-rec-backend` 中完成。

## 一、基础环境搭建

### 1. Maven 依赖调整

修改文件：

- `movie-rec-backend/pom.xml`

关键内容：

- 新增 `langchain4j`
- 新增 `langchain4j-open-ai`
- 去掉与当前 Spring Boot 不兼容的 Starter 方案

### 2. 启用异步能力

修改文件：

- `movie-rec-backend/src/main/java/com/cc/movie/RecommendApplication.java`

关键内容：

- 增加 `@EnableAsync`

### 3. DeepSeek 模型配置

新增文件：

- `movie-rec-backend/src/main/java/com/cc/movie/config/DeepSeekModelConfig.java`
- `movie-rec-backend/src/main/java/com/cc/movie/config/RagDeepSeekProperties.java`

关键内容：

- 通过 `OpenAiChatModel.builder()` 手工构建 `ChatModel`
- 从配置中读取 `apiKey/baseUrl/modelName/timeout/temperature`
- 支持基于配置条件启用

### 4. RAG 异步线程池

新增文件：

- `movie-rec-backend/src/main/java/com/cc/movie/config/AsyncExecutorConfig.java`

关键内容：

- 提供 `ragTaskExecutor`
- 供重度文档处理、切片构建、索引重建等异步任务使用

## 二、模型调用抽象

### 1. 大模型网关接口

新增文件：

- `movie-rec-backend/src/main/java/com/cc/movie/service/DeepSeekChatGateway.java`
- `movie-rec-backend/src/main/java/com/cc/movie/service/impl/DeepSeekChatGatewayImpl.java`

关键内容：

- 对外部大模型调用做统一接口抽象
- 业务层不直接依赖 LangChain4j 细节

### 2. 基础对话服务

新增文件：

- `movie-rec-backend/src/main/java/com/cc/movie/service/RagChatService.java`
- `movie-rec-backend/src/main/java/com/cc/movie/service/impl/RagChatServiceImpl.java`

关键内容：

- 提供最小可用问答能力
- 用于验证 DeepSeek 调用链路

## 三、异常处理增强

新增文件：

- `movie-rec-backend/src/main/java/com/cc/movie/execption/LlmInvokeException.java`

重写文件：

- `movie-rec-backend/src/main/java/com/cc/movie/execption/GlobalExceptionHandler.java`

关键内容：

- 单独处理大模型调用异常
- 保留统一参数校验异常和运行时异常处理

## 四、RAG 数据配置

新增文件：

- `movie-rec-backend/src/main/java/com/cc/movie/config/MovieRagProperties.java`

配置项写入：

- `movie-rec-backend/src/main/resources/application.yml`

新增配置包括：

- `chunk-index-name`
- `vector-dimensions`
- `recall-size`
- `num-candidates`
- `rerank-size`
- `batch-size`
- `movies-csv-path`
- `tags-csv-path`
- `chunk.include-empty-description`
- `chunk.max-tags-per-movie`

## 五、电影分片索引模型与仓储

### 1. 分片文档模型

新增文件：

- `movie-rec-backend/src/main/java/com/cc/movie/entity/MovieChunkDocument.java`

字段包括：

- `id`
- `mid`
- `movieName`
- `chunkType`
- `content`
- `summary`
- `keywords`
- `questionHints`
- `searchableText`
- `tagText`
- `vector`

### 2. 分片索引仓储接口

新增文件：

- `movie-rec-backend/src/main/java/com/cc/movie/repository/MovieChunkRepository.java`

定义能力：

- 重建索引
- 批量写入
- 混合检索

### 3. Elasticsearch 仓储实现

新增文件：

- `movie-rec-backend/src/main/java/com/cc/movie/infrastructure/elasticsearch/ElasticsearchMovieChunkRepository.java`

关键内容：

- 使用 ES HTTP API 创建独立索引
- 建立 `dense_vector` mapping
- 使用 `_bulk` 批量写入
- 使用 `multi_match + knn` 做混合召回

## 六、分片构建与向量化

### 1. 向量化接口与实现

新增文件：

- `movie-rec-backend/src/main/java/com/cc/movie/service/MovieChunkEmbeddingService.java`
- `movie-rec-backend/src/main/java/com/cc/movie/service/impl/HashingMovieChunkEmbeddingService.java`

关键内容：

- 定义向量化服务接口
- 使用本地哈希向量生成方案
- 预留后续替换为真实 embedding 模型的空间

### 2. 分片索引构建服务

新增文件：

- `movie-rec-backend/src/main/java/com/cc/movie/service/MovieChunkIndexService.java`
- `movie-rec-backend/src/main/java/com/cc/movie/service/impl/MovieChunkIndexServiceImpl.java`

关键内容：

- 读取 `movies.csv`
- 读取 `tags.csv`
- 每部电影构造四类逻辑分片：
  - `overview`
  - `metadata`
  - `credits`
  - `tags`
- 对每个分片调用 DeepSeek 做摘要和关键词增强
- 构造向量并批量写入 ES
- 提供同步和异步索引重建能力

## 七、RAG 检索增强与重排

### 1. DeepSeek RAG 能力网关

新增文件：

- `movie-rec-backend/src/main/java/com/cc/movie/service/DeepSeekRagGateway.java`
- `movie-rec-backend/src/main/java/com/cc/movie/service/impl/DeepSeekRagGatewayImpl.java`

支持能力：

- `enrichChunk`：分片语义增强
- `rewriteQuery`：查询改写
- `rerank`：候选片段重排
- `answer`：基于证据生成最终回答

### 2. 检索问答服务

新增文件：

- `movie-rec-backend/src/main/java/com/cc/movie/service/MovieRagService.java`
- `movie-rec-backend/src/main/java/com/cc/movie/service/impl/MovieRagServiceImpl.java`

处理流程：

1. 接收用户问题
2. 调用 DeepSeek 改写检索串
3. 生成查询向量
4. ES 执行混合召回
5. DeepSeek 对候选片段重排
6. DeepSeek 根据最终证据生成答案
7. 返回回答和引用片段

## 八、请求与响应对象

新增文件：

- `movie-rec-backend/src/main/java/com/cc/movie/entity/request/RagChatRequest.java`
- `movie-rec-backend/src/main/java/com/cc/movie/entity/request/RagRetrieveRequest.java`
- `movie-rec-backend/src/main/java/com/cc/movie/entity/response/RagChunkReferenceResponse.java`
- `movie-rec-backend/src/main/java/com/cc/movie/entity/response/RagRetrieveResponse.java`

## 九、控制器接口

重写文件：

- `movie-rec-backend/src/main/java/com/cc/movie/controller/RagController.java`

新增接口：

### 1. 基础对话接口

`POST /rag/chat`

作用：

- 验证最小可用模型调用链路

### 2. 分片索引重建接口

`POST /rag/index/rebuild`

作用：

- 异步触发电影分片索引重建

### 3. 检索增强问答接口

`POST /rag/retrieve`

作用：

- 执行分片召回、重排和答案生成

示例请求：

```json
{
  "question": "想看类似星际穿越这种有哲学感和太空探索主题的电影",
  "topK": 5
}
```

## 运行与配置说明

当前关键环境变量：

```powershell
$env:DEEPSEEK_API_KEY="你的DeepSeek密钥"
$env:DEEPSEEK_BASE_URL="https://api.deepseek.com"
$env:DEEPSEEK_MODEL="deepseek-v4-flash"
```

说明：

- 当 `DEEPSEEK_API_KEY` 未配置时，DeepSeek 相关 Bean 不注册，不会阻断原系统启动
- 当 `DEEPSEEK_API_KEY` 已配置时，RAG 接口启用

## 验证过程

本次主要进行了三轮验证：

### 第一轮

目标：

- 验证 `langchain4j-open-ai-spring-boot-starter` 是否能直接用于当前项目

结果：

- 失败

问题：

- 与 `Spring Boot 3.2.12` 不兼容
- 启动时报 `ClientHttpRequestFactorySettings` 相关类缺失

结论：

- 放弃 Starter 方案
- 改为手工注册 `OpenAiChatModel`

### 第二轮

目标：

- 验证替换成手工 Bean 后，项目在未配置 `DEEPSEEK_API_KEY` 时是否仍能正常启动

结果：

- 成功

结论：

- 条件装配生效

### 第三轮

目标：

- 在完整 RAG 分片、召回、重排链路加入后，验证项目能否正常编译测试

结果：

- `mvn test` 通过

补充说明：

- 现有 `TmdbSyncTest` 中对 TMDB 的外网请求依然会打印连接失败日志
- 但该测试最终通过
- 这不是本次 RAG 改动引入的问题

## 本次工作产出总结

本次已经完成：

- DeepSeek 在 `movie-rec-backend` 中的稳定接入
- LangChain4j 基础环境搭建
- 独立电影 RAG 分片索引设计
- 从 `movies.csv` 和 `tags.csv` 构建电影分片
- DeepSeek 分片语义增强
- 使用 Elasticsearch `dense_vector` 做向量存储
- ES 混合召回能力
- DeepSeek 查询改写
- DeepSeek 重排
- DeepSeek 基于证据生成回答
- 异步索引重建接口
- 全链路可编译可测试

## 当前限制

当前仍有几个现实限制：

### 1. 向量并非真实语义 Embedding

当前使用的是本地哈希向量，而不是专门的 embedding 模型向量。

影响：

- 可运行
- 可完成向量检索
- 但语义表达能力不如真实 embedding 模型

### 2. 重排与答案生成依赖 DeepSeek 在线调用

如果：

- API Key 不存在
- 网络受限
- DeepSeek 服务异常

则：

- RAG 能力不可用
- 但不会影响现有非 RAG 功能启动

### 3. 召回结果还未联动现有 Movie 详情对象

当前 `/rag/retrieve` 返回的是：

- 回答
- 引用片段
- 分片信息

尚未直接拼接：

- 海报
- 评分
- `Movie` 详情字段

## 后续建议

建议按以下顺序继续演进：

### 1. 将 RAG 结果联动现有 Movie 详情

目标：

- 在 `/rag/retrieve` 返回中直接补充电影海报、评分、导演、演员等前端展示字段

### 2. 将本地哈希向量替换为真实 Embedding 模型

目标：

- 提升语义召回质量

可选方向：

- OpenAI compatible embedding provider
- 本地 embedding 模型
- 独立向量服务

### 3. 引入用户画像与行为上下文

目标：

- 将评分、标签、历史浏览引入 Prompt
- 让问答和推荐更个性化

### 4. 为重建索引增加任务状态追踪

目标：

- 支持查看索引构建进度
- 支持失败重试
- 支持统计成功写入数和失败数

## 参考资料

本次实现中参考并核验过的官方资料：

- LangChain4j OpenAI integration  
  https://docs.langchain4j.dev/integrations/language-models/open-ai/

- Elasticsearch dense_vector  
  https://www.elastic.co/guide/en/elasticsearch/reference/current/dense-vector.html

- DeepSeek API docs  
  https://api-docs.deepseek.com/

## 备注

本次整理文档写入位置为当前工作区：

- `movie-front/RAG_DEEPSEEK_BACKEND_SESSION.md`

原因：

- 当前会话的可写目录是 `movie-front`
- 后端项目 `movie-rec-backend` 可读但不在当前可写根目录内

