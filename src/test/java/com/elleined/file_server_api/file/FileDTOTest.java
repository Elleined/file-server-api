package com.elleined.file_server_api.file;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class FileDTOTest {

    @Test
    @DisplayName("Convenience constructor sets uploadedAt, stringifies mediaType, and builds fileName")
    void fileDTO_ConvenienceConstructor_HappyPath() {
        // Arrange
        UUID folder = UUID.randomUUID();
        UUID file = UUID.randomUUID();
        String extension = "png";
        MediaType mediaType = MediaType.IMAGE_PNG;
        String checksum = "testChecksum";
        Instant before = Instant.now();

        // Act
        FileDTO fileDTO = new FileDTO(folder, file, extension, mediaType, checksum);

        // Assert
        Instant after = Instant.now();
        assertThat(fileDTO.uploadedAt()).isBetween(before, after);
        assertThat(fileDTO.folder()).isEqualTo(folder);
        assertThat(fileDTO.fileId()).isEqualTo(file);
        assertThat(fileDTO.extension()).isEqualTo(extension);
        assertThat(fileDTO.mediaType()).isEqualTo(MediaType.IMAGE_PNG_VALUE);
        assertThat(fileDTO.checksum()).isEqualTo(checksum);
        assertThat(fileDTO.getFileName()).isEqualTo(file + "." + extension);
    }

    @Test
    @DisplayName("Canonical constructor preserves explicit uploadedAt Instant")
    void fileDTO_CanonicalConstructor_PreservesUploadedAt() {
        // Arrange
        Instant uploadedAt = Instant.parse("2026-06-15T12:00:00Z");
        UUID folder = UUID.randomUUID();
        UUID file = UUID.randomUUID();

        // Act
        FileDTO fileDTO = new FileDTO(uploadedAt, folder, file, "pdf", MediaType.APPLICATION_PDF_VALUE, "abc123");

        // Assert
        assertThat(fileDTO.uploadedAt()).isEqualTo(uploadedAt);
        assertThat(fileDTO.getFileName()).isEqualTo(file + ".pdf");
    }
}
