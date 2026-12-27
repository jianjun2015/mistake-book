package com.mistakebook.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/**
 * 学习记录 —— 记录各类练习/内容的完成情况（音标练习、数学专项、试卷生成等）
 * 用于首页学习统计和成长曲线
 */
@Data
@Entity
@Table(name = "study_record", indexes = {
        @Index(name = "idx_study_record_user", columnList = "user_id"),
        @Index(name = "idx_study_record_time", columnList = "create_time")
})
public class StudyRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 用户 ID */
    @Column(name = "user_id", nullable = false)
    private Long userId;

    /** 模块类型：phonetic（音标练习）/ math（数学专项）/ exam（试卷） */
    @Column(name = "module", nullable = false, length = 50)
    private String module;

    /** 模块内的具体场景，例如年级、章节名 */
    @Column(name = "scene", length = 100)
    private String scene;

    /** 总题数 */
    @Column(name = "total_count")
    private Integer totalCount;

    /** 正确题数 */
    @Column(name = "correct_count")
    private Integer correctCount;

    /** 得分（0-100） */
    @Column(name = "score")
    private Integer score;

    /** 用时（秒） */
    @Column(name = "duration_seconds")
    private Integer durationSeconds;

    /** 补充说明（例如选了哪个年级） */
    @Column(name = "detail", length = 500)
    private String detail;

    @CreationTimestamp
    @Column(name = "create_time", updatable = false)
    private LocalDateTime createTime;
}
