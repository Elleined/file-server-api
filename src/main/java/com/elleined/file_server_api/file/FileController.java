package com.elleined.file_server_api.file;

import com.elleined.file_server_api.exception.FileServerAPIException;
import com.elleined.file_server_api.exception.ResourceNotFoundException;
import com.elleined.file_server_api.file.util.FileUtil;
import org.apache.tika.mime.MimeTypeException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.UUID;

@RestController
@RequestMapping("/folders/{folder}/files")
public class FileController {
    private final FileService fileService;
    private final FileUtil fileUtil;

    public FileController(FileService fileService, FileUtil fileUtil) {
        this.fileService = fileService;
        this.fileUtil = fileUtil;
    }

    @PostMapping
    public FileDTO save(@PathVariable("folder") UUID folder,
                        @RequestPart("file") MultipartFile file) throws IOException, NoSuchAlgorithmException, FileServerAPIException, ResourceNotFoundException, MimeTypeException {

        return fileService.save(folder, file);
    }

    @GetMapping("/{file}")
    public ResponseEntity<StreamingResponseBody> getByUUID(@PathVariable("folder") UUID folder,
                                                           @PathVariable("file") UUID file) throws IOException, FileServerAPIException, ResourceNotFoundException, MimeTypeException {

        FileEntity fetchedFile = fileService.getByUUID(folder, file)
                .orElseThrow(() -> new ResourceNotFoundException(this.message(folder, file)));
        StreamingResponseBody response = fileUtil.stream(fetchedFile.filePath());
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, fetchedFile.getContentDisposition())
                .contentType(MediaType.parseMediaType(fetchedFile.mediaType()))
                .body(response);
    }

    @GetMapping("/{file}/verify")
    public boolean isChecksumMatched(@PathVariable("folder") UUID folder,
                                     @PathVariable("file") UUID file,
                                     @RequestParam("checksum") String checksum) throws IOException, NoSuchAlgorithmException, FileServerAPIException, ResourceNotFoundException, MimeTypeException {

        FileEntity fetchedFile = fileService.getByUUID(folder, file)
                .orElseThrow(() -> new ResourceNotFoundException(this.message(folder, file)));
        String fetchedFileChecksum = fileUtil.checksum(fetchedFile.filePath());

        return MessageDigest.isEqual(
                fetchedFileChecksum.getBytes(StandardCharsets.UTF_8),
                checksum.getBytes(StandardCharsets.UTF_8)
        );
    }

    @DeleteMapping("/{file}")
    public void delete(@PathVariable("folder") UUID folder,
                       @PathVariable("file") UUID file) throws IOException, MimeTypeException, FileServerAPIException, ResourceNotFoundException {

        FileEntity fetchedFile = fileService.getByUUID(folder, file)
                .orElseThrow(() -> new ResourceNotFoundException(this.message(folder, file)));
        fileService.delete(fetchedFile.filePath());
    }

    private String message(UUID folder,
                           UUID file) {
        return "File " + file + " not found in folder " + folder;
    }
}
