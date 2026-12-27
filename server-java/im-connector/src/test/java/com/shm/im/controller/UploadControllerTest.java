package com.shm.im.controller;

import com.shm.im.config.ImageStoragePathResolver;
import com.shm.im.service.CosService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

/**
 * UploadController 单元测试（Batch 9 F50）
 *
 * <p>验证 MIME/大小校验、按 userId 隔离存储与相对路径返回（配合 F43）。
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("UploadController — 开发环境图片上传")
class UploadControllerTest {

    @TempDir
    Path imagesDir;
    @Mock
    private CosService cosService;

    private UploadController controller() {
        return new UploadController(cosService, new ImageStoragePathResolver(imagesDir.toString()));
    }

    @Test
    @DisplayName("合法图片上传成功，返回相对路径并落盘在 user_{id} 下")
    void uploadImage_shouldStoreUnderUserDirAndReturnRelativeUrl() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file", "a.jpg", "image/jpeg", "fake-jpeg-bytes".getBytes());

        Map<String, Object> result = controller().uploadImage(6L, file);

        assertEquals(0, result.get("code"));
        String url = (String) ((Map<?, ?>) result.get("data")).get("url");
        assertTrue(url.startsWith("/images/user_6/"));
        assertTrue(url.endsWith(".jpg"));
        Path saved = imagesDir.resolve("user_6").resolve(url.substring(url.lastIndexOf('/') + 1));
        assertTrue(Files.isRegularFile(saved));
        assertEquals("fake-jpeg-bytes", Files.readString(saved));
    }

    @Test
    @DisplayName("不支持的 MIME 类型返回 5011")
    void uploadImage_shouldRejectInvalidMime() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "a.gif", "image/gif", "gif".getBytes());
        Map<String, Object> result = controller().uploadImage(6L, file);
        assertEquals(5011, result.get("code"));
    }

    @Test
    @DisplayName("超过 5MB 返回 5010")
    void uploadImage_shouldRejectOversizedFile() {
        byte[] big = new byte[5 * 1024 * 1024 + 1];
        MockMultipartFile file = new MockMultipartFile("file", "a.png", "image/png", big);
        Map<String, Object> result = controller().uploadImage(6L, file);
        assertEquals(5010, result.get("code"));
    }

    @Test
    @DisplayName("空文件返回 5012")
    void uploadImage_shouldRejectEmptyFile() {
        MockMultipartFile file = new MockMultipartFile("file", "a.png", "image/png", new byte[0]);
        Map<String, Object> result = controller().uploadImage(6L, file);
        assertEquals(5012, result.get("code"));
    }

    @Test
    @DisplayName("COS 凭证端点透传 CosService 响应")
    void getCredential_shouldDelegateToCosService() {
        when(cosService.generateCredential(6L)).thenReturn(Map.of("mock", true));
        Map<String, Object> result = controller().getCredential(6L);
        assertEquals(0, result.get("code"));
        assertEquals(Map.of("mock", true), result.get("data"));
    }
}
