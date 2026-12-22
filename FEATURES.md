# BariLog — Comprehensive Project Feature Specification

BariLog is an all-in-one smart residential building management platform designed for medium-to-large apartment communities (typically 50–100+ apartments). It eliminates fragmented communication (WhatsApp groups, ad-hoc spreadsheets, paper registers) and provides an integrated, transparent, role-based platform.

## Purpose and Implementation Status

This file defines the intended 20-feature product scope. [README.md](README.md) covers setup, current module behavior, and API usage; [DESIGN.md](DESIGN.md) covers the interface rules.

**Source review: 2026-12-19.** “Implemented” means code exists for the listed scope; it does not certify runtime behavior or production readiness. “Partial” means a subset exists. “Planned” means the full feature has no dedicated implementation in this checkout. The role responsibilities and feature bullets below describe target requirements unless explicitly marked **Current**.

Current foundations include registration/login, JWT access tokens, refresh cookies, role checks, and user APIs. Active application pages are Overview (`/`), Apartment Registry (`/apartments`), Residency & Tenancy (`/residents`, manager/admin), Resident Directory (`/directory`), Document Repository (`/documents`), Finance & Ledger (`/finance`), Expense & Budget (`/expenses`, manager/admin), Financial Transparency (`/transparency`), Maintenance & SLA (`/maintenance`), Preventive Maintenance (`/preventive-maintenance`), Vendors & Quotations (`/vendors`), Shared Facilities (`/facilities`), Guest Ashbe (`/guests`), Parcel Register (`/parcels`), Incident Reporting (`/incidents`), Community Marketplace (`/marketplace`), and CommuteMate (`/commutemate`). Only Audit & Analytics is a sidebar placeholder. Updates appear after fetches or actions; no live push transport is implemented.

Schema migrations `V1`–`V31` are applied by Flyway at startup; `V14` removed the original rules/notices/complaints/agreements tables when Feature 03 was rebuilt as a file repository (`V15`), so complaints, notices, and maintenance agreements no longer exist as records anywhere in the backend. Building managers and administrators are strictly decoupled from apartment tenancy. Feature 04 provides consent-aware contact responses, contact privacy preferences, and assigned-security building scope.

---

## User Roles & Responsibilities

1. **Residents and Tenants (`ROLE_RESIDENT`)**:
   - Report issues, track maintenance tickets.
   - View monthly service charge bills, make or record payments, and download receipts.
   - Access building notices, community polls, and community decisions.
   - Pre-approve visitors, view incoming delivery/parcel logs.
   - Book shared facilities (e.g., rooftop, community hall).
   - View financial transparency reports and audit summaries.

2. **Building Managers / Committee Members (`ROLE_MANAGER`)**:
   - Maintain building, floor, apartment, resident, and tenancy records.
   - Configure billing rules and generate automated monthly service charges.
   - Track shared expenses, budgets, vendor invoices, and financial reports.
   - Assign maintenance complaints to staff/vendors, monitor SLAs, and handle escalations.
   - Schedule preventive maintenance tasks.
   - Publish notices, conduct polls, record official community decisions.
   - Review audit trails and resolve resident billing or maintenance disputes.

3. **Maintenance Staff & Service Providers (`ROLE_STAFF`)**:
   - Receive assigned maintenance and repair jobs.
   - Update job progress/status (In Progress, Blocked, Resolved).
   - Upload repair evidence (photos, notes, materials used).
   - Submit quotations, invoices, and warranty details.

4. **Security Personnel (`ROLE_SECURITY`)**:
   - Manage physical building access, verify pre-approved visitors, log visitor check-in/check-out.
   - Log incoming parcel and courier deliveries, notify residents, and record collection proof.
   - Report immediate on-premise security or facility emergency incidents.

5. **System Administrator (`ROLE_ADMIN`)** *(Platform level)*:
   - User account provisioning, role and permission management, system configuration, and audit log inspection.

---

## 20 Core Feature Areas

### A. Apartment and Resident Management (Features 1–4)

