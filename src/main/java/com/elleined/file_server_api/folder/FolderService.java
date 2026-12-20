package com.elleined.file_server_api.folder;

import jakarta.validation.constraints.NotNull;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;

public interface FolderService {
    Optional<UUID> save() throws IOException;

    Optional<Path> getByName(@NotNull UUID folder) throws IOException;

    void delete(@NotNull UUID folder) throws IOException;
}
