package com.mistakebook.dto;

import lombok.Data;

/**
 * 错题掌握情况统计
 */
@Data
public class MistakeStatsResponse {

    /**
     * 错题总数
     */
    private long total;

    /**
     * 未掌握数量（status=0）
     */
    private long notMastered;

    /**
     * 半掌握数量（status=1）
     */
    private long halfMastered;

    /**
     * 已掌握数量（status=2）
     */
    private long mastered;
}
