# Plataforma de Portabilidade de Convênios de Desconto em Folha

A small platform that acts as the **new creditor** in the portability of payroll-deduction agreements. The beneficiary
authorizes the platform (opt-in), the platform reads the beneficiary's discount schedule at the **Central de Convênios**,
the user selects installments and a destination account, and the platform requests the portability and follows its
outcome until the Central confirms or rejects it.

- **Backend:** Java 17, Spring Boot 3.5, PostgreSQL, Flyway
- **Frontend:** React 19 + TypeScript (Vite)
- **Central de Convênios:** the Node simulator provided with the challenge (`simulator/mock-central.js`, unmodified)

---

## 1. Architecture and complete flow

```
┌────────────┐  /api   ┌─────────────────────────────┐  HTTP   ┌────────────────────────┐
│  React UI  │ ──────▶ │  Spring Boot backend        │ ──────▶ │  Central de Convênios  │
│  (Vite)    │ ◀────── │  authorization · schedule · │ ◀────── │  (simulator, port 4000)│
└────────────┘         │  operation · central        │         └────────────────────────┘
                       └──────────────┬──────────────┘
                                      │ JPA / Flyway
                                 ┌────▼─────┐
                                 │PostgreSQL│
                                 └──────────┘
```

The backend is organized **by feature** (`authorization/`, `schedule/`, `operation/`) plus two cross-cutting packages:

- `central/` is the **anti-corruption layer**. It is the only place that knows the Central's contract (Portuguese field
  names such as `parcelaId`, `valor`, `protocolo`, and its status codes). The rest of the code uses English domain types.
- `common/` holds the global error handler (RFC 7807 `ProblemDetail`) and small shared helpers.

### Flow

1. **Authorization (opt-in).** `POST /api/authorizations` registers the beneficiary at the Central
   (`POST /autorizacoes`) and stores the result. One authorization per beneficiary; repeating the call returns the stored one.
2. **Schedule.** `GET /api/beneficiaries/{id}/schedule` requires an authorization, reads the schedule at the Central
   (`GET /beneficiarios/{id}/agenda`) and marks each installment as available or not for portability.
3. **Portability request.** `POST /api/portability-operations` with an `Idempotency-Key` header. The backend validates the
   selection against the Central schedule, stores the operation, and then submits it to the Central.
4. **Status tracking.** `GET /api/portability-operations/{id}`. While the operation is `PENDING`, the backend asks the Central
   for the outcome. The UI polls every 2 seconds until the status is final.
5. **Coming back after a reload.** The browser keeps nothing, so a returning beneficiary types the ID and presses
   **"Continuar com a autorização existente"** ("Continue with existing authorization") (no new consent, nothing is registered again and the Central is not called).
   The UI then reads `GET /api/portability-operations?beneficiaryId=...` and shows one operation again: an unresolved one
   (`REQUESTED`, `PENDING`, `UNCERTAIN`) if there is any, otherwise the most recent. `PENDING` goes back to the normal
   polling; `UNCERTAIN` shows the pending-confirmation notice with no new attempt. Restoring is read-only: it never submits
   anything and never changes reservations.

### API summary

| Endpoint | Purpose | Main responses |
|---|---|---|
| `POST /api/authorizations` | Opt-in | 201 created, 200 already existed, 400 invalid, 503/502 Central error |
| `GET /api/authorizations/{id}` | Read the existing authorization (read-only, never calls the Central) | 200, 422 not authorized |
| `GET /api/beneficiaries/{id}/schedule` | Schedule with availability | 200, 422 not authorized, 503/502 |
| `POST /api/portability-operations` | Request portability (`Idempotency-Key` required) | 202 created, 200 replay, 400, 409 (key reused with other data, or installments not eligible), 503/502 |
| `GET /api/portability-operations/{id}` | Operation and status | 200, 404 |
| `GET /api/portability-operations?beneficiaryId=` | The beneficiary's operations, newest first, up to 20 (read-only, no Central call) | 200 (`[]` when none), 400 |

Errors always have the same shape: `{ "title", "status", "detail", ... }` (RFC 7807), with extra fields when useful
(`operationId`, `operationStatus`, `installmentIds`).

---

## 2. Technologies and libraries

