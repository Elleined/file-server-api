# file-server-api

A RESTful File Server API built with Java 25 and Spring Boot 4.2. It manages UUID-scoped folders and file uploads/downloads with Apache Tika media-type detection, checksum verification, streaming responses, and virtual threads.

## Tech Stack

- **Language / Runtime:** Java 25 (Eclipse Temurin)
- **Framework:** Spring Boot 4.2.0 (WebMVC, Validation, Actuator)
- **Build Tool:** Gradle 9.9.4 (via Gradle Wrapper)
- **File Detection:** Apache Tika 3.4.0
- **API Docs:** Springdoc OpenAPI / Swagger UI
- **Static Analysis:** Error Prone + NullAway (enforced on `com.elleined` main sources)

## Prerequisites

- **JDK 25** (required for local development and Gradle builds)
- **Docker & Docker Compose** (required for production/containerized deployment)
- **Git**

> Gradle does not need to be installed globally; use the included `./gradlew` (Linux/macOS) or `gradlew.bat` (Windows) wrapper.

## Project Structure

```text
.
├── deployment/
│   ├── dev/
│   │   ├── .env                  # Local dev overrides (gitignored; copy from .env.example)
│   │   └── .env.example          # Development environment template
│   └── prod/
│       ├── .env                  # Prod env & container variables (gitignored; copy from .env.example)
│       ├── .env.example          # Production environment template
│       └── docker-compose.yaml   # Production Docker Compose setup
├── src/
│   ├── main/
│   │   ├── java/com/elleined/file_server_api/
│   │   └── resources/
│   │       ├── application.properties
│   │       └── folder/           # Default dev upload directory
│   └── test/java/                # Unit and integration tests
├── build.gradle
└── Dockerfile
```

## Configuration & Environment Variables

Application settings are configured in [src/main/resources/application.properties](src/main/resources/application.properties) with dev-ready defaults and can be overridden via environment variables:

| Variable | Description | Dev Default | Prod Example |
| :--- | :--- | :--- | :--- |
| `UPLOAD_PATH` | Directory where uploaded folders/files are stored (must exist, non-symlink) | `./src/main/resources/folder` | `/uploads` (fixed in Docker Compose) |
| `PORT` | HTTP server port | `8090` | `8091` |
| `MAX_FILE_SIZE` | Max multipart file and request size | `3MB` | `3MB` |
| `LOG_LEVEL` | Log level for `com.elleined.file_server_api` | `DEBUG` | `INFO` |
| `ALLOWED_ORIGINS` | Comma-separated CORS allowed origins | Common localhost ports (`3000`–`9000`) | Set to your prod frontend origin(s) |
| `ALLOWED_METHODS` | Comma-separated CORS allowed HTTP methods | `GET,POST,DELETE` | `GET,POST,DELETE` |
| `HEALTH_SHOW_DETAILS` | Actuator health endpoint detail visibility | `always` | `never` |
| `SPRING_OPENAPI_ENABLED` | Enables OpenAPI docs and Swagger UI | `true` | `false` |

Additional variables in [deployment/prod/.env.example](deployment/prod/.env.example) used by [docker-compose.yaml](deployment/prod/docker-compose.yaml):

| Variable | Description | Example / Default |
| :--- | :--- | :--- |
| `TZ` | Container timezone | `Asia/Manila` |
| `CONTAINER_NAME` | Docker container name | `file-server-api` |
| `IMAGE_TAG` | Docker image tag for `elleined/file-server-api` | `latest` |
| `HOST_UPLOAD_PATH` | **Required.** Host directory mounted into `/uploads` | `/path/to/fsa_uploads` |
| `UID` / `GID` | Container user/group IDs (match host owner of `HOST_UPLOAD_PATH`) | `1000` / `1000` |
| `NETWORK_NAME` | Docker network name | `prod-fsa-network` |

## Setup & Running in Development Mode

Because [src/main/resources/application.properties](src/main/resources/application.properties) includes working dev defaults (`PORT=8090`, `UPLOAD_PATH=./src/main/resources/folder`), you can start immediately without extra setup.

1. **Optional: Create your local `.env` file**
   Only needed if you want to override defaults (e.g., `PORT`, `UPLOAD_PATH`, `ALLOWED_ORIGINS`):
   ```bash
   # Linux / macOS
   cp deployment/dev/.env.example deployment/dev/.env
   ```
   ```powershell
   # Windows PowerShell
   Copy-Item deployment/dev/.env.example deployment/dev/.env
   ```

2. **Ensure the upload directory exists**
   The default `./src/main/resources/folder` is already present in the repository. If you point `UPLOAD_PATH` to a custom directory, create it first (the app uses `toRealPath(LinkOption.NOFOLLOW_LINKS)`, so the directory must exist and cannot be a symlink). On Linux/macOS, lock down permissions:
   ```bash
   mkdir -p ./src/main/resources/folder
   chmod 700 ./src/main/resources/folder
   ```

3. **Run the application from your IDE**
   - Open `FileServerApiApplication` (`src/main/java/com/elleined/file_server_api/FileServerApiApplication.java`) and run it using **JDK 25**.
   - If you created `deployment/dev/.env`, load it in your IDE Run Configuration (e.g., in IntelliJ IDEA: **Run/Debug Configurations** → **Modify options** → **Environment variables** / EnvFile plugin → select `deployment/dev/.env`).

