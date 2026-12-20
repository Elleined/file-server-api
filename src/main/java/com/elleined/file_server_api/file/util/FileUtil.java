package com.elleined.file_server_api.file.util;

import jakarta.validation.constraints.NotNull;
import org.apache.tika.mime.MimeTypeException;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.io.IOException;
import java.nio.file.Path;
import java.security.NoSuchAlgorithmException;
import java.util.List;

public interface FileUtil {

    List<MediaType> ALLOWED_MIME_TYPES = List.of(
            MediaType.IMAGE_PNG,
            MediaType.IMAGE_JPEG,
            MediaType.APPLICATION_PDF
    );

    String getFileExtension(@NotNull MediaType mediaType) throws MimeTypeException;

    String checksum(@NotNull Path file) throws NoSuchAlgorithmException, IOException;

    StreamingResponseBody stream(@NotNull Path file);
}
