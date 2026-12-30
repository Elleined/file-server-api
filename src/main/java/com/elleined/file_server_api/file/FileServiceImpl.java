package com.elleined.file_server_api.file;

import com.elleined.file_server_api.exception.FileServerAPIException;
import com.elleined.file_server_api.exception.ResourceNotFoundException;
import com.elleined.file_server_api.file.util.FileUtil;
import com.elleined.file_server_api.folder.FolderService;
import org.apache.tika.Tika;
import org.apache.tika.mime.MimeTypeException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.NoSuchAlgorithmException;
import java.util.Optional;
import java.util.UUID;

import static com.elleined.file_server_api.file.util.FileUtil.ALLOWED_MIME_TYPES;

@Service
@Validated
public class FileServiceImpl implements FileService {
    private static final Logger log = LoggerFactory.getLogger(FileServiceImpl.class);
    private static final int DETECT_MARK_LIMIT = 65_536;

    private final FolderService folderService;
    private final FileUtil fileUtil;
    private final Tika tika;

    public FileServiceImpl(FolderService folderService, FileUtil fileUtil, Tika tika) {
        this.folderService = folderService;
        this.fileUtil = fileUtil;
        this.tika = tika;
    }

    @Override
    public FileDTO save(UUID folder,
                        MultipartFile file) throws NoSuchAlgorithmException, IOException, MimeTypeException, FileServerAPIException, ResourceNotFoundException {

        try (InputStream uploadStream = new BufferedInputStream(file.getInputStream(), DETECT_MARK_LIMIT)) {
            uploadStream.mark(DETECT_MARK_LIMIT);
            MediaType realMediaType = MediaType.parseMediaType(tika.detect(uploadStream));
            uploadStream.reset();

            if (!ALLOWED_MIME_TYPES.contains(realMediaType)) {
                throw new FileServerAPIException("File upload failed! only the following mime types are allowed: " + ALLOWED_MIME_TYPES);
            }

            UUID fileId = UUID.randomUUID();
            String realExtension = fileUtil.getFileExtension(realMediaType);
            String fileName = fileId + "." + realExtension;

            Path folderPath = folderService.getByName(folder);
            Path filePath = folderPath.resolve(fileName).normalize();

            Files.copy(uploadStream, filePath, StandardCopyOption.REPLACE_EXISTING);

            String checksum;
            try {
                checksum = fileUtil.checksum(filePath);
            } catch (IOException | NoSuchAlgorithmException ex) {
                Files.deleteIfExists(filePath);
                throw ex;
            }

            log.info("File saved successfully: {}", fileName);
            return new FileDTO(folder, fileId, realExtension, realMediaType, checksum);
        }
    }

    @Override
    public Optional<FileEntity> getByUUID(UUID folder,
                                          UUID file) throws IOException, MimeTypeException, ResourceNotFoundException {

        Path folderPath = folderService.getByName(folder);
        String expectedPrefix = file + ".";

        try (DirectoryStream<Path> filePaths = Files.newDirectoryStream(folderPath)) {
            for (Path filePath : filePaths) {
                if (filePath.getFileName().toString().startsWith(expectedPrefix)) {
                    MediaType mediaType = MediaType.parseMediaType(tika.detect(filePath));
                    String extension = fileUtil.getFileExtension(mediaType);
                    return Optional.of(new FileEntity(filePath, file, extension, mediaType));
                }
            }
        }
        return Optional.empty();
    }

    @Override
    public void delete(Path file) throws IOException {
        Files.delete(file);
        log.info("File deleted successfully {}", file);
    }
}
