package com.elleined.file_server_api.file;

import com.elleined.file_server_api.exception.FileServerAPIException;
import com.elleined.file_server_api.exception.ResourceNotFoundException;
import com.elleined.file_server_api.file.util.FileUtil;
import com.elleined.file_server_api.folder.FolderService;
import org.apache.tika.Tika;
import org.apache.tika.mime.MimeTypeException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.NoSuchAlgorithmException;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FileServiceImplTest {

    @Mock
    private FolderService folderService;

    @Mock
    private FileUtil fileUtil;

    @Mock
    private Tika tika;

    @InjectMocks
    private FileServiceImpl fileService;

    @TempDir
    private Path tempDir;

    private static Stream<Arguments> allowedMimeTypePayloads() {
        return Stream.of(
                Arguments.of("image/png", "png"),
                Arguments.of("image/jpeg", "jpg"),
                Arguments.of("image/jpeg", "jpeg"),
                Arguments.of("application/pdf", "pdf")
        );
    }

    @ParameterizedTest(name = "save persists {0} as .{1} and returns populated FileDTO")
    @MethodSource("allowedMimeTypePayloads")
    @DisplayName("save: writes allowed file contents to disk and returns FileDTO")
    void save_HappyPath_AllowedMimeTypes(String mediaType, String extension) throws IOException, MimeTypeException, NoSuchAlgorithmException, ResourceNotFoundException {
        // Arrange
        String expectedChecksum = "checksum";
        byte[] payload = ("content-for-" + extension).getBytes(StandardCharsets.UTF_8);
        MultipartFile file = new MockMultipartFile("file", "upload." + extension, mediaType, payload);

        UUID folder = UUID.randomUUID();
        Path folderPath = Files.createDirectory(tempDir.resolve(folder.toString()));

        when(tika.detect(any(InputStream.class))).thenReturn(mediaType);
        when(fileUtil.getFileExtension(MediaType.parseMediaType(mediaType))).thenReturn(extension);
        when(folderService.getByName(folder)).thenReturn(folderPath);
        when(fileUtil.checksum(any(Path.class))).thenReturn(expectedChecksum);

        // Act
        FileDTO fileDTO = assertDoesNotThrow(() -> fileService.save(folder, file));

        // Assert
        assertThat(fileDTO.uploadedAt()).isNotNull();
        assertThat(fileDTO.folder()).isEqualTo(folder);
        assertThat(fileDTO.fileId()).isNotNull();
        assertThat(fileDTO.extension()).isEqualTo(extension);
        assertThat(fileDTO.mediaType()).isEqualTo(mediaType);
        assertThat(fileDTO.checksum()).isEqualTo(expectedChecksum);
        assertThat(fileDTO.getFileName()).isEqualTo(fileDTO.fileId() + "." + extension);

        Path savedFile = folderPath.resolve(fileDTO.getFileName());
        assertThat(savedFile).exists().isRegularFile();
        assertThat(Files.readAllBytes(savedFile)).isEqualTo(payload);

        verify(tika).detect(any(InputStream.class));
        verify(fileUtil).getFileExtension(MediaType.parseMediaType(mediaType));
        verify(folderService).getByName(folder);
        verify(fileUtil).checksum(savedFile);
    }

    @Test
    @DisplayName("save: deletes copied file if checksum computation fails")
    void save_ChecksumFailure_DeletesCopiedFile() throws IOException, MimeTypeException, NoSuchAlgorithmException, ResourceNotFoundException {
        // Arrange
        UUID folder = UUID.randomUUID();
        Path folderPath = Files.createDirectory(tempDir.resolve(folder.toString()));
        MultipartFile file = new MockMultipartFile("file", "sample.png", MediaType.IMAGE_PNG_VALUE, new byte[]{1, 2, 3});

        when(tika.detect(any(InputStream.class))).thenReturn(MediaType.IMAGE_PNG_VALUE);
        when(fileUtil.getFileExtension(MediaType.IMAGE_PNG)).thenReturn("png");
        when(folderService.getByName(folder)).thenReturn(folderPath);
        when(fileUtil.checksum(any(Path.class))).thenThrow(new IOException("Checksum failed"));

        // Act & Assert
        assertThrowsExactly(IOException.class, () -> fileService.save(folder, file));
        try (Stream<Path> remaining = Files.list(folderPath)) {
            assertThat(remaining).isEmpty();
        }
    }

    @Test
    @DisplayName("save: throws FileServerAPIException when detected media type is disallowed")
    void save_ShouldThrowFileServerAPIException_IfMediaTypeIsNotPNG_JPEG_OrPDF() throws IOException {
        // Arrange
        UUID folder = UUID.randomUUID();
        MultipartFile file = mock(MultipartFile.class);
        when(file.getInputStream()).thenReturn(new ByteArrayInputStream(new byte[0]));
        when(tika.detect(any(InputStream.class))).thenReturn(MediaType.APPLICATION_XML.toString());

        // Act & Assert
        assertThrowsExactly(FileServerAPIException.class, () -> fileService.save(folder, file));

        verify(tika).detect(any(InputStream.class));
        verifyNoInteractions(fileUtil, folderService);
    }

    @Test
    @DisplayName("save: propagates ResourceNotFoundException when folder does not exist")
    void save_MissingFolder_ThrowsResourceNotFoundException() throws IOException, MimeTypeException, ResourceNotFoundException {
        // Arrange
        UUID folder = UUID.randomUUID();
        MultipartFile file = new MockMultipartFile("file", "sample.png", MediaType.IMAGE_PNG_VALUE, new byte[]{1, 2, 3});
        when(tika.detect(any(InputStream.class))).thenReturn(MediaType.IMAGE_PNG_VALUE);
        when(fileUtil.getFileExtension(MediaType.IMAGE_PNG)).thenReturn("png");
        when(folderService.getByName(folder)).thenThrow(new ResourceNotFoundException("Folder " + folder + " not found"));

        // Act & Assert
        assertThrowsExactly(ResourceNotFoundException.class, () -> fileService.save(folder, file));
        verify(folderService).getByName(folder);
    }

    @ParameterizedTest(name = "getByUUID resolves {0} file with extension .{1}")
    @MethodSource("allowedMimeTypePayloads")
    @DisplayName("getByUUID: finds matching file by UUID prefix with dot and returns FileEntity")
    void getByUUID_HappyPath(String mediaType, String extension) throws IOException, MimeTypeException, ResourceNotFoundException {
        // Arrange
        UUID folder = UUID.randomUUID();
        UUID file = UUID.randomUUID();
        Path folderPath = Files.createDirectory(tempDir.resolve(folder.toString()));
        String expectedFileName = file + "." + extension;
        Path expectedFilePath = Files.createFile(folderPath.resolve(expectedFileName));

        when(folderService.getByName(folder)).thenReturn(folderPath);
        when(tika.detect(expectedFilePath)).thenReturn(mediaType);
        when(fileUtil.getFileExtension(MediaType.parseMediaType(mediaType))).thenReturn(extension);

        // Act
        Optional<FileEntity> result = assertDoesNotThrow(() -> fileService.getByUUID(folder, file));

        // Assert
        assertThat(result).isPresent();
        FileEntity fileEntity = result.orElseThrow();
        assertThat(fileEntity.filePath()).isEqualTo(expectedFilePath);
        assertThat(fileEntity.fileId()).isEqualTo(file);
        assertThat(fileEntity.mediaType()).isEqualTo(mediaType);
        assertThat(fileEntity.extension()).isEqualTo(extension);
        assertThat(fileEntity.getFileName()).isEqualTo(expectedFileName);

        verify(folderService).getByName(folder);
        verify(tika).detect(expectedFilePath);
        verify(fileUtil).getFileExtension(MediaType.parseMediaType(mediaType));
    }

    @Test
    @DisplayName("getByUUID: returns Optional.empty when no file matches the requested UUID")
    void getByUUID_FileNotFound_ReturnsEmpty() throws IOException, ResourceNotFoundException {
        // Arrange
        UUID folder = UUID.randomUUID();
        UUID requestedFile = UUID.randomUUID();
        UUID otherFile = UUID.randomUUID();
        Path folderPath = Files.createDirectory(tempDir.resolve(folder.toString()));
        Files.createFile(folderPath.resolve(otherFile + ".png"));

        when(folderService.getByName(folder)).thenReturn(folderPath);

        // Act
        Optional<FileEntity> result = assertDoesNotThrow(() -> fileService.getByUUID(folder, requestedFile));

        // Assert
        assertThat(result).isEmpty();
        verify(folderService).getByName(folder);
        verifyNoInteractions(tika, fileUtil);
    }

    @Test
    @DisplayName("getByUUID: ignores filenames that share the UUID prefix without a dot separator")
    void getByUUID_PrefixWithoutDot_ReturnsEmpty() throws IOException, ResourceNotFoundException {
        // Arrange
        UUID folder = UUID.randomUUID();
        UUID requestedFile = UUID.randomUUID();
        Path folderPath = Files.createDirectory(tempDir.resolve(folder.toString()));
        Files.createFile(folderPath.resolve(requestedFile + "-copy.png"));

        when(folderService.getByName(folder)).thenReturn(folderPath);

        // Act
        Optional<FileEntity> result = assertDoesNotThrow(() -> fileService.getByUUID(folder, requestedFile));

        // Assert
        assertThat(result).isEmpty();
        verify(folderService).getByName(folder);
        verifyNoInteractions(tika, fileUtil);
    }

    @Test
    @DisplayName("getByUUID: propagates ResourceNotFoundException when folder does not exist")
    void getByUUID_MissingFolder_ThrowsResourceNotFoundException() throws IOException, ResourceNotFoundException {
        // Arrange
        UUID folder = UUID.randomUUID();
        UUID file = UUID.randomUUID();
        when(folderService.getByName(folder)).thenThrow(new ResourceNotFoundException("Folder " + folder + " not found"));

        // Act & Assert
        assertThrowsExactly(ResourceNotFoundException.class, () -> fileService.getByUUID(folder, file));
        verify(folderService).getByName(folder);
        verifyNoInteractions(tika, fileUtil);
    }

    @Test
    @DisplayName("delete: deletes existing file from disk")
    void delete_HappyPath() throws IOException {
        // Arrange
        Path filePath = Files.createFile(tempDir.resolve(UUID.randomUUID() + ".png"));

        // Act
        assertDoesNotThrow(() -> fileService.delete(filePath));

        // Assert
        assertThat(filePath).doesNotExist();
    }

    @Test
    @DisplayName("delete: throws NoSuchFileException when file does not exist")
    void delete_MissingFile_ThrowsNoSuchFileException() {
        // Arrange
        Path missingFile = tempDir.resolve(UUID.randomUUID() + ".png");

        // Act & Assert
        assertThrowsExactly(java.nio.file.NoSuchFileException.class, () -> fileService.delete(missingFile));
    }
}
