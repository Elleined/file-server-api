# AGENTS.md

Guidance for coding agents working in `file-server-api`.

## Project Context

`file-server-api` is a Java 25 / Spring Boot 4.2.0 REST service for UUID-scoped folder and file storage on disk (no database). See [BRIEF.md](BRIEF.md) for the product summary and [README.md](README.md) for setup and deployment details.

## Build, Test & Verification

Always use the Gradle wrapper and verify changes compile cleanly with Error Prone and NullAway before finishing:

- **Linux / macOS:** `./gradlew build --no-daemon`
- **Windows:** `.\gradlew.bat build --no-daemon`
- **Tests only:** `./gradlew test` (or `.\gradlew.bat test`)

### Static Analysis Rules

- `build.gradle` enforces **Error Prone** and **NullAway** (`CheckSeverity.ERROR`) on `com.elleined` main sources (`src/main/java`).
- NullAway is disabled for `*Test*` compile tasks (`src/test/java`).
- `org.jspecify:jspecify` is available transitively via `spring-core` (Spring Framework 7 is JSpecify-annotated) if explicit nullability annotations are needed; there is no explicit dependency in `build.gradle`.

## Architecture & Package Layout

Root package: `com.elleined.file_server_api`

- `FileServerApiApplication.java` — Spring Boot entrypoint.
- `config/`
  - `ApplicationConfig` — defines the Apache `Tika` bean.
  - `CORSConfig` — configures CORS mappings from `allowed-origins` and `allowed-methods` (`List<String>`).
- `exception/`
  - `FileServerAPIException` — domain exception for file validation/processing failures (`400 Bad Request`).
  - `ResourceNotFoundException` — domain exception for missing folders/files (`404 Not Found`).
  - `ExceptionController` — `@RestControllerAdvice` returning RFC 9457 `ProblemDetail` directly (no logger) and consolidating handlers by HTTP status: `ResourceNotFoundException` → `404`, `DirectoryNotEmptyException` → `409`, `FileServerAPIException`/`BindException`/`ConstraintViolationException` → `400`, and `IOException`/`TikaException` (including missing `UPLOAD_PATH` root) → `500` with generic messages.
- `folder/` & `folder/util/`
  - `FolderController` (`/folders`)
  - `FolderService` / `FolderServiceImpl`
  - `FolderUtil` (concrete service resolving `upload-path`)
- `file/` & `file/util/`
  - `FileController` (`/folders/{folder}/files`)
  - `FileService` / `FileServiceImpl`
  - `FileDTO` (API JSON response record with snake_case `@JsonProperty` fields)
  - `FileEntity` (internal record carrying `Path`, `UUID`, extension, media type, and `Content-Disposition` helper)
  - `FileUtil` (concrete service with Tika extension lookup, 8KB-buffered SHA-256 Base64 URL checksum, `StreamingResponseBody`)

## Key Invariants & Conventions

- **Path Safety:** Never accept or concatenate arbitrary user-supplied filenames or path segments. Folder and file identifiers are `UUID`s; resolve filesystem paths with `.normalize()` and `.toRealPath(LinkOption.NOFOLLOW_LINKS)`.
- **Content Verification:** Detect media types from file contents via `Tika` rather than filename extensions. Keep `ALLOWED_MIME_TYPES` updated when adding new supported file types.
- **Streaming & Memory Bounds:** Read/write files via `InputStream` / `StreamingResponseBody` (`transferTo` / buffered reads of `8192` bytes). Remember the production container runs with a 512M memory limit and read-only root filesystem.
- **API & Config Contract:**
  - Base path is `/api/v2/fsa` (`server.servlet.context-path` in `src/main/resources/application.properties`).
  - Keep environment variable names (`PORT`, `UPLOAD_PATH`, `MAX_FILE_SIZE`, `LOG_LEVEL`, `ALLOWED_ORIGINS`, `ALLOWED_METHODS`, `HEALTH_SHOW_DETAILS`, `SPRING_OPENAPI_ENABLED`) aligned across `src/main/resources/application.properties`, `src/test/resources/application.properties`, `deployment/dev/.env.example`, `deployment/prod/.env.example`, `deployment/prod/docker-compose.yaml`, and `README.md`.
- **Docker & CI Packaging:**
  - `.github/workflows/ci.yml` runs `./gradlew build --no-daemon` on PRs and pushes to `main`, then builds and pushes `elleined/file-server-api:latest` on pushes to `main`.
  - `Dockerfile` copies `build/libs/file-server-api.jar` and `.dockerignore` ignores everything except `!/build/libs/file-server-api.jar`. Do not change the JAR output path/name without updating both.
- **Test Hygiene:** Integration tests write to `./src/test/resources/folder` (`src/test/resources/application.properties`). `.gitignore` excludes contents under `src/main/resources/folder/**` and `src/test/resources/folder/**` except `.git-keep` / `.gitkeep`. Clean up or avoid committing generated files there.
- **Code Style:** Prefer constructor injection, Java records for immutable payloads (`FileDTO`, `FileEntity`), and Conventional Commits (`feat:`, `fix:`, `chore:`, `docs:`, `test:`).

## Local Project Skills

Project-scoped agent skills are installed under `.agents/skills/` (tracked in `skills-lock.json`):
- `java-springboot`
- `java-junit`
- `spring-boot-testing`
- `spring-boot-openapi-documentation`
- `springboot-security`

Consult the relevant `SKILL.md` in `.agents/skills/` when adding Spring Boot endpoints, tests, OpenAPI docs, or security changes.
