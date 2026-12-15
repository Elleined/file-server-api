package com.elleined.file_server_api.file;

import com.elleined.file_server_api.exception.FileServerAPIException;
import com.elleined.file_server_api.file.flattener.FileFlattener;
import com.elleined.file_server_api.file.util.FileUtil;
import com.elleined.file_server_api.folder.FolderService;
import org.apache.tika.Tika;
import org.apache.tika.mime.MimeTypeException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.security.NoSuchAlgorithmException;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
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
    private FileFlattener fileFlattener;

    @Mock
    private Tika tika;

    private FileServiceImpl fileService;

    @TempDir
    private Path tempDir;

    @BeforeEach
    void setUp() {
        fileService = new FileServiceImpl(folderService, fileUtil, fileFlattener, tika);
    }

    private static Stream<Arguments> allowedImageTypes() {
        return Stream.of(
                Arguments.of("image/png", "png"),
                Arguments.of("image/jpeg", "jpg")
        );
    }

    private static Stream<Arguments> allowedMediaTypes() {
        return Stream.of(
                Arguments.of("image/png", "png"),
                Arguments.of("image/jpeg", "jpg"),
                Arguments.of("application/pdf", "pdf")
        );
    }

    @ParameterizedTest(name = "save flattens {0} image and returns FileDTO with .{1}")
    @MethodSource("allowedImageTypes")
    @DisplayName("save: stores allowed image types via FileFlattener and returns FileDTO")
    void save_HappyPath_AllowedImages(String mediaTypeValue, String extension)
            throws IOException, MimeTypeException, NoSuchAlgorithmException, FileServerAPIException {
        // Arrange
        UUID folder = UUID.randomUUID();
        MediaType expectedMediaType = MediaType.parseMediaType(mediaTypeValue);
        MockMultipartFile file = new MockMultipartFile("file", "photo." + extension, mediaTypeValue, new byte[]{1, 2, 3});
        Path folderPath = Files.createDirectory(tempDir.resolve(folder.toString()));
        String expectedChecksum = "expected-checksum";

        when(tika.detect(any(InputStream.class))).thenReturn(mediaTypeValue);
        when(fileUtil.getFileExtension(expectedMediaType)).thenReturn(extension);
        when(fileUtil.getFileName(any(UUID.class), eq(extension)))
                .thenAnswer(invocation -> invocation.getArgument(0, UUID.class) + "." + extension);
        when(folderService.getByName(folder)).thenReturn(folderPath);
        when(fileUtil.resolve(eq(folderPath), any(String.class)))
                .thenAnswer(invocation -> folderPath.resolve(invocation.getArgument(1, String.class)));
        doAnswer(invocation -> {
            Files.createFile(invocation.getArgument(0, Path.class));
            return null;
        }).when(fileFlattener).flattenImage(any(Path.class), eq(file), eq(extension));
        when(fileUtil.checksum(any(Path.class))).thenReturn(expectedChecksum);

        // Act
        FileDTO result = fileService.save(folder, file);

        // Assert
        assertThat(result).isNotNull();
        assertThat(result.uploadedAt()).isNotNull();
        assertThat(result.folder()).isEqualTo(folder);
        assertThat(result.fileId()).isNotNull();
        assertThat(result.extension()).isEqualTo(extension);
        assertThat(result.mediaType()).isEqualTo(mediaTypeValue);
        assertThat(result.checksum()).isEqualTo(expectedChecksum);
        assertThat(result.getFileName()).isEqualTo(result.fileId() + "." + extension);

        Path expectedFilePath = folderPath.resolve(result.getFileName());
        assertThat(expectedFilePath).exists();
        verify(fileFlattener).flattenImage(expectedFilePath, file, extension);
        verify(fileUtil).checksum(expectedFilePath);
    }

    @Test
    @DisplayName("save: copies PDF bytes directly to disk without invoking FileFlattener")
    void save_HappyPath_PDF() throws IOException, MimeTypeException, NoSuchAlgorithmException, FileServerAPIException {
        // Arrange
        UUID folder = UUID.randomUUID();
        byte[] pdfContent = "%PDF-1.4 test content".getBytes(StandardCharsets.UTF_8);
        MockMultipartFile file = new MockMultipartFile("file", "doc.pdf", MediaType.APPLICATION_PDF_VALUE, pdfContent);
        Path folderPath = Files.createDirectory(tempDir.resolve(folder.toString()));
        String expectedChecksum = "pdf-checksum";

        when(tika.detect(any(InputStream.class))).thenReturn(MediaType.APPLICATION_PDF_VALUE);
        when(fileUtil.getFileExtension(MediaType.APPLICATION_PDF)).thenReturn("pdf");
        when(fileUtil.getFileName(any(UUID.class), eq("pdf")))
                .thenAnswer(invocation -> invocation.getArgument(0, UUID.class) + ".pdf");
        when(folderService.getByName(folder)).thenReturn(folderPath);
        when(fileUtil.resolve(eq(folderPath), any(String.class)))
                .thenAnswer(invocation -> folderPath.resolve(invocation.getArgument(1, String.class)));
        when(fileUtil.checksum(any(Path.class))).thenReturn(expectedChecksum);

        // Act
        FileDTO result = fileService.save(folder, file);

        // Assert
        assertThat(result).isNotNull();
        assertThat(result.folder()).isEqualTo(folder);
        assertThat(result.extension()).isEqualTo("pdf");
        assertThat(result.mediaType()).isEqualTo(MediaType.APPLICATION_PDF_VALUE);
        assertThat(result.checksum()).isEqualTo(expectedChecksum);

        Path savedFile = folderPath.resolve(result.getFileName());
        assertThat(savedFile).exists().hasBinaryContent(pdfContent);
        verifyNoInteractions(fileFlattener);
        verify(fileUtil).checksum(savedFile);
    }

    @ParameterizedTest(name = "save rejects disallowed media type: {0}")
    @ValueSource(strings = {"application/xml", "text/plain", "application/zip", "image/gif", "application/octet-stream"})
    @DisplayName("save: throws FileServerAPIException when detected media type is not PNG, JPEG, or PDF")
    void save_DisallowedMediaType_ThrowsFileServerAPIException(String disallowedType) throws IOException {
        // Arrange
        UUID folder = UUID.randomUUID();
        MockMultipartFile file = new MockMultipartFile("file", "bad.bin", disallowedType, new byte[]{1, 2, 3});
        when(tika.detect(any(InputStream.class))).thenReturn(disallowedType);

        // Act & Assert
        FileServerAPIException exception = assertThrowsExactly(
                FileServerAPIException.class,
                () -> fileService.save(folder, file)
        );
        assertThat(exception.getMessage()).contains("only the following mime types are allowed");
        verifyNoInteractions(fileUtil, folderService, fileFlattener);
    }

    @Test
    @DisplayName("save: propagates IOException when reading uploaded file InputStream fails")
    void save_InputStreamFailure_PropagatesIOException() throws IOException {
        // Arrange
        UUID folder = UUID.randomUUID();
        MultipartFile file = mock(MultipartFile.class);
        when(file.getInputStream()).thenThrow(new IOException("stream error"));

        // Act & Assert
        assertThrowsExactly(IOException.class, () -> fileService.save(folder, file));
        verifyNoInteractions(tika, fileUtil, folderService, fileFlattener);
    }

    @Test
    @DisplayName("save: propagates NoSuchFileException when target folder does not exist")
    void save_MissingFolder_PropagatesNoSuchFileException() throws IOException, MimeTypeException, NoSuchAlgorithmException {
        // Arrange
        UUID folder = UUID.randomUUID();
        MockMultipartFile file = new MockMultipartFile("file", "image.png", MediaType.IMAGE_PNG_VALUE, new byte[]{1, 2});

        when(tika.detect(any(InputStream.class))).thenReturn(MediaType.IMAGE_PNG_VALUE);
        when(fileUtil.getFileExtension(MediaType.IMAGE_PNG)).thenReturn("png");
        when(fileUtil.getFileName(any(UUID.class), eq("png")))
                .thenAnswer(invocation -> invocation.getArgument(0, UUID.class) + ".png");
        when(folderService.getByName(folder)).thenThrow(new NoSuchFileException(folder.toString()));

        // Act & Assert
        assertThrowsExactly(NoSuchFileException.class, () -> fileService.save(folder, file));
        verifyNoInteractions(fileFlattener);
        verify(fileUtil, never()).checksum(any(Path.class));
    }

    @Test
    @DisplayName("save: throws NullPointerException when MultipartFile is null")
    void save_NullFile_ThrowsNullPointerException() {
        // Arrange
        UUID folder = UUID.randomUUID();

        // Act & Assert
        assertThrows(NullPointerException.class, () -> fileService.save(folder, null));
        verifyNoInteractions(tika, fileUtil, folderService, fileFlattener);
    }

    @ParameterizedTest(name = "getByUUID finds {0} file with extension {1}")
    @MethodSource("allowedMediaTypes")
    @DisplayName("getByUUID: returns matching FileEntity when file exists in folder")
    void getByUUID_HappyPath(String mediaTypeValue, String extension) throws IOException, MimeTypeException {
        // Arrange
        UUID folder = UUID.randomUUID();
        UUID fileId = UUID.randomUUID();
        String expectedFileName = fileId + "." + extension;
        Path folderPath = Files.createDirectory(tempDir.resolve(folder.toString()));
        Files.createFile(folderPath.resolve(UUID.randomUUID() + ".txt"));
        Path expectedFilePath = Files.createFile(folderPath.resolve(expectedFileName));

        when(folderService.getByName(folder)).thenReturn(folderPath);
        when(tika.detect(expectedFilePath)).thenReturn(mediaTypeValue);
        when(fileUtil.getFileExtension(MediaType.parseMediaType(mediaTypeValue))).thenReturn(extension);

        // Act
        Optional<FileEntity> result = fileService.getByUUID(folder, fileId);

        // Assert
        assertThat(result).isPresent();
        FileEntity entity = result.get();
        assertThat(entity.filePath()).isEqualTo(expectedFilePath);
        assertThat(entity.fileId()).isEqualTo(fileId);
        assertThat(entity.mediaType()).isEqualTo(mediaTypeValue);
        assertThat(entity.extension()).isEqualTo(extension);
        assertThat(entity.getFileName()).isEqualTo(expectedFileName);
    }

    @Test
    @DisplayName("getByUUID: returns empty Optional when folder is empty")
    void getByUUID_EmptyFolder_ReturnsEmpty() throws IOException, MimeTypeException {
        // Arrange
        UUID folder = UUID.randomUUID();
        UUID fileId = UUID.randomUUID();
        Path folderPath = Files.createDirectory(tempDir.resolve(folder.toString()));
        when(folderService.getByName(folder)).thenReturn(folderPath);

        // Act
        Optional<FileEntity> result = fileService.getByUUID(folder, fileId);

        // Assert
        assertThat(result).isEmpty();
        verifyNoInteractions(tika, fileUtil);
    }

    @Test
    @DisplayName("getByUUID: returns empty Optional when folder only has files with other UUIDs")
    void getByUUID_DifferentFilesPresent_ReturnsEmpty() throws IOException, MimeTypeException {
        // Arrange
        UUID folder = UUID.randomUUID();
        UUID requestedFileId = UUID.randomUUID();
        Path folderPath = Files.createDirectory(tempDir.resolve(folder.toString()));
        Files.createFile(folderPath.resolve(UUID.randomUUID() + ".png"));
        when(folderService.getByName(folder)).thenReturn(folderPath);

        // Act
        Optional<FileEntity> result = fileService.getByUUID(folder, requestedFileId);

        // Assert
        assertThat(result).isEmpty();
        verifyNoInteractions(tika, fileUtil);
    }

    @Test
    @DisplayName("getByUUID: propagates NoSuchFileException when folder does not exist")
    void getByUUID_MissingFolder_PropagatesNoSuchFileException() throws IOException {
        // Arrange
        UUID folder = UUID.randomUUID();
        UUID fileId = UUID.randomUUID();
        when(folderService.getByName(folder)).thenThrow(new NoSuchFileException(folder.toString()));

        // Act & Assert
        assertThrowsExactly(NoSuchFileException.class, () -> fileService.getByUUID(folder, fileId));
        verifyNoInteractions(tika, fileUtil);
    }

    @Test
    @DisplayName("delete: removes existing file from disk")
    void delete_HappyPath() throws IOException {
        // Arrange
        Path filePath = Files.createFile(tempDir.resolve(UUID.randomUUID() + ".png"));

        // Act
        fileService.delete(filePath);

        // Assert
        assertThat(filePath).doesNotExist();
    }

    @Test
    @DisplayName("delete: throws NoSuchFileException when file does not exist")
    void delete_MissingFile_ThrowsNoSuchFileException() {
        // Arrange
        Path missingPath = tempDir.resolve(UUID.randomUUID() + ".png");

        // Act & Assert
        assertThrowsExactly(NoSuchFileException.class, () -> fileService.delete(missingPath));
    }
}
