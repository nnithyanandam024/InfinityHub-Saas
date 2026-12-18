# InfinityHub — Multi-Tenant Business SaaS Platform & Standalone Applications

InfinityHub is an enterprise-grade multi-tenant business SaaS platform designed to host, provision, and operate independent business software applications on top of a shared, high-performance cloud infrastructure.

Rather than bundling every capability into an overwhelming single monolithic application, InfinityHub operates as a **Multi-Product SaaS Platform** where clients subscribe to dedicated, standalone business applications tailored to their industry.

```text
                         INFINITYHUB
                    Multi-Product SaaS Platform
                               │
       ┌───────────────┬───────┴───────┬───────────────┐
       │               │               │               │
  Inventory App     POS App     Restaurant App    HR & Payroll
       │               │               │               │
   Tenant A        Tenant B        Tenant C        Tenant D
 (ABC Supermarket) (City Retail)  (XYZ Bistro)    (Apex Corp)
```

---

## 1. Security Architecture & Zero-Trust Access Boundaries

InfinityHub enforces **strict cryptographic and logical segregation between the SaaS Platform Operator (Super Admin) and Customer Business Data (Tenant Admin / Store Staff)**.

```text
                         SaaS PLATFORM
                               │
                        ┌──────┴──────┐
                        │ SUPER ADMIN │
                        └──────┬──────┘
                               │
               ┌───────────────┼────────────────┐
               │               │                │
           Tenants         Subscriptions      Plans
           Status          Billing status     Products Catalog
           Users count     Expiry             Audit Logs
           Usage quotas
```

### Access Boundary Rules

| Domain | Scope | Accessible Resources | Restricted Resources |
|---|---|---|---|
| **Platform Scope** | `SUPER_ADMIN` | Tenants directory, account status (Active/Suspended), plan configurations, applications catalog, subscription expiration dates, usage/quota telemetry | [Restricted] Customer products<br>[Restricted] Inventory stock records<br>[Restricted] Purchases & invoices<br>[Restricted] Suppliers & contacts<br>[Restricted] Financial & valuation reports<br>[Restricted] Customer store files |
| **Tenant Scope** | `TENANT_OWNER`<br>`MANAGER`<br>`STAFF` | Tenant private catalog, SKU definitions, real-time on-hand stock, suppliers, purchase receipts, store settings, team accounts, and valuation reports | [Restricted] Platform admin console<br>[Restricted] Cross-tenant accounts<br>[Restricted] Global billing & application catalogs |

---

## 2. Standalone SaaS Products Catalog

1. **Inventory Management (Phase 1 Live & Production-Ready):**
   - Precision Stock Control & Supply Chain.
   - Products catalog, multi-unit stock, reorder levels, categories, suppliers, purchase invoices, and live stock valuation ledger.
   - Dedicated customer navigation: `Dashboard` · `Products` · `Categories` · `Suppliers` · `Purchases` · `Stock Ledger` · `Reports` · `Store Settings` · `Team`.
2. **Billing & POS (Standalone Suite):**
   - High-Speed Retail Checkout & Invoicing. Barcode checkout, split payments, cash drawers, and daily sales closing.
3. **Restaurant Management (Standalone Suite):**
   - Dine-In, Kitchen Display & Table Operations. Table reservations, KDS, digital menus, and recipe costings.
4. **Employee Management (Standalone Suite):**
   - Workforce Attendance, Shifts & Payroll. Shift rosters, clock-in attendance, leave tracking, and salary slips.
5. **Appointment Management (Standalone Suite):**
   - Customer Booking & Service Calendars. Online booking links, calendar scheduling, and staff allocation.

---

## 3. Monorepo Architecture