| Technology | Why | Alternative considered |
|---|---|---|
| Spring Boot 3.5 (Web, Data JPA, Validation) | Required stack; fast to build a clear REST API | — |
| `RestClient` (Spring 6.1) | Synchronous, built in, simple timeouts | `WebClient` would add WebFlux for no benefit; `RestTemplate` is in maintenance |
| PostgreSQL + Flyway | Reproducible, reviewable schema (`db/migration`) | `ddl-auto=update` is faster but opaque |
| `ProblemDetail` (built in) | Standard error shape with no extra library | Custom error DTO |
| JUnit 5, Mockito, MockMvc, `MockRestServiceServer` | Included in `spring-boot-starter-test`; covers services, controllers and the Central contract | Testcontainers (not used, see limitations) |
| React 19 + TypeScript + Vite | Required stack; small and fast | — |
| Native `fetch`, no router, no state library | The flow is a single page of steps; less code to maintain | React Query, React Router |
| oxlint | Fast linting that ships with the Vite template | ESLint |

No dependency was added without a concrete use.

---

## 3. Running locally

The application does **not** depend on Docker. Docker is only an optional shortcut for the database (section 3.2).

**Requirements:** Java 17, Node.js 20.19+ or 22.12+ (required by Vite 8), PostgreSQL 14+.

**Shell:** the commands below are written for **Git Bash** (the Bash terminal integrated in IntelliJ IDEA and VS Code on
Windows); they also work on Linux and macOS. Every terminal starts in the **project root** (the folder that contains
`backend/`, `frontend/` and `simulator/`).

### 3.1 Local execution (main path)

1. **Database** (once). In `psql` as a superuser:

   ```sql
   CREATE ROLE payroll LOGIN PASSWORD 'payroll';
   CREATE DATABASE payroll_portability OWNER payroll;
   ```

   These are example development values. The backend reads `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, `DB_PASSWORD`,
   `CENTRAL_BASE_URL` and `SERVER_PORT` from the environment; the defaults match the values above (`SERVER_PORT` defaults to
   `8080`; if you change it, also change the `/api` proxy target in `frontend/vite.config.ts`).

   Flyway creates the tables on the first start.

   `.env.example` only lists the database and `CENTRAL_BASE_URL` variables with reference values. **Spring Boot does not load
   it automatically**: the file is not read by the backend, so to override a default you must export the variable in the
   terminal that starts the backend (for example `DB_PORT=5433 ./mvnw spring-boot:run`, as in section 3.2). With the defaults,
   nothing needs to be exported.

2. **Start the three processes, each one in its own terminal** (three separate terminal tabs, all left running):

   **Terminal 1: Central simulator** (port 4000)

   ```bash
   node simulator/mock-central.js
   ```

   **Terminal 2: backend** (port 8080)

   ```bash
   cd backend
   ./mvnw spring-boot:run
   ```

   **Terminal 3: frontend** (port 5173, proxies `/api` to the backend)

   ```bash
   cd frontend
   npm install
   npm run dev
   ```

3. Open <http://localhost:5173>.

**Test data from the simulator:**

| Beneficiary | Behaviour |
|---|---|
| `BEN001` | Installments `P001`, `P002`; portability is **confirmed** about 5 seconds after the request |
| `BEN002` | Installment `P010`; portability is **rejected** ("limite de margem consignável") |
| `BEN_ERRO` | Authorized normally; its schedule is **empty**. The Central answers 503 only to portability requests, which cannot be reached from the UI (see limitations) |

To see the "Central unavailable" behaviour, authorize `BEN001` or `BEN002`, **stop the simulator** (Ctrl+C in its terminal) and press
**Atualizar** on the discount schedule (or request a portability). The screen shows "Central indisponível". Start the simulator
again with `node simulator/mock-central.js` (from the project root) or `node mock-central.js` (from `simulator/`).

**Seeing the `BEN_ERRO` scenario.** In `simulator/mock-central.js`, `BEN_ERRO` is only special for the portability request
(`POST /operacoes-portabilidade`). With the simulator running, call it directly (Git Bash):

```bash
curl -i -X POST http://localhost:4000/operacoes-portabilidade \
  -H "Content-Type: application/json" \
  -d '{"beneficiarioId":"BEN_ERRO"}'
