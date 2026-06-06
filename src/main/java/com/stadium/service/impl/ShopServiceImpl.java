package com.stadium.service.impl;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.stadium.dto.Result;
import com.stadium.entity.Shop;
import com.stadium.mapper.ShopMapper;
import com.stadium.service.IShopService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.stadium.utils.CacheClient;
import com.stadium.utils.SystemConstants;
import org.springframework.data.geo.Circle;
import org.springframework.data.geo.Distance;
import org.springframework.data.geo.GeoResult;
import org.springframework.data.geo.GeoResults;
import org.springframework.data.geo.Point;
import org.springframework.data.redis.connection.RedisGeoCommands;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.Resource;

import java.util.*;
import java.util.concurrent.TimeUnit;

import static com.stadium.utils.RedisConstants.*;

/**
 * <p>
 *  服务实现类
 * </p>
 *
 * @author 智慧场馆技术团队
 * @since 2021-12-22
 */
@Service
public class ShopServiceImpl extends ServiceImpl<ShopMapper, Shop> implements IShopService {

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Resource
    private CacheClient cacheClient;



    /**
     * 根据id查询商铺信息
     * @param id
     * @return
     */
    public Result queryById(Long id) {
        // 解决缓存穿透
        Shop shop = cacheClient.queryWithPassThrough(
                CACHE_SHOP_KEY,
                id,
                Shop.class,
                this::getById,
                CACHE_SHOP_TTL,
                TimeUnit.MINUTES
        );

        //互斥锁解决缓存击穿
        //Shop shop = queryWithMutex(id);

        //逻辑过期解决缓存击穿
        //Shop shop = cacheClient.queryWithLogicalExpire(CACHE_SHOP_KEY, id, Shop.class, this::getById, CACHE_SHOP_TTL, TimeUnit.MINUTES);
        if (shop == null) {
            return Result.fail("商铺不存在");
        }
        return Result.ok(shop);
    }

    /**
     * 逻辑过期解决缓存击穿
     * @param id
     * @return
     */
    /*public Shop queryWithLogicalExpire(Long id){
        String key = CACHE_SHOP_KEY + id;
        // 1.从redis中查商铺缓存
        String shopJson = stringRedisTemplate.opsForValue().get(key);
        // 2.未命中，直接返回null
        if (StrUtil.isBlank(shopJson)) {
            return null;
        }
        // 3.命中，先把json反序列化为RedisData对象
        RedisData redisData = JSONUtil.toBean(shopJson, RedisData.class);
        JSONObject data = (JSONObject) redisData.getData();
        Shop shop = JSONUtil.toBean(data, Shop.class);
        LocalDateTime expireTime = redisData.getExpireTime();
        // 4.判断是否过期
        if (expireTime.isAfter(LocalDateTime.now())) {
            // 5.1未过期，直接返回店铺信息
            return shop;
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
                    this.saveShop2Redis(id, CACHE_SHOP_TTL);
                }
                catch (Exception e) {
                    throw new RuntimeException(e);
                } finally {
                    // 6.4失败，返回过期的商铺信息
                    unlock(lockKey);
                }
            });
        }
        // 6.4失败，返回过期的商铺信息

        return shop;
    }*/




    /**
     * 根据id查询商铺信息-互斥锁缓存击穿解决方案
     * @param id
     * @return
     */
    /*public Shop queryWithMutex(Long id){
        String key = CACHE_SHOP_KEY + id;
        // 1.从redis中查商铺缓存
        String shopJson = stringRedisTemplate.opsForValue().get(key);
        if (StrUtil.isNotBlank(shopJson)) {
            // 2.缓存中有，直接返回
            Shop shop = JSONUtil.toBean(shopJson, Shop.class);
            return shop;
        }
        //判断命中的是否是空值
        if (shopJson != null) {
            // 返回商铺不存在
            return null;
        }

        // 3实现缓存重建
        // 3.1获取互斥锁
        String LockKey = "lock:shop:" + id;

        Shop shop = null;
        try {
            boolean isLock = tryLock(LockKey);

            // 3.2判断互斥锁是否获取成功
            if (!isLock) {
                // 3.3失败则休眠重试

                Thread.sleep(50);

                return queryWithMutex(id);
            }

            //获取锁成功后,再次判断缓存中是否存在
            shopJson = stringRedisTemplate.opsForValue().get(key);
            if (StrUtil.isNotBlank(shopJson)) {
                // 2.缓存中有，直接返回

                return JSONUtil.toBean(shopJson, Shop.class);
            }

            // 3.4成功,缓存中没有，查询数据库
            shop = getById(id);
            if (shop == null) {
                //给TTL加上随机抖动,防止key同时过期引起缓存雪崩
                long nullTtlWithJitter = CACHE_NULL_TTL + ThreadLocalRandom.current().nextLong(1, 5);
                // 将空值写入缓存，防止缓存穿透
                stringRedisTemplate.opsForValue().set(key,"",nullTtlWithJitter, TimeUnit.MINUTES);
                // 4.数据库中没有，返回商铺不存在
                return null;
            }
            //给TTL加上随机抖动
            long shopTtlWithJitter = CACHE_SHOP_TTL + ThreadLocalRandom.current().nextLong(1, 5);
            // 5.数据库中有，写入缓存并返回 ttl设置随机时间防止缓存雪崩
            stringRedisTemplate.opsForValue().set(key,JSONUtil.toJsonStr(shop),shopTtlWithJitter, TimeUnit.MINUTES);
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        }finally {
            //释放互斥锁
            unlock(LockKey);
        }

        //返回商铺信息
        return shop;
    }*/

