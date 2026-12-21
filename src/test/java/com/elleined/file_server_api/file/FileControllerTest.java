package com.elleined.file_server_api.file;

import com.elleined.file_server_api.exception.FileServerAPIException;
import com.elleined.file_server_api.file.util.FileUtil;
import org.apache.tika.mime.MimeTypeException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(FileController.class)
class FileControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private FileService fileService;

    @MockitoBean
    private FileUtil fileUtil;

    @TempDir
    private Path tempDir;

    private static Stream<Arguments> downloadableMediaTypes() {
        return Stream.of(
                Arguments.of(MediaType.IMAGE_PNG, "inline", "png"),
                Arguments.of(MediaType.IMAGE_JPEG, "inline", "jpg"),
                Arguments.of(MediaType.APPLICATION_PDF, "attachment", "pdf")
        );
    }

    @Test
    @DisplayName("POST /folders/{folder}/files returns 200 OK with FileDTO JSON payload")
    void save_HappyPath() throws Exception {
        // Arrange
        UUID folder = UUID.randomUUID();
        UUID fileId = UUID.randomUUID();
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "sample.png",
                MediaType.IMAGE_PNG_VALUE,
                new byte[]{1, 2, 3, 4}
        );
        FileDTO expectedDto = new FileDTO(
                Instant.parse("2026-01-15T10:30:00Z"),
                folder,
                fileId,
                "png",
                MediaType.IMAGE_PNG_VALUE,
                "abc123checksum"
        );
        when(fileService.save(eq(folder), any(MultipartFile.class))).thenReturn(Optional.of(expectedDto));

        // Act & Assert
        mockMvc.perform(multipart("/folders/{folder}/files", folder).file(file))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.folder", is(folder.toString())))
                .andExpect(jsonPath("$.file_id", is(fileId.toString())))
                .andExpect(jsonPath("$.extension", is("png")))
                .andExpect(jsonPath("$.media_type", is(MediaType.IMAGE_PNG_VALUE)))
                .andExpect(jsonPath("$.checksum", is("abc123checksum")))
                .andExpect(jsonPath("$.file_name", is(fileId + ".png")))
                .andExpect(jsonPath("$.uploaded_at").isNotEmpty());

        verify(fileService).save(eq(folder), any(MultipartFile.class));
    }

    @Test
    @DisplayName("POST /folders/{folder}/files returns 400 Bad Request for invalid folder UUID")
    void save_InvalidFolderUuid_ReturnsBadRequest() throws Exception {
        // Arrange
        MockMultipartFile file = new MockMultipartFile("file", "sample.png", MediaType.IMAGE_PNG_VALUE, new byte[]{1});

        // Act & Assert
        mockMvc.perform(multipart("/folders/{folder}/files", "not-a-uuid").file(file))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(fileService);
    }

    @Test
    @DisplayName("POST /folders/{folder}/files returns 400 Bad Request when file part is missing")
    void save_MissingFilePart_ReturnsBadRequest() throws Exception {
        // Arrange
        UUID folder = UUID.randomUUID();

        // Act & Assert
        mockMvc.perform(multipart("/folders/{folder}/files", folder))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(fileService);
    }

    @Test
    @DisplayName("POST /folders/{folder}/files returns 400 Bad Request when fileService returns empty Optional")
    void save_EmptyOptional_ReturnsBadRequest() throws Exception {
        // Arrange
        UUID folder = UUID.randomUUID();
        MockMultipartFile file = new MockMultipartFile("file", "sample.png", MediaType.IMAGE_PNG_VALUE, new byte[]{1});
        when(fileService.save(eq(folder), any(MultipartFile.class))).thenReturn(Optional.empty());

        // Act & Assert
        mockMvc.perform(multipart("/folders/{folder}/files", folder).file(file))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Failed to save file in folder " + folder));
    }

    @Test
    @DisplayName("POST /folders/{folder}/files returns 400 Bad Request when FileServerAPIException is thrown")
    void save_DisallowedMediaType_ReturnsBadRequest() throws Exception {
        // Arrange
        UUID folder = UUID.randomUUID();
        MockMultipartFile file = new MockMultipartFile("file", "bad.txt", MediaType.TEXT_PLAIN_VALUE, new byte[]{1});
        when(fileService.save(eq(folder), any(MultipartFile.class)))
                .thenThrow(new FileServerAPIException("Disallowed mime type"));

        // Act & Assert
        mockMvc.perform(multipart("/folders/{folder}/files", folder).file(file))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Disallowed mime type"));
    }

    @Test
    @DisplayName("POST /folders/{folder}/files returns 400 Bad Request when MimeTypeException is thrown")
    void save_MimeTypeException_ReturnsBadRequest() throws Exception {
        // Arrange
        UUID folder = UUID.randomUUID();
        MockMultipartFile file = new MockMultipartFile("file", "bad.bin", MediaType.APPLICATION_OCTET_STREAM_VALUE, new byte[]{1});
        when(fileService.save(eq(folder), any(MultipartFile.class)))
                .thenThrow(new MimeTypeException("Unknown mime type"));

        // Act & Assert
        mockMvc.perform(multipart("/folders/{folder}/files", folder).file(file))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Unknown mime type"));
    }

    @ParameterizedTest(name = "GET file streams {0} with Content-Disposition {1}")
    @MethodSource("downloadableMediaTypes")
    @DisplayName("GET /folders/{folder}/files/{file} streams file bytes with expected headers")
    void getByUUID_HappyPath(MediaType mediaType, String expectedDisposition, String extension) throws Exception {
        // Arrange
        UUID folder = UUID.randomUUID();
        UUID fileId = UUID.randomUUID();
        Path filePath = tempDir.resolve(fileId + "." + extension);
        byte[] contentBytes = "streamed-file-payload".getBytes(StandardCharsets.UTF_8);
        FileEntity entity = new FileEntity(filePath, fileId, extension, mediaType);

        when(fileService.getByUUID(folder, fileId)).thenReturn(Optional.of(entity));
        when(fileUtil.stream(filePath)).thenReturn(outputStream -> outputStream.write(contentBytes));

        // Act & Assert
        MvcResult mvcResult = mockMvc.perform(get("/folders/{folder}/files/{file}", folder, fileId))
                .andExpect(request().asyncStarted())
                .andReturn();

        mockMvc.perform(asyncDispatch(mvcResult))
                .andExpect(status().isOk())
                .andExpect(content().contentType(mediaType))
                .andExpect(header().string(
                        HttpHeaders.CONTENT_DISPOSITION,
                        expectedDisposition + "; filename=\"" + fileId + "." + extension + "\""
                ))
                .andExpect(content().bytes(contentBytes));

        verify(fileService).getByUUID(folder, fileId);
        verify(fileUtil).stream(filePath);
    }

    @Test
    @DisplayName("GET /folders/{folder}/files/{file} returns 400 Bad Request for invalid UUID")
    void getByUUID_InvalidUuid_ReturnsBadRequest() throws Exception {
        // Act & Assert
        mockMvc.perform(get("/folders/{folder}/files/{file}", UUID.randomUUID(), "invalid-uuid"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(fileService, fileUtil);
    }

    @Test
    @DisplayName("GET /folders/{folder}/files/{file} returns 400 Bad Request when file is absent")
    void getByUUID_FileNotFound_ReturnsBadRequest() throws Exception {
        // Arrange
        UUID folder = UUID.randomUUID();
        UUID fileId = UUID.randomUUID();
        when(fileService.getByUUID(folder, fileId)).thenReturn(Optional.empty());

        // Act & Assert
        mockMvc.perform(get("/folders/{folder}/files/{file}", folder, fileId))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("File " + fileId + " not found in folder " + folder));

        verifyNoInteractions(fileUtil);
    }

    @Test
    @DisplayName("GET /folders/{folder}/files/{file} returns 400 Bad Request when IOException occurs")
    void getByUUID_IOException_ReturnsBadRequest() throws Exception {
        // Arrange
        UUID folder = UUID.randomUUID();
        UUID fileId = UUID.randomUUID();
        when(fileService.getByUUID(folder, fileId)).thenThrow(new IOException("Folder not found"));

        // Act & Assert
        mockMvc.perform(get("/folders/{folder}/files/{file}", folder, fileId))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Folder not found"));
    }

    @Test
    @DisplayName("GET /folders/{folder}/files/{file}/verify returns true when checksum matches")
    void isChecksumMatched_MatchingChecksum_ReturnsTrue() throws Exception {
        // Arrange
        UUID folder = UUID.randomUUID();
        UUID fileId = UUID.randomUUID();
        Path filePath = tempDir.resolve(fileId + ".png");
        FileEntity entity = new FileEntity(filePath, fileId, "png", MediaType.IMAGE_PNG);
        String checksum = "expected-sha256-hash";

        when(fileService.getByUUID(folder, fileId)).thenReturn(Optional.of(entity));
        when(fileUtil.checksum(filePath)).thenReturn(checksum);

        // Act & Assert
        mockMvc.perform(get("/folders/{folder}/files/{file}/verify", folder, fileId)
                        .param("checksum", checksum))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", is(true)));

        verify(fileService).getByUUID(folder, fileId);
        verify(fileUtil).checksum(filePath);
    }

    @Test
    @DisplayName("GET /folders/{folder}/files/{file}/verify returns false when checksum does not match")
    void isChecksumMatched_Mismatch_ReturnsFalse() throws Exception {
        // Arrange
        UUID folder = UUID.randomUUID();
        UUID fileId = UUID.randomUUID();
        Path filePath = tempDir.resolve(fileId + ".png");
        FileEntity entity = new FileEntity(filePath, fileId, "png", MediaType.IMAGE_PNG);

        when(fileService.getByUUID(folder, fileId)).thenReturn(Optional.of(entity));
        when(fileUtil.checksum(filePath)).thenReturn("actual-hash");

        // Act & Assert
        mockMvc.perform(get("/folders/{folder}/files/{file}/verify", folder, fileId)
                        .param("checksum", "different-hash"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", is(false)));
    }

    @Test
    @DisplayName("GET /folders/{folder}/files/{file}/verify returns false when checksum query param is blank")
    void isChecksumMatched_BlankChecksum_ReturnsFalse() throws Exception {
        // Arrange
        UUID folder = UUID.randomUUID();
        UUID fileId = UUID.randomUUID();
        Path filePath = tempDir.resolve(fileId + ".png");
        FileEntity entity = new FileEntity(filePath, fileId, "png", MediaType.IMAGE_PNG);

        when(fileService.getByUUID(folder, fileId)).thenReturn(Optional.of(entity));
        when(fileUtil.checksum(filePath)).thenReturn("actual-hash");

        // Act & Assert
        mockMvc.perform(get("/folders/{folder}/files/{file}/verify", folder, fileId)
                        .param("checksum", "   "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", is(false)));
    }

    @Test
    @DisplayName("GET /folders/{folder}/files/{file}/verify returns 400 Bad Request when checksum param is missing")
    void isChecksumMatched_MissingChecksumParam_ReturnsBadRequest() throws Exception {
        // Act & Assert
        mockMvc.perform(get("/folders/{folder}/files/{file}/verify", UUID.randomUUID(), UUID.randomUUID()))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(fileService, fileUtil);
    }

    @Test
    @DisplayName("GET /folders/{folder}/files/{file}/verify returns 400 Bad Request when file is absent")
    void isChecksumMatched_FileNotFound_ReturnsBadRequest() throws Exception {
        // Arrange
        UUID folder = UUID.randomUUID();
        UUID fileId = UUID.randomUUID();
        when(fileService.getByUUID(folder, fileId)).thenReturn(Optional.empty());

        // Act & Assert
        mockMvc.perform(get("/folders/{folder}/files/{file}/verify", folder, fileId)
                        .param("checksum", "hash"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("File " + fileId + " not found in folder " + folder));

        verifyNoInteractions(fileUtil);
    }

    @Test
    @DisplayName("DELETE /folders/{folder}/files/{file} returns 200 OK and deletes resolved file path")
    void delete_HappyPath() throws Exception {
        // Arrange
        UUID folder = UUID.randomUUID();
        UUID fileId = UUID.randomUUID();
        Path filePath = tempDir.resolve(folder.toString()).resolve(fileId + ".png");
        FileEntity entity = new FileEntity(filePath, fileId, "png", MediaType.IMAGE_PNG);

        when(fileService.getByUUID(folder, fileId)).thenReturn(Optional.of(entity));
        doNothing().when(fileService).delete(filePath);

        // Act & Assert
        mockMvc.perform(delete("/folders/{folder}/files/{file}", folder, fileId))
                .andExpect(status().isOk());

        verify(fileService).getByUUID(folder, fileId);
        verify(fileService).delete(filePath);
    }

    @Test
    @DisplayName("DELETE /folders/{folder}/files/{file} returns 400 Bad Request for invalid UUID")
    void delete_InvalidUuid_ReturnsBadRequest() throws Exception {
        // Act & Assert
        mockMvc.perform(delete("/folders/{folder}/files/{file}", "bad-uuid", UUID.randomUUID()))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(fileService);
    }

    @Test
    @DisplayName("DELETE /folders/{folder}/files/{file} returns 400 Bad Request when file is absent")
    void delete_FileNotFound_ReturnsBadRequest() throws Exception {
        // Arrange
        UUID folder = UUID.randomUUID();
        UUID fileId = UUID.randomUUID();
        when(fileService.getByUUID(folder, fileId)).thenReturn(Optional.empty());

        // Act & Assert
        mockMvc.perform(delete("/folders/{folder}/files/{file}", folder, fileId))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("File " + fileId + " not found in folder " + folder));
    }

    @Test
    @DisplayName("DELETE /folders/{folder}/files/{file} returns 400 Bad Request when delete throws IOException")
    void delete_IOException_ReturnsBadRequest() throws Exception {
        // Arrange
        UUID folder = UUID.randomUUID();
        UUID fileId = UUID.randomUUID();
        Path filePath = tempDir.resolve(fileId + ".png");
        FileEntity entity = new FileEntity(filePath, fileId, "png", MediaType.IMAGE_PNG);

        when(fileService.getByUUID(folder, fileId)).thenReturn(Optional.of(entity));
        doThrow(new IOException("Delete failed")).when(fileService).delete(filePath);

        // Act & Assert
        mockMvc.perform(delete("/folders/{folder}/files/{file}", folder, fileId))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Delete failed"));
    }
}
