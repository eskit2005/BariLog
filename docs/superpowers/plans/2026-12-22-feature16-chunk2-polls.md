# Feature 16 Chunk 2 — Polls Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add building resident polls with manager creation, one vote per resident, and results hidden from residents until the poll closes.

**Architecture:** Spring Boot REST API (`/api/polls`) over migration `V30__polls.sql`, plus a Polls section on the existing React `/community` page. Building access uses `DirectoryAccessService`.

**Tech Stack:** Spring Boot 3, JPA/Hibernate, SQLite + Flyway, JUnit 5 MockMvc, React 19 + Vite.

**Spec:** `docs/superpowers/specs/2026-12-21-feature16-notices-polls-decisions-design.md`

## Global Constraints

- Use `DirectoryAccessService` for building access and `GlobalExceptionHandler` error style.
- Do not modify existing migrations; start at `V30`.
- Roles: managers/admins create polls; residents vote; staff/security have no access.
- One vote per resident account per poll; results show to residents only after `closesAt`, managers always see them.

## Review Focus

- A resident of building A must not list, open, or vote on building B's poll.
- A resident must not see vote counts on an open poll, but must see them after it closes.
- Voting twice, or voting for an option from another poll, must fail (409 / 400).
- A poll needs at least 2 non-blank, unique options and a future `closesAt` (400 otherwise).
- A manager/admin cannot vote; a resident cannot create a poll (403).

---

### Task 1: Polls API + schema

**Files:**
- Create: `Server/src/main/resources/db/migration/V30__polls.sql`
- Create: `Server/src/main/java/com/barilog/entities/Poll.java`, `PollOption.java`, `PollVote.java`
- Create: `Server/src/main/java/com/barilog/repositories/PollRepository.java`, `PollVoteRepository.java`
- Create: `Server/src/main/java/com/barilog/dtos/request/PollRequest.java`, `PollVoteRequest.java`
- Create: `Server/src/main/java/com/barilog/dtos/response/PollResponse.java`, `PollOptionResponse.java`
- Create: `Server/src/main/java/com/barilog/services/PollService.java`
- Create: `Server/src/main/java/com/barilog/controllers/PollController.java`
- Test: `Server/src/test/java/com/barilog/PollsApiTest.java`

**Interfaces:**
- `PollService.listPolls(Long buildingId)` → `List<PollResponse>`
- `PollService.getPoll(Long id)` → `PollResponse`
- `PollService.createPoll(PollRequest)` → `PollResponse`
- `PollService.vote(Long id, PollVoteRequest)` → `PollResponse`
- Request JSON: `{buildingId, question, options: ["A", "B"], closesAt}`; vote JSON: `{optionId}`.
- Response JSON: `{id, buildingId, buildingName, question, options: [{id, label, voteCount}], closesAt, closed, resultsVisible, myVoteOptionId, totalVotes, createdByName, createdAt, updatedAt}`. `voteCount` and `totalVotes` are `null` when `resultsVisible` is false.
- Endpoints: `GET /api/polls?buildingId=`, `GET /api/polls/{id}`, `POST /api/polls`, `POST /api/polls/{id}/vote`.

Steps:
- [ ] Step 1: Write failing MockMvc test `PollsApiTest` covering roles, validation, isolation, duplicate vote, closed poll, and result visibility.
- [ ] Step 2: Run `./mvnw test -Dtest=PollsApiTest` and confirm failure.
- [ ] Step 3: Implement schema, entities, repositories, DTOs, service, controller.
- [ ] Step 4: Run `./mvnw test -Dtest=PollsApiTest` and confirm pass.
- [ ] Step 5: Commit.

### Task 2: Client polls UI

**Files:**
- Create: `Client/src/pages/Community/PollsSection.jsx`
- Modify: `Client/src/services/api.js`, `Client/src/pages/Community/CommunityView.jsx`

Steps:
- [ ] Step 1: Add `getPolls`, `createPoll`, `votePoll` helpers to `api.js`.
- [ ] Step 2: Build `PollsSection` with list of open/closed polls, manager create modal (question, 2+ options, end date), resident vote buttons, and results when visible.
- [ ] Step 3: Add section tabs to `CommunityView` so Polls renders beside Noticeboard.
- [ ] Step 4: Run `npm run build` in `Client/` and confirm pass.
- [ ] Step 5: Update `README.md` and `FEATURES.md`, then commit.
