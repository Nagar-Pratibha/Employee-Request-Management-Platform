# Employee Request Management Platform

The platform lets employees submit administrative requests, such as **Leave** and **Work From Home**, through one application instead of relying on email. Managers approve or reject them on a dashboard.

This is an implementation of the MVP defined in [`Request_Management.txt`](Request_Management.txt) (Database Design & ER Document v2.0).

| Layer | Technology |
|---|---|
| Frontend | Next.js 16 (App Router) + TypeScript |
| Backend | Java 21, Spring Boot 3.5, Spring Security, Spring Data JPA / Hibernate, Jakarta Validation |
| Database | PostgreSQL 16, schema managed by **Flyway** (Hibernate `ddl-auto=validate`) |
| Testing | JUnit 5, Mockito, Spring MockMvc, real PostgreSQL via embedded binaries |
| API testing | Postman collection in [`postman/`](postman/) |
| Containers | Dockerfiles + `docker-compose.yml` |

---

## Quick start

### Option A: Docker (recommended)

```bash
docker compose up --build
```

Open **http://localhost:3000**. The compose file enables the `demo` profile, which seeds a sample organisation.

### Option B: local, without Docker or a PostgreSQL install

Requires JDK 21 and Node 20+.

```bash
# terminal 1: API on :8080 with an embedded PostgreSQL (data in backend/target/dev-postgres)
cd backend
./mvnw spring-boot:test-run        # Windows: mvnw.cmd spring-boot:test-run

# terminal 2: UI on :3000 (proxies /api to :8080)
cd frontend
npm install
npm run dev
```

> **Use `spring-boot:test-run`, not `spring-boot:run`**, unless you have your own PostgreSQL
> running (Option C). `spring-boot:run` (or running `EmployeePlatformApplication` from an IDE)
> connects to `localhost:5432` and fails at startup if no database is there (see Troubleshooting).
> To run from an IDE without a database, run `TestEmployeePlatformApplication` (under `src/test/java`).

### Option C: your own PostgreSQL

Requires PostgreSQL 16 with a database `employee_requests` and an application user, for example:

```sql
CREATE USER erm_app WITH PASSWORD 'change-me';
CREATE DATABASE employee_requests OWNER erm_app;
```

```bash
cd backend
DB_URL=jdbc:postgresql://localhost:5432/employee_requests DB_USERNAME=erm_app DB_PASSWORD=... \
SPRING_PROFILES_ACTIVE=demo ./mvnw spring-boot:run
```

### Demo data (`demo` profile only, every password is `REDACTED_DEMO_PASSWORD`)

The demo seeder (`config/DemoDataSeeder.java`) creates 21 employees and 28 requests. Dates are relative to today, so the data always looks current. Every request has the matching approval history, audit entries and notifications.

```
Diana Director   diana.director@example.com   MANAGER   top of hierarchy
├─ Sam Senior     sam.senior@example.com       MANAGER   Head of Engineering
│  ├─ Mia Manager  mia.manager@example.com     MANAGER   team: Alice, Bob, Priya, Rahul, Chen
│  └─ Omar Khan    omar.khan@example.com       MANAGER   team: Sofia, Liam, Aisha
├─ Nina Rossi     nina.rossi@example.com       MANAGER   Operations: Karan, Emma, Yuki, Tom
├─ Hana HR        hana.hr@example.com          HR
└─ Grace Lee      grace.lee@example.com        HR
Adam Admin        adam.admin@example.com       ADMIN     no manager
Victor Newman     victor.newman@example.com    EMPLOYEE  new joiner, no manager yet
```

Other employees log in as `firstname.lastname@example.com`, for example `alice.employee@`, `bob.employee@`, `priya.sharma@`, `rahul.verma@`, `chen.wei@`, `sofia.garcia@`, `liam.brown@`, `aisha.patel@`, `karan.mehta@`, `emma.wilson@` and `yuki.tanaka@`.

What the data includes:

| Scenario | Where to see it |
|---|---|
| Pending approvals, some edited, some several days old (reminders fire) | Mia, Omar, Nina, Sam, Diana → **Approvals** |
| People away or working from home today | Dashboard → *Away or remote today* |
| Approved, rejected (with comments) and cancelled history | Alice, Rahul, Karan → **My requests** |
| Re-org: Chen moved from Omar to Mia, and his old request still shows Omar as approver | Chen → **My requests**; Admin → **Audit log** |
| An employee with no manager cannot submit a request | Victor → **New request** |
| An inactive account cannot log in | `tom.former@example.com` |
| Private reasons are hidden from colleagues | Bob → **Team calendar** vs. Mia → request details |

