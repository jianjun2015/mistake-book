package com.mistakebook.service;

import com.mistakebook.dto.MistakeRequest;
import com.mistakebook.dto.MistakeResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;

public interface MistakeService {

    /**
     * 创建错题
     */
    MistakeResponse create(Long userId, MistakeRequest request);

    /**
     * 获取错题详情
     */
    MistakeResponse getById(Long id);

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
     * 更新错题
     */
    MistakeResponse update(Long id, MistakeRequest request);

    /**
     * 删除错题
     */
    void delete(Long id);

    /**
     * 更新掌握状态
     */
    MistakeResponse updateStatus(Long id, Integer status);

    /**
     * 获取所有学科列表
     */
    List<String> getSubjects(Long userId);

    /**
     * 错题统计（全部数据，非当前页）
     * 返回 total / unmastered / halfMastered / mastered
     */
    java.util.Map<String, Long> getStatistics(Long userId);

    /**
     * 今日待复习列表（艾宾浩斯）
     */
    java.util.List<com.mistakebook.dto.MistakeResponse> getTodayReview(Long userId);

    /**
     * 完成一次复习：复习次数 +1，按艾宾浩斯曲线顺延下次复习时间
     */
    com.mistakebook.dto.MistakeResponse review(Long id);
}
