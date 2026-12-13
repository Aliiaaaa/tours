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
                .hasMessageContaining("5 МБ");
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
