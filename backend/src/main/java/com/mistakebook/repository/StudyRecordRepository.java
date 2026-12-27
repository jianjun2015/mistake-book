package com.mistakebook.repository;

import com.mistakebook.entity.StudyRecord;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface StudyRecordRepository extends JpaRepository<StudyRecord, Long> {

    Page<StudyRecord> findByUserIdOrderByCreateTimeDesc(Long userId, Pageable pageable);

    /** 按模块统计平均分 / 次数 */
    @Query("SELECT r.module, COUNT(r), AVG(r.score) FROM StudyRecord r WHERE r.userId = :userId GROUP BY r.module")
    List<Object[]> summarizeByModule(@Param("userId") Long userId);

    /** 某模块最近若干条 */
    List<StudyRecord> findTop10ByUserIdAndModuleOrderByCreateTimeDesc(Long userId, String module);

    long countByUserId(Long userId);
}
