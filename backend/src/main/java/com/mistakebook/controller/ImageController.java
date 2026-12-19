package com.mistakebook.controller;

import com.mistakebook.dto.MistakeResponse;
import com.mistakebook.entity.MistakeImage;
import com.mistakebook.exception.BusinessException;
import com.mistakebook.repository.MistakeImageRepository;
import com.mistakebook.repository.MistakeRepository;
import com.mistakebook.service.FileStorageService;
import com.mistakebook.util.Result;
import com.mistakebook.util.UserContext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.net.MalformedURLException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 图片管理控制器
 */
@Slf4j
@Tag(name = "图片管理", description = "错题图片上传与管理")
@RestController
@RequestMapping("/api/images")
public class ImageController {

    private final FileStorageService fileStorageService;
    private final MistakeImageRepository mistakeImageRepository;
    private final MistakeRepository mistakeRepository;

    public ImageController(FileStorageService fileStorageService,
                           MistakeImageRepository mistakeImageRepository,
                           MistakeRepository mistakeRepository) {
        this.fileStorageService = fileStorageService;
        this.mistakeImageRepository = mistakeImageRepository;
        this.mistakeRepository = mistakeRepository;
    }

    @Operation(summary = "上传错题图片")
    @PostMapping("/upload")
    public Result<Map<String, Object>> uploadImage(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "mistakeId", required = false) Long mistakeId,
            @RequestParam(value = "imageType", defaultValue = "1") Integer imageType) {

        Long userId = UserContext.getCurrentUserId();
        log.info("图片上传请求: userId={}, size={}, mistakeId={}, imageType={}",
                userId, file.getSize(), mistakeId, imageType);

        // 若指定了错题，必须是本人的错题
        if (mistakeId != null && mistakeId > 0
                && !mistakeRepository.existsByIdAndUserId(mistakeId, userId)) {
            throw BusinessException.notFound("错题不存在");
        }

        // 类型白名单 + 文件头校验后落盘
        FileStorageService.StoredFile stored = fileStorageService.store(file);

        Long attachMistakeId = mistakeId != null ? mistakeId : 0L;
        MistakeImage image = new MistakeImage();
        image.setUserId(userId);
        image.setMistakeId(attachMistakeId);
        image.setImageUrl(stored.url());
        image.setImageType(imageType);
        image.setSortOrder(mistakeImageRepository
                .findByMistakeIdOrderBySortOrderAsc(attachMistakeId).size() + 1);
        image = mistakeImageRepository.save(image);

        Map<String, Object> result = new HashMap<>();
        result.put("id", image.getId());
        result.put("imageUrl", image.getImageUrl());
        result.put("imageType", image.getImageType());

        log.info("图片上传完成: userId={}, id={}, imageUrl={}", userId, image.getId(), image.getImageUrl());
        return Result.success("图片上传成功", result);
    }

    @Operation(summary = "删除图片")
    @DeleteMapping("/{id}")
    public Result<Void> deleteImage(@PathVariable Long id) {
        Long userId = UserContext.getCurrentUserId();
        log.info("删除图片请求: userId={}, id={}", userId, id);
        MistakeImage image = mistakeImageRepository.findById(id)
                .orElseThrow(() -> BusinessException.notFound("图片不存在"));

        if (!isOwner(image, userId)) {
            log.warn("删除图片被拒绝: userId={}, imageId={}", userId, id);
            throw BusinessException.forbidden("无权删除该图片");
        }

        fileStorageService.deleteByUrl(image.getImageUrl());
        mistakeImageRepository.delete(image);
        log.info("图片删除成功: userId={}, id={}", userId, id);
        return Result.success("图片删除成功", null);
    }

    @Operation(summary = "获取错题图片列表")
    @GetMapping("/mistake/{mistakeId}")
    public Result<List<MistakeResponse.ImageInfo>> getImages(@PathVariable Long mistakeId) {
        Long userId = UserContext.getCurrentUserId();
        if (!mistakeRepository.existsByIdAndUserId(mistakeId, userId)) {
            throw BusinessException.notFound("错题不存在");
        }
        List<MistakeImage> images = mistakeImageRepository.findByMistakeIdOrderBySortOrderAsc(mistakeId);
        List<MistakeResponse.ImageInfo> result = new ArrayList<>();
        for (MistakeImage img : images) {
            MistakeResponse.ImageInfo info = new MistakeResponse.ImageInfo();
            info.setId(img.getId());
            info.setImageUrl(img.getImageUrl());
            info.setImageType(img.getImageType());
            info.setSortOrder(img.getSortOrder());
            result.add(info);
        }
        log.info("错题图片列表: userId={}, mistakeId={}, count={}", userId, mistakeId, result.size());
        return Result.success(result);
    }

    @Operation(summary = "访问图片")
    @GetMapping("/file/{filename}")
    public ResponseEntity<Resource> getImage(@PathVariable String filename) throws MalformedURLException {
        Path filePath = fileStorageService.resolveExisting(filename);
        if (filePath == null) {
            return ResponseEntity.notFound().build();
        }
        Resource resource = new UrlResource(filePath.toUri());

        String contentType = MediaType.APPLICATION_OCTET_STREAM_VALUE;
        String lower = filename.toLowerCase();
        if (lower.endsWith(".png")) contentType = MediaType.IMAGE_PNG_VALUE;
        else if (lower.endsWith(".gif")) contentType = MediaType.IMAGE_GIF_VALUE;
        else if (lower.endsWith(".webp")) contentType = "image/webp";
        else if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) contentType = MediaType.IMAGE_JPEG_VALUE;

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(contentType))
                .header(HttpHeaders.CACHE_CONTROL, "max-age=3600")
                .body(resource);
    }

    /**
     * 判断图片归属：优先用图片记录上的 userId；历史数据（userId 为空）回退为校验所属错题的归属。
     */
    private boolean isOwner(MistakeImage image, Long userId) {
        if (userId.equals(image.getUserId())) {
            return true;
        }
        if (image.getUserId() == null && image.getMistakeId() != null && image.getMistakeId() > 0) {
            return mistakeRepository.existsByIdAndUserId(image.getMistakeId(), userId);
        }
        return false;
    }
}