The seeder runs only when the `employees` table is empty. To start over with fresh demo data:

```powershell
# PowerShell
$env:DEMO_RESET="true"; .\mvnw.cmd spring-boot:test-run; Remove-Item Env:DEMO_RESET
```
```bash
# bash / Git Bash
DEMO_RESET=true ./mvnw spring-boot:test-run
```

With Docker, run `docker compose down -v` to delete the database volume.

Try this: sign in as Alice and submit a leave request. Sign in as Bob and check the team calendar: Bob sees the dates but not the reason. Sign in as Mia and approve it. Then sign in as Alice again and read the notification.

---

## How the requirements are implemented

### Business rules (doc section 2)

| Rule | Implementation |
|---|---|
| Self-referencing hierarchy, unlimited levels | `employees.manager_id` → `employees.id`. `HierarchyValidator` walks the chain and rejects circular relationships. |
| Approver = current manager, frozen at submission | `RequestService.resolveApprover` stores `assigned_approver_id`. The column is `updatable=false` and is left out of the edit query. Changing a manager later (admin API) does not affect existing requests. |
| Manager's own request goes to *their* manager | Same rule applies at every level. The DB check `chk_request_not_self_approved` adds a second guard. |
| No manager means a clear error | HTTP 422: *"You do not have a reporting manager assigned…"* |
| Edit only own PENDING requests; only type, dates and reason are editable | Guarded `UPDATE … WHERE id AND employee_id AND status='PENDING' AND version=?` (doc 8.1). Unknown JSON fields such as `assignedApproverId`, `status` or `employeeId` are rejected with 400. |
| Approved, rejected and cancelled requests are read-only | Guarded updates return 0 rows, so the API returns 409. |
| Only the assigned manager decides, exactly once | Guarded `UPDATE … WHERE assigned_approver_id=? AND status='PENDING'` (doc 8.2/8.3). Then a unique `approval_history.request_id`. Concurrent attempts: exactly one wins, the rest get 409. |
| Status update + history + audit + outbox in one transaction | `ApprovalService.decide` is `@Transactional`. Audit and outbox writes use `Propagation.MANDATORY`. |
| Public vs private data | Separate `PublicRequestDto` (name, type, dates, status) and `PrivateRequestDto`. The public endpoint never serialises private fields. |
| Private access: owner, assigned approver, authorized HR/Admin | `RequestAccessPolicy`. The policy roles are configurable via `app.access.private-detail-roles` (default `HR`). ADMIN has no default access (doc section 9). |
| No automatic approval | Reminders only create notifications. No code path changes status without a manager decision. |

### Database (doc sections 5–8, 13)

The Flyway migrations in `backend/src/main/resources/db/migration` match the document's structure:

- `V1`–`V7`: the nine MVP tables, constraints, indexes and reference data, exactly as specified.
- `V8__add_employee_credentials.sql`: the document does not say where login credentials live. This adds a nullable BCrypt `password_hash` column to `employees` without adding a table. It can be dropped when SSO arrives.
- `V9__protect_audit_and_approval_history.sql`: triggers that reject `UPDATE`/`DELETE` on `audit_logs` and `approval_history`, so these records cannot be silently changed (doc 5.6, 5.8, 15.7). The repositories for these tables also expose only insert and read methods.

### Notifications and reliability (doc section 11)

1. Business transactions write a `notification_outbox` row (`OutboxService`).
2. `OutboxProcessor` runs every 5 s (configurable). It claims `PENDING` events with `FOR UPDATE SKIP LOCKED`, which is safe across multiple instances. It creates the in-app `notifications`, calls any `NotificationChannel` beans (an e-mail placeholder that only logs), and marks events `SENT`.
3. On failure it increments `retry_count` and returns the event to `PENDING`. After `app.outbox.max-retries` it marks the event `FAILED`. The approval itself is already committed.
4. Events stuck in `PROCESSING` after a crash go back to `PENDING` on startup.
5. `ReminderService` sends `PENDING_REMINDER` to approvers of requests pending longer than `app.reminder.pending-after` (default 48 h). It sends at most one reminder per `app.reminder.repeat-interval`.

