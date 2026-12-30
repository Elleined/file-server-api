package com.elleined.file_server_api.file.util;

import org.apache.tika.mime.MimeTypeException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;

class FileUtilTest {

    private final FileUtil fileUtil = new FileUtil();

    @TempDir
    private Path tempDir;

    @ParameterizedTest(name = "getFileExtension({0}) returns \"{1}\" without leading dot")
    @CsvSource({
            "image/png, png",
            "image/jpeg, jpg",
            "application/pdf, pdf"
    })
    @DisplayName("getFileExtension: returns extension without leading dot for supported media types")
    void getFileExtension_HappyPath(String mimeType, String expectedExtension) {
        // Act
        String actual = assertDoesNotThrow(() -> fileUtil.getFileExtension(MediaType.parseMediaType(mimeType)));

        // Assert
        assertThat(actual).isEqualTo(expectedExtension);
    }

    @Test
    @DisplayName("getFileExtension: throws MimeTypeException for unknown media type with empty extension")
    void getFileExtension_UnknownMediaType_ThrowsMimeTypeException() {
        // Arrange
        MediaType invalidMediaType = MediaType.parseMediaType("invalid/nonexistent-type");

        // Act & Assert
        assertThrowsExactly(MimeTypeException.class, () -> fileUtil.getFileExtension(invalidMediaType));
    }

    @Test
    @DisplayName("checksum: returns Base64 URL SHA-256 hash for empty file")
    void checksum_EmptyFile_ReturnsKnownHash() throws IOException {
        // Arrange
        Path filePath = Files.createFile(tempDir.resolve(UUID.randomUUID().toString()));

        // Act
        String actual = assertDoesNotThrow(() -> fileUtil.checksum(filePath));

        // Assert
        assertThat(actual).isEqualTo("47DEQpj8HBSa-_TImW-5JCeuQeRkm5NMpJWZG3hSuFU");
    }

    @Test
    @DisplayName("checksum: returns Base64 URL SHA-256 hash matching MessageDigest for multi-buffer file")
    void checksum_LargeFile_MatchesSha256() throws Exception {
        // Arrange
        byte[] content = "0123456789abcdef".repeat(1024).getBytes(StandardCharsets.UTF_8); // 16 KB > 8 KB buffer
        Path filePath = tempDir.resolve(UUID.randomUUID().toString());
        Files.write(filePath, content);
        String expected = Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(MessageDigest.getInstance("SHA-256").digest(content));

        // Act
        String actual = assertDoesNotThrow(() -> fileUtil.checksum(filePath));

        // Assert
        assertThat(actual).isEqualTo(expected);
    }

    @Test
    @DisplayName("checksum: throws NoSuchFileException when file does not exist")
    void checksum_MissingFile_ThrowsNoSuchFileException() {
        // Arrange
        Path missingFile = tempDir.resolve(UUID.randomUUID().toString());

        // Act & Assert
        assertThrowsExactly(NoSuchFileException.class, () -> fileUtil.checksum(missingFile));
    }

    @Test
    @DisplayName("stream: writes exact file bytes across multiple 8KB buffer reads")
    void stream_HappyPath() throws IOException {
        // Arrange
        byte[] content = "stream-chunk-data-".repeat(1000).getBytes(StandardCharsets.UTF_8); // 18 KB > 8 KB buffer
        Path filePath = tempDir.resolve(UUID.randomUUID().toString());
        Files.write(filePath, content);

        StreamingResponseBody body = fileUtil.stream(filePath);
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();

        // Act
        body.writeTo(outputStream);

        // Assert
        assertThat(outputStream.toByteArray()).isEqualTo(content);
    }

    @Test
    @DisplayName("stream: throws NoSuchFileException when streaming missing file")
    void stream_MissingFile_ThrowsNoSuchFileException() {
        // Arrange
        Path missingFile = tempDir.resolve(UUID.randomUUID().toString());
        StreamingResponseBody body = fileUtil.stream(missingFile);
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();

        // Act & Assert
        assertThrowsExactly(NoSuchFileException.class, () -> body.writeTo(outputStream));
    }
}
