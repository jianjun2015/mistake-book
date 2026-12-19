package com.mistakebook.service;

import com.mistakebook.config.StorageProperties;
import com.mistakebook.exception.BusinessException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.UUID;

/**
 * 文件存储服务
 * <p>
 * 仅允许白名单内的图片类型（jpg/jpeg/png/gif/webp），通过文件头魔术字节判定真实类型，
 * 不信任客户端提供的扩展名与 Content-Type。
 */
@Slf4j
@Service
public class FileStorageService {

    private final Path root;

    public FileStorageService(StorageProperties storageProperties) {
        this.root = Paths.get(storageProperties.getUploadDir()).toAbsolutePath().normalize();
    }

    public StoredFile store(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw BusinessException.badRequest("请选择上传文件");
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            log.error("读取上传文件失败", e);
            throw new BusinessException(HttpStatus.INTERNAL_SERVER_ERROR, "图片上传失败");
        }

        String extension = detectImageExtension(bytes);
        String filename = UUID.randomUUID().toString().replace("-", "") + "." + extension;

        try {
            Files.createDirectories(root);
            Path target = root.resolve(filename).normalize();
            if (!target.startsWith(root)) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "非法的文件路径");
            }
            Files.write(target, bytes);
            log.info("图片保存成功: {}, size={}", filename, bytes.length);
            return new StoredFile(filename, "/uploads/" + filename);
        } catch (IOException e) {
            log.error("保存上传文件失败: {}", filename, e);
            throw new BusinessException(HttpStatus.INTERNAL_SERVER_ERROR, "图片上传失败");
        }
    }

    /**
     * 按访问 URL 删除物理文件，文件不存在不视为错误。
     */
    public void deleteByUrl(String imageUrl) {
        if (imageUrl == null || imageUrl.isBlank()) {
            return;
        }
        try {
            String filename = Paths.get(imageUrl).getFileName().toString();
            Path target = root.resolve(filename).normalize();
            if (!target.startsWith(root)) {
                log.warn("跳过越界文件删除: {}", imageUrl);
                return;
            }
            Files.deleteIfExists(target);
        } catch (IOException e) {
            log.warn("物理文件删除失败: {}, error={}", imageUrl, e.getMessage());
        }
    }

    /**
     * 校验给定的文件名是否在上传目录内且存在，用于图片访问接口的防目录穿越。
     */
    public Path resolveExisting(String filename) {
        Path target = root.resolve(filename).normalize();
        if (!target.startsWith(root) || !Files.exists(target)) {
            return null;
        }
        return target;
    }

    /**
     * 根据文件头魔术字节判定真实图片类型，不匹配白名单则拒绝。
     */
    private String detectImageExtension(byte[] b) {
        if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
            return "jpg";
        }
        if (b.length >= 8
                && (b[0] & 0xFF) == 0x89 && (b[1] & 0xFF) == 0x50 && (b[2] & 0xFF) == 0x4E && (b[3] & 0xFF) == 0x47
                && (b[4] & 0xFF) == 0x0D && (b[5] & 0xFF) == 0x0A && (b[6] & 0xFF) == 0x1A && (b[7] & 0xFF) == 0x0A) {
            return "png";
        }
        if (b.length >= 6 && (b[0] & 0xFF) == 0x47 && (b[1] & 0xFF) == 0x49
                && (b[2] & 0xFF) == 0x46 && (b[3] & 0xFF) == 0x38
                && ((b[4] & 0xFF) == 0x37 || (b[4] & 0xFF) == 0x39) && (b[5] & 0xFF) == 0x61) {
            return "gif";
        }
        if (b.length >= 12
                && (b[0] & 0xFF) == 0x52 && (b[1] & 0xFF) == 0x49 && (b[2] & 0xFF) == 0x46 && (b[3] & 0xFF) == 0x46
                && (b[8] & 0xFF) == 0x57 && (b[9] & 0xFF) == 0x45
                && (b[10] & 0xFF) == 0x42 && (b[11] & 0xFF) == 0x50) {
            return "webp";
        }
        throw BusinessException.badRequest("仅支持 JPG/PNG/GIF/WEBP 格式的图片");
    }

    public record StoredFile(String filename, String url) {
    }
}