```text
SaaSProject/
│
├── apps/
│   ├── api/                     # Java 21 + Spring Boot 3 + PostgreSQL + Flyway + Spring Security JWT
│   │   ├── mvnw / mvnw.cmd      # Maven Wrapper scripts
│   │   ├── pom.xml              # Spring Boot 3.4.5, JPA, Hibernate @Filter, Flyway, jjwt, JUnit 5
│   │   ├── Dockerfile
│   │   └── src/
│   │       ├── main/java/com/infinityhub/api/
│   │       │   ├── auth/        # JWT login, Refresh Token rotation, Team RBAC
│   │       │   ├── common/      # BaseTenantEntity (@FilterDef/@Filter), GlobalExceptionHandler
│   │       │   ├── inventory/   # Products, Suppliers, Purchases, @Version Stock Ledger
│   │       │   ├── platform/    # SUPER_ADMIN Tenant, Plans, Module Subscriptions
│   │       │   ├── pos/         # Idempotent client_uuid checkout, split payments, shifts
│   │       │   └── security/    # OncePerRequestFilter, TenantContext, TenantFilterAspect
│   │       ├── main/resources/db/migration/
│   │       │   ├── V1__init_schema.sql
│   │       │   ├── V2__seed_demo_data.sql
│   │       │   └── V3__extra_demo_personas.sql
│   │       └── test/java/com/infinityhub/api/
│   │           ├── inventory/ConcurrentStockDeductionTest.java
│   │           └── security/RoleScopeSecurityTest.java, TenantIsolationIntegrationTest.java
│   ├── web/                     # React 19 + Vite + Tailwind CSS + TanStack Table + Nginx Dockerfile
│   └── mobile/                  # Pure React Native CLI + TypeScript + SQLite Queue + Java Native Bridge
│       └── android/app/src/main/java/com/infinityhub/mobile/
│           ├── InfinityHubDbHelper.java        # Native SQLite (cached_products + offline_bills_queue)
│           ├── OfflineSqliteModule.java        # RN Bridge for PENDING_SYNC offline queue
│           ├── InfinityHubPosBridgeModule.java # Bluetooth ESC/POS thermal printer + SHA-256/AES receipt signing
│           └── InfinityHubNativePackage.java   # ReactPackage registration
│
├── packages/
│   ├── api-client/              # Unified HTTP client with JWT Bearer injection & auto refresh rotation
│   ├── types/                   # Unified TypeScript interfaces (Scoped Auth, Product, Tenant, User)
│   ├── validation/              # Shared Zod validation schemas
│   ├── constants/               # Roles, scoped permissions, modules, statuses
│   ├── ui/                      # Shared design tokens & formatters
│   └── config/                  # Shared environment & TypeScript configurations
│
├── docker-compose.yml           # Full stack: PostgreSQL 16 + Spring Boot API (:4000) + React Web (:3000)
├── .env.example                 # Environment variable template
├── package.json                 # Monorepo workspaces definition
├── tsconfig.json                # TypeScript solution references
└── README.md
```

---

## 4. Database ER Diagram (PostgreSQL + Flyway)

```mermaid
erDiagram
    PLANS ||--o{ TENANTS : "defines quotas"
    TENANTS ||--o{ TENANT_MODULE_SUBSCRIPTIONS : "subscribes"
    TENANTS ||--o{ USERS : "employs"
    USERS ||--o{ REFRESH_TOKENS : "rotates"
    TENANTS ||--o{ CATEGORIES : "organizes"
    TENANTS ||--o{ SUPPLIERS : "sources from"
    TENANTS ||--o{ PRODUCTS : "owns"
    PRODUCTS ||--o{ INVENTORY : "tracks balances"
    TENANTS ||--o{ PURCHASES : "records"
    PURCHASES ||--o{ PURCHASE_ITEMS : "contains"
    TENANTS ||--o{ STOCK_LEDGER : "audits movements"
    TENANTS ||--o{ REGISTER_SHIFTS : "opens drawer"
    TENANTS ||--o{ ORDERS : "bills"
    ORDERS ||--o{ ORDER_ITEMS : "line items"
    ORDERS ||--o{ PAYMENTS : "split tenders"
    ORDERS ||--|| INVOICES : "issues receipt"
```

---

## 5. Database & API Quickstart (Docker Compose & Local Dev)

Copy the root environment template first:

