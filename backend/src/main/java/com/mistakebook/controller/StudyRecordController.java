package com.mistakebook.controller;

import com.mistakebook.entity.StudyRecord;
import com.mistakebook.repository.StudyRecordRepository;
import com.mistakebook.util.Result;
import com.mistakebook.util.UserContext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 学习记录控制器 —— 记录练习/试卷的完成情况，用于学习统计
 */
@Slf4j
@Tag(name = "学习记录", description = "音标练习、数学专项、试卷等练习结果的记录与统计")
@RestController
@RequestMapping("/api/study-records")
public class StudyRecordController {

    private final StudyRecordRepository repository;

    public StudyRecordController(StudyRecordRepository repository) {
        this.repository = repository;
    }

    @Operation(summary = "记录一次练习结果")
    @PostMapping
    public Result<StudyRecord> create(@RequestBody StudyRecord body) {
        Long userId = UserContext.getCurrentUserId();
        StudyRecord r = new StudyRecord();
        r.setUserId(userId);
        r.setModule(body.getModule() == null ? "unknown" : body.getModule());
        r.setScene(body.getScene());
        r.setTotalCount(body.getTotalCount());
        r.setCorrectCount(body.getCorrectCount());
        r.setScore(body.getScore());
        r.setDurationSeconds(body.getDurationSeconds());
        r.setDetail(body.getDetail());
        StudyRecord saved = repository.save(r);
        log.info("学习记录保存: userId={}, module={}, scene={}, score={}",
                userId, saved.getModule(), saved.getScene(), saved.getScore());
        return Result.success("记录成功", saved);
    }

    @Operation(summary = "分页获取学习记录")
    @GetMapping
    public Result<Page<StudyRecord>> list(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        Long userId = UserContext.getCurrentUserId();
        Pageable pageable = PageRequest.of(page - 1, size, Sort.by(Sort.Direction.DESC, "createTime"));
        Page<StudyRecord> data = repository.findByUserIdOrderByCreateTimeDesc(userId, pageable);
        log.info("学习记录列表: userId={}, total={}", userId, data.getTotalElements());
        return Result.success(data);
    }

    @Operation(summary = "学习记录统计（按模块汇总）")
    @GetMapping("/summary")
    public Result<Map<String, Object>> summary() {
        Long userId = UserContext.getCurrentUserId();
        List<Object[]> rows = repository.summarizeByModule(userId);
        List<Map<String, Object>> modules = new ArrayList<>();
        for (Object[] row : rows) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("module", row[0]);
            m.put("count", row[1]);
            m.put("avgScore", row[2] == null ? null : Math.round(((Number) row[2]).doubleValue()));
            modules.add(m);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("totalCount", repository.countByUserId(userId));
        result.put("modules", modules);
        log.info("学习记录统计: userId={}, modules={}", userId, modules.size());
        return Result.success(result);
    }

    @Operation(summary = "删除一条学习记录")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        repository.deleteById(id);
        return Result.success("删除成功", null);
    }
}
