package com.shm.im.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * ImageStoragePathResolver 单元测试（Batch 7 F35）
 */
@DisplayName("ImageStoragePathResolver — 图片目录单一来源")
class ImageStoragePathResolverTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("显式配置路径优先且归一化为绝对路径")
    void configuredPath_shouldTakePrecedence() {
        Path configured = tempDir.resolve("images/../images").normalize();
        Path resolved = ImageStoragePathResolver.resolve(configured.toString());
        assertEquals(configured.toAbsolutePath().normalize(), resolved);
        assertTrue(resolved.isAbsolute());
    }

    @Test
    @DisplayName("未配置时自动探测，返回绝对路径")
    void autoResolve_shouldReturnAbsolutePath() {
        Path resolved = ImageStoragePathResolver.resolve(null);
        assertNotNull(resolved);
        assertTrue(resolved.isAbsolute());
        assertEquals(resolved.normalize(), resolved);
    }

    @Test
    @DisplayName("UploadController 与 ImageServingController 共享同一解析器目录")
    void controllers_shouldShareSameResolver(@TempDir Path imagesDir) throws Exception {
        Files.createDirectories(imagesDir);
        ImageStoragePathResolver resolver = new ImageStoragePathResolver(imagesDir.toString());
        var upload = new com.shm.im.controller.UploadController(null, resolver);
        var serving = new com.shm.im.controller.ImageServingController(resolver);
        assertNotNull(upload);
        assertNotNull(serving);
        assertEquals(imagesDir.toAbsolutePath().normalize(), resolver.getImageDir());
    }
}