```bash
cp .env.example .env
```

### Option A: One-Command Full Stack (`PostgreSQL + Spring Boot API + React Web`)
> *Notes:*
> - *Inside Docker, [`.dockerignore`](.dockerignore) excludes `**/.env` so `apps/web` uses relative `/api/` paths proxied by Nginx (`apps/web/nginx.conf`) directly to `http://api:4000/api/` instead of baking local dev URLs into the image.*
> - *If a local PostgreSQL service already occupies port `5432`, set `POSTGRES_PORT=5433` in `.env` and stop any local server on port `4000` before launching Docker.*

```bash
docker compose up --build
```
- **Web App:** `http://localhost:3000`
- **Spring Boot API:** `http://localhost:4000` (`GET http://localhost:4000/api/v1/health`)
- **Flyway Migrations:** `V1__init_schema.sql`, `V2__seed_demo_data.sql`, and `V3__extra_demo_personas.sql` execute automatically on boot (verified on PostgreSQL 16 Docker & PostgreSQL 18.1 local).

### Option B: Local Development
For local Vite dev outside Docker, configure `apps/web/.env` so `apps/web` targets your local Spring Boot API:

```bash
echo "VITE_API_URL=http://localhost:4000/api/v1" > apps/web/.env
```

1. **Start PostgreSQL** (local PostgreSQL 16/18 or Docker):
```bash
docker compose up -d postgres
```

2. **Start Java 21 Spring Boot Backend** (port `4000`):
```bash
npm run dev:api
# Verify: curl http://localhost:4000/api/v1/health
```

3. **Install JS workspace dependencies & run Web App** (port `3000`; reads `apps/web/.env`):
```bash
npm install
npm run dev:web
```

4. **Physical Android USB testing** (e.g. `CPH2603`):
```bash
adb reverse tcp:4000 tcp:4000
adb reverse tcp:8081 tcp:8081
npm run android --workspace=@infinityhub/mobile
```

---

## 6. Automated Verification & Tests

```bash
# Backend JUnit 5 + Mockito + Flyway Integration Tests (Tenant Isolation, RBAC, Optimistic Locking)
cd apps/api && ./mvnw test        # Windows: .\mvnw.cmd test

# Web TypeScript & Production Vite Build
npm run build:web

# Mobile TypeScript Check
npm run type-check --workspace=@infinityhub/mobile
```

---

## 7. Key Web Workflows, Modules & API Status

| Route / Module | Purpose | Target Audience | Live API vs. Roadmap/Mock |
|---|---|---|---|
| `/platform`, `/apps`, `/apps/:appId`, `/download-apk` | Public SaaS Storefront, app catalog & APK download | Public / Prospective Clients | Static / Mock Catalog |
| `/provision` | New tenant workspace provisioning wizard | Public / Platform Onboarding | Live API (`POST /api/v1/admin/tenants` via `tenantService`, fallback mock) |
| `/login` | Split-screen login with 1-click evaluation persona drawer | All Users | Live API (`POST /api/v1/auth/login`, fallback mock on offline demo) |
| `/dashboard`, `/inventory/products/*`, `/inventory/stock`, `/inventory/reports` | Core Inventory workspace (Catalog CRUD, stock ledger, valuation) | Inventory Customers | Live API (`/api/v1/inventory/*`) |
| `/inventory/categories`, `/inventory/suppliers`, `/inventory/purchases/*` | Categories, Suppliers, Purchase orders | Inventory Customers | Live API for list/create (update/delete fall back to `mockStore`) |
| `/inventory/brands`, `/bundles`, `/warehouses`, `/transfers`, `/batches`, `/serials`, `/stocktake`, `/reorder`, `/import`, `/forecasting` | Extended Inventory modules | Inventory Customers | Mock (`mockStore` — backend endpoints not yet implemented) |
| `/settings/users` | Tenant team role assignment & member creation | Tenant Owner / Manager | Live API for list/create/update (`/api/v1/team`); delete uses `mockStore` |
| `/settings/business` | Store currency, tax & app branding settings | Tenant Owner | Mock (`mockStore`) |
| `/pos/terminal`, `/pos/invoices`, `/pos/shifts` | POS checkout, invoice listing/voids, register shift open/close | Retail POS Customers | Live API (`/api/v1/pos/*`; drawer movements & returns not yet implemented) |
| `/pos/customers` | POS Khata / customer credit ledger | Retail POS Customers | Live API client (`posService`), endpoints `/api/v1/pos/customers*` not yet implemented |
| `/restaurant/tables`, `/menu`, `/kds`, `/recipes`, `/audit`, `/floor-settings` | Restaurant dine-in floor, KDS, menu & recipes | Restaurant Customers | Mock / Roadmap (`mockStore` — backend endpoints not yet implemented) |
| `/admin/dashboard`, `/admin/tenants`, `/admin/tenants/:id`, `/admin/modules`, `/admin/users` | Super Admin tenant directory, provisioning & status controls | Super Admin (`platform`) | Live API (`/api/v1/admin/*`; module toggles/branding fall back to `mockStore`) |
| `/admin/plans`, `/admin/audit-logs` | Platform subscription plans & audit log console | Super Admin (`platform`) | Mock / Roadmap (`MOCK_PLANS` / static UI) |
| Employee Management & Appointment Management | Workforce HR/payroll & booking calendars | Future SaaS Suites | Roadmap (Catalog only; not yet implemented) |

