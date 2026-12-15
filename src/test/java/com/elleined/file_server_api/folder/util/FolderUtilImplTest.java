package com.elleined.file_server_api.folder.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;

class FolderUtilImplTest {

    @TempDir
    private Path tempDir;

    @ParameterizedTest(name = "getUploadPath strips surrounding whitespace (prefix=\"{0}\")")
    @ValueSource(strings = {"", "  ", "\t", " \n "})
    @DisplayName("getUploadPath: resolves existing directory and strips surrounding whitespace")
    void getUploadPath_HappyPathAndWhitespaceStripping(String padding) throws IOException {
        // Arrange
        String configuredPath = padding + tempDir + padding;
        FolderUtilImpl folderUtil = new FolderUtilImpl(configuredPath);

        // Act
        Path actual = folderUtil.getUploadPath();

        // Assert
        assertThat(actual).isEqualTo(tempDir.toRealPath(LinkOption.NOFOLLOW_LINKS));
    }

    @ParameterizedTest(name = "getUploadPath rejects non-existent path: {0}")
    @ValueSource(strings = {"/not/existing/path", "nonexistent-relative-folder-xyz"})
    @DisplayName("getUploadPath: throws NoSuchFileException when configured directory does not exist")
    void getUploadPath_MissingDirectory_ThrowsNoSuchFileException(String missingPath) {
        // Arrange
        FolderUtilImpl folderUtil = new FolderUtilImpl(missingPath);

        // Act & Assert
        assertThrowsExactly(NoSuchFileException.class, folderUtil::getUploadPath);
    }

    @Test
    @DisplayName("getUploadPath: throws NullPointerException when configured uploadPath is null")
    void getUploadPath_NullUploadPath_ThrowsNullPointerException() {
        // Arrange
        FolderUtilImpl folderUtil = new FolderUtilImpl(null);

        // Act & Assert
        assertThrows(NullPointerException.class, folderUtil::getUploadPath);
    }
}
