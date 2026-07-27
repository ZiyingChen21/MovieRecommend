package com.cc.movie.service.impl;

import com.cc.movie.entity.Rating;
import com.cc.movie.repository.RatingRepository;
import com.cc.movie.service.RatingService;
import com.cc.movie.utils.UserHolder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

/**
 * 用户评分服务实现。
 *
 * <p>评分写入链路分为三步：
 * 1. MongoDB 持久化评分记录；
 * 2. Redis 更新最近评分特征；
 * 3. Kafka 推送实时推荐事件。</p>
 *
 * <p>其中 Kafka 属于推荐增强链路，不应阻断用户主流程。
 * 因此当 Kafka 不可用或版本不兼容时，仅记录告警日志并降级处理，
 * 保证评分接口本身仍然成功。</p>
 */
@Slf4j
@Service
public class RatingServiceImpl implements RatingService {

    private static final int REDIS_MOVIE_RATING_SIZE = 20;

    private final MongoTemplate mongoTemplate;

    private final StringRedisTemplate redisTemplate;

    private final KafkaTemplate<String, String> kafkaTemplate;

    private final RatingRepository ratingRepository;

    public RatingServiceImpl(MongoTemplate mongoTemplate,
                             StringRedisTemplate redisTemplate,
                             KafkaTemplate<String, String> kafkaTemplate,
                             RatingRepository ratingRepository) {
        this.mongoTemplate = mongoTemplate;
        this.redisTemplate = redisTemplate;
        this.kafkaTemplate = kafkaTemplate;
        this.ratingRepository = ratingRepository;
    }

    /**
     * 保存或更新用户评分。
     *
     * @param mid   电影 ID
     * @param score 评分值
     */
    @Override
    public void saveOrUpdateRating(Integer mid, Double score) {
        Integer uid = UserHolder.getUid();
        int timestamp = (int) (System.currentTimeMillis() / 1000);

        saveOrUpdateToMongo(uid, mid, score, timestamp);
        updateRedisQueue(uid, mid, score);
        sendToKafka(uid, mid, score, timestamp);
    }

    /**
     * 将评分写入 MongoDB。
     *
     * @param uid       用户 ID
     * @param mid       电影 ID
     * @param score     评分值
     * @param timestamp 时间戳
     */
    private void saveOrUpdateToMongo(Integer uid, Integer mid, Double score, int timestamp) {
        Query query = new Query(Criteria.where("uid").is(uid).and("mid").is(mid));
        Update update = new Update()
                .set("score", score)
                .set("timestamp", timestamp);

        mongoTemplate.upsert(query, update, Rating.class);
        log.debug("MongoDB rating upsert completed, uid={}, mid={}", uid, mid);
    }

    /**
     * 更新 Redis 中用户最近评分队列。
     *
     * @param uid   用户 ID
     * @param mid   电影 ID
     * @param score 评分值
     */
    private void updateRedisQueue(Integer uid, Integer mid, Double score) {
        String redisKey = "uid:" + uid;
        String redisValue = mid + ":" + score;

        redisTemplate.opsForList().leftPush(redisKey, redisValue);
        redisTemplate.opsForList().trim(redisKey, 0, REDIS_MOVIE_RATING_SIZE - 1);
        log.debug("Redis recent rating queue updated, uid={}", uid);
    }

    /**
     * 向 Kafka 推送实时推荐事件。
     *
     * <p>当 Kafka 不可用、Broker 版本过老或发送失败时，此处仅记录日志，
     * 不抛出异常，避免影响评分主链路。</p>
     *
     * @param uid       用户 ID
     * @param mid       电影 ID
     * @param score     评分值
     * @param timestamp 时间戳
     */
    private void sendToKafka(Integer uid, Integer mid, Double score, long timestamp) {
        String message = uid + "|" + mid + "|" + score + "|" + timestamp;
        try {
            kafkaTemplate.send("recommend", message);
            log.info("Kafka message sent to topic recommend: {}", message);
        } catch (KafkaException e) {
            log.warn("Kafka send skipped due to broker incompatibility or availability issue: {}", e.getMessage());
        } catch (Exception e) {
            log.warn("Kafka send failed, rating request will continue: {}", e.getMessage());
        }
    }

    /**
     * 查询当前登录用户对指定电影的评分。
     *
     * @param mid 电影 ID
     * @return 评分记录，不存在则返回 null
     */
    @Override
    public Rating findMyRating(Integer mid) {
        Integer uid = UserHolder.getUid();
        return ratingRepository.findByUidAndMid(uid, mid).orElse(null);
    }
}
