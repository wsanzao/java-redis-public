package com.stadium.config;

import org.redisson.Redisson;
import org.redisson.api.NatMapper;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.redisson.misc.RedisURI;
import org.redisson.spring.data.connection.RedissonConnectionFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;

@Configuration
public class RedissonConfig {

    @Bean
    public RedissonClient redissonClient() {
        Config config = new Config();
        // ... (保持你之前的 NatMapper 配置不变，这里省略以节省篇幅) ...
        config.useSentinelServers()
                .setMasterName("mymaster")
                .addSentinelAddress("redis://192.168.177.130:26382")
                .addSentinelAddress("redis://192.168.177.130:26383")
                .addSentinelAddress("redis://192.168.177.130:26384")
                .setPassword("Pro@Redis2026")
                .setNatMapper(new NatMapper() {
                    @Override
                    public RedisURI map(RedisURI uri) {
                        if ("172.28.0.2".equals(uri.getHost())) return new RedisURI(uri.getScheme(), "192.168.177.130", 16379);
                        if ("172.28.0.3".equals(uri.getHost())) return new RedisURI(uri.getScheme(), "192.168.177.130", 16380);
                        if ("172.28.0.4".equals(uri.getHost())) return new RedisURI(uri.getScheme(), "192.168.177.130", 16381);
                        return uri;
                    }
                });
        return Redisson.create(config);
    }

    /**
     * 【核心修复】
     * 替换 Spring 默认的 LettuceConnectionFactory，强制让 RedisTemplate 也使用 Redisson。
     * 这样 Spring 也会自动享受到 NatMapper 的 IP 转换功能！
     */
    @Bean
    public RedisConnectionFactory redisConnectionFactory(RedissonClient redissonClient) {
        return new RedissonConnectionFactory(redissonClient);
    }
}