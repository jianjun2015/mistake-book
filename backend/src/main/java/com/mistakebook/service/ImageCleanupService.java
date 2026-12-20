package com.mistakebook.service;

import com.mistakebook.entity.MistakeImage;
import com.mistakebook.repository.MistakeImageRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 清理上传后长期未关联到错题的暂存图片（mistakeId=0）
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ImageCleanupService {

    /**
     * 暂存图片保留时长（小时），超过该时长仍未关联错题则清理
     */
    public static final long PENDING_RETENTION_HOURS = 24;

    private final MistakeImageRepository mistakeImageRepository;
    private final FileStorageService fileStorageService;

    /**
     * 清理超过保留期的暂存图片（记录 + 物理文件）
     *
     * @return 清理的图片数量
     */
    @Transactional
    public int cleanupPendingImages() {
        LocalDateTime cutoff = LocalDateTime.now().minusHours(PENDING_RETENTION_HOURS);
        List<MistakeImage> stale = mistakeImageRepository.findByMistakeIdAndCreateTimeBefore(0L, cutoff);
        if (stale.isEmpty()) {
            return 0;
        }
        for (MistakeImage image : stale) {
            fileStorageService.deleteByUrl(image.getImageUrl());
            mistakeImageRepository.delete(image);
        }
        log.info("清理过期暂存图片: count={}", stale.size());
        return stale.size();
    }
}
