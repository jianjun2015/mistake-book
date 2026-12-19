package com.mistakebook.repository;

import com.mistakebook.entity.MistakeImage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface MistakeImageRepository extends JpaRepository<MistakeImage, Long> {

    List<MistakeImage> findByMistakeIdOrderBySortOrderAsc(Long mistakeId);

    List<MistakeImage> findByMistakeIdIn(List<Long> mistakeIds);

    /**
     * 查询某用户尚未关联到错题的暂存图片（mistakeId=0）
     */
    List<MistakeImage> findByUserIdAndMistakeIdOrderBySortOrderAsc(Long userId, Long mistakeId);

    void deleteByMistakeId(Long mistakeId);
}
