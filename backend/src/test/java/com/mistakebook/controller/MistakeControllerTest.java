package com.mistakebook.controller;

import com.mistakebook.config.StorageProperties;
import com.mistakebook.config.WebMvcConfig;
import com.mistakebook.dto.MistakeResponse;
import com.mistakebook.exception.GlobalExceptionHandler;
import com.mistakebook.interceptor.JwtAuthInterceptor;
import com.mistakebook.service.MistakeService;
import com.mistakebook.service.UserService;
import com.mistakebook.util.JwtUtil;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * MistakeController 接口层测试（Mock Service，不依赖外部中间件）
 */
@WebMvcTest(controllers = MistakeController.class)
@Import({GlobalExceptionHandler.class, StorageProperties.class, WebMvcConfig.class, JwtAuthInterceptor.class})
class MistakeControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private MistakeService mistakeService;

    @MockBean
    private JwtUtil jwtUtil;

    @MockBean
    private UserService userService;

    @Test
    @DisplayName("未登录访问 /api/mistakes → 401")
    void listWithoutToken() throws Exception {
        mockMvc.perform(get("/api/mistakes"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("带合法 Token 获取错题列表 → 200 + 分页数据")
    void listWithToken() throws Exception {
        MistakeResponse item = new MistakeResponse();
        item.setId(1L);
        item.setTitle("测试错题");
        item.setSubject("数学");

        when(jwtUtil.validateToken("valid-token")).thenReturn(true);
        when(userService.isTokenValid(2L, "valid-token")).thenReturn(true);
        when(jwtUtil.getUserIdFromToken("valid-token")).thenReturn(2L);
        when(mistakeService.getList(eq(2L), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(item)));

        mockMvc.perform(get("/api/mistakes")
                        .header("Authorization", "Bearer valid-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.content[0].title").value("测试错题"));
    }

    @Test
    @DisplayName("创建错题 → 200 + 返回新建记录")
    void createMistake() throws Exception {
        MistakeResponse created = new MistakeResponse();
        created.setId(99L);
        created.setTitle("新错题");

        when(jwtUtil.validateToken("valid-token")).thenReturn(true);
        when(userService.isTokenValid(2L, "valid-token")).thenReturn(true);
        when(jwtUtil.getUserIdFromToken("valid-token")).thenReturn(2L);
        when(mistakeService.create(eq(2L), any())).thenReturn(created);

        mockMvc.perform(post("/api/mistakes")
                        .header("Authorization", "Bearer valid-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"新错题\",\"content\":\"题目内容\",\"subject\":\"数学\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.id").value(99));
    }

    @Test
    @DisplayName("Service 抛业务异常 → 500 + 错误信息透传")
    void createMistakeServiceError() throws Exception {
        when(jwtUtil.validateToken("valid-token")).thenReturn(true);
        when(userService.isTokenValid(2L, "valid-token")).thenReturn(true);
        when(jwtUtil.getUserIdFromToken("valid-token")).thenReturn(2L);
        when(mistakeService.create(eq(2L), any()))
                .thenThrow(new RuntimeException("错题不存在"));

        mockMvc.perform(post("/api/mistakes")
                        .header("Authorization", "Bearer valid-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"x\"}"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value(500))
                .andExpect(jsonPath("$.message").value("错题不存在"));
    }

    @Test
    @DisplayName("Token 无效 → 401")
    void invalidToken() throws Exception {
        when(jwtUtil.validateToken("bad-token")).thenReturn(false);

        mockMvc.perform(get("/api/mistakes")
                        .header("Authorization", "Bearer bad-token"))
                .andExpect(status().isUnauthorized());
    }
}
