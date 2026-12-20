package com.mistakebook.controller;

import com.mistakebook.entity.Tag;
import com.mistakebook.exception.BusinessException;
import com.mistakebook.repository.TagRepository;
import com.mistakebook.util.Result;
import com.mistakebook.util.UserContext;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 标签管理控制器
 */
@Slf4j
@io.swagger.v3.oas.annotations.tags.Tag(name = "标签管理", description = "用户标签管理接口")
@RestController
@RequestMapping("/api/tags")
@RequiredArgsConstructor
public class TagController {

    private final TagRepository tagRepository;

    @Operation(summary = "获取用户标签列表")
    @GetMapping
    public Result<List<Map<String, Object>>> getTags() {
        // 始终使用登录用户本人的 ID
        Long userId = UserContext.getCurrentUserId();
        List<Map<String, Object>> tags = tagRepository.findByUserIdOrderByCreateTimeDesc(userId)
                .stream().map(this::toMap)
                .collect(Collectors.toList());
        return Result.success(tags);
    }

    @Operation(summary = "创建标签")
    @PostMapping
    public Result<Map<String, Object>> createTag(
            @RequestParam String name,
            @RequestParam(defaultValue = "#999999") String color) {
        Long userId = UserContext.getCurrentUserId();
        if (!StringUtils.hasText(name)) {
            throw BusinessException.badRequest("标签名称不能为空");
        }
        String trimmed = name.trim();
        if (trimmed.length() > 50) {
            throw BusinessException.badRequest("标签名称不能超过50个字符");
        }
        if (tagRepository.existsByNameAndUserId(trimmed, userId)) {
            throw BusinessException.badRequest("标签已存在");
        }
        if (color == null || !color.matches("#[0-9a-fA-F]{6}")) {
            throw BusinessException.badRequest("颜色格式应为 #RRGGBB");
        }

        Tag tag = new Tag();
        tag.setUserId(userId);
        tag.setName(trimmed);
        tag.setColor(color);
        Tag saved = tagRepository.save(tag);
        log.info("创建标签: userId={}, id={}, name={}", userId, saved.getId(), saved.getName());
        return Result.success("标签创建成功", toMap(saved));
    }

    private Map<String, Object> toMap(Tag tag) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", tag.getId());
        m.put("name", tag.getName());
        m.put("color", tag.getColor());
        return m;
    }
}
