# file-server-api

A RESTful File Server API built with Java 25 and Spring Boot 3.5. It manages UUID-scoped folders and file uploads/downloads with Apache Tika media-type detection, checksum verification, streaming responses, and virtual threads.

## Tech Stack

- **Language / Runtime:** Java 25 (Eclipse Temurin)
- **Framework:** Spring Boot 3.5.16 (Web, Validation, Actuator)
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
│   │   ├── .env                  # Local development environment overrides
│   │   └── .env.example          # Development environment template
│   └── prod/
│       ├── .env                  # Production environment & container variables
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

| Variable | Description | Default | Prod Example |
| :--- | :--- | :--- | :--- |
| `UPLOAD_PATH` | Directory path where uploaded folders/files are stored | `./src/main/resources/folder` | `/uploads` (fixed in Docker Compose) |
| `PORT` | HTTP server port | `8090` | `8091` |
| `MAX_FILE_SIZE` | Max multipart file and request size (falls back to `MAX_FILE_SIZE_IN_MB`) | `3MB` | `3MB` |
| `LOG_LEVEL` | Log level for `com.elleined.file_server_api` | `DEBUG` | `INFO` |
| `ALLOWED_ORIGINS` | Comma-separated CORS allowed origins | `http://localhost:4200,http://localhost:5173` | `http://localhost:4200,http://localhost:5173` |
| `SPRING_OPENAPI_ENABLED` | Enables OpenAPI docs and Swagger UI | `true` | `false` |

Additional variables in [deployment/prod/.env.example](deployment/prod/.env.example) used by Docker Compose:

| Variable | Description | Example |
| :--- | :--- | :--- |
| `TZ` | Container timezone | `Asia/Manila` |
| `CONTAINER_NAME` | Docker container name | `file-server-api` |
| `IMAGE_TAG` | Docker image tag for `elleined/file-server-api` | `latest` |
| `HOST_UPLOAD_PATH` | Host directory mounted into `/uploads` | `/path/to/fsa_uploads` |
| `UID` / `GID` | Optional container user/group IDs (defaults to `1000:1000`) | `1000` |
| `NETWORK_NAME` | Docker network name | `prod-fsa-network` |

## Setup & Running in Development Mode

Because [src/main/resources/application.properties](src/main/resources/application.properties) includes sensible development defaults, you can run the project immediately without setting environment variables first.

1. **Optional: Customize dev environment variables**
   Copy [deployment/dev/.env.example](deployment/dev/.env.example) to `deployment/dev/.env` if you want to override defaults (such as `PORT`, `UPLOAD_PATH`, or `ALLOWED_ORIGINS`).

2. **Prepare the upload directory**
   Ensure `./src/main/resources/folder` (or your custom `UPLOAD_PATH`) exists. On Linux/macOS, restrict its permissions to `rwx------`:
   ```bash
   mkdir -p ./src/main/resources/folder
   chmod 700 ./src/main/resources/folder
   ```

3. **Run the application**
   Run `FileServerApiApplication` from your IDE (e.g., IntelliJ IDEA) and load `deployment/dev/.env` in your Run Configuration.

4. **Verify it is running**
   - Health check: `http://localhost:8090/api/v2/fsa/actuator/health`
   - Swagger UI: `http://localhost:8090/api/v2/fsa/swagger-ui/index.html`

## Setup & Running in Production Mode (Docker)

1. **Configure production environment variables**
   Copy [deployment/prod/.env.example](deployment/prod/.env.example) to `deployment/prod/.env` and set your production values (`HOST_UPLOAD_PATH`, `PORT`, `ALLOWED_ORIGINS`, `IMAGE_TAG`, etc.).

2. **Prepare the host upload directory**
   Ensure `HOST_UPLOAD_PATH` exists on the host with `rwx------` permissions:
   ```bash
   mkdir -p /home/denielle/fsa_uploads
   chmod 700 /home/denielle/fsa_uploads
   ```

3. **Start the container**
   Run Docker Compose from the `deployment/prod` directory so it picks up `deployment/prod/.env`:
   ```bash
   cd deployment/prod
   docker compose up -d
   ```

4. **Check status and logs**
   ```bash
   docker compose ps
   docker compose logs -f
   ```
   Health check endpoint (using default prod `PORT=8091`): `http://localhost:8091/api/v2/fsa/actuator/health`

### Building the Docker Image Locally (Optional)

If you want to build a Docker image from local source instead of pulling `elleined/file-server-api:${IMAGE_TAG}`:

```bash
./gradlew bootJar
docker build -t elleined/file-server-api:local .
```

## Access API Endpoints Easily

- **Swagger UI** (available when `SPRING_OPENAPI_ENABLED=true`):
  - Dev (`PORT=8090`): [http://localhost:8090/api/v2/fsa/swagger-ui/index.html](http://localhost:8090/api/v2/fsa/swagger-ui/index.html)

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
