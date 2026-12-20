package com.mistakebook.job;

import com.mistakebook.service.ImageCleanupService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 定时任务（Spring Scheduled）
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ScheduledTasks {

    private final ImageCleanupService imageCleanupService;

    /**
     * 每天凌晨2点执行 - 清理上传后超过保留期仍未关联错题的暂存图片
     */
    @Scheduled(cron = "0 0 2 * * ?")
    public void dailyCleanup() {
        log.info("[定时任务] 每日数据清理开始");
        try {
            int removed = imageCleanupService.cleanupPendingImages();
            log.info("[定时任务] 每日数据清理完成: 清理暂存图片 {} 张", removed);
        } catch (Exception e) {
            log.error("[定时任务] 每日数据清理失败", e);
        }
    }

    /**
     * 每小时执行一次 - 健康检查日志
     */
    @Scheduled(fixedRate = 3600000)
    public void healthCheck() {
        log.debug("[定时任务] 健康检查 - 系统运行正常");
    }
}
