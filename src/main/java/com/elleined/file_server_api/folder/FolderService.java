package com.elleined.file_server_api.folder;

import com.elleined.file_server_api.exception.ResourceNotFoundException;
import jakarta.validation.constraints.NotNull;

import java.io.IOException;
import java.nio.file.Path;
import java.util.UUID;

public interface FolderService {
    UUID save() throws IOException;

    Path getByName(@NotNull UUID folder) throws IOException, ResourceNotFoundException;

    void delete(@NotNull UUID folder) throws IOException, ResourceNotFoundException;
}
