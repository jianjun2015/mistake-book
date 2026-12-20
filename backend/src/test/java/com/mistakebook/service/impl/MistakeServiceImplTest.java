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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MistakeServiceImplTest {

    @Mock
    private MistakeRepository mistakeRepository;
    @Mock
    private MistakeImageRepository mistakeImageRepository;
    @Mock
    private FileStorageService fileStorageService;

    private MistakeServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new MistakeServiceImpl(mistakeRepository, mistakeImageRepository, fileStorageService);
    }

    private Mistake existingMistake(Long id, Long userId) {
        Mistake m = new Mistake();
        m.setId(id);
        m.setUserId(userId);
        m.setTitle("旧标题");
        m.setContent("旧内容");
        m.setSubject("MATH");
        m.setDifficulty(1);
        m.setTags("旧标签");
        m.setStatus(0);
        return m;
    }

    @Test
    void getById_shouldThrowNotFoundWhenNotOwned() {
        when(mistakeRepository.findByIdAndUserId(99L, 1L)).thenReturn(Optional.empty());

        BusinessException ex = assertThrows(BusinessException.class, () -> service.getById(1L, 99L));

        assertEquals(404, ex.getCode());
    }

    @Test
    void update_shouldOnlyApplyProvidedFields() {
        Mistake existing = existingMistake(10L, 1L);
        when(mistakeRepository.findByIdAndUserId(10L, 1L)).thenReturn(Optional.of(existing));
        when(mistakeRepository.save(any(Mistake.class))).thenAnswer(inv -> inv.getArgument(0));
        when(mistakeImageRepository.findByMistakeIdOrderBySortOrderAsc(10L)).thenReturn(List.of());

        MistakeRequest request = new MistakeRequest();
        request.setContent("新内容");

        MistakeResponse response = service.update(1L, 10L, request);

        assertEquals("旧标题", response.getTitle());
        assertEquals("新内容", response.getContent());
        assertEquals("MATH", response.getSubject());
        assertEquals(1, response.getDifficulty());
        assertEquals("旧标签", String.join(",", response.getTags()));
        verify(mistakeImageRepository, never()).findByUserIdAndMistakeIdOrderBySortOrderAsc(anyLong(), anyLong());
    }

    @Test
    void updateStatus_shouldRejectInvalidStatus() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.updateStatus(1L, 10L, 9));

        assertEquals(400, ex.getCode());
        verify(mistakeRepository, never()).save(any());
    }

    @Test
    void delete_shouldThrowNotFoundWhenNotOwned() {
        when(mistakeRepository.findByIdAndUserId(10L, 2L)).thenReturn(Optional.empty());

        BusinessException ex = assertThrows(BusinessException.class, () -> service.delete(2L, 10L));

        assertEquals(404, ex.getCode());
        verify(mistakeRepository, never()).deleteById(anyLong());
    }

    @Test
    void getStats_shouldReturnCounts() {
        when(mistakeRepository.countByUserId(1L)).thenReturn(10L);
        when(mistakeRepository.countByUserIdAndStatus(1L, 0)).thenReturn(4L);
        when(mistakeRepository.countByUserIdAndStatus(1L, 1)).thenReturn(3L);
        when(mistakeRepository.countByUserIdAndStatus(1L, 2)).thenReturn(3L);

        MistakeStatsResponse stats = service.getStats(1L);

        assertEquals(10L, stats.getTotal());
        assertEquals(4L, stats.getNotMastered());
        assertEquals(3L, stats.getHalfMastered());
        assertEquals(3L, stats.getMastered());
    }

    @Test
    void create_shouldAttachOnlyOwnPendingImage() {
        MistakeRequest request = new MistakeRequest();
        request.setContent("1+1=?");
        request.setSubject("MATH");
        request.setImages(List.of("/uploads/owned.png", "/uploads/other.png"));

        MistakeImage owned = new MistakeImage();
        owned.setId(5L);
        owned.setUserId(1L);
        owned.setMistakeId(0L);
        owned.setImageUrl("/uploads/owned.png");
        when(mistakeImageRepository.findByUserIdAndMistakeIdOrderBySortOrderAsc(1L, 0L))
                .thenReturn(List.of(owned));

        when(mistakeRepository.save(any(Mistake.class))).thenAnswer(inv -> {
            Mistake m = inv.getArgument(0);
            m.setId(20L);
            return m;
        });
        when(mistakeImageRepository.findByMistakeIdOrderBySortOrderAsc(20L)).thenReturn(List.of(owned));

        service.create(1L, request);

        ArgumentCaptor<MistakeImage> captor = ArgumentCaptor.forClass(MistakeImage.class);
        verify(mistakeImageRepository).save(captor.capture());
        MistakeImage attached = captor.getValue();
        assertEquals(20L, attached.getMistakeId());
        assertEquals(1, attached.getSortOrder());
        assertEquals("/uploads/owned.png", attached.getImageUrl());
        assertTrue(true);
    }
}
