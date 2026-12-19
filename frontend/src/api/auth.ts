import request from '../utils/request';
import type { ApiResponse, LoginForm, RegisterForm, LoginResult, UserInfo } from '../types';

// 用户登录（密码明文经 HTTPS 传输，服务端 BCrypt 校验，不再做 Base64 编码）
export const login = (data: LoginForm) => {
  return request.post<any, ApiResponse<LoginResult>>('/auth/login', data);
};

// 用户注册
export const register = (data: RegisterForm) => {
  return request.post<any, ApiResponse<UserInfo>>('/auth/register', data);
};

// 退出登录（通知服务端失效 Token）
export const logout = () => {
  return request.post<any, ApiResponse<null>>('/auth/logout');
};

// 获取当前用户信息
export const getCurrentUser = () => {
  return request.get<any, ApiResponse<UserInfo>>('/auth/me');
};
