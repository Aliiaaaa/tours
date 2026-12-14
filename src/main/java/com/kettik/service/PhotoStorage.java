package com.kettik.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Хранит фотографии туров и PDF-программы в папке на диске (по умолчанию ./uploads).
 *
 * Безопасность:
 *  - тип файла определяем по его первым байтам, а не по расширению или заголовку от браузера —
 *    так под видом картинки не загрузить, например, HTML-страницу со скриптом;
 *  - имя файла придумываем сами (UUID), имя от пользователя не используем — нельзя подложить «../../»;
 *  - удалять можно только файлы с именем нашего формата.
 */
@Component
public class PhotoStorage {

    /** Оригиналы с телефона весят 5–15 МБ – принимаем до 20 МБ, а сохраняем уже уменьшенными. */
    static final long MAX_SIZE = 20 * 1024 * 1024;
    /** PDF-программы бывают тяжёлыми (страницы-картинки), поэтому лимит больше, чем у фото. */
    static final long MAX_PDF_SIZE = 30 * 1024 * 1024;
    /** Больше страниц в картинки не превращаем – длинную программу всё равно можно скачать. */
    static final int MAX_PDF_PAGES = 40;
    /** Ширина картинки страницы: чётко на компьютере и не тяжело для телефона. */
    static final int PAGE_WIDTH_PX = 1400;
    // наши имена: uuid.jpg, uuid.pdf и страницы PDF: uuid-3.jpg
    private static final Pattern OUR_NAME = Pattern.compile("[a-f0-9\\-]{36}(-\\d{1,3})?\\.(jpg|png|webp|pdf)");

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

    /**
     * Сохранить фото, вернуть имя файла.
     * Большое фото (например, оригинал с телефона) уменьшаем до 2000 px и поворачиваем по EXIF –
     * поэтому загружать можно оригиналы «как есть», ничего не уменьшая вручную.
     */
    public String save(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Пустой файл");
        }
        if (file.getSize() > MAX_SIZE) {
            throw new IllegalArgumentException("Фото больше 20 МБ: " + file.getOriginalFilename());
        }
        try {
            byte[] data = file.getBytes();
            String extension = detectExtension(data, Math.min(data.length, 12));
            if (extension == null) {
                throw new IllegalArgumentException("Можно загружать только JPG, PNG или WebP: " + file.getOriginalFilename());
            }
            String id = UUID.randomUUID().toString();
            BufferedImage prepared = prepare(data, extension);
            if (prepared != null) {
                String name = id + ".jpg";
                PhotoProcessing.writeJpeg(prepared, dir.resolve(name));
                return name;
            }
            String name = id + "." + extension;
            Files.write(dir.resolve(name), data);
            return name;
        } catch (IOException e) {
            throw new UncheckedIOException("Не удалось сохранить фото", e);
        }
    }

    /**
     * Нужно ли пересохранить фото: да, если оно больше 2000 px или повёрнуто меткой EXIF.
     * Возвращает готовую картинку или null (тогда сохраняем файл как есть – например, WebP или маленькое фото).
     */
    private static BufferedImage prepare(byte[] data, String extension) {
        if ("webp".equals(extension)) return null; // Java не читает WebP – оставляем как есть
        try {
            BufferedImage image = ImageIO.read(new java.io.ByteArrayInputStream(data));
            if (image == null) return null;
            int orientation = "jpg".equals(extension) ? PhotoProcessing.exifOrientation(data) : 1;
            boolean tooBig = Math.max(image.getWidth(), image.getHeight()) > PhotoProcessing.MAX_SIDE;
            if (!tooBig && orientation == 1) return null;
            return PhotoProcessing.fitWithin(PhotoProcessing.applyOrientation(image, orientation), PhotoProcessing.MAX_SIDE);
        } catch (IOException | RuntimeException e) {
            return null; // необычный JPG (например, CMYK) – просто сохраняем оригинал
        }
    }

    /** Сохранить PDF с программой тура, вернуть имя файла. Проверяем, что это правда PDF (начинается с «%PDF-»). */
    public String savePdf(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Пустой файл");
        }
        if (file.getSize() > MAX_PDF_SIZE) {
            throw new IllegalArgumentException("PDF больше 30 МБ – сожмите его (например, на ilovepdf.com) и загрузите снова");
        }
        try {
            byte[] head = new byte[5];
            int read;
            try (InputStream in = file.getInputStream()) {
                read = in.readNBytes(head, 0, head.length);
            }
            if (!isPdf(head, read)) {
                throw new IllegalArgumentException("Можно загрузить только PDF: " + file.getOriginalFilename());
            }
            String name = UUID.randomUUID() + ".pdf";
            try (InputStream in = file.getInputStream()) {
                Files.copy(in, dir.resolve(name));
            }
            return name;
        } catch (IOException e) {
            throw new UncheckedIOException("Не удалось сохранить PDF", e);
        }
    }

    /**
     * Превратить страницы PDF в картинки JPG рядом с ним: abc.pdf → abc-1.jpg, abc-2.jpg...
     * Вернуть, сколько страниц получилось. Если PDF не читается – 0 (тогда на сайте останутся кнопки «Открыть» и «Скачать»).
     */
    public int renderPdfPages(String pdfName) {
        if (pdfName == null || !OUR_NAME.matcher(pdfName).matches() || !pdfName.endsWith(".pdf")) {
            return 0;
        }
        String stem = pdfName.substring(0, pdfName.length() - 4);
        try (PDDocument document = Loader.loadPDF(dir.resolve(pdfName).toFile())) {
            PDFRenderer renderer = new PDFRenderer(document);
            int pages = Math.min(document.getNumberOfPages(), MAX_PDF_PAGES);
            for (int i = 0; i < pages; i++) {
                float widthPt = document.getPage(i).getMediaBox().getWidth();
                float scale = widthPt > 0 ? PAGE_WIDTH_PX / widthPt : 2f;
                BufferedImage image = renderer.renderImage(i, scale, ImageType.RGB);
                ImageIO.write(image, "jpg", dir.resolve(pageName(stem, i + 1)).toFile());
            }
            return pages;
        } catch (IOException | RuntimeException e) {
            deletePdfPages(pdfName, MAX_PDF_PAGES); // не оставляем половину страниц
            return 0;
        }
    }

    /** Удалить PDF и картинки его страниц. */
    public void deletePdf(String pdfName, int pages) {
        delete(pdfName);
        deletePdfPages(pdfName, pages);
    }

    private void deletePdfPages(String pdfName, int pages) {
        if (pdfName == null || !pdfName.endsWith(".pdf")) return;
        String stem = pdfName.substring(0, pdfName.length() - 4);
        for (int i = 1; i <= pages; i++) {
            delete(pageName(stem, i));
        }
    }

    /** Имя картинки страницы: abc-1.jpg */
    public static String pageName(String stem, int page) {
        return stem + "-" + page + ".jpg";
    }

    static boolean isPdf(byte[] b, int length) {
        return length >= 5 && b[0] == '%' && b[1] == 'P' && b[2] == 'D' && b[3] == 'F' && b[4] == '-';
    }

    public void delete(String name) {
        if (name == null || !OUR_NAME.matcher(name).matches()) {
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
