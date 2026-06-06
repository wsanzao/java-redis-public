package com.stadium;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.bean.copier.CopyOptions;
import cn.hutool.core.io.FileUtil;
import cn.hutool.core.lang.UUID;
import com.stadium.dto.UserDTO;
import com.stadium.entity.Shop;
import com.stadium.entity.User;
import com.stadium.service.IUserService;
import com.stadium.service.impl.ShopServiceImpl;
import com.stadium.utils.CacheClient;
import com.stadium.utils.RedisIdWorker;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.geo.Point;
import org.springframework.data.redis.connection.RedisGeoCommands;
import org.springframework.data.redis.core.StringRedisTemplate;

import javax.annotation.Resource;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static com.stadium.utils.RedisConstants.*;

@SpringBootTest
class ApplicationTests {
    @Resource
    private StringRedisTemplate stringRedisTemplate;
    @Resource
    private IUserService userService;
    @Resource
    private ShopServiceImpl shopService;

    @Resource
    private CacheClient cacheClient;

    @Resource
    private RedisIdWorker redisIdWorker;

    @Test
    public void testSaveShop() throws InterruptedException {
        Shop shop = shopService.getById(1L);
        cacheClient.setWithLogicalExpire(CACHE_SHOP_KEY + 1L, shop, 10L, TimeUnit.SECONDS);
    }

    private ExecutorService es = Executors.newFixedThreadPool(500);

   /* @Test
    void testIdWorker() throws InterruptedException {
        CountDownLatch countDownLatch = new CountDownLatch(300);
        Runnable task = () -> {
            for (int i = 0; i < 100; i++) {
                long id = redisIdWorker.nexId("order");
                System.out.println("id = " + id);
            }
            countDownLatch.countDown();
        };
        long begin = System.currentTimeMillis();
        for (int i = 0; i < 300; i++) {
            es.submit(task);
        }
        countDownLatch.await();
        long end = System.currentTimeMillis();
        System.out.println("time = " + (end - begin));

    }*/

    @Test
    void generateTokensForExistingUsers() {
        // 1. 从数据库读取前 1000 个用户
        // 如果你的表里数据特别多，可以用 .last("LIMIT 1000") 来限制
        List<User> userList = userService.query().last("LIMIT 1000").list();

        System.out.println("从数据库加载用户数量: " + userList.size());

        // 1. 设置你指定的路径 (注意：Java中路径要么用双反斜杠 \\ 要么用单斜杠 /)
        String filePath = "D:/download/tokens.txt";

        // 自动创建文件和父目录(如果不存在)，防止报错
        FileUtil.touch(filePath);
        // 清空旧内容
        FileUtil.writeUtf8String("", filePath);

        List<String> tokenList = new ArrayList<>();

        // 3. 遍历用户，生成 Token 并存入 Redis
        for (User user : userList) {
            // 3.1 生成随机 Token
            String token = UUID.randomUUID().toString(true);

            // 3.2 将 User 转为 UserDTO
            // 你的 tb_user 表有 password，UserDTO 里没有，BeanUtil 会自动忽略多余字段，只拷贝 id, nickName, icon
            UserDTO userDTO = BeanUtil.copyProperties(user, UserDTO.class);

            // 3.3 将 UserDTO 转为 Map (关键步骤！)
            // tb_user 的 id 是 bigint (Java Long)，Redis 要求 String
            // 必须使用 setFieldValueEditor 强制转 String
            Map<String, Object> userMap = BeanUtil.beanToMap(userDTO, new HashMap<>(),
                    CopyOptions.create()
                            .setIgnoreNullValue(true)
                            .setFieldValueEditor((fieldName, fieldValue) -> fieldValue.toString()));

            // 3.4 存入 Redis
            String tokenKey = LOGIN_USER_KEY + token;
            stringRedisTemplate.opsForHash().putAll(tokenKey, userMap);
            // 设置过期时间，建议设长一点 (比如 2 小时)，方便你调试 JMeter
            stringRedisTemplate.expire(tokenKey, 120, TimeUnit.MINUTES);

            // 3.5 收集 Token
            tokenList.add(token);
        }

        // 4. 将 Token 写入文件
        FileUtil.appendUtf8Lines(tokenList, filePath);

        System.out.println("========================================");
        System.out.println("Token 生成完毕！");
        System.out.println("生成数量: " + tokenList.size());
        System.out.println("Redis Key 示例: " + LOGIN_USER_KEY + tokenList.get(0));
        System.out.println("Token 文件保存路径: " + filePath);
        System.out.println("请在 JMeter 的 CSV Data Set Config 中使用该路径。");
        System.out.println("========================================");
    }

    @Test
    void  loadShopData(){
        // 1.查询所有店铺信息
        List<Shop> shops = shopService.list();
        // 2.按照店铺类型分组
        Map<Long, List<Shop>> collect = shops.stream().collect(Collectors.groupingBy(Shop::getTypeId));
        for (Map.Entry<Long, List<Shop>> longListEntry : collect.entrySet()) {
            Long typeId = longListEntry.getKey();
            String key = SHOP_GEO_KEY + typeId;
            List<Shop> value = longListEntry.getValue();
            List<RedisGeoCommands.GeoLocation<String>> locations = new ArrayList<>(value.size());
            for (Shop shop : value) {
                locations.add(new RedisGeoCommands.GeoLocation<>(
                        shop.getId().toString(),
                        new Point(shop.getX(), shop.getY())));
            }
            stringRedisTemplate.opsForGeo().add(key, locations);
        }
    }
    @Test
    void  testHyperLogLog(){
        String[] values = new String[1000];
        for (int i = 0; i < 1000000; i++) {
            int j = i % 1000;
            values[j] = "user_" + i;
            if (j == 999) {
                stringRedisTemplate.opsForHyperLogLog().add("hl1", values);
            }
        }
        Long count = stringRedisTemplate.opsForHyperLogLog().size("hl1");
        System.out.println("count = " + count);
    }
}


