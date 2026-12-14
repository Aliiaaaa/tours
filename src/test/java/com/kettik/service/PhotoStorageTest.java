package com.kettik.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PhotoStorageTest {

    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 16, 'J', 'F', 'I', 'F', 0, 1};
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10, 0, 0, 0, 13};

    @TempDir
    Path dir;

    @Test
    void savesJpeg_withOwnRandomName() throws Exception {
        PhotoStorage storage = new PhotoStorage(dir.toString());

        String name = storage.save(new MockMultipartFile("files", "../../evil.jpg", "image/jpeg", JPEG));

        assertThat(name).matches("[a-f0-9\\-]{36}\\.jpg");
        assertThat(Files.exists(dir.resolve(name))).isTrue();
    }

    @Test
    void detectsPngByContent_evenWithWrongExtension() {
        PhotoStorage storage = new PhotoStorage(dir.toString());

        String name = storage.save(new MockMultipartFile("files", "photo.jpg", "image/jpeg", PNG));

        assertThat(name).endsWith(".png");
    }

    @Test
    void rejectsHtmlPretendingToBeImage() {
        PhotoStorage storage = new PhotoStorage(dir.toString());
        MockMultipartFile fake = new MockMultipartFile("files", "photo.jpg", "image/jpeg",
                "<html><script>alert(1)</script></html>".getBytes());

        assertThatThrownBy(() -> storage.save(fake))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("JPG, PNG или WebP");
    }

    @Test
    void rejectsFilesOver5Mb() {
        PhotoStorage storage = new PhotoStorage(dir.toString());
        byte[] big = new byte[(int) PhotoStorage.MAX_SIZE + 1];
        System.arraycopy(JPEG, 0, big, 0, JPEG.length);

        assertThatThrownBy(() -> storage.save(new MockMultipartFile("files", "big.jpg", "image/jpeg", big)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("20 МБ");
    }

    @Test
    void bigPhotoIsResizedTo2000px() throws Exception {
        PhotoStorage storage = new PhotoStorage(dir.toString());
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(4000, 3000, java.awt.image.BufferedImage.TYPE_INT_RGB), "jpg", out);

        String name = storage.save(new MockMultipartFile("file", "IMG_0001.jpg", "image/jpeg", out.toByteArray()));

        java.awt.image.BufferedImage saved = javax.imageio.ImageIO.read(dir.resolve(name).toFile());
        assertThat(saved.getWidth()).isEqualTo(2000);
        assertThat(saved.getHeight()).isEqualTo(1500);
    }

    @Test
    void smallPhotoIsSavedAsIs() throws Exception {
        PhotoStorage storage = new PhotoStorage(dir.toString());
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(800, 600, java.awt.image.BufferedImage.TYPE_INT_RGB), "png", out);

        String name = storage.save(new MockMultipartFile("file", "small.png", "image/png", out.toByteArray()));

        assertThat(name).endsWith(".png");
        assertThat(Files.readAllBytes(dir.resolve(name))).isEqualTo(out.toByteArray());
    }

    @Test
    void phonePhotoIsTurnedByExif() throws Exception {
        PhotoStorage storage = new PhotoStorage(dir.toString());
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(300, 100, java.awt.image.BufferedImage.TYPE_INT_RGB), "jpg", out);
        byte[] jpg = out.toByteArray();
        // Метка EXIF «повернуть на 90° по часовой» (orientation = 6), как у фото с телефона
        byte[] tiff = {'M', 'M', 0, 42, 0, 0, 0, 8, 0, 1, 0x01, 0x12, 0, 3, 0, 0, 0, 1, 0, 6, 0, 0, 0, 0, 0, 0};
        byte[] app1 = new byte[10 + tiff.length];
        app1[0] = (byte) 0xFF;
        app1[1] = (byte) 0xE1;
        app1[2] = (byte) ((8 + tiff.length) >> 8);
        app1[3] = (byte) (8 + tiff.length);
        System.arraycopy(new byte[]{'E', 'x', 'i', 'f', 0, 0}, 0, app1, 4, 6);
        System.arraycopy(tiff, 0, app1, 10, tiff.length);
        byte[] withExif = new byte[jpg.length + app1.length];
        System.arraycopy(jpg, 0, withExif, 0, 2);
        System.arraycopy(app1, 0, withExif, 2, app1.length);
        System.arraycopy(jpg, 2, withExif, 2 + app1.length, jpg.length - 2);

        String name = storage.save(new MockMultipartFile("file", "phone.jpg", "image/jpeg", withExif));

        java.awt.image.BufferedImage saved = javax.imageio.ImageIO.read(dir.resolve(name).toFile());
        assertThat(saved.getWidth()).isEqualTo(100);
        assertThat(saved.getHeight()).isEqualTo(300);
    }

    @Test
    void savesPdf() {
        PhotoStorage storage = new PhotoStorage(dir.toString());

        String name = storage.savePdf(new MockMultipartFile("file", "Ташкент.pdf", "application/pdf",
                "%PDF-1.7\n%...".getBytes()));

        assertThat(name).matches("[a-f0-9\\-]{36}\\.pdf");
        assertThat(Files.exists(dir.resolve(name))).isTrue();
    }

    @Test
    void rendersPdfPagesToJpg_andDeletesThem() throws Exception {
        PhotoStorage storage = new PhotoStorage(dir.toString());
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        try (org.apache.pdfbox.pdmodel.PDDocument doc = new org.apache.pdfbox.pdmodel.PDDocument()) {
            doc.addPage(new org.apache.pdfbox.pdmodel.PDPage());
            doc.addPage(new org.apache.pdfbox.pdmodel.PDPage());
            doc.save(out);
        }
        String name = storage.savePdf(new MockMultipartFile("file", "program.pdf", "application/pdf", out.toByteArray()));
        String stem = name.substring(0, name.length() - 4);

        assertThat(storage.renderPdfPages(name)).isEqualTo(2);
        assertThat(Files.exists(dir.resolve(stem + "-1.jpg"))).isTrue();
        assertThat(Files.exists(dir.resolve(stem + "-2.jpg"))).isTrue();

        storage.deletePdf(name, 2);
        assertThat(Files.exists(dir.resolve(name))).isFalse();
        assertThat(Files.exists(dir.resolve(stem + "-1.jpg"))).isFalse();
    }

    @Test
    void brokenPdf_givesZeroPages() {
        PhotoStorage storage = new PhotoStorage(dir.toString());
        String name = storage.savePdf(new MockMultipartFile("file", "broken.pdf", "application/pdf", "%PDF-1.7\nmusor".getBytes()));

        assertThat(storage.renderPdfPages(name)).isZero();
    }

    @Test
    void rejectsNonPdfAsProgram() {
        PhotoStorage storage = new PhotoStorage(dir.toString());

        assertThatThrownBy(() -> storage.savePdf(new MockMultipartFile("file", "program.pdf", "application/pdf", JPEG)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("только PDF");
    }

    @Test
    void deleteIgnoresForeignNames() throws Exception {
        Path outside = Files.writeString(dir.getParent().resolve("keep-me.txt"), "important");
        PhotoStorage storage = new PhotoStorage(dir.toString());

        storage.delete("../keep-me.txt");

        assertThat(Files.exists(outside)).isTrue();
        Files.deleteIfExists(outside);
    }
}
