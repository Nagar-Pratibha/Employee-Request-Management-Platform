# Employee Request Management Platform

A web application where employees submit administrative requests, such as **Leave** and **Work From Home**, and their managers approve or reject them, replacing email-based approvals.

## Features

- **Requests**: submit, edit (while pending) and cancel Leave / WFH requests, with overlap detection.
- **Hierarchical approvals**: each request goes to the employee's current manager, at any level of the organisation. The approver is fixed at submission, and each request is decided exactly once, even under concurrent clicks.
- **Privacy**: colleagues see only who is away and when. Reasons and manager comments are visible only to the owner, the assigned approver and authorized HR.
- **Notifications**: in-app notifications for new, updated, cancelled and decided requests, plus reminders for long-pending approvals. Delivery is reliable (transactional outbox with retries). Nothing is ever auto-approved.
- **Audit trail**: append-only audit log and approval history, protected by database triggers.
- **Administration**: manage employees, managers (with cycle detection), roles and active status.
- **Security**: session login with BCrypt passwords, CSRF protection, role-based access (EMPLOYEE, MANAGER, HR, ADMIN), and RFC 7807 error responses without internal details.

## Tech stack

| Layer | Technology |
|---|---|
| Frontend | Next.js 16 (App Router), React 19, TypeScript |
| Backend | Java 21, Spring Boot 3.5, Spring Security, Spring Data JPA / Hibernate |
| Database | PostgreSQL 16, migrations with Flyway |
| Testing | JUnit 5, Mockito, Spring MockMvc, embedded PostgreSQL |
| Tooling | Docker / Docker Compose, Postman collection |

## Project structure

```
backend/                Spring Boot API
  src/main/java/.../    employee, request, approval, notification, audit, security, config, common
  src/main/resources/   application.yml, Flyway migrations (db/migration)
  src/test/java/.../    unit and integration tests, local dev launcher
frontend/               Next.js UI (src/app pages, src/components, src/lib API client)
postman/                API collection
docker-compose.yml      PostgreSQL + API + UI
.env.example            configuration template (copy to .env)
```

## Getting started

All configuration comes from environment variables. Copy the template and fill in your own values:

```bash
cp .env.example .env
```

`.env` is ignored by Git. Never commit real values.

### Option A: Docker Compose

Requires Docker.

```bash
docker compose up --build
```

Open http://localhost:3000.

- **Empty production-style database:** set `BOOTSTRAP_ADMIN_EMAIL` and `BOOTSTRAP_ADMIN_PASSWORD` in `.env`, then sign in with them.
- **Sample data:** set `SPRING_PROFILES_ACTIVE=demo` and `DEMO_PASSWORD` in `.env`, then sign in as `adam.admin@example.com` (or any demo account below) with that password.

To start again with an empty database, run `docker compose down -v`.

### Option B: local development, no database install

Requires JDK 21 and Node.js 20+. The dev launcher starts the API with an embedded PostgreSQL and the demo data.

```bash
# Terminal 1: API on http://localhost:8080
cd backend
DEMO_PASSWORD='<choose-a-password>' ./mvnw spring-boot:test-run
# PowerShell: $env:DEMO_PASSWORD="<choose-a-password>"; .\mvnw.cmd spring-boot:test-run

# Terminal 2: UI on http://localhost:3000 (proxies /api to :8080)
cd frontend
npm install
npm run dev
```

The embedded database is stored in `backend/target/dev-postgres`. Demo data is seeded only once. To wipe it and seed again (for example after changing `DEMO_PASSWORD`), also set `DEMO_RESET=true`.

### Option C: your own PostgreSQL

```sql
CREATE USER erm_app WITH PASSWORD '<strong-password>';
CREATE DATABASE employee_requests OWNER erm_app;
```

```bash
cd backend
export DB_URL=jdbc:postgresql://localhost:5432/employee_requests
export DB_USERNAME=erm_app DB_PASSWORD='<strong-password>'
export BOOTSTRAP_ADMIN_EMAIL='<admin-email>' BOOTSTRAP_ADMIN_PASSWORD='<at-least-12-characters>'
./mvnw spring-boot:run
```

Flyway creates the schema on first start.

### Demo data

The `demo` profile seeds a sample organisation of 21 employees and 28 requests covering every status, with dates relative to today. It is for local evaluation only. Every demo account uses the password you set in `DEMO_PASSWORD`.

| Account | Role |
|---|---|
| `adam.admin@example.com` | Admin |
| `diana.director@example.com`, `sam.senior@example.com` | Senior managers |
| `mia.manager@example.com`, `omar.khan@example.com`, `nina.rossi@example.com` | Team managers (pending approvals) |
| `hana.hr@example.com`, `grace.lee@example.com` | HR |
| `alice.employee@example.com`, `bob.employee@example.com` | Employees in Mia's team |
| `victor.newman@example.com` | Employee without a manager (cannot submit) |
| `tom.former@example.com` | Deactivated (cannot log in) |

## Configuration

