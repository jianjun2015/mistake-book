package com.mistakebook.config;

import com.mistakebook.interceptor.JwtAuthInterceptor;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.List;

@Configuration
@RequiredArgsConstructor
public class WebMvcConfig implements WebMvcConfigurer {

    private final JwtAuthInterceptor jwtAuthInterceptor;

    @Value("${app.docs.enabled:false}")
    private boolean docsEnabled;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // 接口文档的开放/关闭由 DOCS_ENABLED 控制，见 application.yml
        registry.addInterceptor(jwtAuthInterceptor)
                .addPathPatterns("/api/**")
                .excludePathPatterns(List.of(
                        "/api/auth/register",
                        "/api/auth/login",
                        "/api/ai-news/**",
                        "/api/ai-resources/**"
                ));

        // 文档关闭时，Knife4j 的静态外壳页（/doc.html、/webjars/**）也统一返回 404
        if (!docsEnabled) {
            registry.addInterceptor(new HandlerInterceptor() {
                @Override
                public boolean preHandle(jakarta.servlet.http.HttpServletRequest request,
                                         jakarta.servlet.http.HttpServletResponse response,
                                         Object handler) {
                    response.setStatus(404);
                    return false;
                }
            }).addPathPatterns("/doc.html", "/webjars/**", "/swagger-resources/**");
        }
    }
}
