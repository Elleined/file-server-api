package com.elleined.file_server_api;

import com.elleined.file_server_api.file.FileDTO;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class FileServerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JsonMapper jsonMapper;

    @Value("${UPLOAD_PATH}")
    private String uploadPath;

    private static byte[] readResourceBytes(String resourceName) throws IOException {
        try (InputStream is = FileServerIntegrationTest.class.getClassLoader().getResourceAsStream(resourceName)) {
            assertThat(is).as("Test resource %s must exist", resourceName).isNotNull();
            return is.readAllBytes();
        }
    }

    @ParameterizedTest(name = "Full lifecycle with {0}")
    @ValueSource(strings = {"png.png", "jpg.jpg", "jpeg.jpeg", "pdf.pdf"})
    @DisplayName("Folder create/delete, then folder create, file save, get, checksum, delete, and verify deletion")
    void fullLifecycle_FolderAndFileFlow(String resourceName) throws Exception {
        // 1. Folder creation
        UUID firstFolder = createFolder();
        Path firstFolderPath = Paths.get(uploadPath).resolve(firstFolder.toString());
        assertThat(firstFolderPath).exists().isDirectory();

        // 2. Folder delete
        mockMvc.perform(delete("/folders/{folder}", firstFolder))
                .andExpect(status().isOk());
        assertThat(firstFolderPath).doesNotExist();

        // 3. Folder creation (second folder for file operations)
        UUID folder = createFolder();
        Path folderPath = Paths.get(uploadPath).resolve(folder.toString());
        assertThat(folderPath).exists().isDirectory();

        try {
            // 4. File save
            byte[] fileBytes = readResourceBytes(resourceName);
            MockMultipartFile multipartFile = new MockMultipartFile("file", resourceName, null, fileBytes);

            MvcResult saveResult = mockMvc.perform(multipart("/folders/{folder}/files", folder)
                            .file(multipartFile))
                    .andExpect(status().isOk())
                    .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                    .andExpect(jsonPath("$.uploaded_at", Matchers.notNullValue()))
                    .andExpect(jsonPath("$.folder", Matchers.is(folder.toString())))
                    .andExpect(jsonPath("$.file_id", Matchers.notNullValue()))
                    .andExpect(jsonPath("$.extension", Matchers.notNullValue()))
                    .andExpect(jsonPath("$.media_type", Matchers.notNullValue()))
                    .andExpect(jsonPath("$.checksum", Matchers.notNullValue()))
                    .andExpect(jsonPath("$.file_name", Matchers.notNullValue()))
                    .andReturn();

            FileDTO fileDTO = jsonMapper.readValue(saveResult.getResponse().getContentAsString(), FileDTO.class);
            Path filePath = folderPath.resolve(fileDTO.getFileName());
            assertThat(filePath).exists().isRegularFile();

            // 5. File get (verify streamed bytes, content type, and Content-Disposition)
            String expectedDisposition = fileDTO.mediaType().startsWith("image") ? "inline" : "attachment";
            MvcResult getResult = mockMvc.perform(get("/folders/{folder}/files/{file}", folder, fileDTO.fileId()))
                    .andExpect(request().asyncStarted())
                    .andReturn();

            mockMvc.perform(asyncDispatch(getResult))
                    .andExpect(status().isOk())
                    .andExpect(content().contentType(fileDTO.mediaType()))
                    .andExpect(header().string(
                            HttpHeaders.CONTENT_DISPOSITION,
                            expectedDisposition + "; filename=\"" + fileDTO.getFileName() + "\""
                    ))
                    .andExpect(content().bytes(fileBytes));

            // 6. File checksum verification (valid and invalid)
            mockMvc.perform(get("/folders/{folder}/files/{file}/verify", folder, fileDTO.fileId())
                            .param("checksum", fileDTO.checksum()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", Matchers.is(true)));

            mockMvc.perform(get("/folders/{folder}/files/{file}/verify", folder, fileDTO.fileId())
                            .param("checksum", "invalid-checksum"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", Matchers.is(false)));

            // 7. File delete
            mockMvc.perform(delete("/folders/{folder}/files/{file}", folder, fileDTO.fileId()))
                    .andExpect(status().isOk());

            // 8. Verify file delete (removed from disk and returns 404 Not Found on GET)
            assertThat(filePath).doesNotExist();
            mockMvc.perform(get("/folders/{folder}/files/{file}", folder, fileDTO.fileId()))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.status", Matchers.is(404)))
                    .andExpect(jsonPath("$.detail", Matchers.is("File " + fileDTO.fileId() + " not found in folder " + folder)));
        } finally {
            // Clean up the second folder so test artifacts are not left behind
            mockMvc.perform(delete("/folders/{folder}", folder))
                    .andExpect(status().isOk());
            assertThat(folderPath).doesNotExist();
        }
    }

    private UUID createFolder() throws Exception {
        MvcResult result = mockMvc.perform(post("/folders"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", Matchers.notNullValue()))
                .andReturn();

        return UUID.fromString(result.getResponse().getContentAsString().replace("\"", ""));
    }
}