* **01. Apartment Registry and Occupancy Management** `[Assigned: Ibrahim]` `[Implemented]`
  * **Current:** Building/floor creation, apartment specifications, owner/resident links, three occupancy states, elevation/list views, occupancy statistics, and transition history exist. Manager/admin writes and occupied-unit deletion protection are implemented. Multi-building authorization ensures managers only access their assigned buildings. Managers/admins cannot be assigned as apartment residents/tenants (`400 Bad Request`). Owner-occupied units automatically track the owner user as resident. History has no edit endpoint, but is not a tamper-proof ledger.
  * Managers maintain building structure (towers, floors, unit numbers, unit sizes/sqft, BHK specs).
  * Real-time occupancy state tracking: Vacant, Rented, or Owner-Occupied.
  * History log of occupancy changes per unit.

* **02. Resident and Tenancy Management** `[Assigned: Bryan]` `[Implemented]`
  * **Current:** `/residents` (manager/admin) drives resident profiles (`/api/residents`: create, list, read, update) and tenancy agreements (`/api/tenancies`: create, list, read, update, `PATCH /{id}/inspections`, `POST /{id}/terminate`) over `V6__residency_tenancy_schema.sql`. Agreements snapshot the unit number, classify the occupant as `OWNER` or `TENANT`, and carry `ACTIVE`/terminated status, commencement and expiry dates, monthly rent, security deposit, rental terms, separate move-in and move-out inspection date/status/notes, termination reason, and archival metadata, so landlord and tenant records stay separate from the apartment registry's occupancy fields. Family member records, identity-document storage, and generated clearance certificates remain planned.
  * Resident profiles, family/occupant details, identity verification documents.
  * Tenancy contracts, lease agreements, start/end dates, move-in and move-out checklists and clearance certificates.
  * Dynamic apartment-to-resident assignments.

* **03. Digital Document Repository** `[Assigned: Alid]` `[Implemented]`
  * **Current:** A real file repository rebuilt from scratch in `V14`/`V15` (`documents`, `document_files`, `document_categories`). Managers/admins upload real files (`POST /api/documents`, multipart) into a building with a title, description, one of 7 seeded categories (Building Bylaws, Lease Agreements, Vendor Contracts, Public Notices, Insurance Certificates, Licenses & Safety Certificates, Meeting Minutes), an `accessLevel` of `PUBLIC` (building residents and managers) or `MANAGER_ONLY`, and an optional expiry date. The `/documents` page lists documents with category filtering and search, previews or downloads the stored bytes inline (`GET /api/documents/{id}/file?inline=`), edits metadata, and archives/restores records. File bytes live in `document_files` as a SQLite BLOB so document lists stay light. Expiry monitoring is manager-facing: `GET /api/documents/expiring?buildingId=&days=30` feeds a renewal banner on the page. Access tiers beyond the two levels, roles such as resident-only, versioning, and background renewal alerts remain planned.
  * Centralized digital storage for building bylaws, deed/title deeds, tenancy contracts, fire certificates, vendor contracts, and meeting minutes.
  * Granular role-based view/download permissions (public, resident-only, committee-only).
  * Document expiration tracking and alert reminders (e.g., lift license renewal, fire inspection expiry).

* **04. Resident Directory and Emergency Contacts** `[Assigned: Ilham]` `[Implemented]`
  * **Current:** `/directory` provides a building-scoped resident phonebook, separate default-off phone/email/emergency sharing preferences (managed via `GET|PUT|PATCH /api/directory/me/preferences`), and optional blood group, next-of-kin and physician records. Managers/admins maintain emergency profiles; assigned security and building managers retain emergency access regardless of peer consent. Security assignment/revocation and admin manager association are included. Existing apartment/user responses respect contact privacy. Multi-building isolation ensures managers only see directories for their assigned buildings. Backend and transport tests and a client build cover this implementation.
  * Controlled, privacy-conscious resident phonebook (opt-in phone/email visibility).
  * Emergency contacts register (blood group, emergency next-of-kin, physician).
  * One-click emergency contact access for building managers and security personnel.

---

### B. Finance and Transparency (Features 5–8)

