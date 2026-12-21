package com.elleined.file_server_api.folder;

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
import java.util.Optional;
import java.util.UUID;

import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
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
        when(folderService.save()).thenReturn(Optional.of(folder));

        // Act & Assert
        mockMvc.perform(post("/folders"))
                .andExpect(status().isOk())
                .andExpect(content().string("\"" + folder + "\""));

        verify(folderService).save();
    }

    @Test
    @DisplayName("POST /folders returns 400 Bad Request when FolderService returns empty Optional")
    void save_EmptyOptional_ReturnsBadRequest() throws Exception {
        // Arrange
        when(folderService.save()).thenReturn(Optional.empty());

        // Act & Assert
        mockMvc.perform(post("/folders"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Failed to create folder"));
    }

    @Test
    @DisplayName("POST /folders returns 400 Bad Request when FolderService throws IOException")
    void save_IOException_ReturnsBadRequest() throws Exception {
        // Arrange
        when(folderService.save()).thenThrow(new IOException("Upload directory missing"));

        // Act & Assert
        mockMvc.perform(post("/folders"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Upload directory missing"));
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
    @DisplayName("DELETE /folders/{folder} returns 400 Bad Request when folder does not exist")
    void delete_MissingFolder_ReturnsBadRequest() throws Exception {
        // Arrange
        UUID folder = UUID.randomUUID();
        doThrow(new NoSuchFileException(folder.toString())).when(folderService).delete(folder);

        // Act & Assert
        mockMvc.perform(delete("/folders/{folder}", folder))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(folder.toString()));
    }

    @Test
    @DisplayName("DELETE /folders/{folder} returns 400 Bad Request when folder is not empty")
    void delete_NonEmptyFolder_ReturnsBadRequest() throws Exception {
        // Arrange
        UUID folder = UUID.randomUUID();
        doThrow(new DirectoryNotEmptyException(folder.toString())).when(folderService).delete(folder);

        // Act & Assert
        mockMvc.perform(delete("/folders/{folder}", folder))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(folder.toString()));
    }
}
