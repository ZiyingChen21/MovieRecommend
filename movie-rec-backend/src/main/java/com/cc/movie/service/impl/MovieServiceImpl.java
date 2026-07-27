package com.cc.movie.service.impl;

import com.cc.movie.entity.Movie;
import com.cc.movie.entity.request.PageResult;
import com.cc.movie.repository.MovieRepository;
import com.cc.movie.service.MovieService;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Random;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
public class MovieServiceImpl implements MovieService {
    private final MovieRepository movieRepository;

    private final MongoTemplate mongoTemplate;

    // Redis 操作
    private final StringRedisTemplate stringRedisTemplate;

    //与 JSON 转换工具
    private final ObjectMapper objectMapper;
    public MovieServiceImpl(MovieRepository movieRepository,
                            MongoTemplate mongoTemplate,
                            StringRedisTemplate stringRedisTemplate,
                            ObjectMapper objectMapper) {
        this.movieRepository = movieRepository;
        this.mongoTemplate = mongoTemplate;
        this.stringRedisTemplate = stringRedisTemplate;
        this.objectMapper = objectMapper;
    }

    @Override
    public Movie getByMid(Integer mid) {
        String cacheKey = "movie:info:" + mid;
        String lockKey = "lock:movie:info:" + mid;

        try {
            // 第一步：查缓存
            String movieJson = stringRedisTemplate.opsForValue().get(cacheKey);

            if (movieJson != null) {
                // 【防御 1：缓存穿透】如果是咱们标记的空值，直接拦截，不要去查数据库！
                if ("EMPTY".equals(movieJson)) {
                    return null;
                }
                // 缓存正常命中，反序列化返回
                return objectMapper.readValue(movieJson, Movie.class);
            }

            // 第二步：缓存没命中，准备查数据库。
            // 【防御 2：缓存击穿】抢互斥锁！只允许一个线程去查数据库重建缓存
            // setIfAbsent 就是 Redis 的 SETNX。超时时间设为 10 秒，防止当前节点挂了导致死锁
            Boolean isLock = stringRedisTemplate.opsForValue().setIfAbsent(lockKey, "1", 10, TimeUnit.SECONDS);

            if (Boolean.TRUE.equals(isLock)) {
                try {
                    // 【极度重要：双重检查 (Double Check)】
                    // 拿到锁之后，必须再查一次 Redis！万一在你等锁的期间，别的线程已经把缓存建好了呢？
                    movieJson = stringRedisTemplate.opsForValue().get(cacheKey);
                    if (movieJson != null) {
                        if ("EMPTY".equals(movieJson)) return null;
                        return objectMapper.readValue(movieJson, Movie.class);
                    }

                    // 第三步：真正的深层数据库查询 (此时全系统只有你这一个线程在查)
                    Movie movie = movieRepository.findByMid(mid).orElse(null);

                    if (movie == null) {
                        // 【防御 1 落地：缓存穿透】数据库里也没有！塞入一个空值 "EMPTY"，过期时间设短一点(2分钟)
                        stringRedisTemplate.opsForValue().set(cacheKey, "EMPTY", 2, TimeUnit.MINUTES);
                        return null;
                    }

                    // 【防御 3：缓存雪崩】数据库有数据，写回 Redis
                    // 基础过期时间设为 12 小时，加上 0~2 小时的【随机抖动】，彻底打散过期时间点！
                    long ttl = 12 * 60 * 60 + new Random().nextInt(2 * 60 * 60);
                    stringRedisTemplate.opsForValue().set(cacheKey, objectMapper.writeValueAsString(movie), ttl, TimeUnit.SECONDS);

                    return movie;

                } finally {
                    // 第四步：不论成功还是异常，绝对不能忘了解锁！
                    stringRedisTemplate.delete(lockKey);
                }
            } else {
                // 没抢到锁？说明别人正在查数据库。
                // 乖乖原地睡 50 毫秒（自旋），然后重新调用自己再去查一遍缓存
                Thread.sleep(50);
                return getByMid(mid);
            }
        } catch (Exception e) {
            log.error("电影详情查询与缓存重建失败, mid: {}", mid, e);
            // 降级策略：如果 Redis 彻底宕机了，为了不让前端白屏，硬着头皮去查一次 Mongo (视业务容忍度而定)
            return movieRepository.findByMid(mid).orElse(null);
        }
    }

    @Override
    public List<Movie> getMoviesByMids(List<Integer> mids) {
        return movieRepository.findByMidIn(mids);
    }

    @Override
    public List<Movie> getNewMovies(int limit) {
        // 使用 MongoTemplate 实现按发行时间排序的“最新电影”查询
        Query query = new Query()
                .with(Sort.by(Sort.Order.desc("issue")))
                .limit(limit);
        return mongoTemplate.find(query, Movie.class);
    }

    @Override
    public PageResult<Movie> getMoviesByFilter(int page, int size, String genre, String year, String sortType) {
        Query query = new Query();

        // 1. 构建类型过滤条件
        // genres : "Action|Sci-Fi" 用正则模糊包含
        if (genre != null && !genre.trim().isEmpty() && !"全部".equals(genre)) {
            query.addCriteria(Criteria.where("genres").regex(genre, "i")); // "i" 忽略大小写
        }

        // 2. 构建年份过滤条件
        if (year != null && !year.trim().isEmpty() && !"全部".equals(year)) {
            if (year.contains("-")) {
                // 处理范围区间，如 "2020-2012"
                String[] parts = year.split("-");
                query.addCriteria(Criteria.where("issue")
                        .gte(parts[0] + "-01-01")
                        .lte(parts[1] + "-12-31"));
            } else if ("更早".equals(year)) {
                query.addCriteria(Criteria.where("issue").lt("2012-01-01"));
            } else {
                // 处理具体单一年份，如 "2026"
                // 转换为: 大于等于 "2026-01-01"，小于等于 "2026-12-31"
                query.addCriteria(Criteria.where("issue")
                        .gte(year + "-01-01")
                        .lte(year + "-12-31"));
            }
        }

        // 3. 先查出符合条件的总条数 (用于前端分页器展示)
        long total = mongoTemplate.count(query, Movie.class);

        // 4. 构建排序条件
        if ("rating".equals(sortType)) {
            // 好评最高：按 MongoDB 原生表里的 score 字段降序
            query.with(Sort.by(Sort.Direction.DESC, "score"));
        } else if ("hot".equals(sortType)) {
            query.with(Sort.by(Sort.Direction.DESC, "mid"));
        } else if ("issue".equals(sortType)) {
            query.with(Sort.by(Sort.Direction.DESC, "issue", "_id"));
        }

        // 5. 构建分页条件 (Spring Data 的页码是从 0 开始的，而前端传的是从 1 开始)
        query.with(PageRequest.of(page - 1, size));

        // 6. 执行最终的组合查询
        List<Movie> movies = mongoTemplate.find(query, Movie.class);

        return new PageResult<>(movies, total);
    }

}
