package com.kettik.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Path;

/**
 * Отдаём загруженные фото по адресу /uploads/имя-файла.
 * Папку берём прямо из настройки (а не из PhotoStorage), чтобы этот класс
 * не тянул сервисы в лёгкие тесты контроллеров (@WebMvcTest).
 */
@Configuration
public class UploadsConfig implements WebMvcConfigurer {

    private final Path directory;

    public UploadsConfig(@Value("${kettik.uploads.dir:uploads}") String dir) {
        this.directory = Path.of(dir).toAbsolutePath().normalize();
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        String location = directory.toUri().toString();
        if (!location.endsWith("/")) location += "/";
        registry.addResourceHandler("/uploads/**")
                .addResourceLocations(location)
                .setCachePeriod(60 * 60 * 24 * 30); // имена файлов уникальные — браузер может кэшировать надолго
    }
}
