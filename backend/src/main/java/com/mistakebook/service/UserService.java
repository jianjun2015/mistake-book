package com.mistakebook.service;

import com.mistakebook.dto.*;

public interface UserService {

    /**
     * 用户注册
     */
    UserResponse register(RegisterRequest request);

    /**
     * 用户登录
     */
    LoginResponse login(LoginRequest request);

    /**
     * 用户退出登录（仅注销当前会话，不影响该用户其他设备）
     */
    void logout(Long userId, String token);

    /**
     * 退出该用户全部设备
     */
    void logoutAll(Long userId);

    /**
     * 验证 Token 是否有效
     */
    boolean isTokenValid(Long userId, String token);

    /**
     * 获取用户信息
     */
    UserResponse getUserInfo(Long userId);
}
