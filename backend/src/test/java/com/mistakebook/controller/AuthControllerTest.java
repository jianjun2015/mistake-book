package com.mistakebook.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mistakebook.dto.LoginResponse;
import com.mistakebook.dto.RegisterRequest;
import com.mistakebook.dto.UserResponse;
import com.mistakebook.config.StorageProperties;
import com.mistakebook.config.WebMvcConfig;
import com.mistakebook.exception.GlobalExceptionHandler;
import com.mistakebook.interceptor.JwtAuthInterceptor;
import com.mistakebook.service.UserService;
import com.mistakebook.util.JwtUtil;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * AuthController 接口层测试（Mock Service，不依赖 MySQL/Redis/Mongo）
 */
@WebMvcTest(controllers = AuthController.class)
@Import({GlobalExceptionHandler.class, StorageProperties.class, WebMvcConfig.class, JwtAuthInterceptor.class})
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private UserService userService;

    @MockBean
    private JwtUtil jwtUtil;

    @Test
    @DisplayName("登录成功返回 token 与用户信息")
    void loginSuccess() throws Exception {
        UserResponse user = new UserResponse();
        user.setId(2L);
        user.setUsername("admin");
        when(userService.login(any())).thenReturn(new LoginResponse("fake-jwt-token", user));

        String body = "{\"username\":\"admin\",\"password\":\"MTIzNDU2\"}";

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.token").value("fake-jwt-token"))
                .andExpect(jsonPath("$.data.user.username").value("admin"));
    }

    @Test
    @DisplayName("登录缺少密码参数 → 400 参数校验失败")
    void loginMissingPassword() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("密码不能为空")));
    }

    @Test
    @DisplayName("注册用户名过短 → 400 参数校验失败")
    void registerShortUsername() throws Exception {
        RegisterRequest req = new RegisterRequest();
        req.setUsername("ab");
        req.setPassword("123456");
        req.setGrade(3);
        req.setGender(1);

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("用户名长度3-50")));
    }

    @Test
    @DisplayName("注册年级越界 → 400 参数校验失败")
    void registerGradeOutOfRange() throws Exception {
        RegisterRequest req = new RegisterRequest();
        req.setUsername("student001");
        req.setPassword("123456");
        req.setGrade(99);
        req.setGender(1);

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    @DisplayName("注册成功返回用户信息")
    void registerSuccess() throws Exception {
        UserResponse user = new UserResponse();
        user.setId(10L);
        user.setUsername("student001");
        when(userService.register(any())).thenReturn(user);

        RegisterRequest req = new RegisterRequest();
        req.setUsername("student001");
        req.setPassword("123456");
        req.setGrade(3);
        req.setGender(1);

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.username").value("student001"));
    }

    @Test
    @DisplayName("Service 抛异常 → 全局异常处理器返回 500 + 错误信息")
    void loginServiceThrows() throws Exception {
        when(userService.login(any())).thenThrow(new RuntimeException("用户名或密码错误"));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"bad\"}"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value(500))
                .andExpect(jsonPath("$.message").value("用户名或密码错误"));
    }

    @Test
    @DisplayName("/api/auth/me 未带 Token → 401（拦截器生效）")
    void meWithoutToken() throws Exception {
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized());
    }
}
