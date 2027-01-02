package com.elleined.file_server_api.folder;

import com.elleined.file_server_api.exception.ResourceNotFoundException;
import com.elleined.file_server_api.folder.util.FolderUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.nio.file.DirectoryNotEmptyException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FolderServiceImplTest {

    @Mock
    private FolderUtil folderUtil;

    private FolderServiceImpl folderService;

    @TempDir
    private Path tempDir;

    @BeforeEach
    void setUp() {
        folderService = new FolderServiceImpl(folderUtil);
    }

    @Test
    @DisplayName("save: creates a new UUID directory under upload path and returns its UUID")
    void save_HappyPath() throws IOException, ResourceNotFoundException {
        // Arrange
        when(folderUtil.getUploadPath()).thenReturn(tempDir);

        // Act
        UUID folder = folderService.save();
        Path createdPath = folderService.getByName(folder);

        // Assert
        assertThat(folder).isNotNull();
        assertThat(createdPath).exists().isDirectory();
        assertThat(createdPath.getFileName().toString()).isEqualTo(folder.toString());
        verify(folderUtil, times(2)).getUploadPath();
    }

    @Test
    @DisplayName("save: propagates IOException when upload path cannot be resolved")
    void save_UploadPathUnavailable_PropagatesIOException() throws IOException {
        // Arrange
        when(folderUtil.getUploadPath()).thenThrow(new NoSuchFileException("/missing/upload"));

        // Act & Assert
        assertThrowsExactly(NoSuchFileException.class, () -> folderService.save());
    }

    @Test
    @DisplayName("getByName: resolves real path of existing folder without following symlinks")
    void getByName_HappyPath() throws IOException, ResourceNotFoundException {
        // Arrange
        UUID folder = UUID.randomUUID();
        Path expectedPath = Files.createDirectory(tempDir.resolve(folder.toString()));
        when(folderUtil.getUploadPath()).thenReturn(tempDir);

        // Act
        Path actualPath = folderService.getByName(folder);

        // Assert
        assertThat(actualPath)
                .exists()
                .isDirectory()
                .isEqualTo(expectedPath.toRealPath(LinkOption.NOFOLLOW_LINKS));
        verify(folderUtil).getUploadPath();
    }

    @Test
    @DisplayName("getByName: throws ResourceNotFoundException when folder does not exist")
    void getByName_MissingFolder_ThrowsResourceNotFoundException() throws IOException {
        // Arrange
        UUID missingFolder = UUID.randomUUID();
        when(folderUtil.getUploadPath()).thenReturn(tempDir);

        // Act & Assert
        assertThrowsExactly(ResourceNotFoundException.class, () -> folderService.getByName(missingFolder));
        verify(folderUtil).getUploadPath();
    }

    @Test
    @DisplayName("getByName: propagates NoSuchFileException when root upload path does not exist")
    void getByName_MissingUploadPath_PropagatesNoSuchFileException() throws IOException {
        // Arrange
        UUID folder = UUID.randomUUID();
        when(folderUtil.getUploadPath()).thenThrow(new NoSuchFileException("/missing/upload"));

        // Act & Assert
        assertThrowsExactly(NoSuchFileException.class, () -> folderService.getByName(folder));
        verify(folderUtil).getUploadPath();
    }

    @Test
    @DisplayName("getByName: throws NullPointerException when folder UUID is null")
    void getByName_NullFolder_ThrowsNullPointerException() {
        // Act & Assert
        assertThrows(NullPointerException.class, () -> folderService.getByName(null));
    }

    @Test
    @DisplayName("delete: removes existing empty folder from disk")
    void delete_HappyPath() throws IOException, ResourceNotFoundException {
        // Arrange
        UUID folder = UUID.randomUUID();
        Path expectedPath = Files.createDirectory(tempDir.resolve(folder.toString()));
        when(folderUtil.getUploadPath()).thenReturn(tempDir);

        // Act
        folderService.delete(folder);

        // Assert
        assertThat(expectedPath).doesNotExist();
        verify(folderUtil).getUploadPath();
    }

    @Test
    @DisplayName("delete: throws ResourceNotFoundException when folder does not exist")
    void delete_MissingFolder_ThrowsResourceNotFoundException() throws IOException {
        // Arrange
        UUID missingFolder = UUID.randomUUID();
        when(folderUtil.getUploadPath()).thenReturn(tempDir);

        // Act & Assert
        assertThrowsExactly(ResourceNotFoundException.class, () -> folderService.delete(missingFolder));
        verify(folderUtil).getUploadPath();
    }

    @Test
    @DisplayName("delete: throws DirectoryNotEmptyException when folder still contains a file")
    void delete_NonEmptyFolder_ThrowsDirectoryNotEmptyException() throws IOException {
        // Arrange
        UUID folder = UUID.randomUUID();
        Path folderPath = Files.createDirectory(tempDir.resolve(folder.toString()));
        Files.createFile(folderPath.resolve(UUID.randomUUID() + ".png"));
        when(folderUtil.getUploadPath()).thenReturn(tempDir);

        // Act & Assert
        assertThrowsExactly(DirectoryNotEmptyException.class, () -> folderService.delete(folder));
        assertThat(folderPath).exists();
        verify(folderUtil).getUploadPath();
    }

    @Test
    @DisplayName("delete: propagates IOException when upload path cannot be resolved")
    void delete_UploadPathUnavailable_PropagatesIOException() throws IOException {
        // Arrange
        UUID folder = UUID.randomUUID();
        when(folderUtil.getUploadPath()).thenThrow(new IOException("upload path inaccessible"));

        // Act & Assert
        assertThrowsExactly(IOException.class, () -> folderService.delete(folder));
    }

    @Test
    @DisplayName("delete: throws NullPointerException when folder UUID is null")
    void delete_NullFolder_ThrowsNullPointerException() {
        // Act & Assert
        assertThrows(NullPointerException.class, () -> folderService.delete(null));
    }
}