4. **Verify it is running**
   - Health check (expects `{"status":"UP"}`): `http://localhost:8090/api/v2/fsa/actuator/health`
   - Swagger UI: `http://localhost:8090/api/v2/fsa/swagger-ui/index.html`

## Setup & Running in Production Mode (Docker)

1. **Create and configure `deployment/prod/.env`**
   ```bash
   cp deployment/prod/.env.example deployment/prod/.env
   ```
   Edit `deployment/prod/.env` and check these key values before starting:
   - `HOST_UPLOAD_PATH`: Real directory on the host machine (must exist, not a symlink).
   - `ALLOWED_ORIGINS`: Set to your actual production frontend URL(s).
   - `UID` / `GID`: Uncomment and set to match the host user owning `HOST_UPLOAD_PATH` (run `id -u` and `id -g` to check; defaults to `1000:1000`). The container runs as non-root with a read-only filesystem, so mismatched ownership will cause upload write errors.
   - `PORT` (`8091`), `IMAGE_TAG` (`latest` or a pinned release), and `SPRING_OPENAPI_ENABLED` (`false`).

2. **Prepare the host upload directory**
   Replace `/path/to/fsa_uploads` with your `HOST_UPLOAD_PATH`:
   ```bash
   mkdir -p /path/to/fsa_uploads
   chmod 700 /path/to/fsa_uploads
   ```

3. **Pull the image and start the container**
   Run Docker Compose from `deployment/prod` so it automatically reads `deployment/prod/.env`:
   ```bash
   cd deployment/prod
   docker compose pull
   docker compose up -d
   ```

4. **Verify status, health, and logs**
   ```bash
   docker compose ps
   docker compose logs -f
   ```
   Health check (default `PORT=8091`, expects `{"status":"UP"}`): `http://localhost:8091/api/v2/fsa/actuator/health`

5. **Common day-2 commands** (run from `deployment/prod`):
   - Stop: `docker compose down`
   - Update to newer image & restart: `docker compose pull && docker compose up -d`

## Access API Endpoints Easily

**Swagger UI** (dev, when `SPRING_OPENAPI_ENABLED=true`): [http://localhost:8090/api/v2/fsa/swagger-ui/index.html](http://localhost:8090/api/v2/fsa/swagger-ui/index.html)

## Java File Handling & Security Notes

### Folder & Path Operations
- **`toRealPath(LinkOption.NOFOLLOW_LINKS)`**
  - Automatically normalizes the path.
  - Automatically resolves the absolute path.
  - Prevents following symbolic links.
  - Verifies whether the file or folder exists and is accessible.
- **`getFileName()`**
  - Extracts only the last element of the path string, helping prevent path traversal payloads.
- **`normalize()`**
  - Normalizes the path by removing redundant `.` and `..` elements, helping prevent path traversal payloads.
- **`resolve(path)`**
  - Automatically inserts the appropriate path separator based on the underlying OS (`/` for Linux/macOS, `\` for Windows).

### Java NIO & File Representations
- **`Files`**: Utility class for performing operations such as moving, copying, deleting, reading, and writing on `Path` objects.
- **`Paths`**: Utility class for creating `Path` objects.
- **`Path`**: Represents a file or directory path.
- **`File`**: Represents a file (legacy `java.io` API).
- **`MultipartFile`**: Represents an uploaded file (Spring Boot-specific).

### Apache Tika & MIME Types
- Used to detect the actual content of a file rather than relying solely on its extension.
- **`MimeType` (Spring Boot)**: Represents the MIME type or media type of a file.
- **`MimeTypes` (Apache Tika)**: Maintains a list of valid, known MIME types / media types and retrieves the associated file extension based on a given MIME type.

### Security: Using a UUID as the File Name
1. Prevents path traversal attacks.
2. Eliminates file name injection.
3. Prevents information disclosure.
4. Prevents enumeration attacks.
5. Eliminates file system conflicts.
6. Prevents social engineering attacks.
7. Eliminates the need for manual validation checks covering items 1 through 6.
8. Requires less code and is easier to unit test.
9. Leaves fewer edge cases to handle.

---

## Code Quality

[![Quality gate status](https://sonarcloud.io/api/project_badges/measure?project=Elleined_file-server-api&metric=alert_status)](https://sonarcloud.io/summary/new_code?id=Elleined_file-server-api)
[![Security Rating](https://sonarcloud.io/api/project_badges/measure?project=Elleined_file-server-api&metric=security_rating)](https://sonarcloud.io/summary/overall?id=Elleined_file-server-api)
[![Reliability Rating](https://sonarcloud.io/api/project_badges/measure?project=Elleined_file-server-api&metric=reliability_rating)](https://sonarcloud.io/summary/overall?id=Elleined_file-server-api)
[![Maintainability Rating](https://sonarcloud.io/api/project_badges/measure?project=Elleined_file-server-api&metric=sqale_rating)](https://sonarcloud.io/summary/overall?id=Elleined_file-server-api)
