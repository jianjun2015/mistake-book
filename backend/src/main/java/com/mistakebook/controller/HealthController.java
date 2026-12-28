package com.mistakebook.controller;

import com.mistakebook.util.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

/**
 * 健康检查接口（运维/监控用，无需登录）
 */
@Tag(name = "健康检查", description = "服务存活探测")
@RestController
@RequestMapping("/api/health")
public class HealthController {

    @Operation(summary = "健康检查")
    @GetMapping
    public Result<Map<String, Object>> health() {
        Map<String, Object> info = new HashMap<>();
        info.put("status", "UP");
        info.put("service", "mistake-book");
        info.put("time", LocalDateTime.now().toString());
        Runtime rt = Runtime.getRuntime();
        info.put("heapUsedMB", (rt.totalMemory() - rt.freeMemory()) / 1024 / 1024);
        info.put("heapMaxMB", rt.maxMemory() / 1024 / 1024);
        return Result.success("服务正常", info);
    }
}