Notification messages and audit metadata never contain reason text or manager comments.

### Security (doc section 15)

- Session-based Spring Security login. The session cookie is HttpOnly and SameSite=Lax, and the session id rotates on login.
- CSRF protection uses an `XSRF-TOKEN` cookie plus the `X-XSRF-TOKEN` header. The frontend handles this automatically.
- The employee identity always comes from the security context and is never taken from request payloads.
- RBAC at URL level: `/api/manager/**` requires MANAGER, and `/api/admin/**` requires ADMIN (audit log: ADMIN or HR). Resource-level checks (owner, assigned approver) live in the services.
- The principal is re-read from the database on each request, so deactivation and role changes take effect immediately.
- BCrypt passwords, uniform login error messages, pagination with a max page size of 100, and no stack traces in error responses (RFC 7807 problem JSON).
- The app uses an application-specific database account (`erm_app`). Hibernate does not manage the schema.

---

## REST API

All endpoints are under `/api` and need an authenticated session unless noted otherwise. The endpoints in doc section 10 are all implemented. A few supporting endpoints were added (marked ➕).

| Method | Endpoint | Purpose |
|---|---|---|
| GET | `/api/auth/csrf` ➕ | Get the CSRF token (public) |
| POST | `/api/auth/login` | Authenticate (public) |
| POST | `/api/auth/logout` | End the session |
| GET | `/api/auth/me` | Authenticated user |
| GET | `/api/employees/me` | Own profile |
| GET | `/api/employees/team` | Manager, peers, direct reports |
| GET | `/api/request-types` ➕ | Active request types |
| POST | `/api/requests` | Submit a request |
| GET | `/api/requests/my` | Own requests (`?status=&page=&size=`) |
| GET | `/api/requests/summary` ➕ | Dashboard counters |
| GET | `/api/requests/public` | Public view (`?from=&to=&type=&status=&employee=`) |
| GET | `/api/requests/{id}` | Private details (authorized users only) |
| PUT | `/api/requests/{id}` | Edit own pending request (requires `version`) |
| PATCH | `/api/requests/{id}/cancel` | Cancel own pending request |
| GET | `/api/requests/{id}/history` | Timeline (authorized users only) |
| GET | `/api/manager/requests` | Requests assigned to me (`?status=`) |
| GET | `/api/manager/requests/pending` | My pending approvals |
| POST | `/api/manager/requests/{id}/approve` | Approve (`{"comments": "..."}` optional) |
| POST | `/api/manager/requests/{id}/reject` | Reject |
| GET | `/api/notifications` | My notifications (`?unreadOnly=`) |
| GET | `/api/notifications/unread-count` ➕ | Badge counter |
| PATCH | `/api/notifications/{id}/read` | Mark as read |
| PATCH | `/api/notifications/read-all` ➕ | Mark all as read |
| GET/POST | `/api/admin/employees` ➕ | List / create employees (ADMIN) |
| PUT | `/api/admin/employees/{id}/manager` ➕ | Change manager, with cycle check (audited as `EMPLOYEE_MANAGER_CHANGED`) |
| PUT | `/api/admin/employees/{id}/roles` ➕ | Change roles |
| PUT | `/api/admin/employees/{id}/status` ➕ | Activate or deactivate |
| GET | `/api/admin/audit-logs` ➕ | Read-only audit trail (ADMIN, HR) |

Error responses use HTTP status codes: 400 validation, 401 unauthenticated, 403 forbidden, 404 not found, 409 state/version conflict, 422 business rule.

---

## Tests

```bash
cd backend
./mvnw test
```

The integration tests run against a real PostgreSQL started from embedded binaries (no Docker needed), using the production Flyway migrations. Every scenario in doc section 14 is covered:

| Scenario (doc section 14) | Test |
|---|---|
| Submit Leave / WFH → PENDING | `RequestWorkflowIntegrationTest.submitLeave / submitWfh` |
| Employee has no manager → clear error | `…noManager` |
| Manager submits own → assigned to their manager | `…managerSubmitsOwn` |
| Edit own pending / approved / another's / change approver | `…editOwnPending / editApproved / editOthers / changeProtectedFields` |
| Assigned / unassigned manager approves, self-approval | `ApprovalWorkflowIntegrationTest.assignedManagerApproves / unassignedManager / selfApproval` |
| Two simultaneous approvals → one succeeds | `…concurrentDecisions` (6 parallel threads) |
| Approval / rejection history created | `…assignedManagerApproves / rejection` |
| Manager change keeps existing approver | `RequestWorkflowIntegrationTest.managerChangeKeepsApprover` |
| Other employee views public request → no reason | `PrivacyIntegrationTest.publicViewHasNoPrivateFields` |
| Unauthorized user reads manager comments → denied | `…unauthorizedCommentsDenied` |
| Notification delivery fails → event kept for retry | `NotificationIntegrationTest.deliveryFailureIsRetried` |
| Employee modifies audit history → denied | `AuditIntegrityIntegrationTest.*` (API and database triggers) |

Additional tests cover optimistic locking, cancellation, overlap detection, reminders (no auto-approval), CSRF, login/logout, circular hierarchy, deactivation, plus Mockito unit tests for `ApprovalService` and `HierarchyValidator`.

The frontend has no automated tests yet. Its checks are type-checking and a production build:

```bash
cd frontend
npm run typecheck
npm run build
```

---

## Configuration

| Property / env var | Default | Meaning |
|---|---|---|
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | local `erm_app` | Database connection |
| `SPRING_PROFILES_ACTIVE=demo` | off | Seed demo organisation (never in production) |
| `PRIVATE_DETAIL_ROLES` | `HR` | Roles allowed to read private request details per company policy |
| `OUTBOX_POLL_INTERVAL_MS`, `OUTBOX_MAX_RETRIES`, `OUTBOX_BATCH_SIZE` | 5000 / 5 / 50 | Outbox worker and retry policy |
| `REMINDER_PENDING_AFTER`, `REMINDER_REPEAT_INTERVAL`, `REMINDER_CHECK_INTERVAL_MS` | 48h / 24h / 3600000 | Reminder timing |
| `SECURE_COOKIES` | false | Set to `true` behind HTTPS |
| `SESSION_TIMEOUT` | 30m | Idle session timeout |
| `BACKEND_URL` (frontend, build time) | `http://localhost:8080` | API target for the Next.js proxy |

---

## Troubleshooting

| Symptom | Cause / fix |
|---|---|
| `Error starting Tomcat context … Cannot resolve reference to bean 'jpaSharedEM_entityManagerFactory'` | The database is unreachable. The real cause is the last `Caused by:` line, usually `Connection to localhost:5432 refused`. Start PostgreSQL and check `DB_URL`/`DB_USERNAME`/`DB_PASSWORD`, or use `./mvnw spring-boot:test-run` (embedded database). |
| `Port 8080 was already in use` | Another backend instance is still running. Stop it, or set `SERVER_PORT`. |
| Embedded database fails to start on port 54329 | A previous `test-run` did not shut down cleanly. Stop the leftover `postgres.exe`, or delete `backend/target/dev-postgres` (this also deletes demo data). |
| Login works but actions return 403 | A missing CSRF token. Use the UI or the Postman collection, which send `X-XSRF-TOKEN` automatically. |

## Project structure

```
backend/                         Spring Boot modular monolith
  src/main/java/com/example/employeeplatform/
    employee/   entity, repository, service, controller, dto   (hierarchy, profiles, admin)
    request/    entity, repository, service, controller, dto, enums
    approval/   entity, repository, service, controller, dto
    notification/ entity, repository, service, scheduler, controller, dto (outbox, reminders)
    audit/      entity, repository, service, controller
    security/   Spring Security config, principal, access policy, auth API
    config/     properties, clock, demo seeder
    common/     exceptions, error handling, paging
  src/main/resources/db/migration/   Flyway V1–V9
frontend/                        Next.js + TypeScript UI
  src/app/        pages (login, dashboard, requests, team calendar, approvals, notifications, admin)
  src/components/ shared UI (shell, forms, dialogs, tables)
  src/lib/        API client (CSRF aware), types, formatting
postman/                         API collection
docker-compose.yml
```

## Out of scope for the MVP (as specified)

Attachments, approval delegation, multi-stage approvals, attendance corrections, late-login/early-logout requests, shift changes and comp-off are not implemented. The schema leaves room for them (doc section 16).

> The platform must receive the necessary company HR/IT authorization before its records replace the existing email-based approval process.
