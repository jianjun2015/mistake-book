package com.mistakebook.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Locale;
import java.util.Set;

/**
 * /uploads/** 静态图片访问的加固过滤器：
 * <ul>
 *   <li>仅允许白名单扩展名（与上传校验一致），其它路径直接 404</li>
 *   <li>补充 nosniff / CSP 响应头，避免被浏览器当作脚本/HTML 执行</li>
 * </ul>
 * 说明：/uploads/** 仍是公开只读（文件名 UUID 不可枚举），如需完全鉴权应改为签名 URL。
 */
@Component
public class UploadsSecurityFilter extends OncePerRequestFilter {

    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(".jpg", ".jpeg", ".png", ".gif", ".webp");

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return path == null || !path.startsWith("/uploads/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = request.getRequestURI().substring("/uploads/".length());
        String filename = path.toLowerCase(Locale.ROOT);
        boolean allowed = !filename.isEmpty()
                && !filename.contains("/")
                && !filename.contains("\\")
                && !filename.contains("..")
                && ALLOWED_EXTENSIONS.stream().anyMatch(filename::endsWith);
        if (!allowed) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader("Content-Security-Policy", "default-src 'none'; sandbox");
        chain.doFilter(request, response);
    }
}
