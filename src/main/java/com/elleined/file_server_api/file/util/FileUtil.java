package com.elleined.file_server_api.file.util;

import jakarta.validation.constraints.NotNull;
import org.apache.tika.mime.MimeTypeException;
import org.apache.tika.mime.MimeTypes;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.List;

@Service
public class FileUtil {

    public static final List<MediaType> ALLOWED_MIME_TYPES = List.of(
            MediaType.IMAGE_PNG,
            MediaType.IMAGE_JPEG,
            MediaType.APPLICATION_PDF
    );

    public String getFileExtension(@NotNull MediaType mediaType) throws MimeTypeException {
        String extension = MimeTypes.getDefaultMimeTypes()
                .forName(mediaType.toString())
                .getExtension();

        if (extension == null || extension.isEmpty() || !extension.startsWith(".")) {
            throw new MimeTypeException("No file extension registered for media type: " + mediaType);
        }

        return extension.substring(1);
    }

    public String checksum(@NotNull Path file) throws NoSuchAlgorithmException, IOException {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");

        try (InputStream is = Files.newInputStream(file)) {
            byte[] buffer = new byte[8192]; // 8kb per buffer read
            int bytesRead;

            while ((bytesRead = is.read(buffer)) != -1) {
                digest.update(buffer, 0, bytesRead);
            }
        }

        byte[] hash = digest.digest();
        return Base64.getUrlEncoder().withoutPadding().encodeToString(hash);
    }

    public StreamingResponseBody stream(@NotNull Path file) {
        return outputStream -> {
            try (InputStream inputStream = Files.newInputStream(file)) {
                inputStream.transferTo(outputStream);
            }
        };
    }
}
