package com.stadium.utils;

import cn.hutool.core.util.BooleanUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

import static com.stadium.utils.RedisConstants.*;

@Slf4j
@Component
public class CacheClient {
    private final StringRedisTemplate stringRedisTemplate;

    private static final ExecutorService CACHE_REBUILD_EXECUTOR = Executors.newFixedThreadPool(10);

    public CacheClient(StringRedisTemplate stringRedisTemplate) {
        this.stringRedisTemplate = stringRedisTemplate;
    }

    public void set(String key, Object value, Long time, TimeUnit unit) {
        stringRedisTemplate.opsForValue().set(key, JSONUtil.toJsonStr(value), time, unit);

    }

    public void setWithLogicalExpire(String key, Object value, Long time, TimeUnit unit) {
        //设置逻辑过期
        RedisData redisData = new RedisData();
        redisData.setData(value);
        redisData.setExpireTime(LocalDateTime.now().plusSeconds(unit.toSeconds(time)));

        stringRedisTemplate.opsForValue().set(key, JSONUtil.toJsonStr(redisData));

    }

    public <R,ID> R queryWithPassThrough(String keyPrefix, ID id, Class<R> type, Function<ID,R> dbFallback,Long time, TimeUnit unit) {
        String key = keyPrefix + id;
        // 1.从redis中查商铺缓存
        String json = stringRedisTemplate.opsForValue().get(key);
        if (StrUtil.isNotBlank(json)) {
            // 2.缓存中有，直接返回

            return JSONUtil.toBean(json, type);
        }
        //判断命中的是否是空值
        if (json != null) {
            // 返回商铺不存在
            return null;
        }


        // 3.缓存中没有，查询数据库
        R r = dbFallback.apply(id);
        if (r == null) {
            //给TTL加上随机抖动,防止key同时过期引起缓存雪崩
            long nullTtlWithJitter = CACHE_NULL_TTL + ThreadLocalRandom.current().nextLong(1, 5);
            // 将空值写入缓存，防止缓存穿透
            stringRedisTemplate.opsForValue().set(key,"",nullTtlWithJitter, TimeUnit.MINUTES);
            // 4.数据库中没有，返回商铺不存在
            return null;
        }
        //给TTL加上随机抖动
        long ttlWithJitter = time + ThreadLocalRandom.current().nextLong(1, 5);
        // 5.数据库中有，写入缓存并返回 ttl设置随机时间防止缓存雪崩
        this.set(key,r,ttlWithJitter,unit);
        //返回商铺信息
        return r;
    }


    /**
     * 逻辑过期解决缓存击穿
     * @param id
     * @return
     */
    public <R,ID> R queryWithLogicalExpire(String keyPrefix, ID id, Class<R> type, Function<ID,R> dbFallback,Long time, TimeUnit unit) {
        String key = keyPrefix + id;
        // 1.从redis中查商铺缓存
        String json = stringRedisTemplate.opsForValue().get(key);;
        // 2.未命中，直接返回null
        if (StrUtil.isBlank(json)) {
            return null;
        }
        // 3.命中，先把json反序列化为RedisData对象
        RedisData redisData = JSONUtil.toBean(json, RedisData.class);
        JSONObject data = (JSONObject) redisData.getData();
        R r = JSONUtil.toBean(data, type);
        LocalDateTime expireTime = redisData.getExpireTime();
        // 4.判断是否过期
        if (expireTime.isAfter(LocalDateTime.now())) {
            // 5.1未过期，直接返回信息
            return r;
        }

        // 5.2过期，缓存重建
        // 6.缓存重建
        // 6.1获取互斥锁
        String lockKey = LOCK_SHOP_KEY + id;
        boolean isLock = tryLock(lockKey);
        // 6.2判断互斥锁是否获取成功
        if (isLock) {
            CACHE_REBUILD_EXECUTOR.submit(() -> {
                try {
                    // 6.3成功，开启独立线程，实现缓存重建
                    R r1 = dbFallback.apply(id);
                    // 写入redis
                    this.setWithLogicalExpire(key, r1, time, unit);
                }
                catch (Exception e) {
                    throw new RuntimeException(e);
                } finally {
                    // 6.4失败，返回过期的信息
                    unlock(lockKey);
                }
            });
        }

        // 返回过期的信息
        return r;
    }

    /**
     * 尝试获取锁
     * @param key
     * @return
     */
    public boolean tryLock(String key){
        Boolean flag = stringRedisTemplate.opsForValue().setIfAbsent(key, "1", 10, TimeUnit.SECONDS);
        return BooleanUtil.isTrue(flag);
    }

    /**
     * 释放锁
     * @param key
     */
    public void unlock(String key){
        stringRedisTemplate.delete(key);
    }
}
