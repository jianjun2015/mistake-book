package com.mistakebook.service;

import com.mistakebook.dto.MistakeRequest;
import com.mistakebook.dto.MistakeResponse;
import com.mistakebook.dto.MistakeStatsResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;

public interface MistakeService {

    /**
     * 创建错题
     */
    MistakeResponse create(Long userId, MistakeRequest request);

    /**
     * 获取错题详情（仅限本人）
     */
    MistakeResponse getById(Long userId, Long id);

    /**
     * 分页获取错题列表
     */
    Page<MistakeResponse> getList(Long userId, Pageable pageable);

    /**
     * 按学科筛选
     */
    Page<MistakeResponse> getBySubject(Long userId, String subject, Pageable pageable);

    /**
     * 搜索错题
     */
    Page<MistakeResponse> search(Long userId, String keyword, Pageable pageable);

    /**
     * 更新错题（仅限本人）
     */
    MistakeResponse update(Long userId, Long id, MistakeRequest request);

    /**
     * 删除错题（仅限本人）
     */
    void delete(Long userId, Long id);

    /**
     * 更新掌握状态（仅限本人）
     */
    MistakeResponse updateStatus(Long userId, Long id, Integer status);

    /**
     * 获取所有学科列表
     */
    List<String> getSubjects(Long userId);

    /**
     * 获取当前用户的掌握情况统计
     */
    MistakeStatsResponse getStats(Long userId);
}
