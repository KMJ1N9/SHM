package com.shm.im.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * 图片存储目录解析器（Batch 7 F35，单一来源）
 *
 * <p>统一供 {@code UploadController} 与 {@code ImageServingController} 使用，
 * 避免三处重复探测逻辑各自漂移导致上传目录与读取目录不一致。
 *
 * <p>目录优先级：
 * <ol>
 *   <li>{@code image.storage.path} / {@code IMAGE_STORAGE_PATH} 环境变量（绝对路径）</li>
 *   <li>按候选路径探测（按精确优先顺序，适配 IDEA / mvn / 项目根启动）</li>
 *   <li>均未命中时使用兜底路径</li>
 * </ol>
 */
@Component
public class ImageStoragePathResolver {

    private static final Logger log = LoggerFactory.getLogger(ImageStoragePathResolver.class);

    private final Path imageDir;

    public ImageStoragePathResolver(@Value("${image.storage.path:#{null}}") String configuredPath) {
        this.imageDir = resolve(configuredPath);
        log.info("[ImageStoragePathResolver] 图片存储目录: {}", imageDir.toAbsolutePath());
    }

    /** 获取归一化为绝对路径的图片存储目录 */
    public Path getImageDir() {
        return imageDir;
    }

    /**
     * 解析图片存储目录（静态实现，便于单测与复用）
     *
     * @param configuredPath 外部配置路径，可为 null 或空白
     * @return 绝对路径且已 normalize
     */
    public static Path resolve(String configuredPath) {
        if (configuredPath != null && !configuredPath.isBlank()) {
            return Paths.get(configuredPath).toAbsolutePath().normalize();
        }

        Path cwd = Paths.get("").toAbsolutePath();
        String[][] candidates = {
                {"server/public/images", "cwd = SHM/ (project root)"},
                {"../server/public/images", "cwd = server-java/ (mvn from parent)"},
                {"../../server/public/images", "cwd = im-connector/ (IDEA module dir)"},
        };
        for (String[] c : candidates) {
            Path path = cwd.resolve(c[0]).normalize();
            if (Files.isDirectory(path)) {
                log.info("[ImageStoragePathResolver] 命中候选路径 [{}]: {}", c[1], path);
                return path;
            }
        }

        Path fallback = cwd.resolve("../../server/public/images").normalize();
        log.warn("[ImageStoragePathResolver] 所有候选路径均不存在，使用兜底路径: {}", fallback);
        return fallback;
    }
}
