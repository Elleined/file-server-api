package com.elleined.file_server_api.file.flattener;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class FileFlattenerImplTest {

    private FileFlattenerImpl fileFlattener;

    @TempDir
    private Path tempDir;

    @BeforeEach
    void setUp() {
        fileFlattener = new FileFlattenerImpl();
    }

    private static byte[] createImageBytes(String format, int width, int height) throws IOException {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setColor(Color.BLUE);
            graphics.fillRect(0, 0, width, height);
        } finally {
            graphics.dispose();
        }
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(image, format, baos);
        return baos.toByteArray();
    }

    @ParameterizedTest(name = "flattenImage writes valid {0} image to target path")
    @ValueSource(strings = {"png", "jpg"})
    @DisplayName("flattenImage: re-encodes valid image bytes to target path preserving dimensions")
    void flattenImage_ValidImage_WritesReadableImage(String extension) throws IOException {
        // Arrange
        byte[] sourceBytes = createImageBytes(extension, 16, 12);
        MockMultipartFile multipartFile = new MockMultipartFile(
                "file",
                "sample." + extension,
                "image/" + ("jpg".equals(extension) ? "jpeg" : extension),
                sourceBytes
        );
        Path targetPath = tempDir.resolve("flattened." + extension);

        // Act
        fileFlattener.flattenImage(targetPath, multipartFile, extension);

        // Assert
        assertThat(targetPath).exists();
        assertThat(Files.size(targetPath)).isPositive();
        BufferedImage outputImage = ImageIO.read(targetPath.toFile());
        assertThat(outputImage).isNotNull();
        assertThat(outputImage.getWidth()).isEqualTo(16);
        assertThat(outputImage.getHeight()).isEqualTo(12);
    }

    @Test
    @DisplayName("flattenImage: throws IllegalArgumentException when input bytes are not a valid image")
    void flattenImage_InvalidImageBytes_ThrowsIllegalArgumentException() {
        // Arrange
        MockMultipartFile invalidFile = new MockMultipartFile(
                "file",
                "corrupt.png",
                "image/png",
                "not-an-image".getBytes(StandardCharsets.UTF_8)
        );
        Path targetPath = tempDir.resolve("corrupt.png");

        // Act & Assert
        assertThrows(IllegalArgumentException.class, () -> fileFlattener.flattenImage(targetPath, invalidFile, "png"));
    }

    @Test
    @DisplayName("flattenImage: throws IllegalArgumentException when uploaded file is empty")
    void flattenImage_EmptyBytes_ThrowsIllegalArgumentException() {
        // Arrange
        MockMultipartFile emptyFile = new MockMultipartFile("file", "empty.png", "image/png", new byte[0]);
        Path targetPath = tempDir.resolve("empty.png");

        // Act & Assert
        assertThrows(IllegalArgumentException.class, () -> fileFlattener.flattenImage(targetPath, emptyFile, "png"));
    }

    @Test
    @DisplayName("flattenImage: propagates IOException when MultipartFile input stream fails")
    void flattenImage_InputStreamFailure_PropagatesIOException() throws IOException {
        // Arrange
        MultipartFile file = mock(MultipartFile.class);
        when(file.getInputStream()).thenThrow(new IOException("read failed"));
        Path targetPath = tempDir.resolve("failed.png");

        // Act & Assert
        assertThrowsExactly(IOException.class, () -> fileFlattener.flattenImage(targetPath, file, "png"));
    }

    @Test
    @DisplayName("flattenImage: throws IOException when target parent directory does not exist")
    void flattenImage_MissingParentDirectory_ThrowsIOException() throws IOException {
        // Arrange
        byte[] sourceBytes = createImageBytes("png", 8, 8);
        MockMultipartFile multipartFile = new MockMultipartFile("file", "sample.png", "image/png", sourceBytes);
        Path targetPath = tempDir.resolve("nonexistent-dir").resolve("output.png");

        // Act & Assert
        assertThrows(IOException.class, () -> fileFlattener.flattenImage(targetPath, multipartFile, "png"));
    }
}
