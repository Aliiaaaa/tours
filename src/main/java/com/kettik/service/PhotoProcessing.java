package com.kettik.service;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;

/**
 * Подготовка фото для сайта:
 *  - большие фото с телефона (4000–8000 px) уменьшаем до 2000 px по длинной стороне – чётко и быстро грузится;
 *  - поворачиваем по метке EXIF: телефон часто сохраняет фото «лёжа» и пишет в файл, как его повернуть.
 *    Если просто пересохранить без поворота, фото на сайте окажется боком.
 */
final class PhotoProcessing {

    /** Длинная сторона фото на сайте. Шире 2000 px экран почти не показывает. */
    static final int MAX_SIDE = 2000;
    static final float JPEG_QUALITY = 0.85f;

    private PhotoProcessing() {
    }

    /** Ориентация из EXIF у JPG (1 – как есть, 6 – повернуть на 90° по часовой и т. д.). Нет метки – 1. */
    static int exifOrientation(byte[] jpg) {
        if (jpg.length < 4 || (jpg[0] & 0xFF) != 0xFF || (jpg[1] & 0xFF) != 0xD8) return 1;
        int pos = 2;
        while (pos + 4 <= jpg.length && (jpg[pos] & 0xFF) == 0xFF) {
            int marker = jpg[pos + 1] & 0xFF;
            if (marker == 0xDA || marker == 0xD9) break; // дальше сама картинка – меток уже не будет
            int length = ((jpg[pos + 2] & 0xFF) << 8) | (jpg[pos + 3] & 0xFF);
            int start = pos + 4;
            if (marker == 0xE1 && length >= 8 && start + 6 <= jpg.length
                    && jpg[start] == 'E' && jpg[start + 1] == 'x' && jpg[start + 2] == 'i' && jpg[start + 3] == 'f') {
                return orientationFromTiff(jpg, start + 6, Math.min(jpg.length, pos + 2 + length));
            }
            pos += 2 + length;
        }
        return 1;
    }

    private static int orientationFromTiff(byte[] b, int tiff, int end) {
        if (tiff + 8 > end) return 1;
        boolean little = b[tiff] == 'I' && b[tiff + 1] == 'I';
        int ifd = tiff + (int) readInt(b, tiff + 4, little);
        if (ifd + 2 > end || ifd < tiff) return 1;
        int entries = readShort(b, ifd, little);
        for (int i = 0; i < entries; i++) {
            int entry = ifd + 2 + i * 12;
            if (entry + 12 > end) break;
            if (readShort(b, entry, little) == 0x0112) {
                int value = readShort(b, entry + 8, little);
                return value >= 1 && value <= 8 ? value : 1;
            }
        }
        return 1;
    }

    private static int readShort(byte[] b, int i, boolean little) {
        return little ? (b[i] & 0xFF) | ((b[i + 1] & 0xFF) << 8) : ((b[i] & 0xFF) << 8) | (b[i + 1] & 0xFF);
    }

    private static long readInt(byte[] b, int i, boolean little) {
        return little
                ? (b[i] & 0xFFL) | ((b[i + 1] & 0xFFL) << 8) | ((b[i + 2] & 0xFFL) << 16) | ((b[i + 3] & 0xFFL) << 24)
                : ((b[i] & 0xFFL) << 24) | ((b[i + 1] & 0xFFL) << 16) | ((b[i + 2] & 0xFFL) << 8) | (b[i + 3] & 0xFFL);
    }

    /** Повернуть или отразить картинку по метке EXIF. */
    static BufferedImage applyOrientation(BufferedImage src, int orientation) {
        if (orientation <= 1 || orientation > 8) return src;
        int w = src.getWidth();
        int h = src.getHeight();
        boolean swap = orientation >= 5; // 5–8: ширина и высота меняются местами
        AffineTransform t = new AffineTransform();
        switch (orientation) {
            case 2 -> { t.translate(w, 0); t.scale(-1, 1); }
            case 3 -> { t.translate(w, h); t.rotate(Math.PI); }
            case 4 -> { t.translate(0, h); t.scale(1, -1); }
            case 5 -> { t.rotate(-Math.PI / 2); t.scale(-1, 1); }
            case 6 -> { t.translate(h, 0); t.rotate(Math.PI / 2); }
            case 7 -> { t.scale(-1, 1); t.translate(-h, 0); t.translate(0, w); t.rotate(3 * Math.PI / 2); }
            case 8 -> { t.translate(0, w); t.rotate(3 * Math.PI / 2); }
            default -> { return src; }
        }
        BufferedImage out = new BufferedImage(swap ? h : w, swap ? w : h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, out.getWidth(), out.getHeight());
        g.drawImage(src, t, null);
        g.dispose();
        return out;
    }

    /**
     * Уменьшить так, чтобы длинная сторона была не больше maxSide. Уменьшаем в несколько шагов «пополам» –
     * так фото остаётся чётким, без «лесенок».
     */
    static BufferedImage fitWithin(BufferedImage src, int maxSide) {
        BufferedImage current = toRgb(src);
        int longSide = Math.max(current.getWidth(), current.getHeight());
        if (longSide <= maxSide) return current;
        double scale = (double) maxSide / longSide;
        int targetW = Math.max(1, (int) Math.round(current.getWidth() * scale));
        int targetH = Math.max(1, (int) Math.round(current.getHeight() * scale));
        int w = current.getWidth();
        int h = current.getHeight();
        while (w / 2 >= targetW && h / 2 >= targetH) {
            w /= 2;
            h /= 2;
            current = resize(current, w, h);
        }
        return resize(current, targetW, targetH);
    }

    /** Прозрачный PNG и прочие форматы → обычная цветная картинка на белом фоне (JPG прозрачность не умеет). */
    static BufferedImage toRgb(BufferedImage src) {
        if (src.getType() == BufferedImage.TYPE_INT_RGB) return src;
        BufferedImage out = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, out.getWidth(), out.getHeight());
        g.drawImage(src, 0, 0, null);
        g.dispose();
        return out;
    }

    private static BufferedImage resize(BufferedImage src, int w, int h) {
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.drawImage(src, 0, 0, w, h, null);
        g.dispose();
        return out;
    }

    /** Сохранить JPG с хорошим качеством (85%). */
    static void writeJpeg(BufferedImage image, Path target) throws IOException {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpg").next();
        ImageWriteParam param = writer.getDefaultWriteParam();
        param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
        param.setCompressionQuality(JPEG_QUALITY);
        try (ImageOutputStream out = ImageIO.createImageOutputStream(target.toFile())) {
            writer.setOutput(out);
            writer.write(null, new IIOImage(image, null, null), param);
        } finally {
            writer.dispose();
        }
    }
}