| Variable | Default | Description |
|---|---|---|
| `DB_URL` | `jdbc:postgresql://localhost:5432/employee_requests` | JDBC URL |
| `DB_USERNAME` | `erm_app` | Database user (use a dedicated, non-superuser account) |
| `DB_PASSWORD` | **required** | Database password |
| `BOOTSTRAP_ADMIN_EMAIL`, `BOOTSTRAP_ADMIN_PASSWORD` | empty | First admin account. Used only while there are no employees. Password must be at least 12 characters. |
| `BOOTSTRAP_ADMIN_NAME`, `BOOTSTRAP_ADMIN_EMPLOYEE_CODE` | `Administrator`, `ADMIN001` | Details of the first admin |
| `SPRING_PROFILES_ACTIVE` | empty | `demo` seeds sample data. Never use it in production. |
| `DEMO_PASSWORD` | required with `demo` | Password for all demo accounts |
| `SECURE_COOKIES` | `false` | Set to `true` when served over HTTPS |
| `SESSION_TIMEOUT` | `30m` | Idle session timeout |
| `PRIVATE_DETAIL_ROLES` | `HR` | Roles allowed to read private request details |
| `REMINDER_PENDING_AFTER`, `REMINDER_REPEAT_INTERVAL` | `48h`, `24h` | Reminder timing |
| `OUTBOX_POLL_INTERVAL_MS`, `OUTBOX_MAX_RETRIES`, `OUTBOX_BATCH_SIZE` | `5000`, `5`, `50` | Notification delivery |
| `SERVER_PORT` | `8080` | API port |
| `BACKEND_URL` (frontend, build time) | `http://localhost:8080` | Where the UI proxies `/api` |

## Deployment

1. **Database:** provision PostgreSQL 16 and a dedicated database user. Store its password in your platform's secret manager, not in files.
2. **Backend:** build the image from `backend/Dockerfile`. It runs as a non-root user. Provide `DB_URL`, `DB_USERNAME` and `DB_PASSWORD`, plus `BOOTSTRAP_ADMIN_EMAIL` and `BOOTSTRAP_ADMIN_PASSWORD` for the first start only. Flyway applies migrations automatically.
3. **Frontend:** build the image from `frontend/Dockerfile` with `--build-arg BACKEND_URL=<internal API URL>`. The UI serves the app and proxies `/api`, so the API does not need to be public.
4. **HTTPS:** put a TLS-terminating reverse proxy or load balancer in front of the frontend and set `SECURE_COOKIES=true`.
5. **After the first login:** remove the `BOOTSTRAP_ADMIN_*` variables and create the real accounts from the admin screens.

Production checklist:

- [ ] `SPRING_PROFILES_ACTIVE` does **not** contain `demo`
- [ ] Strong, unique `DB_PASSWORD` and `BOOTSTRAP_ADMIN_PASSWORD` from a secret store
- [ ] `SECURE_COOKIES=true` behind HTTPS
- [ ] Only the frontend is publicly reachable; the API and database are private
- [ ] Database backups are configured

Only `/actuator/health` and `/actuator/info` are exposed, without details.

## API

All endpoints are under `/api` and require a signed-in session, except the CSRF and login endpoints. State-changing calls need the `X-XSRF-TOKEN` header; the UI and the Postman collection send it automatically.

| Method | Endpoint | Purpose |
|---|---|---|
| GET | `/api/auth/csrf` | CSRF token |
| POST | `/api/auth/login`, `/api/auth/logout` | Sign in / out |
| GET | `/api/auth/me`, `/api/employees/me`, `/api/employees/team` | Current user, profile, team |
| GET | `/api/request-types` | Request types |
| POST | `/api/requests` | Submit a request |
| GET | `/api/requests/my`, `/api/requests/summary` | Own requests, dashboard counters |
| GET | `/api/requests/public` | Team calendar (no private fields) |
| GET / PUT | `/api/requests/{id}` | Private details / edit own pending request |
| PATCH | `/api/requests/{id}/cancel` | Cancel own pending request |
| GET | `/api/requests/{id}/history` | Request timeline |
| GET | `/api/manager/requests`, `/api/manager/requests/pending` | Assigned requests |
| POST | `/api/manager/requests/{id}/approve`, `/reject` | Decide |
| GET | `/api/notifications`, `/api/notifications/unread-count` | Notifications |
| PATCH | `/api/notifications/{id}/read`, `/api/notifications/read-all` | Mark as read |
| GET / POST | `/api/admin/employees` | List / create employees (ADMIN) |
| PUT | `/api/admin/employees/{id}/manager`, `/roles`, `/status` | Manage employees (ADMIN) |
| GET | `/api/admin/audit-logs` | Audit trail (ADMIN, HR) |

To use the Postman collection in `postman/`, set the `email` and `password` collection variables to an account, run **Auth / CSRF token**, then **Login**.

## Testing

```bash
cd backend
./mvnw test          # unit + integration tests against an embedded PostgreSQL

cd frontend
npm run typecheck
npm run build
```
