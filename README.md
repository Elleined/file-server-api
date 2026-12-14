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
| `UPLOAD_PATH` | Directory path where uploaded folders/files are stored | `./src/main/resources/folder` | `/uploads` |
| `PORT` | HTTP server port | `8099` | `8085` |
| `MAX_FILE_SIZE` | Max multipart file and request size (falls back to `MAX_FILE_SIZE_IN_MB`) | `3MB` | `3MB` |
| `LOG_LEVEL` | Log level for `com.elleined.file_server_api` | `DEBUG` | `INFO` |
| `ALLOWED_ORIGINS` | Comma-separated CORS allowed origins | `http://localhost:4200,http://localhost:5173` | `http://localhost:4200,http://localhost:5173` |
| `SPRING_OPENAPI_ENABLED` | Enables OpenAPI docs and Swagger UI | `true` | `false` |

Additional variables in [deployment/prod/.env.example](deployment/prod/.env.example) used by Docker Compose:

| Variable | Description | Example |
| :--- | :--- | :--- |
| `TZ` | Container timezone | `Asia/Manila` |
| `CONTAINER_NAME` | Docker container name | `file-server-api` |
| `IMAGE_TAG` | Docker image tag for `elleined/file-server-api` | `v2.0.1` |
| `HOST_UPLOAD_PATH` | Host directory mounted into `UPLOAD_PATH` | `/path/to/fsa_uploads` |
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
   - **Using an IDE (e.g., IntelliJ IDEA):**
     Run `FileServerApiApplication` directly (optionally load `deployment/dev/.env` in your Run Configuration).
   - **Using the terminal (Linux/macOS):**
     ```bash
     # Zero-config run using defaults:
     ./gradlew bootRun

     # Or load overrides from deployment/dev/.env first:
     set -a && source deployment/dev/.env && set +a
     ./gradlew bootRun
     ```
   - **Using the terminal (Windows PowerShell):**
     ```powershell
     # Zero-config run using defaults:
     .\gradlew.bat bootRun

     # Or load overrides from deployment/dev/.env first:
     Get-Content deployment/dev/.env | Where-Object { $_ -and $_ -notmatch '^#' } | ForEach-Object { $k, $v = $_ -split '=', 2; [Environment]::SetEnvironmentVariable($k, $v, 'Process') }
     .\gradlew.bat bootRun
     ```

4. **Verify it is running**
   - Health check: `http://localhost:8099/api/v2/fsa/actuator/health`
   - Swagger UI: `http://localhost:8099/api/v2/fsa/swagger-ui/index.html`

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
   Health check endpoint (using default prod `PORT=8085`): `http://localhost:8085/api/v2/fsa/actuator/health`

### Building the Docker Image Locally (Optional)

If you want to build a Docker image from local source instead of pulling `elleined/file-server-api:${IMAGE_TAG}`:

```bash
./gradlew bootJar
docker build -t elleined/file-server-api:local .
```

## Build & Test

Run the full Gradle build (compiles with Error Prone / NullAway and runs all unit & integration tests):

```bash
# Linux / macOS
./gradlew build

# Windows
.\gradlew.bat build
```

To run only the test suite:

```bash
./gradlew test
```

## API Overview

All endpoints are served under the `/api/v2/fsa` context path:

- **Folders**
  - `POST /api/v2/fsa/folders` — Create a new UUID folder
  - `DELETE /api/v2/fsa/folders/{folder}` — Delete a folder
- **Files**
  - `POST /api/v2/fsa/folders/{folder}/files` — Upload a file (`multipart/form-data`, field `file`)
  - `GET /api/v2/fsa/folders/{folder}/files/{file}` — Stream/download a file
  - `GET /api/v2/fsa/folders/{folder}/files/{file}/verify?checksum={checksum}` — Verify file checksum
  - `DELETE /api/v2/fsa/folders/{folder}/files/{file}` — Delete a file
- **Actuator**
  - `GET /api/v2/fsa/actuator/health`
  - `GET /api/v2/fsa/actuator/info`

## Access API Endpoints Easily

1. **Swagger UI** (available when `SPRING_OPENAPI_ENABLED=true`):
   - Dev (`PORT=8099`): [http://localhost:8099/api/v2/fsa/swagger-ui/index.html](http://localhost:8099/api/v2/fsa/swagger-ui/index.html)
   - Prod (`PORT=8085`, if enabled): [http://localhost:8085/api/v2/fsa/swagger-ui/index.html](http://localhost:8085/api/v2/fsa/swagger-ui/index.html)
2. **Postman:** [File Server API Collection](https://www.postman.com/voltesiv/workspace/file-server-api/collection/26932885-6a94afb7-fb7c-460c-bb45-6a372f7a763d?action=share&creator=26932885&active-environment=26932885-8ec50e78-6db0-416e-9f27-24a50886824f)
