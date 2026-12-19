# BariLog — Comprehensive Project Feature Specification

BariLog is an all-in-one smart residential building management platform designed for medium-to-large apartment communities (typically 50–100+ apartments). It eliminates fragmented communication (WhatsApp groups, ad-hoc spreadsheets, paper registers) and provides an integrated, transparent, role-based platform.

## Purpose and Implementation Status

This file defines the intended 20-feature product scope. [README.md](README.md) covers setup, current module behavior, and API usage; [DESIGN.md](DESIGN.md) covers the interface rules.

**Source review: 2026-11-18.** “Implemented” means code exists for the listed scope; it does not certify runtime behavior or production readiness. “Partial” means a subset exists. “Planned” means the full feature has no dedicated implementation in this checkout. The role responsibilities and feature bullets below describe target requirements unless explicitly marked **Current**.

Current foundations include registration/login, JWT access tokens, refresh cookies, role checks, and user APIs. Application pages are Overview (`/` or `/overview`), Apartment Registry (`/apartments`), Resident Directory (`/directory`), and Documents (`/documents`), plus login/register. Other sidebar modules are placeholders. Updates appear after fetches or actions; no live push transport is implemented.

Document complaints and maintenance agreements are strictly scoped to the manager's assigned buildings (`isResidentInManagedBuilding`), and resolving complaints or acknowledging agreements for another manager's building is blocked with `403 Forbidden`. Building-level maintenance contracts (elevators, generators, fire safety) are transparently accessible by building owners and residents. Building managers and administrators are strictly decoupled from apartment tenancy. Feature 04 provides consent-aware contact responses, contact privacy preferences, and assigned-security building scope.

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
  * **Current:** User profiles and apartment-to-owner/resident links exist. Family records, identity document storage, lease lifecycle, and move-in/out workflows remain planned.
  * Resident profiles, family/occupant details, identity verification documents.
  * Tenancy contracts, lease agreements, start/end dates, move-in and move-out checklists and clearance certificates.
  * Dynamic apartment-to-resident assignments.

* **03. Digital Document Repository** `[Assigned: Alid]` `[Implemented]`
  * **Current:** The `/documents` page and `/api/documents` API manage structured building rules, notices, complaints, and maintenance agreement records. V3 creates these tables and seeds 10 rules. Managers/admins create rules and notices, resolve complaints, and acknowledge agreements; residents submit complaints/agreements and see their own plus management agreements. Complaints and maintenance agreements are strictly building-scoped: managers can only view and resolve complaints or agreements for residents in their managed buildings (`isResidentInManagedBuilding`). Building-level maintenance contracts (elevators, generators, fire safety) are marked `NOTED` and visible to all owners/tenants for transparency; flat-level contracts start `PENDING` until acknowledged by a manager. Non-managers read active notices. On-demand expiry reminders exist for notices and agreements. File upload/download, general document types, and background delivery of alerts remain planned.
  * Centralized digital storage for building bylaws, deed/title deeds, tenancy contracts, fire certificates, vendor contracts, and meeting minutes.
  * Granular role-based view/download permissions (public, resident-only, committee-only).
  * Document expiration tracking and alert reminders (e.g., lift license renewal, fire inspection expiry).

* **04. Resident Directory and Emergency Contacts** `[Assigned: Ilham]` `[Implemented]`
  * **Current:** `/directory` provides a building-scoped resident phonebook, separate default-off phone/email/emergency sharing preferences (managed via `/api/directory/me/preferences` and `/api/directory/privacy`), and optional blood group, next-of-kin and physician records. Managers/admins maintain emergency profiles; assigned security and building managers retain emergency access regardless of peer consent. Security assignment/revocation and admin manager association are included. Existing apartment/user responses respect contact privacy. Multi-building isolation ensures managers only see directories for their assigned buildings. Backend and transport tests and a client build cover this implementation.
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

* **06. Bill Payment and Receipt Management** `[Implemented]`
  * **Current:** Integrated into `/finance` (`ServiceCharges.jsx`), `/api/service-charges/{id}/pay-online`, `/api/service-charges/{id}/manual-payment`, `/api/service-charges/{id}/record-payment`, `/api/payments/pending`, `/api/payments/{id}/verify`, `/api/payments/{id}/slip`, and `/api/payments/{id}/receipt/pdf` (`V9__bill_payments_and_receipts.sql`). Residents view monthly dues with deterministic `INV-YYYYMM-######` invoice numbers and itemized breakdowns, pay via online gateway simulation (Card/SSLCommerz, bKash, Nagad sandbox), or upload manual payment slips (PNG/JPG/WEBP/PDF) for manager verification. Managers/admins verify or reject pending slips (or record offline payments) with cross-building isolation via `DirectoryAccessService`. Verified payments generate unique `RCP-YYYYMM-######` receipt numbers, downloadable PDF receipts, and update `ServiceCharge.status` to `PAID`, automatically updating Feature 08 financial transparency metrics. Tenant and owner billing are separated per payer: a tenant sees and pays only their flat's tenant bill, and the owner sees and pays only their own flat's owner bill (from rules flagged "charge flat owner") — owners are never billed for flats they rent out. One active payment per bill (pending slip or verified payment) is enforced by a partial unique index (`V12__one_active_payment_per_charge.sql`), so a bill can never be paid twice. Payment, slip, and receipt access are restricted to the bill's payer, with managers retaining verification access.
  * Digital ledger of monthly dues, breakdown of costs (water, generator, security, elevator maintenance, sinking fund).
  * Online payment simulation/gateway integration, manual payment slip uploads, manager verification.
  * Automated receipt generation (PDF) with unique invoice numbers and payment tracking.

