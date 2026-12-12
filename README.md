# Task Board

A small **Kanban-style task board** built with Spring Boot.
Create tasks, give them a priority and an assignee, and move them across
**To do → In progress → Done** — from the web page or through the REST API.

It runs as a single application and stores tasks in **PostgreSQL**, which is required.

## Features

- Web page (`/`) showing the board with three columns
- REST API with 4 endpoints (list/filter, create, change status, delete)
- Health check endpoint: `GET /health` (includes database status)
- Tasks are stored in PostgreSQL and survive restarts
- Structured **JSON logs** (one JSON object per line) with `INFO`, `WARN` and `ERROR` levels
- Automated tests against a real PostgreSQL started by Testcontainers (only Docker is needed)

## Requirements

- Java 17 or newer
- PostgreSQL (the included `compose.yaml` starts one with Docker)
- Docker, to run the tests
- No Maven install needed — the Maven wrapper (`mvnw`) is included

## Run

Start PostgreSQL (once). Copy `.env.example` to `.env` and choose a password first:

```bash
cp .env.example .env
docker compose up -d
```

The app reads the same `.env` file (environment variables override it). Start it:

```bash
./mvnw spring-boot:run          # Linux / macOS / Git Bash
mvnw.cmd spring-boot:run        # Windows CMD / PowerShell
```

Then open **http://localhost:8080** in a browser.

Or build a jar and run it:

```bash
./mvnw package
java -jar target/task-api-1.0.0.jar
```

### Configuration

| Environment variable | Default | Description |
|----------------------|---------|-------------|
| `PORT` | `8080` | HTTP port |
| `DB_URL` | `jdbc:postgresql://localhost:5432/taskboard` | JDBC URL of the PostgreSQL database |
| `DB_USERNAME` | — (required, from `.env` or the environment) | Database user |
| `DB_PASSWORD` | — (required, from `.env` or the environment) | Database password |

## API

| Method | Path | Description | Success |
|--------|------|-------------|---------|
| `GET` | `/health` | Application and database health | `200` |
| `GET` | `/api/tasks` | List tasks, highest priority first. Optional filter: `?status=TODO\|IN_PROGRESS\|DONE` | `200` |
| `POST` | `/api/tasks` | Create a task (starts in `TODO`) | `201` |
| `PATCH` | `/api/tasks/{id}/status` | Move a task to another column | `200` |
| `DELETE` | `/api/tasks/{id}` | Delete a task | `204` |

Errors: `400` for invalid input (blank title, unknown status/priority), `404` for an unknown task id.

A task looks like:

```json
{
  "id": 1,
  "title": "Fix login bug",
  "description": "Users cannot log in with uppercase emails",
  "status": "IN_PROGRESS",
  "priority": "HIGH",
  "assignee": "defne",
  "createdAt": "2026-12-12T10:15:30Z"
}
```

`priority` is `LOW`, `MEDIUM` (default) or `HIGH`. `description` and `assignee` are optional.

### Examples

```bash
curl http://localhost:8080/health

curl -X POST http://localhost:8080/api/tasks \
     -H "Content-Type: application/json" \
     -d '{"title": "Fix login bug", "priority": "HIGH", "assignee": "defne"}'

curl "http://localhost:8080/api/tasks?status=TODO"

curl -X PATCH http://localhost:8080/api/tasks/1/status \
     -H "Content-Type: application/json" \
     -d '{"status": "IN_PROGRESS"}'

curl -X DELETE http://localhost:8080/api/tasks/1
```

## Logging

Logs are written to the console as JSON (Spring Boot structured logging, Logstash format),
so they can be collected by tools such as Loki, ELK or CloudWatch.

| Level | When |
|-------|------|
| `INFO` | Successful requests (2xx/3xx); task created, moved or deleted |
| `WARN` | Client errors (4xx) such as unknown task or invalid input; moving a task to the status it already has |
| `ERROR` | Server errors (5xx) |

Every HTTP request produces one line with `httpMethod`, `path`, `status` and `durationMs` fields.
Business events carry their own fields (`taskId`, `fromStatus`, `toStatus`, …):

```json
{"@timestamp":"2026-12-12T10:15:30.123+03:00","message":"Task 1 moved from TODO to IN_PROGRESS","logger_name":"org.minijira.taskapi.task.TaskService","level":"INFO","taskId":1,"fromStatus":"TODO","toStatus":"IN_PROGRESS"}
{"@timestamp":"2026-12-12T10:15:31.456+03:00","message":"DELETE /api/tasks/42 -> 404 in 3 ms","logger_name":"org.minijira.taskapi.web.RequestLoggingFilter","level":"WARN","httpMethod":"DELETE","path":"/api/tasks/42","status":404,"durationMs":3}
```

## Tests

```bash
./mvnw test
```

The tests start a throwaway PostgreSQL container (Testcontainers, Docker must be running), start the whole application against it and call the API with MockMvc:
health check, creating tasks, moving them across the board, filtering, sorting, deleting, and 400/404 cases.

## Project structure

```
src/main/java/org/minijira/taskapi/
├── TaskApiApplication.java          # entry point
├── task/                            # Task entity, repository, service, controller, request/response types
└── web/                             # request logging filter, exception handler
src/main/resources/
├── application.yml                  # port, PostgreSQL connection, /health mapping, JSON logging
└── static/index.html                # the task board web page
src/test/java/.../TaskApiTest.java   # automated tests
compose.yaml                         # local PostgreSQL
.env.example                         # template for database credentials
```
