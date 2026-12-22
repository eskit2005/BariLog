# Feature 16 Chunk 3 — AGM Minutes and Resolutions Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add a building archive of AGM minutes and binding resolutions. Managers/admins record them; residents read and confirm they have read each resolution.

**Architecture:** Spring Boot REST API (`/api/decisions`) over migration `V31__community_decisions.sql`, plus an AGM & Resolutions section on the existing React `/community` page. Building access uses `DirectoryAccessService`.

**Tech Stack:** Spring Boot 3, JPA/Hibernate, SQLite + Flyway, JUnit 5 MockMvc, React 19 + Vite.

**Spec:** `docs/superpowers/specs/2026-12-21-feature16-notices-polls-decisions-design.md`

## Global Constraints

- Use `DirectoryAccessService` for building access and `GlobalExceptionHandler` error style.
- Do not modify existing migrations; start at `V31`.
- Roles: managers/admins create/edit decisions; residents view and confirm; staff/security have no access.
- One confirmation per user per decision; repeating it does not change the count.

## Review Focus

- A resident of building A must not list, open, or confirm building B's decision.
- A manager of another building must not create or edit a decision in a building they do not manage.
- Blank title, minutes, or resolution, or a missing meeting date, must fail with 400.
- Confirming read twice must keep the count at 1.
- Staff and security must get 403 on every endpoint.

---

### Task 1: Decisions API + schema

**Files:**
- Create: `Server/src/main/resources/db/migration/V31__community_decisions.sql`
- Create: `Server/src/main/java/com/barilog/entities/CommunityDecision.java`, `DecisionReceipt.java`
- Create: `Server/src/main/java/com/barilog/repositories/CommunityDecisionRepository.java`, `DecisionReceiptRepository.java`
- Create: `Server/src/main/java/com/barilog/dtos/request/DecisionRequest.java`
- Create: `Server/src/main/java/com/barilog/dtos/response/DecisionResponse.java`
- Create: `Server/src/main/java/com/barilog/services/DecisionService.java`
- Create: `Server/src/main/java/com/barilog/controllers/DecisionController.java`
- Test: `Server/src/test/java/com/barilog/DecisionsApiTest.java`

**Interfaces:**
- `DecisionService.listDecisions(Long buildingId)` → `List<DecisionResponse>`
- `DecisionService.getDecision(Long id)` → `DecisionResponse`
- `DecisionService.createDecision(DecisionRequest)` → `DecisionResponse`
- `DecisionService.updateDecision(Long id, DecisionRequest)` → `DecisionResponse`
- `DecisionService.markRead(Long id)` → `DecisionResponse`
- Request JSON: `{buildingId, title, meetingDate: "YYYY-MM-DD", minutes, resolution}`.
- Response JSON: `{id, buildingId, buildingName, title, meetingDate, minutes, resolution, read, readCount, createdByName, createdAt, updatedAt}`.
- Endpoints: `GET /api/decisions?buildingId=`, `GET /api/decisions/{id}`, `POST /api/decisions`, `PUT /api/decisions/{id}`, `PATCH /api/decisions/{id}/read`.

Steps:
- [ ] Step 1: Write failing MockMvc test `DecisionsApiTest` covering roles, validation, isolation, edit, and read confirmations.
- [ ] Step 2: Run `./mvnw test -Dtest=DecisionsApiTest` and confirm failure.
- [ ] Step 3: Implement schema, entities, repositories, DTOs, service, controller.
- [ ] Step 4: Run `./mvnw test -Dtest=DecisionsApiTest` and confirm pass.
- [ ] Step 5: Commit.

### Task 2: Client decisions UI

**Files:**
- Create: `Client/src/pages/Community/DecisionsSection.jsx`
- Modify: `Client/src/services/api.js`, `Client/src/pages/Community/CommunityView.jsx`

Steps:
- [ ] Step 1: Add `getDecisions`, `createDecision`, `updateDecision`, `markDecisionRead` helpers to `api.js`.
- [ ] Step 2: Build `DecisionsSection` with manager create/edit modal, resident read confirmation, and read counts.
- [ ] Step 3: Add AGM & Resolutions tab to `CommunityView`.
- [ ] Step 4: Run `npm run build` in `Client/` and confirm pass.
- [ ] Step 5: Update `README.md` and `FEATURES.md`, mark Feature 16 implemented, then commit.
