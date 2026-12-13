package com.kettik.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Хранит фотографии туров в папке на диске (по умолчанию ./uploads).
 *
 * Безопасность:
 *  - тип файла определяем по его первым байтам, а не по расширению или заголовку от браузера —
 *    так под видом картинки не загрузить, например, HTML-страницу со скриптом;
 *  - имя файла придумываем сами (UUID), имя от пользователя не используем — нельзя подложить «../../»;
 *  - удалять можно только файлы с именем нашего формата.
 */
@Component
public class PhotoStorage {

    static final long MAX_SIZE = 5 * 1024 * 1024;
    private static final Pattern OUR_NAME = Pattern.compile("[a-f0-9\\-]{36}\\.(jpg|png|webp)");

    private final Path dir;

    public PhotoStorage(@Value("${kettik.uploads.dir:uploads}") String dir) {
        this.dir = Path.of(dir).toAbsolutePath().normalize();
        try {
            Files.createDirectories(this.dir);
        } catch (IOException e) {
            throw new UncheckedIOException("Не удалось создать папку для фото: " + this.dir, e);
        }
    }

    public Path directory() {
        return dir;
    }

    /** Сохранить фото, вернуть имя файла. */
    public String save(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Пустой файл");
        }
        if (file.getSize() > MAX_SIZE) {
            throw new IllegalArgumentException("Фото больше 5 МБ: " + file.getOriginalFilename());
        }
        try {
            byte[] head = new byte[12];
            int read;
            try (InputStream in = file.getInputStream()) {
                read = in.readNBytes(head, 0, head.length);
            }
            String extension = detectExtension(head, read);
            if (extension == null) {
                throw new IllegalArgumentException("Можно загружать только JPG, PNG или WebP: " + file.getOriginalFilename());
            }
            String name = UUID.randomUUID() + "." + extension;
            try (InputStream in = file.getInputStream()) {
                Files.copy(in, dir.resolve(name));
            }
            return name;
        } catch (IOException e) {
            throw new UncheckedIOException("Не удалось сохранить фото", e);
        }
    }

    public void delete(String name) {
        if (!OUR_NAME.matcher(name).matches()) {
            return; // чужие имена не трогаем
        }
        try {
            Files.deleteIfExists(dir.resolve(name));
        } catch (IOException e) {
            // файл не удалился — не страшно: в базе ссылки на него уже нет
        }
    }

    /** JPEG: FF D8 FF. PNG: 89 50 4E 47. WebP: "RIFF" .... "WEBP". */
    static String detectExtension(byte[] b, int length) {
        if (length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
            return "jpg";
        }
        if (length >= 4 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') {
            return "png";
        }
        if (length >= 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') {
            return "webp";
        }
        return null;
    }
}
