package com.mistakebook.service.impl;

import com.mistakebook.dto.MistakeRequest;
import com.mistakebook.dto.MistakeResponse;
import com.mistakebook.dto.MistakeStatsResponse;
import com.mistakebook.entity.Mistake;
import com.mistakebook.entity.MistakeImage;
import com.mistakebook.exception.BusinessException;
import com.mistakebook.repository.MistakeImageRepository;
import com.mistakebook.repository.MistakeRepository;
import com.mistakebook.service.FileStorageService;
import com.mistakebook.service.MistakeService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 错题服务实现
 */
@Slf4j
@Service
public class MistakeServiceImpl implements MistakeService {

    private final MistakeRepository mistakeRepository;
    private final MistakeImageRepository mistakeImageRepository;
    private final FileStorageService fileStorageService;

    public MistakeServiceImpl(MistakeRepository mistakeRepository,
                              MistakeImageRepository mistakeImageRepository,
                              FileStorageService fileStorageService) {
        this.mistakeRepository = mistakeRepository;
        this.mistakeImageRepository = mistakeImageRepository;
        this.fileStorageService = fileStorageService;
    }

    @Override
    @Transactional
    public MistakeResponse create(Long userId, MistakeRequest request) {
        log.info("创建错题: userId={}, title={}", userId, request.getTitle());

        Mistake mistake = new Mistake();
        mistake.setUserId(userId);
        mistake.setTitle(request.getTitle());
        mistake.setContent(request.getContent());
        mistake.setCorrectAnswer(request.getCorrectAnswer());
        mistake.setWrongReason(request.getWrongReason());
        mistake.setSubject(request.getSubject());
        mistake.setDifficulty(request.getDifficulty());
        mistake.setTags(request.getTags());
        mistake.setStatus(0); // 默认未掌握
        mistake.setReviewCount(0);

        Mistake saved = mistakeRepository.save(mistake);
        log.info("错题保存成功: id={}", saved.getId());

        // 仅关联本用户已上传且尚未关联（mistakeId=0）的图片，忽略无法识别的 URL
        if (request.getImages() != null && !request.getImages().isEmpty()) {
            attachImages(userId, saved.getId(), request.getImages());
        }

        return convertToResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public MistakeResponse getById(Long userId, Long id) {
        return convertToResponse(getOwnedMistake(userId, id));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<MistakeResponse> getList(Long userId, Pageable pageable) {
        log.debug("获取错题列表: userId={}, page={}, size={}", userId, pageable.getPageNumber(), pageable.getPageSize());
        return convertPage(mistakeRepository.findByUserIdOrderByCreateTimeDesc(userId, pageable));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<MistakeResponse> getBySubject(Long userId, String subject, Pageable pageable) {
        log.debug("按学科筛选: userId={}, subject={}", userId, subject);
        return convertPage(mistakeRepository.findByUserIdAndSubjectOrderByCreateTimeDesc(userId, subject, pageable));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<MistakeResponse> search(Long userId, String keyword, Pageable pageable) {
        log.debug("搜索错题: userId={}, keyword={}", userId, keyword);
        return convertPage(mistakeRepository.searchByKeyword(userId, keyword, pageable));
    }

    @Override
    @Transactional
    public MistakeResponse update(Long userId, Long id, MistakeRequest request) {
        log.info("更新错题: userId={}, id={}", userId, id);
        Mistake mistake = getOwnedMistake(userId, id);

        // 仅更新请求中提供的字段（null 表示保持原值；空字符串表示清空）
        if (request.getTitle() != null) {
            mistake.setTitle(request.getTitle());
        }
        if (request.getContent() != null) {
            mistake.setContent(request.getContent());
        }
        if (request.getCorrectAnswer() != null) {
            mistake.setCorrectAnswer(request.getCorrectAnswer());
        }
        if (request.getWrongReason() != null) {
            mistake.setWrongReason(request.getWrongReason());
        }
        if (request.getSubject() != null) {
            mistake.setSubject(request.getSubject());
        }
        if (request.getDifficulty() != null) {
            mistake.setDifficulty(request.getDifficulty());
        }
        if (request.getTags() != null) {
            mistake.setTags(request.getTags());
        }

        Mistake saved = mistakeRepository.save(mistake);

        // images == null 表示不调整图片；为空数组表示清空；非空数组按目标顺序做差异同步
        if (request.getImages() != null) {
            syncImages(userId, id, request.getImages());
        }

        log.info("错题更新成功: id={}", id);
        return convertToResponse(saved);
    }

    @Override
    @Transactional
    public void delete(Long userId, Long id) {
        log.info("删除错题: userId={}, id={}", userId, id);
        getOwnedMistake(userId, id);

        // 删除图片记录前先删除物理文件
        List<MistakeImage> images = mistakeImageRepository.findByMistakeIdOrderBySortOrderAsc(id);
        images.forEach(img -> fileStorageService.deleteByUrl(img.getImageUrl()));
        mistakeImageRepository.deleteByMistakeId(id);
        mistakeRepository.deleteById(id);
        log.info("错题删除成功: id={}", id);
    }

    @Override
    @Transactional
    public MistakeResponse updateStatus(Long userId, Long id, Integer status) {
        if (status == null || status < 0 || status > 2) {
            throw BusinessException.badRequest("状态值非法，仅允许 0/1/2");
        }
        log.info("更新掌握状态: userId={}, id={}, status={}", userId, id, status);
        Mistake mistake = getOwnedMistake(userId, id);
        mistake.setStatus(status);
        Mistake saved = mistakeRepository.save(mistake);
        log.info("状态更新成功: id={}, newStatus={}", id, status);
        return convertToResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<String> getSubjects(Long userId) {
        log.debug("获取学科列表: userId={}", userId);
        List<String> subjects = mistakeRepository.findSubjectsByUserId(userId);
        log.debug("学科列表: userId={}, count={}", userId, subjects.size());
        return subjects;
    }

    @Override
    @Transactional(readOnly = true)
    public MistakeStatsResponse getStats(Long userId) {
        MistakeStatsResponse stats = new MistakeStatsResponse();
        stats.setTotal(mistakeRepository.countByUserId(userId));
        stats.setNotMastered(mistakeRepository.countByUserIdAndStatus(userId, 0));
        stats.setHalfMastered(mistakeRepository.countByUserIdAndStatus(userId, 1));
        stats.setMastered(mistakeRepository.countByUserIdAndStatus(userId, 2));
        return stats;
    }

    /**
     * 取出属于当前用户的错题，不存在或不属于本人统一返回 404（不泄露资源是否存在）。
     */
    private Mistake getOwnedMistake(Long userId, Long id) {
        return mistakeRepository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> {
                    log.warn("错题不存在或无权访问: userId={}, id={}", userId, id);
                    return BusinessException.notFound("错题不存在");
                });
    }

    /**
     * 创建错题时关联本用户的暂存图片（mistakeId=0），按提交顺序排序。
     */
    private void attachImages(Long userId, Long mistakeId, List<String> imageUrls) {
        List<MistakeImage> pending = mistakeImageRepository
                .findByUserIdAndMistakeIdOrderBySortOrderAsc(userId, 0L);
        Map<String, MistakeImage> pendingByUrl = pending.stream()
                .collect(Collectors.toMap(MistakeImage::getImageUrl, Function.identity(), (a, b) -> a));

        int sortOrder = 1;
        for (String imageUrl : imageUrls) {
            MistakeImage image = pendingByUrl.get(imageUrl);
            if (image != null) {
                image.setMistakeId(mistakeId);
                image.setSortOrder(sortOrder++);
                mistakeImageRepository.save(image);
                log.debug("关联暂存图片: imageId={}, mistakeId={}", image.getId(), mistakeId);
            } else {
                log.warn("忽略无法识别的图片URL: userId={}, url={}", userId, imageUrl);
            }
        }
    }

    /**
     * 更新错题时同步图片：移除被删除的、关联新上传的暂存图片、按目标顺序重排。
     */
    private void syncImages(Long userId, Long mistakeId, List<String> desiredUrls) {
        List<MistakeImage> current = mistakeImageRepository.findByMistakeIdOrderBySortOrderAsc(mistakeId);
        Map<String, MistakeImage> currentByUrl = current.stream()
                .collect(Collectors.toMap(MistakeImage::getImageUrl, Function.identity(), (a, b) -> a));

        // 删除目标列表中已不存在的图片（记录 + 物理文件）
        for (MistakeImage image : current) {
            if (!desiredUrls.contains(image.getImageUrl())) {
                fileStorageService.deleteByUrl(image.getImageUrl());
                mistakeImageRepository.delete(image);
                log.debug("移除图片: imageId={}, mistakeId={}", image.getId(), mistakeId);
            }
        }

        // 关联本用户新上传的暂存图片
        List<MistakeImage> pending = mistakeImageRepository
                .findByUserIdAndMistakeIdOrderBySortOrderAsc(userId, 0L);
        Map<String, MistakeImage> pendingByUrl = pending.stream()
                .collect(Collectors.toMap(MistakeImage::getImageUrl, Function.identity(), (a, b) -> a));

        int sortOrder = 1;
        for (String imageUrl : desiredUrls) {
            MistakeImage image = currentByUrl.get(imageUrl);
            if (image == null) {
                image = pendingByUrl.get(imageUrl);
                if (image != null) {
                    image.setMistakeId(mistakeId);
                }
            }
            if (image != null) {
                image.setSortOrder(sortOrder++);
                mistakeImageRepository.save(image);
            } else {
                log.warn("忽略无法识别的图片URL: userId={}, url={}", userId, imageUrl);
            }
        }
    }

    private Page<MistakeResponse> convertPage(Page<Mistake> page) {
        List<Long> ids = page.getContent().stream().map(Mistake::getId).toList();
        Map<Long, List<MistakeImage>> imagesByMistakeId = ids.isEmpty()
                ? Map.of()
                : mistakeImageRepository.findByMistakeIdIn(ids).stream()
                        .collect(Collectors.groupingBy(MistakeImage::getMistakeId));
        return page.map(mistake -> convertToResponse(mistake,
                imagesByMistakeId.getOrDefault(mistake.getId(), List.of())));
    }

    private MistakeResponse convertToResponse(Mistake mistake) {
        List<MistakeImage> images =
                mistakeImageRepository.findByMistakeIdOrderBySortOrderAsc(mistake.getId());
        return convertToResponse(mistake, images);
    }

    private MistakeResponse convertToResponse(Mistake mistake, List<MistakeImage> images) {
        MistakeResponse response = new MistakeResponse();
        response.setId(mistake.getId());
        response.setUserId(mistake.getUserId());
        response.setTitle(mistake.getTitle());
        response.setContent(mistake.getContent());
        response.setCorrectAnswer(mistake.getCorrectAnswer());
        response.setWrongReason(mistake.getWrongReason());
        response.setSubject(mistake.getSubject());
        response.setDifficulty(mistake.getDifficulty());
        response.setTags(parseTags(mistake.getTags()));
        response.setStatus(mistake.getStatus());
        response.setReviewCount(mistake.getReviewCount());
        response.setNextReviewTime(mistake.getNextReviewTime());
        response.setCreateTime(mistake.getCreateTime());
        response.setUpdateTime(mistake.getUpdateTime());

        List<MistakeResponse.ImageInfo> imageInfos = images.stream().map(img -> {
            MistakeResponse.ImageInfo info = new MistakeResponse.ImageInfo();
            info.setId(img.getId());
            info.setImageUrl(img.getImageUrl());
            info.setImageType(img.getImageType());
            info.setSortOrder(img.getSortOrder());
            return info;
        }).collect(Collectors.toList());
        response.setImages(imageInfos);

        return response;
    }

    private List<String> parseTags(String tagsJson) {
        if (!StringUtils.hasText(tagsJson)) {
            return new ArrayList<>();
        }
        return List.of(tagsJson.split(","));
    }
}