* **05. Automated Monthly Service-Charge Generation** `[Assigned: Farhan]` `[Implemented]`
  * **Current:** Charge rules per building are `FIXED`, `PER_SQFT`, or `SHARED_UTILITY`, each with `applyToVacant` ("charge vacant flats"), `applyToTenant` ("charge flat tenant") and `applyToOwner` ("charge flat owner") flags. Generation writes one occupant bill (`payerType = RESIDENT`) per flat from the tenant-flagged rules and, when owner-flagged rules exist, a separate owner bill (`payerType = OWNER`) only for flats with a registered owner, so tenant dues and owner dues stay isolated (`V10__owner_charges_and_payer_split.sql`). A rule can be flagged for both, so whoever lives in the flat is charged: the tenant on the tenant bill (rent + utility), or the owner on the separate owner bill when the owner lives there (utility only). A tenant-flagged rule is never billed to an owner, and an owner is never billed for a flat they rent out (`V11__charge_rules_apply_to_tenant.sql`).
  * Rule-driven bill generator (fixed monthly fee, area-based sqft rate, split utility allocation, or consumption-based).
  * Automated batch generation on the 1st of every month using scheduled background tasks.
  * Late fee penalties and early payment discount rules.

* **06. Bill Payment and Receipt Management** `[Assigned: Farhan]` `[Implemented]`
  * **Current:** Integrated into `/finance` (`ServiceCharges.jsx`), `/api/service-charges/{id}/pay-online`, `/api/service-charges/{id}/manual-payment`, `/api/service-charges/{id}/record-payment`, `/api/payments/pending`, `/api/payments/{id}/verify`, `/api/payments/{id}/slip`, and `/api/payments/{id}/receipt/pdf` (`V9__bill_payments_and_receipts.sql`). Residents view monthly dues with deterministic `INV-YYYYMM-######` invoice numbers and itemized breakdowns, pay via online gateway simulation (Card/SSLCommerz, bKash, Nagad sandbox), or upload manual payment slips (PNG/JPG/WEBP/PDF) for manager verification. Managers/admins verify or reject pending slips (or record offline payments) with cross-building isolation via `DirectoryAccessService`. Verified payments generate unique `RCP-YYYYMM-######` receipt numbers, downloadable PDF receipts, and update `ServiceCharge.status` to `PAID`, automatically updating Feature 08 financial transparency metrics. Tenant and owner billing are separated per payer: a tenant sees and pays only their flat's tenant bill, and the owner sees and pays only their own flat's owner bill (from rules flagged "charge flat owner") — owners are never billed for flats they rent out. One active payment per bill (pending slip or verified payment) is enforced by a partial unique index (`V12__one_active_payment_per_charge.sql`), so a bill can never be paid twice. Payment, slip, and receipt access are restricted to the bill's payer, with managers retaining verification access.
  * Digital ledger of monthly dues, breakdown of costs (water, generator, security, elevator maintenance, sinking fund).
  * Online payment simulation/gateway integration, manual payment slip uploads, manager verification.
  * Automated receipt generation (PDF) with unique invoice numbers and payment tracking.

* **07. Expense and Budget Tracking** `[Assigned: Bryan]` `[Implemented]`
  * **Current:** `/expenses` (manager/admin) and `/api/expenses` over `V13__expense_and_budget_tracking.sql`. Building-scoped budget categories can be created, edited, deactivated/reactivated, or deleted (`/categories`), budgets are allocated per period (`/allocations`, `MONTHLY` or `ANNUAL` with year/month and amount), and expenses record date, description, amount, category, vendor name and contact, and voucher number/date (`GET|POST /expenses`, `PUT /expenses/{id}`). `GET /expenses/overview?buildingId=&period=&year=&month=` returns the budget-versus-actual variance view the page renders. Receipt/attachment uploads and a formal approval workflow remain planned; expenses are recorded by managers directly.