```

The simulator answers `HTTP/1.1 503 Service Unavailable` with `{"erro":"Central indisponível no momento (simulado). Tente novamente."}`.

- **Why the screen never shows it:** for `BEN_ERRO` the simulator's schedule (`GET /beneficiarios/BEN_ERRO/agenda`) is an empty
  list, so there is no installment to select and the portability request is never sent. The backend also refuses to send one:
  it only accepts installments that exist in the Central schedule, so requesting an invented installment for `BEN_ERRO` returns
  `409` without calling the Central.
- **This is not the same as stopping the simulator.** Stopping it tests an unreachable Central (connection refused, on any
  call). The `503` above is the Central answering, and only to the portability request; the backend marks that operation `FAILED`.
  Both paths are covered by automated tests (`CentralClientTest`, `CentralUnavailableIntegrationTest`).

**Running the scenarios again.** Stopping and restarting every process does **not** give a clean slate:

- **PostgreSQL keeps its data.** Authorizations and operations survive restarts. After `BEN001` is confirmed, `P001` and `P002`
  stay reserved ("Em portabilidade") and cannot be requested again; the schedule then shows "Nenhuma parcela disponível".
  `BEN002` can be repeated as many times as you like, because a rejection releases its installment.
- **The simulator keeps its operations in memory.** Restarting it forgets every protocol: an operation still `PENDING` becomes
  `UNCERTAIN` (`404` from the Central) the next time it is read.

To start over, empty the tables with the backend stopped (database `payroll_portability`, user `payroll`):

```sql
TRUNCATE portability_operation_installment, portability_operation, beneficiary_authorization RESTART IDENTITY CASCADE;
```

With the Docker database, `docker compose down -v` followed by `docker compose up -d` does the same (Flyway recreates the tables
on the next backend start).

### 3.2 Running with Docker (optional alternative)

Docker starts **only PostgreSQL** (image `postgres:16-alpine`), published on host port **5433** so it does not clash with a
local PostgreSQL on 5432. The simulator, the backend and the frontend still run locally, **each one in its own terminal**,
exactly as in 3.1. Only the backend terminal changes: it needs `DB_PORT=5433`.

**Terminal 0 (any terminal, once, from the project root): database container**

```bash
docker compose up -d
```

Wait until `docker ps` shows the container `payroll-portability-db` as `healthy`.

**Terminal 1: Central simulator** (unchanged)

```bash
node simulator/mock-central.js
```

**Terminal 2: backend, with the database on port 5433**

```bash
cd backend
DB_PORT=5433 ./mvnw spring-boot:run
```

`DB_PORT=5433` written before the command applies **only to that process**: it is not saved in the terminal or in any
file. Without it the backend uses port 5432, which may be a different (local) PostgreSQL that happens to have the same
database name and user.

**Terminal 3: frontend** (unchanged)

```bash
cd frontend
npm install
npm run dev
```

To confirm the backend is really using the container, connect to `localhost:5433` (database `payroll_portability`, user
`payroll`, password `payroll`, the example values from `docker-compose.yml`) with `psql` or any SQL client: after the backend
starts, the tables `beneficiary_authorization`, `portability_operation`, `portability_operation_installment` and
`flyway_schema_history` exist there, and new authorizations and operations are stored there.

To stop the database without losing data: `docker compose stop`. (`docker compose down -v` deletes the data volume.)

> **Validated** on Windows 11 with Docker Desktop (Docker 27.2): the container becomes healthy; the backend with
> `DB_PORT=5433` applies the Flyway migrations to it; and an authorization, a portability request and its confirmation
> were stored in the container database, with the local PostgreSQL on 5432 left untouched.

### 3.3 Tests

```bash
cd backend
./mvnw test
cd ../frontend
npm run lint
npm run build
```

The backend tests do not use a database, so they do not depend on Docker or on PostgreSQL.

---

## 4. Integration with the Central simulator

The simulator is used **as provided** (copied from the challenge, not changed). Reading its code showed behaviours that shaped the design:

| Central endpoint | Behaviour that matters |
|---|---|
| `POST /autorizacoes` | Ignores the body and returns `201 { autorizacaoId }` |
| `GET /beneficiarios/{id}/agenda` | Returns installments with status `ABERTA`; unknown beneficiary returns `200 []` |
| `POST /operacoes-portabilidade` | Uses **only** `beneficiarioId`; `BEN_ERRO` returns `503`; otherwise `202 { protocolo }` |
| `GET /operacoes-portabilidade/{protocolo}` | `204` + `Retry-After: 2` for the first 5 seconds, then `200 { status, motivoRejeicao }`; unknown protocol `404` |

Consequences:

- **The Central receives only `beneficiarioId` in the portability request.** Installments and the destination account are
  validated and stored in our database, linked to the protocol. A test compares the JSON sent to the Central in strict mode,
  so any extra field fails the build.
- **The Central does not validate authorization or installments, and never changes the status of an installment.** The backend is
  the source of truth: it requires an authorization before showing a schedule, re-reads the schedule when a portability
  is requested (it never trusts what the browser sends) and blocks installments already used by another operation.
- **The simulator keeps its state in memory.** If it restarts, protocols that were valid become `404`. The backend treats
  this as an *unknown outcome*, never as a failure (section 7).
- **Timeouts:** connect 2 s, read 5 s (`application.yml`).

---

## 5. Idempotency and fingerprint

The Central has no idempotency of its own, so duplicates must be prevented **before** calling it.

- The client sends an `Idempotency-Key` that identifies one *intent*. The React form generates it with
  `crypto.randomUUID()`, keeps it while the data is the same (double click, retry after a network error) and creates a new one
  when the data changes.
- The backend computes a **fingerprint** (SHA-256) of the normalized request: beneficiary id (trimmed, upper case),
  installment ids (trimmed, de-duplicated, sorted) and destination account. `ben001` + `[P002, P001]` has the same fingerprint as
  `BEN001` + `[P001, P002]`, because it is the same intent.
- The key and fingerprint are stored with a **`UNIQUE` constraint on `idempotency_key`**.

| Situation | Result |
|---|---|
| New key | Operation created, Central called once |
| Same key, same data | Existing operation returned (`200`), **the Central is not called again** |
| Same key, different data | `409 Conflict` |
| Same key sent concurrently | Both receive the same operation; one row in the database |

How concurrency is handled (`PortabilityService`):

1. The operation is saved as `REQUESTED` **before** calling the Central ("insert-first"), so at most one call is made per key.
2. The reservation runs in a transaction that locks the beneficiary's authorization row (`SELECT ... FOR UPDATE`).
   Concurrent requests of the same beneficiary are serialized: the second one sees the first one's key and reserved installments.
3. The transaction **ends before the HTTP call**, so no database lock or connection is held while waiting for the Central.
4. The unique constraint is a last safety net.

Installments are reserved while an operation is `REQUESTED`, `PENDING`, `CONFIRMED` or `UNCERTAIN`. The rule lives in one
place (`BeneficiarySchedule.isAvailable`) and is used both to build the schedule shown in the UI and to validate the request.

---

## 6. Operation states

```mermaid
stateDiagram-v2
    [*] --> REQUESTED: saved locally
    REQUESTED --> PENDING: Central accepted (protocol received)
    REQUESTED --> FAILED: Central certainly did not process it
    REQUESTED --> UNCERTAIN: timeout / connection lost / unexpected answer
    PENDING --> CONFIRMED: Central confirmed
    PENDING --> REJECTED: Central rejected (reason stored)
    PENDING --> UNCERTAIN: Central no longer knows the protocol (404)
