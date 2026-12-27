package com.shm.im.controller;

import com.shm.im.config.ImageStoragePathResolver;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * ImageServingController 单元测试（Batch 7 F35 / Batch 9 F50）
 *
 * <p>验证共享目录解析、正常文件读取与路径穿越防护。
 */
@DisplayName("ImageServingController — 图片文件服务")
class ImageServingControllerTest {

    @TempDir
    Path imagesDir;

    @Test
    @DisplayName("正常图片路径返回文件内容")
    void shouldServeImageInsideDir() throws Exception {
        Path userDir = imagesDir.resolve("user_6");
        Files.createDirectories(userDir);
        Path file = userDir.resolve("test.jpg");
        Files.writeString(file, "jpeg-content", StandardCharsets.UTF_8);

        ImageServingController controller = new ImageServingController(
                new ImageStoragePathResolver(imagesDir.toString()));
        ResponseEntity<Resource> response = controller.serveImage("user_6/test.jpg");

        assertEquals(200, response.getStatusCode().value());
        assertNotNull(response.getBody());
        assertEquals("jpeg-content", response.getBody().getContentAsString(StandardCharsets.UTF_8));
    }

    @Test
    @DisplayName("路径穿越被阻止（返回 404）")
    void shouldBlockPathTraversal() {
        ImageServingController controller = new ImageServingController(
                new ImageStoragePathResolver(imagesDir.toString()));
        ResponseEntity<Resource> traversal = controller.serveImage("../secret.txt");
        assertEquals(404, traversal.getStatusCode().value());
        assertNull(traversal.getBody());
    }

    @Test
    @DisplayName("不存在的文件返回 404")
    void shouldReturn404ForMissingFile() {
        ImageServingController controller = new ImageServingController(
                new ImageStoragePathResolver(imagesDir.toString()));
        assertEquals(404, controller.serveImage("user_6/not-exists.jpg").getStatusCode().value());
    }
}
