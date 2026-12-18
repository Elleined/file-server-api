package com.elleined.file_server_api.file.util;

import org.apache.tika.mime.MimeTypeException;
import org.junit.jupiter.api.BeforeEach;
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
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;

class FileUtilImplTest {

    private FileUtilImpl fileUtil;

    @TempDir
    private Path tempDir;

    @BeforeEach
    void setUp() {
        fileUtil = new FileUtilImpl();
    }

    @ParameterizedTest(name = "getFileExtension({0}) returns \"{1}\" without leading dot")
    @CsvSource({
            "image/png,png",
            "image/jpeg,jpg",
            "application/pdf,pdf",
            "text/plain,txt"
    })
    @DisplayName("getFileExtension: resolves known MediaType to extension without leading dot")
    void getFileExtension_KnownMediaTypes_ReturnsExtensionWithoutDot(String mediaTypeValue, String expectedExtension)
            throws MimeTypeException {
        // Arrange
        MediaType mediaType = MediaType.parseMediaType(mediaTypeValue);

        // Act
        String actualExtension = fileUtil.getFileExtension(mediaType);

        // Assert
        assertThat(actualExtension).isEqualTo(expectedExtension);
    }

    @Test
    @DisplayName("getFileExtension: throws NullPointerException when MediaType is null")
    void getFileExtension_NullMediaType_ThrowsNullPointerException() {
        // Act & Assert
        assertThrows(NullPointerException.class, () -> fileUtil.getFileExtension(null));
    }

    @Test
    @DisplayName("checksum: returns SHA-256 URL-safe Base64 without padding for empty file")
    void checksum_EmptyFile_ReturnsKnownSha256() throws IOException, NoSuchAlgorithmException {
        // Arrange
        Path emptyFile = Files.createFile(tempDir.resolve(UUID.randomUUID().toString()));

        // Act
        String actual = fileUtil.checksum(emptyFile);

        // Assert
        assertThat(actual).isEqualTo("47DEQpj8HBSa-_TImW-5JCeuQeRkm5NMpJWZG3hSuFU");
    }

    @Test
    @DisplayName("checksum: hashes multi-chunk file larger than 8KB buffer accurately")
    void checksum_LargeFileAcrossMultipleBufferReads_ReturnsExpectedSha256()
            throws IOException, NoSuchAlgorithmException {
        // Arrange
        byte[] content = new byte[20_000];
        for (int i = 0; i < content.length; i++) {
            content[i] = (byte) (i % 251);
        }
        Path file = Files.write(tempDir.resolve("large.bin"), content);
        byte[] expectedDigest = MessageDigest.getInstance("SHA-256").digest(content);
        String expected = Base64.getUrlEncoder().withoutPadding().encodeToString(expectedDigest);

        // Act
        String actual = fileUtil.checksum(file);

        // Assert
        assertThat(actual).isEqualTo(expected);
    }

    @Test
    @DisplayName("checksum: throws NoSuchFileException when file does not exist")
    void checksum_MissingFile_ThrowsNoSuchFileException() {
        // Arrange
        Path missingFile = tempDir.resolve("missing.bin");

        // Act & Assert
        assertThrowsExactly(NoSuchFileException.class, () -> fileUtil.checksum(missingFile));
    }

    @Test
    @DisplayName("stream: writes full file contents exceeding 8KB buffer to OutputStream")
    void stream_LargeFile_WritesExactBytes() throws IOException {
        // Arrange
        byte[] expectedBytes = new byte[18_500];
        for (int i = 0; i < expectedBytes.length; i++) {
            expectedBytes[i] = (byte) (i % 127);
        }
        Path file = Files.write(tempDir.resolve("stream-test.bin"), expectedBytes);
        StreamingResponseBody body = fileUtil.stream(file);
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();

        // Act
        body.writeTo(outputStream);

        // Assert
        assertThat(outputStream.toByteArray()).isEqualTo(expectedBytes);
    }

    @Test
    @DisplayName("stream: writes zero bytes for an empty file")
    void stream_EmptyFile_WritesZeroBytes() throws IOException {
        // Arrange
        Path emptyFile = Files.createFile(tempDir.resolve("empty.txt"));
        StreamingResponseBody body = fileUtil.stream(emptyFile);
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();

        // Act
        body.writeTo(outputStream);

        // Assert
        assertThat(outputStream.toByteArray()).isEmpty();
    }

    @Test
    @DisplayName("stream: throws NoSuchFileException when file does not exist")
    void stream_MissingFile_ThrowsNoSuchFileException() {
        // Arrange
        Path missingFile = tempDir.resolve("does-not-exist.txt");
        StreamingResponseBody body = fileUtil.stream(missingFile);
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();

        // Act & Assert
        assertThrowsExactly(NoSuchFileException.class, () -> body.writeTo(outputStream));
    }

    @ParameterizedTest(name = "getFileName formats UUID with extension \"{0}\"")
    @CsvSource({
            "png",
            "jpg",
            "pdf"
    })
    @DisplayName("getFileName: combines UUID and extension with dot separator")
    void getFileName_HappyPath(String extension) {
        // Arrange
        UUID fileId = UUID.randomUUID();

        // Act
        String actual = fileUtil.getFileName(fileId, extension);

        // Assert
        assertThat(actual).isEqualTo(fileId + "." + extension);
    }

    @Test
    @DisplayName("resolve: resolves and normalizes target file path beneath base directory")
    void resolve_HappyPathAndNormalization() {
        // Arrange
        String fileName = "./nested/../file.png";

        // Act
        Path resolved = fileUtil.resolve(tempDir, fileName);

        // Assert
        assertThat(resolved).isEqualTo(tempDir.resolve("file.png").normalize());
        assertThat(resolved.getParent()).hasParentRaw(tempDir);
    }

    @Test
    @DisplayName("checksum: produces deterministic Base64 URL-safe hash for UTF-8 text")
    void checksum_TextFile_IsDeterministic() throws IOException, NoSuchAlgorithmException {
        // Arrange
        byte[] bytes = "hello file-server-api".getBytes(StandardCharsets.UTF_8);
        Path file = Files.write(tempDir.resolve("hello.txt"), bytes);

        // Act
        String first = fileUtil.checksum(file);
        String second = fileUtil.checksum(file);

        // Assert
        assertThat(first).isNotBlank().isEqualTo(second);
    }
}
