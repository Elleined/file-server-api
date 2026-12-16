# Project Brief: file-server-api

## Overview

`file-server-api` is a lightweight, stateless RESTful file storage microservice built with Java 25 and Spring Boot 4.2.0. It provides UUID-scoped folder management, content-verified file uploads, streaming downloads, and SHA-256 checksum verification backed directly by the local filesystem—with no database required.

## Goals & Capabilities

- **UUID-Scoped Storage:** Organize uploaded files under server-generated UUID folder directories and UUID filenames.
- **Content-Verified Uploads:** Inspect uploaded byte streams with Apache Tika rather than trusting client-supplied filenames or extensions. Currently supported MIME types are `image/png`, `image/jpeg`, and `application/pdf`.
- **Image Flattening:** Re-encode uploaded images through `ImageIO` (`FileFlattener`) before writing to disk.
- **Streaming Downloads & Checksums:** Stream files over HTTP using `StreamingResponseBody` with `inline` disposition for images and `attachment` disposition for PDFs, and verify file integrity with URL-safe Base64 SHA-256 checksums.
- **High-Concurrency I/O:** Enable Spring Boot virtual threads (`spring.threads.virtual.enabled=true`) for request handling.
- **Operational Readiness:** Expose Actuator `health` and `info` endpoints, toggleable Swagger UI / OpenAPI docs, and hardened Docker Compose production deployment.

## API Surface

Base servlet context path: `/api/v2/fsa`

| Method | Path | Purpose |
| :--- | :--- | :--- |
| `POST` | `/folders` | Create a new UUID folder and return its UUID string |
| `DELETE` | `/folders/{folder}` | Delete an empty UUID folder |
| `POST` | `/folders/{folder}/files` | Upload multipart `file`, detect MIME type, save, and return `FileDTO` |
| `GET` | `/folders/{folder}/files/{file}` | Stream file contents with detected `Content-Type` and `Content-Disposition` |
| `GET` | `/folders/{folder}/files/{file}/verify` | Compare `checksum` query param against the stored file's SHA-256 digest (`boolean`) |
| `DELETE` | `/folders/{folder}/files/{file}` | Delete a stored file |
| `GET` | `/actuator/health` | Service health check |
| `GET` | `/actuator/info` | Application info endpoint |

## Security & Design Constraints

- **No Database:** Folder and file lookup is filesystem-based; filenames are `<uuid>.<ext>` inside `<upload-path>/<folder-uuid>/`.
- **Path & Symlink Safety:** `UPLOAD_PATH` and resolved folder paths use `toRealPath(LinkOption.NOFOLLOW_LINKS)` and `normalize()`. The upload root directory must exist before startup and must not be a symlink.
- **No Built-In Auth:** Designed to sit behind an API gateway or private network, with origin access controlled via `ALLOWED_ORIGINS` (`GET`, `POST`, `DELETE` CORS policy).
- **Hardened Runtime:** Production deployment (`deployment/prod/docker-compose.yaml`) runs non-root (`UID:GID`), read-only root filesystem, `cap_drop: [ALL]`, `no-new-privileges:true`, a `tmpfs` `/tmp`, and a single bind-mounted `/uploads` volume.

## Tech Stack

- **Runtime:** Java 25 (Eclipse Temurin)
- **Framework:** Spring Boot 4.2.0 (`webmvc`, `validation`, `actuator`)
- **Build & Analysis:** Gradle 9.9.4 (wrapper), Error Prone 4.4.0, NullAway 0.14.4, JSpecify 1.0.1 (transitive via `spring-core`)
- **Media Detection & Docs:** Apache Tika 3.4.0, Springdoc OpenAPI 3.3.0
- **Testing:** JUnit 5, Spring Boot Test (`MockMvc`, `@SpringBootTest`), AssertJ
