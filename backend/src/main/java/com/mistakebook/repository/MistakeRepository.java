package com.mistakebook.repository;

import com.mistakebook.entity.Mistake;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface MistakeRepository extends JpaRepository<Mistake, Long> {

    Page<Mistake> findByUserIdOrderByCreateTimeDesc(Long userId, Pageable pageable);

    Page<Mistake> findByUserIdAndSubjectOrderByCreateTimeDesc(Long userId, String subject, Pageable pageable);

    @Query("SELECT m FROM Mistake m WHERE m.userId = :userId AND " +
           "(m.content LIKE %:keyword% OR m.title LIKE %:keyword%)")
    Page<Mistake> searchByKeyword(@Param("userId") Long userId,
                                  @Param("keyword") String keyword,
                                  Pageable pageable);

    @Query("SELECT DISTINCT m.subject FROM Mistake m WHERE m.userId = :userId")
    List<String> findSubjectsByUserId(@Param("userId") Long userId);

    long countByUserId(Long userId);

    long countByUserIdAndStatus(Long userId, Integer status);

    /**
     * 今日待复习：未掌握/半掌握，且（从未排过复习 或 复习时间已到）
     * nextReviewTime 为空的历史数据也纳入，避免老数据永不出现
     */
    @Query("SELECT m FROM Mistake m WHERE m.userId = :userId AND (m.status IS NULL OR m.status <> 2) "
            + "AND (m.nextReviewTime IS NULL OR m.nextReviewTime <= :now) "
            + "ORDER BY m.nextReviewTime ASC, m.id ASC")
    List<Mistake> findDueForReview(@Param("userId") Long userId, @Param("now") java.time.LocalDateTime now);

    /**
     * 统计今日待复习数量
     */
    @Query("SELECT COUNT(m) FROM Mistake m WHERE m.userId = :userId AND (m.status IS NULL OR m.status <> 2) "
            + "AND (m.nextReviewTime IS NULL OR m.nextReviewTime <= :now)")
    long countDueForReview(@Param("userId") Long userId, @Param("now") java.time.LocalDateTime now);
}