---

## 8. Mobile Application (Pure React Native CLI)

> **Expo is not used.** The mobile application includes native `android/` and `ios/` projects, a local SQLite offline queue (`OfflineSqliteModule.java`), and a Bluetooth ESC/POS + receipt signing Java bridge (`InfinityHubPosBridgeModule.java`).

```bash
# Ensure an Android emulator or USB debug device is connected
npm run android --workspace=@infinityhub/mobile
```

---

## 9. Seeded Demo Accounts (Flyway `V2__seed_demo_data.sql` & `V3__extra_demo_personas.sql`)

All seeded accounts use password: **`password123`**

| Role | Email | Tenant | Scope | Migration | Access Summary |
|---|---|---|---|---|---|
| **Super Admin** | `admin@infinityhub.io` | *None* | `platform` | `V2` | Tenant management, plan limits, module toggles. Blocked from customer business data (`403`). |
| **Tenant Owner** | `rajesh@abcsupermarket.in` | `ABC Supermarket` | `tenant` | `V2` | Full catalog CRUD, purchases, stock adjustments, valuation reports, POS, and team roles. |
| **Store Manager** | `kavitha@abcsupermarket.in` | `ABC Supermarket` | `tenant` | `V2` | Product CRUD, purchase inflows, stock adjustments, POS checkout & voids. |
| **Store Staff** | `manoj@abcsupermarket.in` | `ABC Supermarket` | `tenant` | `V2` | Product/stock lookup and POS billing. Blocked from stock adjustments, valuation, and team management (`403`). |
| **Tenant Owner** | `arvind@cityretailtools.com` | `City Retail Hardware` | `tenant` | `V2` | Isolated hardware store workspace (`tenant-city-retail`). |
| **Cashier (Staff)** | `cashier@cityretailtools.com` | `City Retail Hardware` | `tenant` | `V3` | POS cashier staff for `tenant-city-retail` (`Dinesh Kumar`). |
| **Tenant Owner** | `rahul@xyzbistro.com` | `XYZ Gourmet Bistro` | `tenant` | `V2` | Isolated restaurant workspace (`tenant-xyz-restaurant`). |
| **Captain (Staff)** | `suresh.captain@xyzbistro.com` | `XYZ Gourmet Bistro` | `tenant` | `V3` | Floor captain staff for `tenant-xyz-restaurant` (`Captain Suresh`). |
| **Tenant Owner (Suspended)** | `owner@suspendedmart.in` | `Metro Daily Mart` | `tenant` | `V3` | Suspended tenant account (`tenant-suspended-mart`); returns `423 Locked` on tenant endpoints. |
