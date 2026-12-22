# Feature 16 — Notices, Polls, and Community Decisions (Design)

**Goal:** Give each building a noticeboard with read receipts, resident polls,
and an archive of AGM minutes and binding resolutions.

**Roles:** Managers and admins of a building publish and manage content.
Residents of the building read content, confirm notices, and vote.
Staff and security have no access.

**Building isolation:** All reads and writes use `DirectoryAccessService`
(`requireReadAccess` / `canManageBuilding`), the same helper as Features 13–15.

**Approach:** One new page `/community` (sidebar: "Notices & Polls") with three
sections. Each section has its own table and API under `/api/notices`,
`/api/polls`, and `/api/decisions`, so the chunks ship independently. Schema
starts at migration `V29`.

**Alternatives considered:**
- Add notices to the document repository. Rejected: documents store files, not
  publishable notices with read receipts.
- One combined "community" table with a type column. Rejected: polls and
  decisions have different fields and rules; separate tables stay simple.

## Chunk 1 — Notices

- Categories: `URGENT`, `GENERAL`, `AGM`, `SOCIAL`.
- Manager/admin creates, edits, archives, and restores a notice for a building
  they manage. Optional `expiresAt`; expired or archived notices are hidden
  from residents.
- Resident sees non-archived, non-expired notices of buildings they live in,
  with optional category filter.
- Resident marks a notice as read; one receipt per user per notice.
- Manager sees the read count for each notice.
- API:
  - `GET /api/notices?buildingId=&category=&includeArchived=`
  - `GET /api/notices/{id}`
  - `POST /api/notices`
  - `PUT /api/notices/{id}`
  - `PATCH /api/notices/{id}/archive`
  - `PATCH /api/notices/{id}/restore`
  - `PATCH /api/notices/{id}/read`

## Chunk 2 — Polls (planned)

- Manager creates a poll for a building with a question, 2+ options, and an
  end date. One vote per resident account. Residents see their building's open
  and closed polls; results show after the poll closes (managers always see them).

## Chunk 3 — AGM Minutes and Resolutions (planned)

- Manager uploads minutes (text) and records binding resolutions per building.
  Residents view them and confirm they read the resolution.
