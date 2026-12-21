package com.elleined.file_server_api.file;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.MediaType;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class FileEntityTest {

    @Test
    @DisplayName("Canonical constructor stores all metadata fields")
    void fileEntity_HappyPath() {
        // Arrange
        Path filePath = Paths.get("/path/to/file");
        UUID fileId = UUID.randomUUID();
        String extension = "png";
        String mediaType = MediaType.IMAGE_PNG_VALUE;

        // Act
        FileEntity fileEntity = new FileEntity(filePath, fileId, extension, mediaType);

        // Assert
        assertThat(fileEntity.filePath()).isEqualTo(filePath);
        assertThat(fileEntity.fileId()).isEqualTo(fileId);
        assertThat(fileEntity.extension()).isEqualTo(extension);
        assertThat(fileEntity.mediaType()).isEqualTo(mediaType);
    }

    @ParameterizedTest(name = "getContentDisposition returns {2} for {0}")
    @CsvSource({
            "image/png, png, inline",
            "image/jpeg, jpg, inline",
            "application/pdf, pdf, attachment"
    })
    @DisplayName("getContentDisposition includes disposition and quoted filename")
    void getContentDisposition_ReturnsExpectedHeader(String mimeType, String extension, String expectedDisposition) {
        // Arrange
        Path filePath = Paths.get("/path/to/file");
        UUID fileId = UUID.randomUUID();
        FileEntity fileEntity = new FileEntity(filePath, fileId, extension, MediaType.parseMediaType(mimeType));

        // Act & Assert
        assertThat(fileEntity.getContentDisposition())
                .isEqualTo(expectedDisposition + "; filename=\"" + fileId + "." + extension + "\"");
    }

    @Test
    @DisplayName("getFileName concatenates fileId and extension with a dot")
    void getFileName_HappyPath() {
        // Arrange
        Path filePath = Paths.get("/path/to/file");
        UUID fileId = UUID.randomUUID();
        String extension = "extension";
        FileEntity fileEntity = new FileEntity(filePath, fileId, extension, MediaType.IMAGE_PNG);

        // Act & Assert
        assertThat(fileEntity.getFileName()).isEqualTo(fileId + "." + extension);
    }
}
