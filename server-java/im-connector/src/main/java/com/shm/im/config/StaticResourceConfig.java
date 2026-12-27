package com.shm.im.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 静态资源服务配置 — 历史占位（Batch 7 F35）
 *
 * <p>图片静态文件服务已完全迁移至 {@link com.shm.im.controller.ImageServingController}，
 * 图片目录解析统一由 {@link ImageStoragePathResolver} 提供。
 * 本类不再注册 {@code ResourceHandlerRegistry}，仅保留以说明历史迁移原因。
 *
 * <p>原先使用 {@code ResourceHandlerRegistry + ResourceHttpRequestHandler} 的方案在
 * Windows 中文路径上不稳定：{@code Path.toUri()} 产生百分号编码 URI，
 * {@code UrlResource.createRelative()} 对编码路径的解析可能失败。
 */
@Configuration
public class StaticResourceConfig implements WebMvcConfigurer {

    private static final Logger log = LoggerFactory.getLogger(StaticResourceConfig.class);

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // 图片服务由 ImageServingController 接管，不在此注册 resource handler
        log.info("图片静态资源服务已由 ImageServingController 接管 — 不再通过 ResourceHttpRequestHandler 注册");
    }
}
