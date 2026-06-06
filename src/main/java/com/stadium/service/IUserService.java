package com.stadium.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.stadium.dto.LoginFormDTO;
import com.stadium.dto.Result;
import com.stadium.entity.User;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;

/**
 * <p>
 *  服务类
 * </p>
 *
 * @author 智慧场馆技术团队
 * @since 2021-12-22
 */
public interface IUserService extends IService<User> {

    /**
     * 发送手机验证码
     * @param phone
     * @param session
     * @return
     */
    Result sendCode(String phone, HttpSession session);

    /**
     * 登录功能
     * @param loginForm 登录参数，包含手机号、验证码；或者手机号、密码
     */
    Result login(LoginFormDTO loginForm, HttpSession session);

    /**
     * 登出功能
     * @param request
     * @return
     */
    Result logout(HttpServletRequest request);

    Result sign();

    Result signCount();
}