* **08. Financial Transparency Dashboard** `[Assigned: Ibrahim]` `[Implemented]`
  * **Current:** `/transparency` and `/api/finance/transparency` provide a building-scoped, read-only financial portal for residents (and management controls for managers/admins). Displays approved monthly and annual income vs. expenditure summaries (integrating paid service charges from Feature 05 and approved ledger entries), sinking fund and general reserve balances, anonymized aggregate outstanding dues (plus the resident's own pending dues), 6-month/12-month comparison charts, category breakdowns, and downloadable PDF and Excel-compatible CSV statements. Cross-building isolation is enforced via `DirectoryAccessService`.
  * Read-only financial portal for residents to view approved monthly income vs. expenditure.
  * Sinking fund balance and building reserve fund visibility.
  * List of aggregate outstanding dues (without undue public shaming or with privacy controls).
  * Downloadable monthly and annual financial statements (PDF/Excel).

---

### C. Maintenance and Shared Resources (Features 9–13)

* **09. Maintenance Complaint and Ticketing System** `[Assigned: Ilham]` `[Implemented]`
  * **Current:** `/maintenance` and `/api/maintenance/tickets` over `V22__maintenance_tickets.sql`. Residents raise a ticket for their own flat or a common area of their building (building plus location detail required for common areas) with a category (`PLUMBING`, `ELECTRICAL`, `ELEVATOR`, `MASONRY`, `PESTS`, `OTHER`), a priority (`LOW`, `MEDIUM`, `HIGH`, `EMERGENCY`), a description, and up to 6 photos (PNG/JPG/WEBP, 5 MB each) stored as BLOBs in `maintenance_ticket_photo_data`. Status follows `OPEN -> ASSIGNED -> IN_PROGRESS -> RESOLVED -> CLOSED -> REOPENED`; managers/admins see tickets for their buildings and assign active `STAFF` accounts, staff see only tickets assigned to them and can start work and mark resolved, and the raising resident can close a resolved ticket and reopen a resolved or closed one. Managers/admins can delete a closed ticket together with its photos and history. Residents see only their own tickets, and cross-building isolation reuses `DirectoryAccessService`. Notes on status changes, reopen count, and timestamps are recorded.
  * Resident-facing ticket creation for personal flat or common areas (plumbing, electrical, elevator, masonry, pests).
  * Photo attachments, location tagging (flat vs. 3rd-floor corridor), priority tags (Low, Medium, High, Emergency).
  * Ticket status lifecycle: Open -> Assigned -> In Progress -> Resolved -> Closed -> Reopened.

* **10. Work Assignment and SLA Tracking** `[Assigned: Ibrahim]` `[Implemented]`
  * **Current:** Extends `/maintenance` and `/api/maintenance/tickets` over `V27__work_assignment_sla_tracking.sql`. Tickets receive priority-based default SLA deadlines (`EMERGENCY` 4h, `HIGH` 24h, `MEDIUM` 72h, `LOW` 120h) and managers can set custom deadlines on assignment or via `PATCH /api/maintenance/tickets/{id}/sla`. Active tickets past `slaDeadline` are flagged `overdue = true` and filterable (`overdueOnly`, `escalatedOnly`). Managers can escalate active tickets (`POST /api/maintenance/tickets/{id}/escalate`) or run overdue emergency escalation (`POST /api/maintenance/tickets/escalate-overdue`), alongside scheduled auto-escalation in `NotificationReminderJob`. Escalations and assignments emit Feature 18 notifications while preserving `DirectoryAccessService` cross-building isolation.

* **11. Preventive Maintenance Scheduler** `[Planned]`
  * Recurring task scheduler for building assets (generator check every 2 weeks, water tank cleaning every 6 months, elevator service every month, fire extinguisher audit annually).
  * Checklists, service vendor logs, and historical maintenance track record.

* **12. Repair Vendor and Quotation Management** `[Planned]`
  * **Current:** Only vendor name and contact are captured as free-text fields on expenses (Feature 07); there is no vendor or quotation module.
  * Vendor database (electricians, plumbers, lift manufacturers, painters) with rating and contact history.
  * Multi-quotation submission and comparison workflow for major repair projects.
  * Storage of vendor contracts, warranty certificates, and work completion sign-offs.

* **13. Shared Facility Booking** `[Assigned: Ilham]` `[Implemented]`
  * **Current:** `/facilities` and `/api/facilities` over `V26__shared_facility_booking.sql`. Managers/admins maintain building-scoped facilities (`ROOFTOP_GARDEN`, `COMMUNITY_HALL`, `BBQ_PATIO`, `GUEST_PARKING`, `OTHER`) with capacity, cleaning fee, active flag, a per-resident monthly weekend booking limit, and either instant approval or manager approval. Residents see only active facilities of their building, read a monthly availability calendar in fixed daily slots (`MORNING`, `AFTERNOON`, `EVENING`, `FULL_DAY`), book a slot with a guest count up to the capacity, and cancel their own pending or approved bookings. Managers see all bookings in managed buildings, approve or reject pending requests, cancel active bookings, and edit or deactivate facilities. Active (`PENDING_APPROVAL`/`APPROVED`) bookings block overlapping slots in the service and through a partial unique index plus SQLite insert/update triggers, so a slot cannot be double-booked; `FULL_DAY` conflicts with every other slot. The cleaning fee is captured on each booking as a snapshot; no online payment is taken by this feature. Cross-building isolation reuses `DirectoryAccessService`.

---

### D. Security and Community Coordination (Features 14–17)

* **14. Visitor Pre-Approval and Entry Logs** `[Assigned: Alid]` `[Implemented]`
  * **Current:** `/guests` (Guest Ashbe) and `/api/guest-passes` over `V7__guest_passes_schema.sql`. A resident requests a pass for an expected visitor; a manager or admin approves or denies it (`PATCH /{id}/decision`), the resident can cancel (`PATCH /{id}/cancel`), and security for the assigned building enters the 3-digit gate code to verify and check the guest in (`POST /verify`). Only the requesting resident sees the code — managers and security never do. Route access is role-gated in the sidebar for residents, managers, admins, and security, with an unread pass-count badge. QR codes, photo capture, departure logging, and push/SMS notification remain planned.
  * Resident pre-authorization of guests/cabs/services with a digital pass code / OTP / QR code.
  * Gatekeeper/Security tablet UI to record walk-in visitors, take photos, capture purpose, verify approval, and log departure time.
  * Real-time entry notification push/SMS to the respective resident.

* **15. Parcel and Delivery Register** `[Assigned: Farhan]` `[Implemented]`
  * **Current:** `/parcels` and `/api/parcels` (`ParcelController`, `ParcelService`, `V21__parcels.sql`) let security staff assigned to a building log a parcel for a flat with a current resident (courier/sender and optional description). Each parcel gets a 4-digit pickup code that only the flat's resident sees on their own list; security and managers never see codes, and a vacant flat cannot receive a parcel. When the resident collects it, security enters the code the resident gives; a match marks the parcel `COLLECTED` with who handed it over and when, and the same code cannot be used again. Residents see only their own parcels; managers/admins have a read-only view of parcels in their buildings; codes are unique among waiting parcels in a building. Cross-building isolation reuses `BuildingSecurityAssignment` and `DirectoryAccessService`. SMS/email/push notifications and photo or signature proof remain planned.
  * Security checkpoint logs parcels from couriers (Amazon, courier services, food delivery).
  * Automated notification to resident with locker/security desk reference code.
  * Digital signature or OTP verification when resident collects their parcel.

* **16. Notices, Polls, and Community Decisions** `[Assigned: Ilham]` `[Implemented]`
  * **Current:** Chunks 1–2 are implemented in `/community`. The noticeboard (`/api/notices`, `V29__notices.sql`) lets managers/admins publish a building notice with category (`URGENT`, `GENERAL`, `AGM`, `SOCIAL`), title, body, and optional expiry, and edit, archive, or restore it. Residents see non-archived, non-expired notices of their buildings, filter by category, and mark a notice read; each resident has one receipt per notice, and managers see the read count. Polls (`/api/polls`, `V30__polls.sql`) let managers/admins create a building poll with a question, 2–10 options, and an end date. Residents vote once; results stay hidden from residents until the poll closes, while managers always see counts. AGM minutes and binding resolutions (`/api/decisions`, `V31__community_decisions.sql`) let managers/admins record a title, meeting date, minutes text, and binding resolution, and edit them later; residents view their building's records and confirm they read each resolution, with one confirmation per user. Cross-building isolation reuses `DirectoryAccessService`.
  * Digital noticeboard with category tags (Urgent, General, AGM, Social) and read-receipt confirmations.
  * Democratic polling module for community decisions (e.g., painting color choice, festival budget approval).
  * Official archiving of Annual General Meeting (AGM) minutes and binding resolutions.

* **17. Incident and Emergency Reporting** `[Assigned: Farhan]` `[Partial]`
  * **Current:** `/incidents` and `/api/incidents` (`IncidentController`, `IncidentService`, `V22__incidents.sql`) let residents (own building), security (assigned buildings) and managers/admins (managed buildings) report an incident with a type (`WATER_LEAKAGE`, `POWER_FAILURE`, `SECURITY_CONCERN`, `OTHER`), a short note and an optional flat. Managers/admins see all incidents of their buildings, newest first. A resident sees only incidents for flats where they are the tenant (current resident) or the owner, so residents of different flats do not see each other's incidents. Incidents with no flat (whole building / common area) are visible to managers/admins and assigned security, not to residents. Security personnel see all incidents of their assigned buildings. Only a manager/admin of that building can mark an incident `RESOLVED` with an optional note. Cross-building isolation reuses `DirectoryAccessService`. No alerts are sent by this feature: `IncidentService` publishes `IncidentReportedEvent` and `IncidentResolvedEvent` (package `com.barilog.events`) after saving, so Feature 18 (Smart Notifications) can add a listener to notify the responsible people without changing Feature 17. Photo attachments, panic/SOS button and investigation logs remain planned.
  * Panic/SOS or urgent incident report trigger (fire alarm, lift stuck, severe pipe burst, trespasser).
  * Instant multi-channel broadcast (Push/SMS/Email/In-app) to security, managers, and affected residents (hook ready via the two events; delivery belongs to Feature 18).
  * Post-incident investigation logs and preventive action documentation.

---

### E. Intelligence, Reporting, and Accountability (Features 18–20)

* **18. Smart Notifications and Reminders** `[Assigned: Ibrahim]` `[Implemented]`
  * **Current:** `/notifications` and `/api/notifications` over `V28__smart_notifications.sql` provide a user-scoped inbox, live sidebar unread badge (`useNotificationBadge`), and per-user preference center (`GET|PUT /api/notifications/preferences`). Real-time triggers in `GuestPassService`, `SharedFacilityService`, and `MaintenanceTicketService`, plus scheduled/on-demand scans (`NotificationReminderJob`, `POST /api/notifications/check-reminders`), generate preference-aware, deduplicated in-app alerts for `UNPAID_BILL`, `UPCOMING_MAINTENANCE`, `BOOKING_CONFIRMATION`, `VISITOR_ARRIVAL`, and `UNRESOLVED_COMPLAINT`. `emailDigest` is persisted as a user preference; external SMTP/SMS/push transport remains future work.

* **19. Building Performance Analytics** `[Partial]`
  * **Current:** The registry displays occupancy counts and rate from `/api/buildings/{id}/occupancy-stats`. Overview is a module launcher, not a performance dashboard. Financial, maintenance, and utilization analytics remain planned.
  * Manager and committee executive dashboards.
  * Metrics: Mean Time to Resolution (MTTR) for complaints, recurring issue clusters, monthly cash flow, collection efficiency %, occupancy rates, and facility utilization rates.

* **20. Audit Trail and Dispute Resolution** `[Partial]`
  * **Current:** Occupancy transitions record previous/new status, users, effective date, timestamp, and notes. Cross-module immutable auditing, formal disputes, and adjudication are planned. Deleting a vacant apartment also deletes its occupancy history through the database foreign key; this is not permanent audit retention.
  * Immutable event logging: captures who modified bills, who changed complaint status, who authorized expenses, and timestamps.
  * Formal dispute filing mechanism for residents (disputing a service charge or dissatisfaction with a closed maintenance ticket).
  * Manager adjudication portal with dispute resolution notes and audit history.

---

## Out-of-Scope Modules in the Build

These two modules ship in the product but are **not** part of the 20 core feature areas above, so they are excluded from the roadmap counts and should not be presented as SRS coverage.

* **Community Marketplace** `[Assigned: Alid]` `[Implemented]` — `/marketplace` and `/api/marketplace` over `V16`/`V17`. Residents create service and tutoring listings with categories and class levels, other residents apply, the poster selects an applicant, and listings can be booked, hidden, restored, or closed. Tutor listings store university/class metadata.
* **CommuteMate** `[Assigned: Alid]` `[Implemented]` — `/commutemate` and `/api/commutemate` over `V18`–`V20`. Residents publish rides (route, time, seats), others book or cancel seats, and the driver starts, ends, and completes the ride; bookings track confirmation state and my-activity views list both sides.