```

| State | Meaning | Installments | New attempt |
|---|---|---|---|
| `REQUESTED` | Stored locally, submission to the Central in progress | Reserved | — |
| `PENDING` | Accepted by the Central, waiting for its decision | Reserved | — |
| `CONFIRMED` | Confirmed by the Central | Reserved | — |
| `REJECTED` | Rejected by the Central, with its reason | **Released** | Allowed (new request) |
| `FAILED` | Proven that the Central did **not** process the request | **Released** | Allowed, with a **new** key |
| `UNCERTAIN` | The Central **may** have processed it; we do not know | **Reserved** | **Not offered** |

---

## 7. Failure handling

**Principle: never resubmit automatically, and never call something a failure without proof.**
Because the Central has no idempotency, a retry after an inconclusive answer could create a duplicate there.

| What happened when submitting | State | Why |
|---|---|---|
| Connection refused, unknown host, connect timeout | `FAILED` | Nothing reached the Central |
| Central answered `503` | `FAILED` | The challenge simulator explicitly answers `503` when it does not process the request (see the note below) |
| Read timeout, connection lost mid-request, other `5xx` | `UNCERTAIN` | The request may have been processed |
| `202` without a protocol, unreadable body | `UNCERTAIN` | The Central may have registered it |

> **Note:** this classification follows the explicit behavior of the challenge simulator. A production integration would
> need a documented guarantee from the external system. An HTTP `503` alone does not prove, in every system, that no
> operation was processed.

- **Same key after a failure** returns the stored operation without calling the Central. A new attempt after `FAILED` needs
  an explicit user action ("Iniciar nova tentativa", in the Portuguese UI), which creates a new key. After `UNCERTAIN` the UI shows the operation as
  "Outcome uncertain / pending confirmation" and does **not** offer a new attempt; a new key on the same installments gets `409`.
- **Status tracking:** `204` keeps the operation `PENDING`; `200` moves it to `CONFIRMED` or `REJECTED`. A `404` for a protocol
  the Central itself gave us means it **lost** the operation (for example, the simulator restarted), so the operation becomes
  `UNCERTAIN` and keeps its installments reserved. It is never marked `FAILED`.
- **Central unavailable while reading the status:** the last known state is returned; reading a status never fails because
  the Central is down.
- **Errors shown to the user:** every error has the same shape with a clear message. Unexpected exceptions return a generic
  `500` message; details stay in the server log.

---

## 8. Tests

**Backend: 90 automated tests, 0 failures** (`./mvnw test`).

| Class | Tests | What it covers |
|---|---|---|
| `CentralClientTest` | 22 | Exact body sent to the Central, parsing, `BigDecimal` precision, `204/200/404` status handling, timeout vs. refused connection vs. connection lost, `503` vs. other `5xx`, malformed JSON |
| `PortabilityServiceTest` | 16 | Idempotency (same key, other data, concurrent key), eligibility, reservation under lock, `FAILED` vs. `UNCERTAIN`, no resubmission |
| `OperationTrackingServiceTest` | 10 | All status transitions, `404` → `UNCERTAIN`, Central down while tracking, read-only listing (no Central call, no writes) |
| `PortabilityOperationControllerTest` | 17 | HTTP codes, validation messages, `ProblemDetail` fields, unexpected error without internal details, operations listing |
| `AuthorizationServiceTest` / `AuthorizationControllerTest` | 6 / 6 | Opt-in, repetition, concurrency, validation, read-only lookup that never calls the Central |
| `ScheduleServiceTest` / `ScheduleControllerTest` | 4 / 5 | Authorization required, availability rules, unknown status |
| `CentralUnavailableIntegrationTest` | 2 | Real `CentralClient` + services against a local HTTP stub of the simulator (database faked): `503` on submission → `FAILED`, installments released, one call only, same key does not resubmit; `BEN_ERRO` empty schedule + invented installment → `409`, Central never called |
| `PortabilityRequestTest` | 2 | Fingerprint normalization |

**Manual scenarios with the provided simulator** (UI in Portuguese):

| Scenario | What was checked | Result |
|---|---|---|
| `BEN001` | Authorization, schedule with two installments, selection, portability request, confirmation after about 5 seconds | Validated |
| `BEN002` | Authorization, installment `P010`, portability request, rejection by business rule ("limite de margem consignável"); a rejection does **not** mean the authorization was denied, and the installment is released | Validated |
| `BEN_ERRO` | Authorization and an empty schedule ("Nenhuma parcela futura encontrada") | Validated |
| Central unavailable (connection failure) | Simulator stopped after loading the schedule: **Atualizar** shows the "Central indisponível" error (connection refused, answered by the backend with HTTP 503 and translated by the frontend). This is **not** the `503` the simulator returns for `BEN_ERRO` | Validated |

**Also verified manually, end to end** with the real simulator and PostgreSQL: confirmation (`BEN001`), rejection (`BEN002`),
concurrent requests with the same key (one row, one Central call), double click in the UI (one request), simulator restart
(`404` → `UNCERTAIN`), and a real **read timeout** (a test double that received the request and never answered) showing
the `UNCERTAIN` operation in the UI with no new attempt offered and the installment still reserved. After a page reload,
"Continuar com a autorização existente" restored a `PENDING` operation (which then moved to `CONFIRMED`) and an `UNCERTAIN`
one, with no new request to the Central. The rule that picks which operation to show (`frontend/src/restoreOperation.ts`)
was checked with a throwaway Node script, not with a committed test.

---

## 9. Known limitations

- **Restoring after a reload shows one operation only, and needs the beneficiary ID again.** The browser stores nothing, so
  the user types the ID and presses "Continuar com a autorização existente". If there are several unresolved operations, the
  others are visible only as installments marked "Em portabilidade". If the operations list cannot be loaded, the screen
  shows no error for it (the schedule still marks reserved installments).
- **`UNCERTAIN` has no automatic resolution.** It keeps the installments reserved until someone confirms the result with the Central.
- **A crash between saving `REQUESTED` and calling the Central** (or between the Central accepting and us saving the protocol)
  leaves an operation in `REQUESTED` without a protocol, with its installments reserved. Nothing recovers it automatically,
  and the Central cannot be queried by beneficiary.
- **A timeout can leave a registered operation at the Central** that we have no protocol for. This is inherent to a Central without idempotency.
- **Status is synchronized on demand** (when the client reads it), not by a background job.
- **The row lock was validated manually**, not by an automated test against a real PostgreSQL (no Testcontainers).
- **No automated frontend tests**; the UI was validated manually, plus type check and lint.
- **`BEN_ERRO` cannot demonstrate its simulator-provided `503` through the normal UI flow.** Its schedule endpoint returns HTTP `200` with an empty list, while the simulator returns HTTP `503` only when a portability request is submitted. Since the backend validates installments against the schedule before submitting, the normal UI flow stops at validation (an invented installment gets `409`, and the Central is not called). The simulator-provided `503` is covered by automated backend tests (`CentralClientTest`, `CentralUnavailableIntegrationTest`) and can be reproduced directly with the `curl` in section 3.1. Separately, the UI's "Central indisponível" message was verified manually by stopping the simulator, which is a connection failure (not that `503`); on a portability request the backend handles it as `FAILED`.
- **No authentication or authorization of API callers**; out of the challenge scope.
- **Docker covers only the database**; there are no Dockerfiles for the backend or the frontend.

## 10. What I would do next

1. Integration tests with Testcontainers (row lock, concurrent keys).
2. A recovery job for operations stuck in `REQUESTED`, and a way to resolve `UNCERTAIN` operations manually.
3. Optional items from the challenge: HMAC signing of messages to the Central and an event history per operation.
4. Scheduled status synchronization instead of on-demand only.
5. Remember the beneficiary in the browser (with a "change beneficiary" control) so the screen restores without typing the ID,
   and an operations list instead of a single restored card.
6. Frontend tests (React Testing Library) and a `docker-compose` that also runs the backend and frontend.

---

## 11. How AI was used

I used **Claude (Claude Code)** as a pair programmer, with the following process:

- **Reading the challenge:** the PDF had no extractable text, so the assistant rendered its pages to read the requirements and
  the simulator code. The Central's real contract was taken from that code, not assumed.
- **Plan first, then code:** I reviewed and corrected the plan before any file was created (for example: only `beneficiarioId`
  goes to the Central; same key + same data returns the existing operation, different data returns `409`; no automatic retry;
  Docker optional; reduced scope).
- **One feature at a time:** implement, test, show me the diff and the test results, and only then commit, after my approval.
  Each commit is one coherent, tested step (`git log`).
- **Questioning the output:** I reviewed the work with explicit checklists and technical reviews. Two examples where this changed the result:
  - A failure-handling review found that a **timeout was stored as `FAILED`, which released the installments** and allowed
    "Start a new attempt" to create a duplicate at the Central. This led to the `UNCERTAIN` state and to the rule that a `404`
    on a known protocol is also never `FAILED`.
  - A checklist on the schedule found that the **selection was not cleared** when the beneficiary or the data changed, and that
    some Central error cases (timeout, malformed JSON, unknown status, precision of amounts) had no tests.
- **Validation of suggestions:** relevant technical suggestions were validated through automated tests, integration with the
  simulator and database, and manual UI checks, depending on the scenario (for example duplicate clicks, concurrent requests,
  a restarted simulator and a real read timeout). Things that were wrong at first and were fixed: the header validation response (`HandlerMethodValidationException`) lost
  its messages, and two initial plan items (404 → `FAILED`, treating every connection error as `FAILED`).
- Limits of this validation are listed in section 9.