* **07. Expense and Budget Tracking** `[Planned]`
  * Categorized expenditure tracking (cleaning, security staff payroll, diesel for generator, lift repairs, gardening).
  * Monthly and annual budget setting per category with variance analysis (actual vs. budgeted).
  * Expense approval workflows with attached receipts, vendor bills, and vouchers.

* **08. Financial Transparency Dashboard** `[Assigned: Ibrahim]` `[Implemented]`
  * **Current:** `/transparency` and `/api/finance/transparency` provide a building-scoped, read-only financial portal for residents (and management controls for managers/admins). Displays approved monthly and annual income vs. expenditure summaries (integrating paid service charges from Feature 05 and approved ledger entries), sinking fund and general reserve balances, anonymized aggregate outstanding dues (plus the resident's own pending dues), 6-month/12-month comparison charts, category breakdowns, and downloadable PDF and Excel-compatible CSV statements. Cross-building isolation is enforced via `DirectoryAccessService`.
  * Read-only financial portal for residents to view approved monthly income vs. expenditure.
  * Sinking fund balance and building reserve fund visibility.
  * List of aggregate outstanding dues (without undue public shaming or with privacy controls).
  * Downloadable monthly and annual financial statements (PDF/Excel).

---

### C. Maintenance and Shared Resources (Features 9–13)

* **09. Maintenance Complaint and Ticketing System** `[Partial]`
  * **Current:** Residents file text complaints in the Documents module. Managers view complaints only from residents in their managed buildings and resolve them with a note; resolving complaints in other managers' buildings is strictly forbidden (`403 Forbidden`). Only `OPEN` and `RESOLVED` exist; photos, location fields, priority, assignments, SLA tracking, and the remaining lifecycle states are planned.
  * Resident-facing ticket creation for personal flat or common areas (plumbing, electrical, elevator, masonry, pests).
  * Photo attachments, location tagging (flat vs. 3rd-floor corridor), priority tags (Low, Medium, High, Emergency).
  * Ticket status lifecycle: Open -> Assigned -> In Progress -> Resolved -> Closed -> Reopened.

* **10. Work Assignment and SLA Tracking** `[Planned]`
  * Manager dispatch interface to assign tickets to in-house technicians or external vendors.
  * Service Level Agreement (SLA) timers based on priority (e.g., water leaks: 4 hrs, bulb replacement: 24 hrs).
  * Automatic escalation alerts to committee members for overdue tickets.

* **11. Preventive Maintenance Scheduler** `[Planned]`
  * Recurring task scheduler for building assets (generator check every 2 weeks, water tank cleaning every 6 months, elevator service every month, fire extinguisher audit annually).
  * Checklists, service vendor logs, and historical maintenance track record.

* **12. Repair Vendor and Quotation Management** `[Planned]`
  * **Current:** The Documents module stores vendor name, service type, dates, and descriptions on maintenance agreements. Contracts are split into Building-Level (managed infrastructure like lifts, generators; visible to all residents/owners) and Flat-Level (private in-unit contractor jobs submitted by residents, acknowledged by managers). A vendor directory, quotations, ratings, attachments, and completion sign-offs remain planned.
  * Vendor database (electricians, plumbers, lift manufacturers, painters) with rating and contact history.
  * Multi-quotation submission and comparison workflow for major repair projects.
  * Storage of vendor contracts, warranty certificates, and work completion sign-offs.

* **13. Shared Facility Booking** `[Planned]`
  * Reservation engine for shared resources: rooftop garden, community hall, BBQ patio, guest parking slots.
  * Slot availability calendar, capacity caps, booking rules (e.g., max 1 weekend booking per month), and cleaning fee charges.
  * Instant or manager-approved booking workflow preventing double bookings.

---

### D. Security and Community Coordination (Features 14–17)

* **14. Visitor Pre-Approval and Entry Logs** `[Assigned: Alid]` `[Implemented]`
  * Resident pre-authorization of guests/cabs/services with a digital pass / 4-digit OTP / QR code.
  * Gatekeeper/Security tablet UI to record walk-in visitors, take photos, capture purpose, verify approval, and log departure time.
  * Real-time entry notification push/SMS to the respective resident.

* **15. Parcel and Delivery Register** `[Implemented]`
  * **Current:** `/parcels` and `/api/parcels` (`ParcelController`, `ParcelService`, `V21__parcels.sql`) let security staff assigned to a building log a parcel for a flat with a current resident (courier/sender and optional description). Each parcel gets a 4-digit pickup code that only the flat's resident sees on their own list; security and managers never see codes, and a vacant flat cannot receive a parcel. When the resident collects it, security enters the code the resident gives; a match marks the parcel `COLLECTED` with who handed it over and when, and the same code cannot be used again. Residents see only their own parcels; managers/admins have a read-only view of parcels in their buildings; codes are unique among waiting parcels in a building. Cross-building isolation reuses `BuildingSecurityAssignment` and `DirectoryAccessService`. SMS/email/push notifications and photo or signature proof remain planned.
  * Security checkpoint logs parcels from couriers (Amazon, courier services, food delivery).
  * Automated notification to resident with locker/security desk reference code.
  * Digital signature or OTP verification when resident collects their parcel.

* **16. Notices, Polls, and Community Decisions** `[Partial]`
  * **Current:** Managers/admins publish and delete categorized notices with optional expiry. Categories currently are `GENERAL`, `URGENT`, `MAINTENANCE`, and `EVENT`. Polls, server-side read receipts, AGM minutes storage, and binding resolutions remain planned. Browser-local “new” markers are not read receipts.
  * Digital noticeboard with category tags (Urgent, General, AGM, Social) and read-receipt confirmations.
  * Democratic polling module for community decisions (e.g., painting color choice, festival budget approval).
  * Official archiving of Annual General Meeting (AGM) minutes and binding resolutions.

* **17. Incident and Emergency Reporting** `[Partial]`
  * **Current:** `/incidents` and `/api/incidents` (`IncidentController`, `IncidentService`, `V22__incidents.sql`) let residents (own building), security (assigned buildings) and managers/admins (managed buildings) report an incident with a type (`WATER_LEAKAGE`, `POWER_FAILURE`, `SECURITY_CONCERN`, `OTHER`), a short note and an optional flat. Managers/admins see all incidents of their buildings, newest first. A resident sees only incidents for flats where they are the tenant (current resident) or the owner, so residents of different flats do not see each other's incidents. Incidents with no flat (whole building / common area) are visible to managers/admins and assigned security, not to residents. Security personnel see all incidents of their assigned buildings. Only a manager/admin of that building can mark an incident `RESOLVED` with an optional note. Cross-building isolation reuses `DirectoryAccessService`. No alerts are sent by this feature: `IncidentService` publishes `IncidentReportedEvent` and `IncidentResolvedEvent` (package `com.barilog.events`) after saving, so Feature 18 (Smart Notifications) can add a listener to notify the responsible people without changing Feature 17. Photo attachments, panic/SOS button and investigation logs remain planned.
  * Panic/SOS or urgent incident report trigger (fire alarm, lift stuck, severe pipe burst, trespasser).
  * Instant multi-channel broadcast (Push/SMS/Email/In-app) to security, managers, and affected residents (hook ready via the two events; delivery belongs to Feature 18).
  * Post-incident investigation logs and preventive action documentation.

---

### E. Intelligence, Reporting, and Accountability (Features 18–20)

* **18. Smart Notifications and Reminders** `[Partial]`
  * **Current:** The Documents page fetches expiry reminders (default 30 days) and displays a banner and browser-local new-item markers. There is no background notification dispatcher, email/SMS/push delivery, central notification inbox, or preference center.
  * Central notification dispatcher: email, in-app bell notification, and SMS.
  * Configurable triggers: bill generation, due date approaching, overdue payment, visitor arrival, parcel received, ticket status change, AGM notice.
  * User-level notification preference center (opt-in / mute non-critical alerts).

* **19. Building Performance Analytics** `[Partial]`
  * **Current:** The registry displays occupancy counts and rate from `/api/buildings/{id}/occupancy-stats`. Overview is a module launcher, not a performance dashboard. Financial, maintenance, and utilization analytics remain planned.
  * Manager and committee executive dashboards.
  * Metrics: Mean Time to Resolution (MTTR) for complaints, recurring issue clusters, monthly cash flow, collection efficiency %, occupancy rates, and facility utilization rates.

* **20. Audit Trail and Dispute Resolution** `[Partial]`
  * **Current:** Occupancy transitions record previous/new status, users, effective date, timestamp, and notes. Cross-module immutable auditing, formal disputes, and adjudication are planned. Deleting a vacant apartment also deletes its occupancy history through the database foreign key; this is not permanent audit retention.
  * Immutable event logging: captures who modified bills, who changed complaint status, who authorized expenses, and timestamps.
  * Formal dispute filing mechanism for residents (disputing a service charge or dissatisfaction with a closed maintenance ticket).
  * Manager adjudication portal with dispute resolution notes and audit history.
