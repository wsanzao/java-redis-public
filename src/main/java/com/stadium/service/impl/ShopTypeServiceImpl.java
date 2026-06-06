package com.stadium.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.stadium.dto.Result;
import com.stadium.entity.ShopType;
import com.stadium.mapper.ShopTypeMapper;
import com.stadium.service.IShopTypeService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.util.List;

import static com.stadium.utils.RedisConstants.CACHE_SHOPTYPE_KEY;

/**
 * <p>
 *  服务实现类
 * </p>
 *
 * @author 智慧场馆技术团队
 * @since 2021-12-22
 */
@Service
public class ShopTypeServiceImpl extends ServiceImpl<ShopTypeMapper, ShopType> implements IShopTypeService {

    @Resource
    private StringRedisTemplate stringRedisTemplate;
    /**
     * 查询商铺类型列表
     * @return
     */
    public Result queryTypeList() {
        String key = CACHE_SHOPTYPE_KEY;
        // 1.从缓存中查询店铺类型列表 (String类型)
        String shopTypeJson = stringRedisTemplate.opsForValue().get(key);

        // 2.存在,直接返回
        if (StrUtil.isNotBlank(shopTypeJson)) {
            // 将JSON字符串转回 List<ShopType> 对象集合
            List<ShopType> shopTypes = JSONUtil.toList(shopTypeJson, ShopType.class);
            return Result.ok(shopTypes);
        }

        // 3.不存在,查询数据库
        List<ShopType> typeList = query().orderByAsc("sort").list();

        // 4.数据库中不存在,返回错误
        if (typeList == null || typeList.isEmpty()) {
            return Result.fail("店铺类型不存在");
        }

        // 5.数据库中存在,写入缓存并返回
        // 将整个集合转为 JSON 字符串存入 String
        stringRedisTemplate.opsForValue().set(key, JSONUtil.toJsonStr(typeList));

        return Result.ok(typeList);
    }
}
