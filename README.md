# State Machine Engine

A Spring Boot service that models business workflows as state machines. Define a **pipeline** of stages connected by **transition rules**, then create **leads** that move through those stages with full audit history.

---

## Table of contents

1. [Features](#features)
2. [Tech stack](#tech-stack)
3. [Local setup](#local-setup)
4. [API reference](#api-reference)
5. [Concurrency model — the snapshot pattern](#concurrency-model--the-snapshot-pattern)
6. [Idempotency — the hybrid approach](#idempotency--the-hybrid-approach)
7. [Validation rules](#validation-rules)
8. [Error responses](#error-responses)
9. [Project structure](#project-structure)
10. [Known limitations](#known-limitations)

---

## Features

- **Pipeline definition** — declare stages and the rules that connect them.
- **Conditional transitions** — rules can require a specific string condition to fire (`enforceCondition: true`).
- **Multi-path transitions** — multiple rules can share a `from → to` pair; any matching rule allows the move.
- **Terminal stages** — stages marked `endStage: true` cannot be transitioned out of.
- **Lead lifecycle** — create leads, move them between stages, fetch them and their full history.
- **Hybrid idempotency** — client-supplied `Idempotency-Key` header for safe retries + automatic no-op when the target stage equals the current stage.
- **Race-free** — all domain models are immutable records; every reference returned from the service is a self-contained snapshot.
- **Structured errors** — every failure path returns a JSON body with an `error` code and human-readable `reason`.

---

## Tech stack

- Java 17
- Spring Boot 3.2.5 (Web)
- SpringDoc OpenAPI 2.3.0 (Swagger UI)
- Maven
- In-memory storage (`ConcurrentHashMap`)

No external database. State lives for the lifetime of the JVM.

---

## Local setup

### Prerequisites

- **Java 17 or later** — verify with `java -version`. The project targets Java 17 in `pom.xml`.
- **Git** to clone the repository.
- **Maven is *not* required** — the project ships with the Maven wrapper (`mvnw`/`mvnw.cmd`), which auto-downloads Maven 3.9.x on first run.
- Optional: [`jq`](https://stedolan.github.io/jq/) to format JSON in the smoke-test snippets, and `uuidgen` (preinstalled on macOS/Linux) for idempotency keys.

If you don't have Java 17, the easiest install is via [SDKMAN!](https://sdkman.io):
```bash
curl -s "https://get.sdkman.io" | bash
sdk install java 17.0.9-tem
```

### 1. Get the code

```bash
git clone <repository-url> state-machine
cd state-machine
```

### 2. Build

```bash
./mvnw clean package
```

First run takes ~30s as Maven downloads dependencies. Produces an executable JAR at `target/state-machine-0.0.1-SNAPSHOT.jar`.

To compile without packaging:
```bash
./mvnw compile
```

To skip tests during the package step:
```bash
./mvnw clean package -DskipTests
```

### 3. Run

Run via the Spring Boot Maven plugin (recommended for development):
```bash
./mvnw spring-boot:run
```

Or run the packaged JAR:
```bash
java -jar target/state-machine-0.0.1-SNAPSHOT.jar
```

The server starts on **http://localhost:5500**. The port is configured in `src/main/resources/application.properties` — change `server.port` if 5500 is in use.

Stop the server with `Ctrl+C`.

### 4. Verify it's running

In a second terminal:
```bash
curl -s http://localhost:5500/v3/api-docs | jq .info
```

Expected:
```json
{
  "title": "State Machine Engine API",
  "version": "0.0.1",
  ...
}
```

Then open the interactive docs in your browser:

- **Swagger UI:** http://localhost:5500/swagger-ui.html
- **OpenAPI JSON spec:** http://localhost:5500/v3/api-docs

### 5. Smoke test the full flow

With the server running:

```bash
# 1. Create a pipeline
PIPELINE_ID=$(curl -s -X POST http://localhost:5500/pipeline \
  -H "Content-Type: application/json" \
  -d '{
    "name": "Sales Pipeline",
    "stages": [
      {"id": "new", "name": "New", "endStage": false},
      {"id": "contacted", "name": "Contacted", "endStage": false},
      {"id": "qualified", "name": "Qualified", "endStage": false},
      {"id": "won", "name": "Won", "endStage": true}
    ],
    "transitions": [
      {"fromStage": "new", "toStage": "contacted", "condition": null, "enforceCondition": false},
      {"fromStage": "contacted", "toStage": "qualified", "condition": "demo_done", "enforceCondition": true},
      {"fromStage": "qualified", "toStage": "won", "condition": "contract_signed", "enforceCondition": true}
    ]
  }' | jq -r .id)

echo "Pipeline: $PIPELINE_ID"

# 2. Create a lead
LEAD_ID=$(curl -s -X POST http://localhost:5500/lead \
  -H "Content-Type: application/json" \
  -d "{\"pipelineId\":\"$PIPELINE_ID\",\"stage\":\"new\",\"data\":{\"name\":\"Acme Corp\"}}" \
  | jq -r .id)

echo "Lead: $LEAD_ID"

# 3. Transition it (with idempotency key)
curl -X POST http://localhost:5500/leads/$LEAD_ID/transition \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: $(uuidgen)" \
  -d '{"targetState":"contacted"}'

# 4. Read its history
curl http://localhost:5500/leads/$LEAD_ID/history | jq .
```

### IDE setup — IntelliJ IDEA

1. **File → Open** → select the `state-machine` folder. IntelliJ detects `pom.xml` and prompts to import as a Maven project — accept.
2. **File → Project Structure → Project** → set "SDK" to Java 17 (or later) and "Language level" to 17.
3. **After any `pom.xml` change**, IntelliJ shows a "Load Maven Changes" popup at the top-right of the editor. Click it. Alternatively: right-click `pom.xml` → **Maven** → **Reload project**, or press **Cmd+Shift+I** (Mac) / **Ctrl+Shift+O** (Win/Linux).
4. To run from the IDE: open `StateMachineApplication.java` and click the green ▶︎ next to `main`. Or create a Maven run config for `spring-boot:run`.

### IDE setup — VS Code

1. Install the **Extension Pack for Java** (Microsoft) — bundles Java language support, Maven, and Spring Boot tools.
2. Open the project folder. The Java extension auto-imports the Maven project (watch the bottom-right status bar).
3. To run: open `StateMachineApplication.java` and use the **Run** code-lens above `main`, or use the **Spring Boot Dashboard** sidebar.

### Troubleshooting

**IDE shows `package io.swagger.v3.oas.models does not exist` (or any missing-package error)**
The IDE hasn't re-synced after a `pom.xml` change. Reload Maven (see IDE setup above). Sanity-check from the command line — `./mvnw compile` should exit 0. If it does, the build is fine and only the IDE cache is stale.

**`Web server failed to start. Port 5500 was already in use.`**
Either stop the other process (`lsof -i :5500` to find the PID, then `kill <pid>`) or change `server.port` in `src/main/resources/application.properties`.

**`./mvnw: Permission denied`**
The wrapper script lost its executable bit. Run `chmod +x mvnw`.

**`Unsupported class file major version` or `release version 17 not supported`**
Your default Java is older than 17. Install Java 17 (via SDKMAN! as shown above) or set `JAVA_HOME` for this session: `export JAVA_HOME=$(/usr/libexec/java_home -v 17)` (macOS).

**Slow first build / dependency resolution issues**
The first build downloads several hundred MB of Maven dependencies into `~/.m2/repository/`. Make sure you have a working internet connection. If you're behind a corporate proxy, configure Maven settings in `~/.m2/settings.xml`.

---

## API reference

### Pipelines

#### `POST /pipeline` — create a pipeline

```json
{
  "name": "Sales Pipeline",
  "stages": [
    {"id": "new", "name": "New", "endStage": false},
    {"id": "won", "name": "Won", "endStage": true}
  ],
  "transitions": [
    {"fromStage": "new", "toStage": "won", "condition": null, "enforceCondition": false}
  ]
}
```

Returns the persisted `Pipeline` with a server-generated `id`.

### Leads

#### `POST /lead` — create a lead

```json
{
  "pipelineId": "<pipeline-id>",
  "stage": "new",
  "data": { "name": "Acme Corp", "value": 15000 }
}
```

Returns the new `Lead` with one initial `LeadHistoryEntry` (`fromStage: null`, `toStage: <stage>`).

#### `POST /leads/{id}/transition` — move a lead

Request body:
```json
{ "targetState": "qualified", "condition": "demo_done" }
```

Optional header:
```
Idempotency-Key: <opaque-string>
```

See [Idempotency](#idempotency--the-hybrid-approach) for full semantics.

#### `GET /leads/{id}` — fetch a lead

#### `GET /leads/{id}/history` — fetch a lead's transition history (oldest first)

---

## Concurrency model — the snapshot pattern

### The problem

Spring runs requests on a thread pool. Without coordination, two requests touching the same lead can:

- Race on the same `currentStage` and clobber each other.
- Serialize a `Lead` to JSON while another thread mutates its history list → `ConcurrentModificationException` or a torn JSON response.

Locks alone don't solve this fully: Spring serializes the response body **after** the controller method returns. Holding a lock through serialization requires bypassing Spring's response-rendering pipeline.

### The solution: immutable records as inherent snapshots

Every domain type — `Pipeline`, `Stage`, `TransitionRule`, `Lead`, `LeadHistoryEntry` — is a **Java record** with copy-on-construct semantics:

```java
public record Lead(
        String id,
        String pipelineId,
        String currentStage,
        Map<String, Object> data,
        List<LeadHistoryEntry> history
) {
    public Lead {
        data = data == null ? Map.of() : Collections.unmodifiableMap(new HashMap<>(data));
        history = history == null ? List.of() : List.copyOf(history);
    }
}
```

- Fields are `final` (records).
- `data` and `history` are wrapped in unmodifiable collections inside the canonical constructor.
- **Nothing can mutate a `Lead` after construction.** Every reference *is* a snapshot.

### Atomic state changes

State transitions happen inside `leads.compute(...)`. The lambda builds a **new** `Lead` (with the updated `currentStage` and a fresh history list with one extra entry) and returns it — `compute` atomically replaces the map entry.

```java
public Lead moveLead(String leadId, String targetStage, String condition) {
    return leads.compute(leadId, (key, existing) -> {
        // ...validation...
        List<LeadHistoryEntry> newHistory = new ArrayList<>(existing.history());
        newHistory.add(new LeadHistoryEntry(Instant.now(), fromStage, targetStage));
        return new Lead(
                existing.id(),
                existing.pipelineId(),
                targetStage,
                existing.data(),
                newHistory
        );
    });
}
```

### Why this works

| Scenario | Behavior |
|---|---|
| Two concurrent transitions on the same lead | `compute` serializes them. T1 produces snapshot L1; T2 reads L1, produces snapshot L2. Both observed states are fully consistent. |
| Concurrent `GET /leads/{id}` while a transition is in flight | `leads.get` returns either the old or the new immutable snapshot. Never partial state. Jackson serializes safely. |
| Idempotency replay | The cached body is the immutable `Lead` from the original call. Replays return byte-identical responses regardless of subsequent state. |
| `GET /leads/{id}/history` during a transition | Returns the immutable history list of *whichever* lead reference was current at read time. No `ConcurrentModificationException` is possible. |

### Mental model

> Treat every object that leaves a service method as if it had been carved into stone. Mutating "the same" lead means creating a *new* lead and atomically swapping the map entry.

This is the snapshot pattern at the type level — it doesn't require remembering to copy at every call site, because the type system guarantees immutability.

---

## Idempotency — the hybrid approach

A transition request can arrive twice — a network retry, a queue redelivery, a double-clicked button. Without protection, the second attempt either fails (because the lead has already moved) or produces a duplicate history entry. This service handles both cases with **two cooperating layers**.

### Layer 1 — `Idempotency-Key` header (Stripe / AWS pattern)

Clients supply an opaque key on the transition request:

```http
POST /leads/abc-123/transition
Idempotency-Key: 7f3e-9a1b-...
Content-Type: application/json

{ "targetState": "qualified", "condition": "demo_done" }
```

The server, via `IdempotencyService`:

1. Computes a fingerprint from the request: `"transition|<leadId>|<targetState>|<condition>"`.
2. Acquires a `ReentrantLock` for that key (so concurrent retries serialize).
3. Looks up the key in an in-memory cache:
   - **Cache hit, same fingerprint** → return the cached body and HTTP status (success or failure).
   - **Cache hit, different fingerprint** → `409 idempotency_conflict`.
   - **Cache miss** → execute the transition, cache the result (success **or** structured error), return it.

The cache stores both successes and failures, so a 400 on the first call replays as the same 400 on retries. Because every `Lead` is immutable, the cached body is safe to return indefinitely.

### Layer 2 — same-stage no-op short-circuit

Inside `LeadService.moveLead`, before validation:

```java
if (Objects.equals(fromStage, targetStage)) {
    return existing;
}
```

If the lead is already at the requested stage, the call succeeds with no history entry and no state change. This catches accidental duplicates even when the client didn't send an Idempotency-Key.

### Behavior matrix

| Idempotency-Key sent? | Lead is at target stage? | Behavior |
|---|---|---|
| No | No | Validate transition; on success, mutate-and-snapshot; on failure, structured 400. |
| No | Yes | No-op success, returns the lead as-is. |
| Yes, same body | No (first call) | Process, cache response, return. |
| Yes, same body | No (replay) | Return cached response without re-processing. |
| Yes, different body | (either) | `409 idempotency_conflict`. |
| Yes | Yes | No-op success returned the first time, cached and replayed. |

### Examples

**First call:**
```bash
curl -X POST http://localhost:5500/leads/abc/transition \
  -H "Idempotency-Key: 7f3e" \
  -d '{"targetState":"qualified","condition":"demo_done"}'

→ 200 { ...lead with currentStage="qualified"... }
```

**Same key, same body — replay (cached):**
```bash
curl -X POST http://localhost:5500/leads/abc/transition \
  -H "Idempotency-Key: 7f3e" \
  -d '{"targetState":"qualified","condition":"demo_done"}'

→ 200 { ...byte-identical response... }
```

**Same key, different body — conflict:**
```bash
curl -X POST http://localhost:5500/leads/abc/transition \
  -H "Idempotency-Key: 7f3e" \
  -d '{"targetState":"lost"}'

→ 409 { "error": "idempotency_conflict",
        "reason": "Idempotency-Key '7f3e' was previously used with a different request body" }
```

**No key, lead already at target — no-op:**
```bash
curl -X POST http://localhost:5500/leads/abc/transition \
  -d '{"targetState":"qualified"}'

→ 200 { ...lead, history unchanged... }
```

**Cached failure replay:**
```bash
# first attempt fails — no rule from "new" to "won"
curl -X POST http://localhost:5500/leads/xyz/transition \
  -H "Idempotency-Key: bad1" \
  -d '{"targetState":"won"}'

→ 400 { "error": "invalid_transition", "reason": "No transition rule defined...", ... }

# retry with same key + body — returns identical 400 without re-processing
curl -X POST http://localhost:5500/leads/xyz/transition \
  -H "Idempotency-Key: bad1" \
  -d '{"targetState":"won"}'

→ 400 { ...same body as first attempt... }
```

---

## Validation rules

### Pipeline creation
- Stage IDs must be unique within the pipeline (`Duplicate stage id`).
- Every rule's `fromStage` and `toStage` must reference a stage in the pipeline (`Transition rule references unknown ...`).
- `null` `stages` or `transitionRules` lists are normalized to empty.

### Lead creation
- The pipeline must exist (`Pipeline not found`).
- The `stage` must be one of the pipeline's stage IDs (`Stage 'X' not found in pipeline 'Y'`).
- An initial `LeadHistoryEntry` (`fromStage: null`, `toStage: <stage>`) is recorded automatically.

### Lead transition
- The lead must exist (`Lead not found`).
- The pipeline of the lead must exist.
- The current stage must not be a terminal stage (`Cannot transition out of terminal stage 'X'`).
- A rule must exist for `currentStage → targetState` (`No transition rule defined ...`).
- If any matching rule has `enforceCondition: true`, the request `condition` must equal that rule's `condition`. Multiple rules sharing the same `from → to` pair are alternatives — the transition succeeds if **any** of them accepts.

---

## Error responses

All errors are JSON.

| HTTP status | `error` code | When |
|---|---|---|
| 400 | `bad_request` | Validation failure (e.g. duplicate stage id, unknown stage in lead). |
| 400 | `malformed_request` | Request body is not valid JSON or has wrong shape. |
| 400 | `invalid_transition` | Transition is not allowed (no rule / condition mismatch / terminal stage). Includes `fromStage`, `toStage`, `condition` for context. |
| 404 | `not_found` | Pipeline or lead missing. |
| 409 | `idempotency_conflict` | Idempotency-Key reused with a different request body. |

Example invalid-transition response:
```json
{
  "error": "invalid_transition",
  "reason": "Condition mismatch for transition 'contacted' -> 'qualified': rule requires 'demo_done' but received 'wrong'",
  "fromStage": "contacted",
  "toStage": "qualified",
  "condition": "wrong"
}
```

---

## Project structure

```
src/main/java/com/example/statemachine/
├── StateMachineApplication.java         # Spring Boot entry point
├── config/
│   └── OpenApiConfig.java               # Swagger metadata
├── model/                               # Immutable domain records
│   ├── Pipeline.java
│   ├── Stage.java
│   ├── TransitionRule.java
│   ├── Lead.java
│   └── LeadHistoryEntry.java
├── dto/                                 # Request/response shapes
│   ├── CreatePipelineRequest.java
│   ├── CreateLeadRequest.java
│   ├── TransitionLeadRequest.java
│   ├── ErrorResponse.java
│   └── InvalidTransitionResponse.java
├── service/
│   ├── PipelineService.java             # createPipeline, validateTransition, getPipeline
│   ├── LeadService.java                 # createLead, moveLead (compute-based), getLead, getHistory
│   ├── IdempotencyService.java          # Per-key locks + response cache
│   ├── TransitionValidation.java        # record(valid, reason)
│   ├── InvalidTransitionException.java  # carries fromStage/toStage/condition/reason
│   ├── ResourceNotFoundException.java
│   └── IdempotencyConflictException.java
└── controller/
    ├── PipelineController.java
    ├── LeadController.java
    └── ApiExceptionHandler.java         # @RestControllerAdvice — maps exceptions to JSON
```

---

## Known limitations

These are intentional trade-offs for an in-memory demo. Each is straightforward to address for production:

- **No persistence.** State lives in `ConcurrentHashMap` instances; restarting the JVM clears everything.
- **Idempotency cache and lock map grow without bound.** No TTL or eviction. Production fix: back the cache with Redis and add expiry; sweep the lock map.
- **Shallow `Lead.data` copy.** Nested mutable values inside `data` (e.g., a nested map) share references with the original. No one server-side mutates them, but a defensive deep clone would close this entirely.
- **Bucket lock held across `validateTransition`.** `leads.compute` holds the hash slot lock during the validation read. Validation only reads from another map, so deadlock is impossible, but if validation grows expensive (e.g., remote condition evaluation), move it outside `compute` and use optimistic retry.
- **No authentication or authorization.** The API is open.
- **No pagination on history.** A lead with thousands of transitions returns them all in one response.
