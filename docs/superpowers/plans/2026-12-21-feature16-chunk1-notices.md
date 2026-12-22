# Feature 16 Chunk 1 — Notices Implementation Plan

> **For agentic workers:** Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add a building noticeboard with categories, manager publish/edit/archive, and resident read receipts.

**Architecture:** Spring Boot REST API (`/api/notices`) over a new `V29__notices.sql` migration, plus a React page `/community`. Building access uses `DirectoryAccessService`.

**Tech Stack:** Spring Boot 3, JPA/Hibernate, SQLite + Flyway, JUnit 5 MockMvc, React 19 + Vite.

**Spec:** `docs/superpowers/specs/2026-12-21-feature16-notices-polls-decisions-design.md`

## Global Constraints

- Use `DirectoryAccessService` for building access and `GlobalExceptionHandler` error style.
- Do not modify existing migrations; start at `V29`.
- Follow existing entity/DTO/service style from Feature 13.

## Review Focus

- A resident of building A must not read, mark read, or see notices of building B.
- An archived or expired notice must not appear to residents but must remain for managers.
- Marking the same notice read twice must not create a second receipt or change the count.
- Editing or archiving another building's notice must fail with 403.
- A blank title/body or unknown category must fail with 400.

---

### Task 1: Notices API + schema

**Files:**
- Create: `Server/src/main/resources/db/migration/V29__notices.sql`
- Create: `Server/src/main/java/com/barilog/entities/Notice.java`, `NoticeCategory.java`, `NoticeReceipt.java`
- Create: `Server/src/main/java/com/barilog/repositories/NoticeRepository.java`, `NoticeReceiptRepository.java`
- Create: `Server/src/main/java/com/barilog/dtos/request/NoticeRequest.java`
- Create: `Server/src/main/java/com/barilog/dtos/response/NoticeResponse.java`
- Create: `Server/src/main/java/com/barilog/services/NoticeService.java`
- Create: `Server/src/main/java/com/barilog/controllers/NoticeController.java`
- Test: `Server/src/test/java/com/barilog/NoticesApiTest.java`

**Interfaces:**
- `NoticeService.listNotices(Long buildingId, NoticeCategory category, Boolean includeArchived)` → `List<NoticeResponse>`
- `NoticeService.getNotice(Long id)` → `NoticeResponse`
- `NoticeService.createNotice(NoticeRequest)` → `NoticeResponse`
- `NoticeService.updateNotice(Long id, NoticeRequest)` → `NoticeResponse`
- `NoticeService.setArchived(Long id, boolean archived)` → `NoticeResponse`
- `NoticeService.markRead(Long id)` → `NoticeResponse`

Steps:
- [x] Step 1: Write failing MockMvc test `NoticesApiTest` covering roles, validation, isolation, archive/expiry, and read receipts.
- [x] Step 2: Run `./mvnw test -Dtest=NoticesApiTest` and confirm failure.
- [x] Step 3: Implement schema, entities, repositories, DTOs, service, controller.
- [x] Step 4: Run `./mvnw test -Dtest=NoticesApiTest` and confirm pass.

### Task 2: Client page

**Files:**
- Create: `Client/src/pages/Community/CommunityView.jsx` (Notices section)
- Modify: `Client/src/services/api.js`, `Client/src/App.jsx`, `Client/src/components/layout/Sidebar.jsx`, `Client/src/pages/Overview/Overview.jsx`
- Update: `README.md`, `FEATURES.md`, `Server/src/test` docs only if needed.

Steps:
- [x] Step 1: Add API helpers for notices.
- [x] Step 2: Build `/community` page with notice list, category filter, read button, and manager create/edit/archive.
- [x] Step 3: Add route, sidebar entry, overview card; update README/FEATURES.
- [x] Step 4: Run `npm run build` in `Client/` and confirm pass.
