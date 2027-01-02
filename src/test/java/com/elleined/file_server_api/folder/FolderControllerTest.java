package com.elleined.file_server_api.folder;

import com.elleined.file_server_api.exception.ResourceNotFoundException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.io.IOException;
import java.nio.file.DirectoryNotEmptyException;
import java.nio.file.NoSuchFileException;
import java.util.UUID;

import static org.hamcrest.Matchers.is;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(FolderController.class)
class FolderControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private FolderService folderService;

    @Test
    @DisplayName("POST /folders returns 200 OK with created folder UUID string")
    void save_HappyPath() throws Exception {
        // Arrange
        UUID folder = UUID.randomUUID();
        when(folderService.save()).thenReturn(folder);

        // Act & Assert
        mockMvc.perform(post("/folders"))
                .andExpect(status().isOk())
                .andExpect(content().string("\"" + folder + "\""));

        verify(folderService).save();
    }

    @Test
    @DisplayName("POST /folders returns 500 Internal Server Error without leaking details when FolderService throws IOException")
    void save_IOException_ReturnsInternalServerError() throws Exception {
        // Arrange
        when(folderService.save()).thenThrow(new IOException("/secret/upload/path"));

        // Act & Assert
        mockMvc.perform(post("/folders"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.status", is(500)))
                .andExpect(jsonPath("$.detail", is("An internal error occurred while processing the file")));
    }

    @Test
    @DisplayName("DELETE /folders/{folder} returns 200 OK and delegates exact UUID to service")
    void delete_HappyPath() throws Exception {
        // Arrange
        UUID folder = UUID.randomUUID();
        doNothing().when(folderService).delete(folder);

        // Act & Assert
        mockMvc.perform(delete("/folders/{folder}", folder))
                .andExpect(status().isOk());

        verify(folderService).delete(folder);
    }

    @ParameterizedTest(name = "DELETE /folders/{0} returns 400 Bad Request for malformed UUID")
    @ValueSource(strings = {"not-a-uuid", "12345", "   "})
    @DisplayName("DELETE /folders/{folder} returns 400 Bad Request for invalid UUID path variable")
    void delete_InvalidUuid_ReturnsBadRequest(String invalidUuid) throws Exception {
        // Act & Assert
        mockMvc.perform(delete("/folders/{folder}", invalidUuid))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(folderService);
    }

    @Test
    @DisplayName("DELETE /folders/{folder} returns 404 Not Found when ResourceNotFoundException is thrown")
    void delete_MissingFolder_ReturnsNotFound() throws Exception {
        // Arrange
        UUID folder = UUID.randomUUID();
        doThrow(new ResourceNotFoundException("Folder " + folder + " not found")).when(folderService).delete(folder);

        // Act & Assert
        mockMvc.perform(delete("/folders/{folder}", folder))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status", is(404)))
                .andExpect(jsonPath("$.detail", is("Folder " + folder + " not found")));
    }

    @Test
    @DisplayName("DELETE /folders/{folder} returns 500 Internal Server Error without leaking path when root UPLOAD_PATH is missing")
    void delete_MissingUploadPath_ReturnsInternalServerError() throws Exception {
        // Arrange
        UUID folder = UUID.randomUUID();
        doThrow(new NoSuchFileException("/secret/upload/root")).when(folderService).delete(folder);

        // Act & Assert
        mockMvc.perform(delete("/folders/{folder}", folder))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.status", is(500)))
                .andExpect(jsonPath("$.detail", is("An internal error occurred while processing the file")));
    }

    @Test
    @DisplayName("DELETE /folders/{folder} returns 409 Conflict without leaking path when folder is not empty")
    void delete_NonEmptyFolder_ReturnsConflict() throws Exception {
        // Arrange
        UUID folder = UUID.randomUUID();
        doThrow(new DirectoryNotEmptyException("/secret/path/" + folder)).when(folderService).delete(folder);

        // Act & Assert
        mockMvc.perform(delete("/folders/{folder}", folder))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status", is(409)))
                .andExpect(jsonPath("$.detail", is("Folder is not empty")));
    }
}