    /**
     * 通过新商铺对象redisData实现对店铺对象和过期时间的封装
     * 逻辑过期解决缓存击穿方案
     * @param id
     * @param expireSeconds
     */
    /*public void saveShop2Redis(Long id, Long expireSeconds) throws InterruptedException {
        //查询商品信息
        Shop shop = getById(id);

        Thread.sleep(200); //模拟重建延时
        //存入redisData对象里,包含商铺信息和过期时间
        RedisData redisData = new RedisData();
        redisData.setData(shop);
        //设置过期时间
        redisData.setExpireTime(LocalDateTime.now().plusSeconds(expireSeconds));
        //写入redis
        stringRedisTemplate.opsForValue().set(CACHE_SHOP_KEY + id, JSONUtil.toJsonStr(redisData));
    }*/



    /**
     * 根据id查询商铺信息-缓存穿透解决方案
     * @param id
     * @return
     */
    /*public Shop queryWithPassThrough(Long id){
        String key = CACHE_SHOP_KEY + id;
        // 1.从redis中查商铺缓存
        String shopJson = stringRedisTemplate.opsForValue().get(key);
        if (StrUtil.isNotBlank(shopJson)) {
            // 2.缓存中有，直接返回
            Shop shop = JSONUtil.toBean(shopJson, Shop.class);
            return shop;
        }
        //判断命中的是否是空值
        if (shopJson != null) {
            // 返回商铺不存在
            return null;
        }


        // 3.缓存中没有，查询数据库
        Shop shop = getById(id);
        if (shop == null) {
            //给TTL加上随机抖动,防止key同时过期引起缓存雪崩
            long nullTtlWithJitter = CACHE_NULL_TTL + ThreadLocalRandom.current().nextLong(1, 5);
            // 将空值写入缓存，防止缓存穿透
            stringRedisTemplate.opsForValue().set(key,"",nullTtlWithJitter, TimeUnit.MINUTES);
            // 4.数据库中没有，返回商铺不存在
            return null;
        }
        //给TTL加上随机抖动
        long shopTtlWithJitter = CACHE_SHOP_TTL + ThreadLocalRandom.current().nextLong(1, 5);
        // 5.数据库中有，写入缓存并返回 ttl设置随机时间防止缓存雪崩
        stringRedisTemplate.opsForValue().set(key,JSONUtil.toJsonStr(shop),shopTtlWithJitter, TimeUnit.MINUTES);
        //返回商铺信息
        return shop;
    }*/


    /**
     * 尝试获取锁
     * @param key
     * @return
     */
    /*public boolean tryLock(String key){
        Boolean flag = stringRedisTemplate.opsForValue().setIfAbsent(key, "1", 10, TimeUnit.SECONDS);
        return BooleanUtil.isTrue(flag);
    }*/

    /**
     * 释放锁
     * @param key
     */
    /*public void unlock(String key){
        stringRedisTemplate.delete(key);
    }*/


    /**
     * 更新商铺信息
     * @param shop
     * @return
     */
    @Transactional
    public Result update(Shop shop) {
        Long id = shop.getId();
        if (id == null) {
            return Result.fail("商铺id不能为空");
        }
        // 1.更新数据库
        updateById(shop);
        // 2.删除缓存
        stringRedisTemplate.delete(CACHE_SHOP_KEY + id);
        
        return Result.ok();
    }

    @Override
    public Result queryShopByType(Integer typeId, Integer current, Double x, Double y) {
        // 1.判断是否需要x,y坐标
        if (x == null || y == null){
            // 根据类型分页查询
            Page<Shop> page = query()
                    .eq("type_id", typeId)
                    .page(new Page<>(current, SystemConstants.DEFAULT_PAGE_SIZE));
            // 返回数据
            return Result.ok(page.getRecords());
        }
        // 2.计算分页参数
        int from = (current - 1) * SystemConstants.DEFAULT_PAGE_SIZE;
        int end = current * SystemConstants.DEFAULT_PAGE_SIZE;
        // 3.查询redis,按距离排序分页
        String key = SHOP_GEO_KEY + typeId;
        GeoResults<RedisGeoCommands.GeoLocation<String>> results = stringRedisTemplate.opsForGeo().radius(
                key,
                new Circle(new Point(x, y), new Distance(5000)),
                RedisGeoCommands.GeoRadiusCommandArgs.newGeoRadiusArgs().includeDistance().limit(end)
        );
        // 4.解析id
        if (results == null) {
            return Result.ok();
        }
        List<GeoResult<RedisGeoCommands.GeoLocation<String>>> list = results.getContent();
        // 关键点：如果跳过(skip)后没有数据，直接返回
        if (list.size() <= from) {
            return Result.ok(Collections.emptyList());
        }
        List<Long> ids = new ArrayList<>(list.size());
        Map<String,Distance> distanceMap = new HashMap<>(list.size());
        list.stream().skip(from).forEach(result -> {
            // 4.1.获取店铺id
            String shopIdStr = result.getContent().getName();
            ids.add(Long.valueOf(shopIdStr));
            // 4.2.获取距离
            Distance distance = result.getDistance();
            distanceMap.put(shopIdStr, distance);
        });

        // 5.查询店铺信息
        String idStr = StrUtil.join(",", ids);
        List<Shop> shops = query().in("id", ids).last("ORDER BY FIELD(id," + idStr + ")").list();
        for (Shop shop : shops) {
            shop.setDistance(distanceMap.get(shop.getId().toString()).getValue());
        }
        return Result.ok(shops);
    }
}
