package com.stadium.service;

import com.stadium.dto.Result;
import com.stadium.entity.ShopType;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * <p>
 *  服务类
 * </p>
 *
 * @author 智慧场馆技术团队
 * @since 2021-12-22
 */
public interface IShopTypeService extends IService<ShopType> {

    /**
     * 查询商铺类型列表
     * @return
     */
    Result queryTypeList();

}
