# BariLog (বাড়িলগ) — Smart Residential Operations & Management Platform

[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.0.4-brightgreen.svg?logo=springboot)](https://spring.io/projects/spring-boot)
[![Java](https://img.shields.io/badge/Java-17-orange.svg?logo=openjdk)](https://openjdk.org/)
[![React](https://img.shields.io/badge/React-19.0-blue.svg?logo=react)](https://react.dev/)
[![Vite](https://img.shields.io/badge/Vite-6-purple.svg?logo=vite)](https://vitejs.dev/)
[![SQLite](https://img.shields.io/badge/SQLite-3-003B57.svg?logo=sqlite)](https://www.sqlite.org/)
[![Flyway](https://img.shields.io/badge/Flyway-managed-red.svg?logo=flyway)](https://flywaydb.org/)
[![License](https://img.shields.io/badge/License-Academic%20Project-lightgrey.svg)](<>)

> **BariLog** aims to be a centralized web platform for medium-to-large residential apartment buildings (typically 50–100+ units). It eliminates fragmented communication (WhatsApp groups, ad-hoc spreadsheets, paper gate registers) and provides an integrated, transparent, role-based platform for residents, committee managers, technicians, and security staff.

**Documentation roles:** This README covers setup, current behavior, and API usage. [FEATURES.md](FEATURES.md) defines the full product scope and implementation gaps. [DESIGN.md](DESIGN.md) defines visual rules and labels future interface patterns.

**Status checked against source: 2026-12-19.** All eight apartment, resident, and finance features (**01–08**) plus visitor management (**14**) and the parcel register (**15**) are implemented across the Spring Boot backend, Flyway-managed SQLite schema (`V1`–`V21`), and React frontend. Two out-of-scope modules (Community Marketplace, CommuteMate) also ship. Maintenance, facilities, incidents, notifications, analytics, and audit remain planned or partial.

---

## Table of Contents

1. [Problem Statement & Vision](#problem-statement--vision)
2. [User Roles & Access Levels](#user-roles--access-levels)
3. [Architecture & Tech Stack](#architecture--tech-stack)
4. [Repository Structure](#repository-structure)
5. [Implemented Modules (Features 01–08, 14–15)](#implemented-modules-features-0108-1415)
6. [20-Feature Collaborative Roadmap](#20-feature-collaborative-roadmap)
7. [Quick Start Guide](#quick-start-guide)
8. [Quick Usage Walkthrough](#quick-usage-walkthrough)
9. [API Reference & Sample Payloads](#api-reference--sample-payloads)
10. [Developer Guidelines for Future Features](#developer-guidelines-for-future-features)

---

## Problem Statement & Vision

In typical multi-family buildings with 50–100 flats:

- Residents discuss critical water/lift failures in unstructured WhatsApp groups where issues get buried.
- Managers track maintenance expenses and service charges in private spreadsheets, creating financial suspicion and disputes.
- Physical guest logs and parcel deliveries are handwritten in paper books, causing lost deliveries and security risks.
- Flat ownership, tenant turnover, and occupancy records are scattered across manual files.

**BariLog** aims to solve this by offering a shared, auditable operational ledger where physical assets, occupancy states, financial transactions, maintenance SLAs, and security registers are recorded and verified in real-time.

---

## User Roles & Access Levels

The backend checks authentication and role permissions; the frontend hides restricted actions. The sidebar is filtered by role. Broader intended responsibilities are in [FEATURES.md](FEATURES.md).

| Role                             | System Authority | Current behavior                                                                                                                                                                                                                                                                                                                                                                                                                                                                        |
| :------------------------------- | :--------------- | :-------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| **Building Manager / Committee** | `ROLE_MANAGER`   | Create buildings/floors; create, edit, and delete vacant apartments; change occupancy; manage resident and tenancy agreements; configure charge rules and generate monthly bills; verify payment slips and record offline payments; maintain budget categories, allocations, and expenses; upload and archive repository documents; approve or deny guest passes; maintain the resident directory and security assignments. Managers cannot be assigned as apartment residents/tenants. |
| **Resident / Apartment Tenant**  | `ROLE_RESIDENT`  | Read registry data; view and pay their own tenant/owner bill and download receipts; view transparency reports; browse `PUBLIC` repository documents; manage privacy preferences in the directory; request guest passes; use the marketplace and CommuteMate.                                                                                                                                                                                                                            |
| **Maintenance Staff / Vendor**   | `ROLE_STAFF`     | Authenticated read access to the building registry; no operational module exists yet, and a dedicated job queue is planned.                                                                                                                                                                                                                                                                                                                                                             |
| **Security Personnel**           | `ROLE_SECURITY`  | Authenticated read access to assigned buildings, the emergency directory, and guest passes without gate codes; verify a visitor's code to check them in at the gate; log parcels at the gate and mark them collected with the resident's pickup code.                                                                                                                                                                                                                                                                                         |
| **System Administrator**         | `ROLE_ADMIN`     | Manager module actions plus user deletion and cross-building manager assignments through the API.                                                                                                                                                                                                                                                                                                                                                                                       |

`GET /api/users` is available to managers/admins. Registry reads and modifications enforce strict building authorization: managers only see buildings they manage, and querying another manager's building yields `403 Forbidden`. Repository documents are building-scoped and filtered by `accessLevel` (`PUBLIC` for residents and managers, `MANAGER_ONLY` for managers/admins), and the file endpoint applies the same check. Guest passes are scoped to the resident's building or the security officer's assigned buildings.

---

## Architecture & Tech Stack

```mermaid
flowchart LR
    subgraph Client["Frontend Client (Vite + React 19)"]
        UI[Design System / Matrix View]
        Context[Auth & Building Context]
        API_Client[Resilient API Client]
    end

    subgraph Server["Backend Server (Spring Boot 4.0.4)"]
        Sec[Spring Security + JWT Filter]
        Controllers[REST Controllers]
        Services[Transactional Service Layer]
        Mappers[MapStruct DTO Mappers]
        Repos[Spring Data JPA Repositories]
    end

    subgraph Database["Relational Store (SQLite file)"]
        Flyway[Flyway Migrations V1–V21]
        Tables[(users, buildings, floors, apartments, tenancy_agreements, documents, service_charges, bill_payments, financial_records, expenses, guest_passes, parcels, listings, carpool_rides)]
    end

    UI --> Context --> API_Client
    API_Client -- "REST / JSON (JWT + Cookie)" --> Sec
    Sec --> Controllers --> Services --> Mappers & Repos
    Repos --> Tables
    Flyway -.-> Tables
```

### Backend

- **Framework**: Spring Boot 4.0.4 (Maven Java target: 17)
- **Security**: Spring Security stateless architecture with JJWT (API/impl 0.12.6; Jackson adapter 0.12.5)
  - Short-lived signed JWT access token transmitted in the `Authorization: Bearer <token>` header.
  - Long-lived HttpOnly refresh token cookie for transparent session renewal.
- **Database Persistence**: Spring Data JPA / Hibernate ORM with the SQLite JDBC driver; the database is a local `barilog.db` file relative to the backend process working directory (`Server/barilog.db` when started from `Server/`).
- **Database Migrations**: Flyway Community edition for deterministic, versioned SQL migrations (`V1`–`V21`). Migrations run automatically on startup and create the database file if it is missing.
- **Data Transfer**: MapStruct 1.6.2 and Project Lombok for compile-time boilerplate-free mapping.

### Frontend

- **Framework**: React 19 (SPA) with Vite 6 (`^6.2.0` in `Client/package.json`).
- **Routing**: `react-router-dom` v7 with `ProtectedRoute` guards and role-gated action controls.
- **Design System**: Tailored architectural blueprint interface inspired by [DESIGN.md](DESIGN.md):
  - Primary Accent: Architectural Teal (`#0D9488`).
  - Surfaces: Light canvas (`#F8FAFC`), white cards (`#FFFFFF`), slate text (`#0F172A`), and hairline borders (`#E2E8F0`).
  - Font: Plus Jakarta Sans / Inter with `tabular-nums` for precision metrics.
  - Icons: `lucide-react`.

---

## Repository Structure

```
BariLog/
├── FEATURES.md                       # Comprehensive 20-feature specification
├── DESIGN.md                         # UI/UX design tokens & visual blueprint rules
├── README.md                         # Main documentation & developer onboarding
├── .gitignore                        # Global repository ignore rules (ignores .env)
│
├── Server/                           # Spring Boot Backend Project
│   ├── mvnw / mvnw.cmd               # Maven wrapper executable
│   ├── pom.xml                       # Maven build file (Spring Boot 4, Flyway, JJWT, SQLite)
│   ├── .env.example                  # Environment template (NO secrets)
│   ├── .gitignore                    # Backend-specific ignore rules
│   └── src/
│       ├── main/
│       │   ├── java/com/barilog/
│       │   │   ├── config/           # SecurityConfig, JwtConfig
│       │   │   ├── controllers/      # Auth, User, Building, Apartment, Resident, ResidentDirectory, BuildingSecurityAssignment, Document, ServiceCharge, BillPayment, Expense, FinancialTransparency, GuestPass, Parcel, Marketplace, CommuteMate
│       │   │   ├── dtos/             # Request & Response DTO records
│       │   │   ├── entities/         # Users/roles, Building, Floor, Apartment, OccupancyHistory, Resident, ResidentProfile, TenancyAgreement, documents, ServiceCharge, ChargeRule, BillPayment, Expense, Budget*, FinancialRecord, GuestPass, Parcel, MarketplaceListing, CarpoolRide
│       │   │   ├── exceptions/       # GlobalExceptionHandler, ResourceNotFound, DuplicateResource
│       │   │   ├── filters/          # JwtAuthenticationFilter
│       │   │   ├── mappers/          # MapStruct mappers (ApartmentMapper, BuildingMapper, UserMapper)
│       │   │   ├── repositories/     # Spring Data JPA interfaces
│       │   │   └── services/         # Auth, Building, Apartment, Residency, Directory, Document, ServiceCharge, BillPayment, Expense, FinancialTransparency, GuestPass, Parcel, Marketplace, CommuteMate
│       │   └── resources/
│       │       ├── application.yaml  # Spring configuration referencing env variables
│       │       └── db/migration/     # Flyway SQL schema scripts (V1–V21)
│       └── test/                     # Service and API test suites (Apartment, Building, Auth, ServiceCharge, BillPayment, ExpenseBudget, FinancialTransparency, Residency, ResidentDirectory, DirectoryPrivacy, Parcel)
│
└── Client/                           # React + Vite Frontend Project
    ├── package.json                  # Dependencies (React 19, react-router-dom, lucide-react)
    ├── vite.config.js                # Port 5173 with proxy /api -> http://localhost:8080
    ├── index.html                    # Root HTML document
    └── src/
        ├── components/
        │   ├── common/Logo.jsx       # SVG Ledger Facade brand mark
        │   ├── layout/               # AppLayout, Sidebar, Header
        │   ├── apartment/            # UnitSlideOver (specifications & audit trail drawer)
        │   └── modals/               # CreateBuildingModal, AddFloorModal, CreateApartmentModal, UpdateOccupancyModal
        ├── context/                  # AuthContext (login, logout, active user profile)
        ├── pages/
        │   ├── Auth/                 # Login.jsx, Register.jsx
        │   ├── Overview/             # Overview.jsx (Executive module console)
        │   ├── ApartmentRegistry/    # Elevation matrix & table view
        │   ├── ResidentManagement/   # Resident profiles & tenancy agreements
        │   ├── ResidentDirectory/    # Directory, privacy preferences, emergency records
        │   ├── DocumentRepository/   # File repository: upload, search, preview, archive
        │   ├── ServiceCharges/       # Charge rules, bill generation, payments, receipts
        │   ├── ExpenseTracking/      # Budget categories, allocations, expenses, variance
        │   ├── FinancialTransparency/# Income vs. expenditure, reserves, exports
        │   ├── GuestAshbe/           # Visitor passes and gate verification
        │   ├── ParcelRegister/       # Parcel logging, pickup codes, collection
        │   ├── CommunityMarketplace/ # Out-of-scope module: listings and applications
        │   └── CommuteMate/          # Out-of-scope module: shared rides
        └── services/                 # api.js (Fetch wrapper with a refresh-and-retry path)
```

---

## Implemented Modules (Features 01–08, 14–15)

- **01. Apartment Registry & Occupancy (`/apartments`)**: Building and floor hierarchy, physical unit specs (`sizeSqft`, BHK, meters, parking), interactive elevation matrix & list views, occupancy state machine (`VACANT`, `OWNER_OCCUPIED`, `RENTED`), occupancy audit history, occupied-unit deletion guard, manager/tenancy decoupling, and strict multi-building manager isolation.
- **02. Resident & Tenancy Management (`/residents`, manager/admin)**: Resident profiles with owner/tenant classification, tenancy agreements with commencement/expiry dates, rent, deposit, and rental terms, separate move-in and move-out inspections (`PATCH /api/tenancies/{id}/inspections`), termination with reason, and archival. Family records and identity-document storage remain planned.
- **03. Digital Document Repository (`/documents`)**: Real file repository rebuilt in `V14`/`V15` — multipart upload into 7 seeded categories, `PUBLIC` vs. `MANAGER_ONLY` access levels, inline preview and download of stored bytes, metadata editing, archive/restore, category filtering and search, and a manager-facing expiry/renewal banner (`/api/documents/expiring`). The earlier rules/notices/complaints/agreements tabs no longer exist.
- **04. Resident Directory & Emergency Contacts (`/directory`)**: Building-scoped resident phonebook, three-tier opt-in contact privacy preferences (`sharePhone`, `shareEmail`, `shareEmergencyContacts`), emergency medical/next-of-kin register, and building-scoped security guard assignments.
- **05. Automated Monthly Service Charge Generation (`/finance`)**: Configurable building charge rules (`FIXED`, `PER_SQFT`, `SHARED_UTILITY`) with "charge vacant flats", "charge flat tenant" and "charge flat owner" flags, so a rule can bill the tenant, the owner, or both (a tenant pays rent + their utility; the owner pays only their own flat's owner-flagged charges, never for flats they rent out), payer-split monthly bill generation (separate tenant and flat-owner bills), idempotent re-runs, and itemized resident fee breakdowns.
- **06. Bill Payment & Receipts (`/finance`)**: Tenants and owners each see and pay only the bill addressed to them (`payerType` `RESIDENT` / `OWNER`), with online gateway simulation, manual slip upload and manager verification, offline recording, and PDF receipts. Managers still see and verify every bill for their buildings.
- **07. Expense & Budget Tracking (`/expenses`, manager/admin)**: Building-scoped budget categories, monthly/annual allocations, expense recording (category, amount, vendor, voucher), and a budget-vs-actual variance overview.
- **08. Financial Transparency Dashboard (`/transparency`)**: Building-scoped, read-only resident portal displaying approved monthly/annual income vs. expenditure, sinking & reserve fund balances, anonymized aggregate outstanding dues, 6-month/12-month comparison charts, category breakdowns, and downloadable **PDF** and **Excel (CSV)** statements.
- **14. Guest Ashbe — Visitor Pre-Approval & Gate Verification (`/guests`)**: Resident visitor pre-approval passes with 3-digit gate verification codes, manager/admin approval & denial, resident cancellation, and security code verification with gate check-in.
- **15. Parcel & Courier Delivery Register (`/parcels`)**: Security logs parcels at the gate for a flat (courier + optional note); the flat's resident sees a 4-digit pickup code, and security enters that code to mark the parcel collected.
- **13. Shared Facility Booking (`/facilities`)**: Managers add building facilities (community hall, rooftop garden, BBQ patio, guest parking, other) with capacity, cleaning fee, approval mode and a weekend booking limit. Residents read a monthly slot calendar and book a free slot; active bookings block overlapping slots (including `FULL_DAY`), and managers approve or reject pending requests.

**Out-of-scope modules:** **Community Marketplace** (`/marketplace`, `V16`–`V17`) lets residents post listings, apply, and book; **CommuteMate** (`/commutemate`, `V18`–`V20`) lets residents share rides with seat booking and ride lifecycle tracking. Neither belongs to the 20 core feature areas.

---

## 20-Feature Collaborative Roadmap

Statuses reflect the current codebase (`main`).

| Module                         | #      | Feature Title                                       | Assignee    | Status                                             |
| :----------------------------- | :----- | :-------------------------------------------------- | :---------- | :------------------------------------------------- |
| **A. Apartment & Resident**    | **01** | **Apartment Registry & Occupancy Management**       | **Ibrahim** | **Implemented**                                    |
|                                | **02** | **Resident and Tenancy Management**                 | **Bryan**   | **Implemented**                                    |
|                                | **03** | **Digital Document Repository**                     | **Alid**    | **Implemented**                                    |
|                                | **04** | **Resident Directory & Emergency Contacts**         | **Ilham**   | **Implemented**                                    |
| **B. Finance & Transparency**  | **05** | **Automated Monthly Service Charge Generation**     | **Farhan**  | **Implemented**                                    |
|                                | **06** | **Bill Payment & Digital Receipt Management**       | **Farhan**  | **Implemented**                                    |
|                                | **07** | **Expense & Budget Category Tracking**              | **Bryan**   | **Implemented**                                    |
|                                | **08** | **Financial Transparency Dashboard**                | **Ibrahim** | **Implemented**                                    |
| **C. Maintenance & Resources** | 09     | Maintenance Complaint & Ticketing System            | **Ilham**   | **Implemented**                                    |
|                                | **10** | **Work Assignment & SLA Tracking**                  | **Ibrahim** | **Implemented**                                    |
|                                | 11     | Preventive Maintenance Scheduler                    | —           | Planned                                            |
|                                | 12     | Repair Vendor & Quotation Management                | —           | Planned                                            |
|                                | 13     | Shared Facility Booking (Rooftop, Hall)             | **Ilham**   | **Implemented**                                    |
| **D. Security & Community**    | **14** | **Visitor Pre-Approval & Entry Logs (Guest Ashbe)** | **Alid**    | **Implemented**                                    |
|                                | **15** | **Parcel & Courier Delivery Register**              | **Farhan**  | **Implemented**                                    |
|                                | 16     | Notices, Resident Polls & Decisions                 | **Ilham**   | Implemented: notices, polls, AGM resolutions       |
|                                | 17     | Incident & Emergency Incident Broadcast             | **Farhan**  | Partial: reporting + resolve only; alerts via 18   |
| **E. Intelligence & Audit**    | **18** | **Smart Notifications & Reminders**                 | **Ibrahim** | **Implemented**                                    |
|                                | 19     | Building Performance Analytics                      | —           | Partial: occupancy statistics only                 |
|                                | 20     | Audit Trail & Dispute Resolution                    | —           | Partial: occupancy history only                    |

---

## Quick Start Guide

### Prerequisites

- **Java Development Kit (JDK)**: Version 17 or newer (Maven targets Java 17)
- **Node.js**: Version 18+ and `npm`
- **No database server needed.** SQLite is embedded; `Server/barilog.db` is created automatically on first run.

---

### Step 1: Backend Configuration & Startup

1. Navigate to the `Server` directory:
   ```bash
   cd Server
   ```
2. Create your local `.env` configuration file from the template:
   ```bash
   cp .env.example .env
   ```
3. Edit `Server/.env` and set a JWT secret:
   ```env
   # Base64-encoded 256-bit secret (generate with openssl rand -base64 32)
   JWT_SECRET=<paste-your-generated-base64-secret-here>
   PORT=8080
   ```
4. Run the unit test suite to verify business logic:
   ```bash
   ./mvnw test
   ```
5. Start the Spring Boot backend server:
   ```bash
   ./mvnw spring-boot:run
   ```

When run from `Server/`, Flyway creates `Server/barilog.db`, applies `V1`–`V21`, and seeds the 7 document categories. The server defaults to `http://localhost:8080`.

### Reset the local database

For a disposable local database only: stop the backend, back up anything needed, delete the database file used by that process, and start it again. This removes all local accounts and records. Flyway rebuilds `V1`–`V21` and the seed document categories. Database files are git-ignored.

---

### Step 2: Frontend Client Startup

1. Open a new terminal and navigate to the `Client` directory:
   ```bash
   cd Client
   ```
2. Install dependencies:
   ```bash
   npm install
   ```
3. Start the Vite development server:
   ```bash
   npm run dev
   ```
   _The application will be live at `http://localhost:5173`._

---

## Quick Usage Walkthrough

### 1. Manager Onboarding & Flat Creation

1. Use an existing trusted manager account; public registration creates resident accounts only.
2. Obtain that account through trusted local/administrator provisioning if none exists.
3. Sign in on the `/login` screen.
4. You will be greeted with the **Overview** dashboard on `/` (or click **Apartment Registry** on `/apartments`).
5. Click **"New Building"** → Name: `Green Valley Tower A`, Address: `Road 12, Banani`, Total Floors: `10`.
6. Click **"Add Floor"** → Floor: `1`, Wing: `Main`.
7. Click **"+ Register Apartment"** → Unit: `1A`, Gross Area: `1450 sqft`, Layout: `3 BHK`, Owner: `Mr. Rahim`, Status: `VACANT`. _(Note: Managers/admins cannot be selected as residents or tenants)._
8. The unit immediately appears in the elevation matrix. Click on unit `1A` to inspect its slide-over specs drawer.
9. Click **"Change Status"** inside the drawer → Change to `RENTED` or `OWNER_OCCUPIED`, specify effective transition date and reason notes. `RENTED` requires the user ID of an existing resident; register that account first.
10. The drawer instantly appends a new chronological entry to the **Occupancy Audit Trail**.

### 2. Resident Experience (Role-Gated)

1. Log out using the sidebar sign-out icon (redirects immediately to `/login`).
2. Register a second account; the public form creates a resident account.
3. Log in as the resident. Notice:
   - Administrative buttons (`New Building`, `Add Floor`, `Register Apartment`) are automatically hidden.
   - The header displays a **"Resident Access: View & Emergency Directory"** badge. Open `/directory` for the implemented directory and emergency contacts.
   - Opening an apartment drawer displays specifications in read-only mode with the **"Delete Unit"** and **"Change Status"** controls hidden.

---

## API Reference & Sample Payloads

All protected endpoints require the HTTP header:
`Authorization: Bearer <your_access_token>`

### 1. Authentication Endpoints

Use `GET /api/auth/refresh` with the refresh cookie to renew access, and `GET /api/auth/me` with an access token to retrieve the current profile.

#### Register User

```bash
POST /api/users/register
Content-Type: application/json

{
  "name": "Sarah Ahmed",
  "email": "sarah@example.com",
  "password": "Password123!",
  "phoneNumber": "+8801700112233",
  "role": "RESIDENT"
}
```

#### User Login

```bash
POST /api/auth/login
Content-Type: application/json

{
  "email": "sarah@example.com",
  "password": "Password123!"
}
```

_Returns `{"accessToken": "..."}` and sets an HttpOnly `refreshToken` cookie._

#### Revoke Session / Logout

```bash
DELETE /api/auth/logout
```

_Clears the HttpOnly refresh token cookie and revokes the token in the database._

---

### 2. Feature 01 Endpoints

#### Register Building (Manager/Admin)

```bash
POST /api/buildings
Authorization: Bearer <token>
Content-Type: application/json

{
  "name": "Green Valley Tower",
  "address": "Block D, Bashundhara R/A",
  "totalFloors": 12
}
```

#### Add Floor Level (Manager/Admin)

```bash
POST /api/buildings/1/floors
Authorization: Bearer <token>
Content-Type: application/json

{
  "floorNumber": 4,
  "blockWing": "East Wing",
  "description": "4-unit residential layout"
}
```

#### Register Apartment (Manager/Admin)

```bash
POST /api/apartments
Authorization: Bearer <token>
Content-Type: application/json

{
  "buildingId": 1,
  "floorId": 1,
  "unitNumber": "4B",
  "sizeSqft": 1550.00,
  "netCarpetSqft": 1320.00,
  "bhkType": "3 BHK",
  "numberOfBedrooms": 3,
  "numberOfBathrooms": 3,
  "numberOfBalconies": 2,
  "parkingSlotNumber": "P-12",
  "utilityMeterNumber": "GAS-8821",
  "occupancyStatus": "VACANT",
  "ownerName": "Mrs. Farhana",
  "ownerPhone": "+8801811223344",
  "ownerEmail": "farhana@example.com"
}
```

#### Update Occupancy State (Manager/Admin)

```bash
PATCH /api/apartments/1/occupancy
Authorization: Bearer <token>
Content-Type: application/json

{
  "newStatus": "RENTED",
  "newResidentId": 4,
  "effectiveDate": "2026-12-01",
  "notes": "Lease agreement executed for 12 months with 2 months deposit."
}
```

#### Fetch Apartment Audit History

```bash
GET /api/apartments/1/history
Authorization: Bearer <token>
```

#### Delete Vacant Apartment (Manager/Admin)

```bash
DELETE /api/apartments/1
Authorization: Bearer <token>
```

_Returns `204 No Content`. If the flat is occupied, returns `400 Bad Request`._

---

### 3. Document Repository Endpoints (Feature 03)

All require authentication and enforce building access plus the document's `accessLevel`. “Authenticated” does not mean anonymous/public access. Storage is `documents` + `document_files` (SQLite BLOB) with categories in `document_categories`.

| Method | Path                                                              | Access / behavior                                                           |
| :----- | :---------------------------------------------------------------- | :-------------------------------------------------------------------------- |
| GET    | `/api/document-categories`                                        | Manager/admin/resident: list the 7 seeded categories                        |
| GET    | `/api/documents?buildingId=&categoryId=&search=&includeArchived=` | Manager/admin/resident: list documents, filtered by access level            |
| POST   | `/api/documents`                                                  | Manager/admin: multipart upload                                             |
| PUT    | `/api/documents/{id}`                                             | Manager/admin: update title, description, category, access level, expiry    |
| PATCH  | `/api/documents/{id}/archive`                                     | Manager/admin: archive                                                      |
| PATCH  | `/api/documents/{id}/restore`                                     | Manager/admin: restore from archive                                         |
| GET    | `/api/documents/{id}/file?inline=`                                | Manager/admin/resident: preview (`inline=true`) or download the stored file |
| GET    | `/api/documents/expiring?buildingId=&days=30`                     | Manager/admin: expired or soon-to-expire documents                          |

Upload is multipart; `accessLevel` is `PUBLIC` or `MANAGER_ONLY`.

```bash
curl -X POST http://localhost:8080/api/documents \
  -H "Authorization: Bearer <token>" \
  -F "buildingId=1" \
  -F "title=Lift licence 2026" \
  -F "categoryId=6" \
  -F "accessLevel=PUBLIC" \
  -F "expiryDate=2027-03-31" \
  -F "file=@lift-licence.pdf"
```

Other registry reads: `GET /api/buildings`, `/api/buildings/{id}`, `/api/buildings/{id}/floors`, `/api/buildings/{id}/occupancy-stats`, `/api/apartments`, `/api/apartments/{id}`. Apartment list accepts `buildingId`, `floorId`, `status`, `residentId`, `ownerId`. The service uses ordered filter branches; these are not arbitrary combinable filters (only `buildingId` + `status` are combined). Managers/admins can edit specifications with `PUT /api/apartments/{id}`; use the dedicated occupancy endpoint for transitions and history.

---

### 4. Resident & Tenancy Endpoints (Feature 02)

All routes below are manager/admin only.

| Method | Path                                                                 | Access / behavior                                         |
| :----- | :------------------------------------------------------------------- | :-------------------------------------------------------- |
| GET    | `/api/residents?buildingId=`                                         | List resident profiles, optionally scoped to one building |
| POST   | `/api/residents`                                                     | Create a resident profile                                 |
| GET    | `/api/residents/{id}`                                                | Read one profile                                          |
| PUT    | `/api/residents/{id}`                                                | Update a profile                                          |
| GET    | `/api/tenancies?buildingId=&apartmentId=&residentProfileId=&status=` | List agreements; `status` is `ACTIVE` or `ARCHIVED`       |
| POST   | `/api/tenancies`                                                     | Create an agreement                                       |
| GET    | `/api/tenancies/{id}`                                                | Read one agreement                                        |
| PUT    | `/api/tenancies/{id}`                                                | Update an agreement                                       |
| PATCH  | `/api/tenancies/{id}/inspections`                                    | Schedule or record move-in/move-out inspections           |
| POST   | `/api/tenancies/{id}/terminate`                                      | Terminate and archive an agreement                        |

`classification` drives how the occupant is treated elsewhere in the system and must be `OWNER` or `TENANT`; `phoneNumber` is validated on the backend, and `residentId` optionally links the profile to an existing login account.

```http
POST /api/residents
{
  "buildingId": 1,
  "name": "Rahim Uddin",
  "email": "rahim@example.com",
  "phoneNumber": "+8801711223344",
  "classification": "TENANT",
  "nidPassportNumber": "1990123456789",
  "occupation": "Engineer",
  "dateOfBirth": "1990-04-12",
  "permanentAddress": "Mirpur, Dhaka",
  "emergencyContact": {
    "name": "Fatima Uddin",
    "relationship": "Spouse",
    "phone": "+8801711223355"
  }
}
```

```http
POST /api/tenancies
{
  "apartmentId": 4,
  "residentProfileId": 2,
  "residentClassification": "TENANT",
  "commencementDate": "2026-12-01",
  "expiryDate": "2027-11-30",
  "monthlyRent": 25000.00,
  "securityDeposit": 50000.00,
  "rentalTerms": "12 months, 2 months deposit, utilities excluded.",
  "moveInInspectionDate": "2026-12-01",
  "moveInInspectionNotes": "Meter readings recorded."
}
```

Inspection updates accept any subset of `moveInInspectionDate`, `moveInInspectionStatus`, `moveInInspectionNotes`, `moveOutInspectionDate`, `moveOutInspectionStatus`, `moveOutInspectionNotes`. Termination accepts `terminationDate`, `terminationReason` (required), and the optional `moveOut*` fields.

### 5. Service Charge Endpoints (Feature 05)

| Method | Path                                      | Access / behavior                                 |
| :----- | :---------------------------------------- | :------------------------------------------------ |
| POST   | `/api/charge-rules`                       | Manager/admin: create a charge rule               |
| GET    | `/api/charge-rules?buildingId=`           | Manager/admin: list rules                         |
| PATCH  | `/api/charge-rules/{id}/active?value=`    | Manager/admin: activate or deactivate a rule      |
| DELETE | `/api/charge-rules/{id}`                  | Manager/admin: delete a rule (`204`)              |
| POST   | `/api/service-charges/generate`           | Manager/admin: generate bills for one month       |
| GET    | `/api/service-charges?buildingId=&month=` | Manager/admin: list bills, `month` as `YYYY-MM`   |
| GET    | `/api/service-charges/my`                 | Payer: own bills only (tenant bill or owner bill) |

```http
POST /api/charge-rules
{
  "buildingId": 1,
  "name": "Generator fuel",
  "ruleType": "SHARED_UTILITY",
  "amount": 1200.00,
  "applyToVacant": false,
  "applyToTenant": true,
  "applyToOwner": false
}
```

`ruleType` is `FIXED`, `PER_SQFT`, or `SHARED_UTILITY`. Generation is **manual**, not a scheduled job:

```http
POST /api/service-charges/generate
{ "buildingId": 1, "month": "2026-12" }
```

The response reports `billingMonth`, `generatedCount`, `skippedCount`, `totalBilled`, and the generated `charges`. Re-running for the same month is safe: flats with an existing bill for that month (or with no applicable rule) are counted in `skippedCount` instead of being duplicated.

### 6. Bill Payment & Receipt Endpoints (Feature 06)

| Method | Path                                       | Access / behavior                                                        |
| :----- | :----------------------------------------- | :----------------------------------------------------------------------- |
| POST   | `/api/service-charges/{id}/pay-online`     | Payer: simulated gateway payment (`ONLINE_SIMULATION`, `BKASH`, `NAGAD`) |
| POST   | `/api/service-charges/{id}/manual-payment` | Payer: multipart slip upload, status `PENDING_VERIFICATION`              |
| POST   | `/api/service-charges/{id}/record-payment` | Manager/admin: record an offline payment                                 |
| GET    | `/api/payments/pending?buildingId=`        | Manager/admin: slips awaiting verification                               |
| PATCH  | `/api/payments/{paymentId}/verify`         | Manager/admin: approve or reject a slip                                  |
| GET    | `/api/payments/{paymentId}/slip`           | Payer or manager: download the uploaded slip                             |
| GET    | `/api/payments/{paymentId}/receipt/pdf`    | Payer or manager: receipt PDF                                            |
| GET    | `/api/service-charges/{id}/receipt/pdf`    | Payer or manager: receipt PDF by bill                                    |

```http
POST /api/service-charges/12/pay-online
{ "paymentMethod": "BKASH", "gatewayChannel": "BKASH_SANDBOX", "notes": "Paid from savings" }
```

```bash
curl -X POST http://localhost:8080/api/service-charges/12/manual-payment \
  -H "Authorization: Bearer <token>" \
  -F "paymentMethod=BANK_TRANSFER" \
  -F "transactionReference=TRX-99231" \
  -F "notes=Bank transfer" \
  -F "file=@slip.jpg"
```

```http
PATCH /api/payments/5/verify
{ "approved": true, "verificationNote": "Matched bank statement." }
```

Verification moves the bill to `PAID`, assigns an `RCP-YYYYMM-######` receipt number, and feeds the transparency dashboard. `PaymentMethod` values are `ONLINE_SIMULATION`, `BANK_TRANSFER`, `BKASH`, `NAGAD`, `CASH`, and `CHEQUE`; `PaymentStatus` values are `PENDING_VERIFICATION`, `VERIFIED`, and `REJECTED`. One active payment per bill is enforced, so a second attempt is rejected.

### 7. Expense & Budget Endpoints (Feature 07)

| Method | Path                                                         | Access / behavior                         |
| :----- | :----------------------------------------------------------- | :---------------------------------------- |
| GET    | `/api/expenses/categories?buildingId=&includeInactive=`      | Manager/admin: list categories            |
| POST   | `/api/expenses/categories`                                   | Manager/admin: create a category          |
| PUT    | `/api/expenses/categories/{id}`                              | Manager/admin: rename or describe         |
| PATCH  | `/api/expenses/categories/{id}/active?value=`                | Manager/admin: activate/deactivate        |
| DELETE | `/api/expenses/categories/{id}`                              | Manager/admin: delete (`204`)             |
| GET    | `/api/expenses/allocations?buildingId=&period=&year=&month=` | Manager/admin: list budgets               |
| POST   | `/api/expenses/allocations`                                  | Manager/admin: allocate a budget          |
| PUT    | `/api/expenses/allocations/{id}`                             | Manager/admin: update an allocation       |
| GET    | `/api/expenses?buildingId=&period=&year=&month=&categoryId=` | Manager/admin: list expenses              |
| POST   | `/api/expenses`                                              | Manager/admin: record an expense          |
| PUT    | `/api/expenses/{id}`                                         | Manager/admin: update an expense          |
| GET    | `/api/expenses/overview?buildingId=&period=&year=&month=`    | Manager/admin: budget vs. actual variance |

```http
POST /api/expenses/allocations
{
  "buildingId": 1,
  "categoryId": 3,
  "periodType": "MONTHLY",
  "budgetYear": 2026,
  "budgetMonth": 12,
  "allocatedAmount": 15000.00,
  "notes": "Generator diesel"
}
```

```http
POST /api/expenses
{
  "buildingId": 1,
  "categoryId": 3,
  "expenseDate": "2026-12-05",
  "description": "Diesel refill for generator",
  "amount": 14500.00,
  "vendorName": "Padma Fuel Station",
  "vendorContact": "+8801811223344",
  "voucherNumber": "VCH-2026-0142",
  "voucherDate": "2026-12-05",
  "notes": "Receipt kept in the office file."
}
```

`periodType` is `MONTHLY` or `ANNUAL`; omit `budgetMonth` for annual allocations. `budgetYear` must be 2000–2100 and `amount` must be greater than zero. Expenses have no attachment field yet.

### 8. Guest Pass Endpoints (Feature 14)

| Method | Path                              | Access / behavior                                                                                                              |
| :----- | :-------------------------------- | :----------------------------------------------------------------------------------------------------------------------------- |
| GET    | `/api/guest-passes`               | Resident: own passes (with the code once approved); manager/admin: their buildings; security: assigned buildings without codes |
| POST   | `/api/guest-passes`               | Resident: request a visitor pass                                                                                               |
| PATCH  | `/api/guest-passes/{id}/decision` | Manager/admin: approve (issues a 3-digit code) or deny                                                                         |
| PATCH  | `/api/guest-passes/{id}/cancel`   | Resident: cancel an own pass                                                                                                   |
| POST   | `/api/guest-passes/verify`        | Security: verify the gate code and check the guest in                                                                          |

```http
POST /api/guest-passes
{
  "apartmentId": 4,
  "guestName": "Karim Ahmed",
  "numberOfGuests": 2,
  "visitDate": "2026-12-15",
  "expectedTime": "19:30"
}
```

```http
PATCH /api/guest-passes/7/decision
{ "approve": true, "note": "Expected for dinner." }
```

```http
POST /api/guest-passes/verify
{ "code": "482" }
```

Statuses move `PENDING` → `APPROVED`/`DENIED` → `CHECKED_IN`, or `PENDING` → `CANCELLED`. The 3-digit code is generated per building and visit date, is visible **only** to the requesting resident, and is never exposed to managers or security; security learns it from the guest at the gate. Verification only accepts a code for an approved pass on its visit date, rejects already-passed dates, and fails if the same code matches guests in more than one of the officer's assigned buildings.

### 9. Directory & Emergency Contacts (Feature 04)

Contact details are filtered per-field: a peer sees a value only when the resident has shared it, while building managers and assigned security keep operational emergency access. `STAFF` is refused outright by `/api/directory/buildings`.

| Method | Path                                                                | Access / behavior                                        |
| :----- | :------------------------------------------------------------------ | :------------------------------------------------------- |
| GET    | `/api/directory/buildings`                                          | Buildings the actor may browse (`STAFF` denied)          |
| GET    | `/api/directory/me/preferences`                                     | Read own sharing preferences                             |
| PUT    | `/api/directory/me/preferences`                                     | Replace all three sharing flags                          |
| PATCH  | `/api/directory/me/preferences`                                     | Same handler as `PUT`                                    |
| GET    | `/api/directory/me/emergency`                                       | Read own emergency record                                |
| PUT    | `/api/directory/me/emergency`                                       | Update own emergency record                              |
| PUT    | `/api/directory/me/phone`                                           | Update own phone number, body `{ "phoneNumber": "..." }` |
| GET    | `/api/buildings/{buildingId}/directory`                             | Phonebook rows for one authorized building               |
| GET    | `/api/buildings/{buildingId}/directory/{residentId}/emergency`      | One resident's emergency record, visibility-filtered     |
| PUT    | `/api/buildings/{buildingId}/directory/{residentId}/emergency`      | Manager/admin: maintain a resident's emergency record    |
| GET    | `/api/buildings/{buildingId}/security-assignments`                  | Manager/admin: list assigned security accounts           |
| PUT    | `/api/buildings/{buildingId}/security-assignments/{securityUserId}` | Manager/admin: assign a security account                 |
| DELETE | `/api/buildings/{buildingId}/security-assignments/{securityUserId}` | Manager/admin: revoke (`204`)                            |

```http
PUT /api/directory/me/preferences
{ "sharePhone": false, "shareEmail": false, "shareEmergencyContacts": true }
```

```http
PUT /api/buildings/1/directory/2/emergency
{
  "bloodGroup": "B+",
  "emergencyContactName": "Fatima Uddin",
  "emergencyContactRelationship": "Spouse",
  "emergencyContactPhone": "+8801711223355",
  "physicianName": "Dr. Alam",
  "physicianPhone": "+8801811223366"
}
```

All three sharing flags default to `false`, and the flags are independent — sharing a phone number does not expose an email address. Contact values come back with a visibility marker of `HIDDEN` (not shared), `NOT_PROVIDED` (no value stored), or `VISIBLE`. Assigning security is scoped to the manager's own buildings; only an admin can attach a manager to a building.

### 10. Financial Transparency (Feature 08)

| Method | Path                                                                    | Access / behavior                                                      |
| :----- | :---------------------------------------------------------------------- | :--------------------------------------------------------------------- |
| GET    | `/api/finance/transparency?buildingId=&period=&month=&year=`            | Building-scoped dashboard; `period` is `MONTHLY` (default) or `ANNUAL` |
| GET    | `/api/finance/transparency/export/csv?buildingId=&period=&month=&year=` | Download the statement as CSV                                          |
| GET    | `/api/finance/transparency/export/pdf?buildingId=&period=&month=&year=` | Download the statement as PDF                                          |
| POST   | `/api/finance/transparency/records`                                     | Manager/admin: add an approved ledger record                           |
| DELETE | `/api/finance/transparency/records/{id}`                                | Manager/admin: delete a record (`204`)                                 |
| PUT    | `/api/finance/transparency/reserves`                                    | Manager/admin: set reserve balances and monthly contribution           |

```http
POST /api/finance/transparency/records
{
  "buildingId": 1,
  "entryType": "EXPENSE",
  "category": "Maintenance",
  "title": "Lift servicing contract",
  "vendorOrSource": "Otis Bangladesh",
  "amount": 32000.00,
  "entryDate": "2026-12-08",
  "notes": "Quarterly service."
}
```

```http
PUT /api/finance/transparency/reserves
{
  "buildingId": 1,
  "sinkingFundBalance": 480000.00,
  "reserveFundBalance": 265000.00,
  "monthlySinkingContribution": 25000.00,
  "notes": "Updated after November close."
}
```

`entryType` is `INCOME` or `EXPENSE`, and only records created here are treated as approved ledger entries. The dashboard response carries `buildingId`, `buildingName`, `period`, `periodLabel`, `summary` (charged income, other income, totals, net balance, collection rate), `reserveFunds`, `outstandingDues` (aggregate plus the caller's own pending bills and a per-month breakdown), `monthlyComparisons`, `categoryBreakdown`, and `approvedRecords`. Service-charge income is computed from verified payments, so a bill only appears once Feature 06 has marked it paid. Export filenames follow `barilog-financial-statement-{buildingId}-{periodLabel}.{ext}` and are sent with `Cache-Control: no-store`.

---

### 11. Parcel Register Endpoints (Feature 15)

Security staff assigned to a building log parcels at the gate. Residents see only their own parcels and the 4-digit pickup code; managers/admins get a read-only list without codes. Security enters the pickup code to mark a parcel collected.

| Method | Path                  | Access / behavior                                                     |
| :----- | :-------------------- | :-------------------------------------------------------------------- |
| GET    | `/api/parcels`        | Resident: own parcels; Manager/Admin: building parcels; Security: building parcels (codes hidden) |
| GET    | `/api/parcels/units`  | Security: flats with a current resident in assigned buildings         |
| POST   | `/api/parcels`        | Security: log a parcel (`apartmentId`, `courier`, Optional `note`)    |
| POST   | `/api/parcels/collect`| Security: mark collected with `{ "code": "1234" }`                   |

```http
POST /api/parcels
{ "apartmentId": 4, "courier": "Pathao", "note": "Small box" }
```

```http
POST /api/parcels/collect
{ "code": "1234" }
```

---

## Developer Guidelines for Future Features

When developing the remaining features (e.g., Feature 09 tickets, Feature 13 facility booking, Feature 16 polls):

1. **Database Schema Evolution**:
   - Don't make any changes to already-applied Flyway migration files (`V1`–`V21`).
   - Create sequential Flyway migration files in `Server/src/main/resources/db/migration/` (e.g., `V21__maintenance_tickets.sql`).
   - Use snake_case for table and column names in SQLite.
   - Resetting a disposable database replays migrations and deletes all local records; it is not a substitute for a new migration on shared databases.
   - SQLite cannot `ALTER TABLE ... ADD CONSTRAINT` or change a column type; such a change needs a new table + `INSERT INTO new SELECT ... FROM old` + rename, inside a new migration.
2. **DTO & Entity Separation**:
   - Entities (`entities/`) must never be exposed directly to controllers.
   - Create request/response DTOs in `dtos/request/` and `dtos/response/`.
   - Register MapStruct mappings in `mappers/`.
3. **Role Enforcement**:
   - Protect modifying endpoints using `@PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")`.
   - Protect staff/security endpoints using `@PreAuthorize("hasAnyRole('STAFF', 'MANAGER', 'ADMIN')")`.
4. **Environment & Credential Safety**:
   - **Never commit `.env` files** or hardcode secrets into `pom.xml` or `application.yaml`.
   - Require secrets through environment variables (`${JWT_SECRET}`); use local fallbacks only for non-secret settings such as `${PORT:8080}`.
   - Update `Server/.env.example` if new environment keys are introduced.
5. **Frontend Styling Consistency**:
   - Adhere to the design system in [DESIGN.md](DESIGN.md).
   - Use CSS variables (`var(--brand-primary)`, `var(--bg-surface)`, `var(--border-hairline)`).
   - Use the `tabular-nums` class on numeric quantities and financial figures to maintain alignment.

## Resident Directory (Feature 04)

Open `/directory` to search current residents in an authorized building. Residents control three independent sharing settings (`sharePhone`, `shareEmail`, `shareEmergencyContacts`), hidden from peers by default. Privacy settings can be viewed and saved through `GET|PUT|PATCH /api/directory/me/preferences`. Managers/admins maintain optional emergency records; building managers and assigned security retain operational emergency access regardless of peer-sharing switches. Managers assign existing security account IDs to their own buildings; admins can associate a manager with a building. Existing apartment contact responses follow the same privacy rules.

Multi-building isolation guarantees that managers and security personnel can only view directories, resident rosters, and emergency details for buildings they have been assigned to. Registration requires phone number validation on both frontend and backend. Managers and administrators are strictly decoupled from apartment tenancy.

Directory API: `GET /api/directory/buildings`; `GET|PUT|PATCH /api/directory/me/preferences`; `GET|PUT /api/directory/me/emergency`; `PUT /api/directory/me/phone`; `GET /api/buildings/{id}/directory`; `GET|PUT /api/buildings/{id}/directory/{residentId}/emergency`; `GET /api/buildings/{id}/security-assignments`; `PUT|DELETE /api/buildings/{id}/security-assignments/{securityUserId}`; admin-only `PUT /api/buildings/{id}/manager` with `managerId`.

---

## Financial Transparency Dashboard (Feature 08)

Open `/transparency` to view the building-scoped, read-only financial transparency portal (managers/admins also get controls to record approved income/expense entries and update sinking/reserve fund balances).

- **Approved Income & Expenditure Summaries**: Combines paid service charges (Feature 05) with approved ledger income/expense entries (`financial_records`) for both **Monthly** and **Annual** views.
- **Sinking & Reserve Funds**: Tracks building sinking fund balance, general reserve fund balance, and monthly sinking contribution (`building_reserve_funds`).
- **Privacy-Protected Outstanding Dues**: Displays aggregate pending amounts and pending unit counts per billing month without exposing individual neighbor names or unit numbers, while showing residents their own personal pending dues.
- **Monthly Comparisons & Breakdowns**: 6-month (monthly view) or 12-month (annual view) income vs. expenditure comparison chart and category breakdown.
- **Downloadable Statements**: Export monthly or annual statements as **PDF** (`GET /api/finance/transparency/export/pdf`) or Excel-compatible **CSV** (`GET /api/finance/transparency/export/csv`).
- **API**: `GET /api/finance/transparency`, `GET /api/finance/transparency/export/pdf`, `GET /api/finance/transparency/export/csv`, manager/admin `POST /api/finance/transparency/records`, `DELETE /api/finance/transparency/records/{id}`, and `PUT /api/finance/transparency/reserves`.

---

## Work Assignment & SLA Tracking (Feature 10)

Open `/maintenance` to manage maintenance assignments, SLA deadlines, overdue tasks, and escalations (`V27__work_assignment_sla_tracking.sql`).

- **Priority-Based SLA Deadlines**: New tickets automatically receive a target `slaDeadline` (`EMERGENCY` 4h, `HIGH` 24h, `MEDIUM` 72h, `LOW` 120h); managers can set or update custom deadlines during assignment or via `PATCH /api/maintenance/tickets/{id}/sla`.
- **Overdue Detection & Filters**: Active tickets past `slaDeadline` are flagged `overdue = true` with KPI counters (`Active Tickets`, `Within SLA`, `Overdue SLA`, `Escalated`) and `?overdueOnly=true` / `?escalatedOnly=true` filters.
- **Manual & Automatic Escalation**: Managers can escalate any active ticket (`POST /api/maintenance/tickets/{id}/escalate`) or trigger overdue emergency escalation (`POST /api/maintenance/tickets/escalate-overdue`); a scheduled background job (`NotificationReminderJob`) also auto-escalates overdue unescalated `EMERGENCY` tickets and dispatches urgent alerts.

---

## Smart Notifications & Reminders (Feature 18)

Open `/notifications` for the user-scoped notification inbox and preference center (`V28__smart_notifications.sql`), with a live unread badge in the sidebar.

- **Covered Alert Categories**:
  - `UNPAID_BILL`: Deduplicated reminders for pending `ServiceCharge` bills.
  - `UPCOMING_MAINTENANCE`: Reminders for active `PreventiveSchedule` items due within 7 days.
  - `BOOKING_CONFIRMATION`: Real-time alerts when facility bookings are auto-approved or decided by a manager.
  - `VISITOR_ARRIVAL`: Real-time alerts when security verifies and checks in a pre-approved guest.
  - `UNRESOLVED_COMPLAINT`: Real-time alerts for ticket assignments, escalations, and overdue SLA reminders.
- **User Preference Center**: `GET|PUT /api/notifications/preferences` lets each user enable/disable individual categories and `emailDigest`; `NotificationService.notifyUser` enforces preferences before saving notifications.
- **Inbox API**: `GET /api/notifications`, `GET /api/notifications/unread-count`, `PATCH /api/notifications/{id}/read`, `PATCH /api/notifications/read-all`, `DELETE /api/notifications/{id}`, and `POST /api/notifications/check-reminders`.
---

## Shared Facility Booking (Feature 13)

Open `/facilities` as a resident or manager/admin. Managers create facilities per building with a type (`ROOFTOP_GARDEN`, `COMMUNITY_HALL`, `BBQ_PATIO`, `GUEST_PARKING`, `OTHER`), capacity, cleaning fee, approval mode, weekend booking limit, and active flag. Residents see active facilities of their building, read a monthly calendar of fixed slots (`MORNING`, `AFTERNOON`, `EVENING`, `FULL_DAY`), book a free slot, and cancel their own pending or approved bookings. Active bookings (`PENDING_APPROVAL` / `APPROVED`) block overlapping slots, including `FULL_DAY`, using service checks, a partial unique index, and SQLite insert/update triggers in `V26__shared_facility_booking.sql`. Weekend bookings are limited per resident per building per month. Cleaning fees are stored as a snapshot on the booking; this module does not take an online payment.

| Method | Endpoint | Access |
| :----- | :------- | :----- |
| GET | `/api/facilities?buildingId=` | Resident (active only), Manager/Admin (all in managed buildings) |
| POST | `/api/facilities` | Manager/Admin |
| PUT | `/api/facilities/{id}` | Manager/Admin of the building |
| PATCH | `/api/facilities/{id}/active?active=` | Manager/Admin of the building |
| GET | `/api/facilities/{id}/availability?from=&to=` | Resident/Manager/Admin with building access (max 63 days) |
| GET | `/api/facilities/bookings` | Resident (own), Manager/Admin (managed buildings) |
| POST | `/api/facilities/bookings` | Resident |
| PATCH | `/api/facilities/bookings/{id}/decision` | Manager/Admin (`{"status":"APPROVED"|"REJECTED","note":"..."}`) |
| PATCH | `/api/facilities/bookings/{id}/cancel` | Booking owner or Manager/Admin |

---

## Notices, Polls & Community Decisions (Feature 16)

Open `/community` as a resident, manager or admin. The page has three sections: Noticeboard, Polls, and AGM & Resolutions.

- **Noticeboard**: Managers/admins publish a notice for a building they manage with a category (`URGENT`, `GENERAL`, `AGM`, `SOCIAL`), a title, a body, and an optional expiry time. They can edit, archive, and restore notices and see the read count.
- **Resident view**: Residents see non-archived, non-expired notices of their buildings, filter by category, and mark a notice as read. Each resident has one read receipt per notice.
- **Notice API**: `GET /api/notices?buildingId=&category=`, `GET /api/notices/{id}`, `POST /api/notices`, `PUT /api/notices/{id}`, `PATCH /api/notices/{id}/archive`, `PATCH /api/notices/{id}/restore`, `PATCH /api/notices/{id}/read`. Schema: `V29__notices.sql`.
- **Polls**: Managers/admins create a poll for a building they manage with a question, 2–10 unique options, and a future end date. Residents see their building's open and closed polls and vote once. Vote counts stay hidden from residents while the poll is open and show after it closes; managers/admins always see counts. Schema: `V30__polls.sql`.
- **Poll API**: `GET /api/polls?buildingId=`, `GET /api/polls/{id}`, `POST /api/polls`, `POST /api/polls/{id}/vote`. Schema: `V30__polls.sql`.
- **AGM Minutes & Resolutions**: Managers/admins record AGM minutes and a binding resolution for a managed building with a title, meeting date, minutes text, and resolution text, and can edit the record. Residents view their building's records and confirm they have read each resolution; each user has one confirmation per decision, and managers see the count. Schema: `V31__community_decisions.sql`.
- **Decision API**: `GET /api/decisions?buildingId=`, `GET /api/decisions/{id}`, `POST /api/decisions`, `PUT /api/decisions/{id}`, `PATCH /api/decisions/{id}/read`.
