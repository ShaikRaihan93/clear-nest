# ClearNest · Household Loan Planner

ClearNest helps users manage household loans, record repayments, compare prepayment options, and plan a date for becoming debt-free. It brings balances, EMIs, interest estimates, payment history, reports, and closure goals into one private workspace.

The application uses **Groovy 4 with Spring Boot**, **Gradle**, **React**, and **MariaDB**. Docker Compose serves the frontend and backend at **http://localhost:9088**.

Source repository: [ShaikRaihan93/clear-nest](https://github.com/ShaikRaihan93/clear-nest). Run the commands below from the cloned repository root.

## Contents

- [Functionality](#functionality)
- [Interest and repayment calculations](#interest-and-repayment-calculations)
- [Architecture](#architecture)
- [Technology stack](#technology-stack)
- [Data model](#data-model)
- [Project structure](#project-structure)
- [Local prerequisites and dependencies](#local-prerequisites-and-dependencies)
- [Run with Docker](#run-with-docker)
- [Local development](#local-development)
- [Configuration](#configuration)
- [API overview](#api-overview)
- [Security and access control](#security-and-access-control)
- [Testing and verification](#testing-and-verification)
- [Operations and troubleshooting](#operations-and-troubleshooting)
- [Current limitations](#current-limitations)
- [Future improvements](#future-improvements)

## Functionality

### Accounts and private workspaces

Users can register, sign in, and sign out. Each account has its own loans, payments, forecasts, and saved closure targets. Registration creates a regular user account; it does not grant admin privileges.

A first-time installation requires a one-time setup key to create its first administrator. If upgrading an older installation with loans that have no owner, that initial admin receives those existing loans.

### Household overview

The overview displays:

- Total outstanding principal and the number of active loans.
- Combined regular monthly EMIs for active loans.
- Principal repaid and progress against the balances entered into the app.
- Estimated future interest on the current repayment plan.
- Upcoming EMI dates and shortcuts to loan and prepayment tools.

For an existing loan entered using its current balance, progress starts from that opening balance. It does not include payments made before the loan was added to ClearNest.

### Loan management

Add home, car, personal, education, and other loans with a name, lender, principal balance, annual rate, remaining tenure, balance date, first/next EMI date, interest method, and reminder preference.

Enter the bank's actual EMI if available. Otherwise, the backend calculates an estimated EMI from the balance, annual rate, and tenure.

Each loan card has an **edit pencil icon**. Before any payments are recorded, users can correct all loan inputs. After payments exist, they can edit the name, lender, category, and reminder settings; financial terms are locked so historical interest splits remain consistent. To correct the original financial inputs, undo recorded payments in reverse order first.

Deleting a loan also deletes its payment records, following an explicit confirmation in the UI. Sample data is created only when the user selects **Explore with a sample loan**.

### Payment logging and history

Log a **regular EMI** or an **extra principal payment** after paying the lender. The backend calculates the principal and interest split, updates the outstanding balance, and returns the revised forecast.

Regular EMI records use the configured EMI amount, capped at the remaining principal plus interest for the final payment. Extra payments reduce principal. Payments must be recorded in chronological order, and only the latest payment on a loan can be undone.

**An elapsed EMI date does not automatically record a payment.** An unlogged installment becomes overdue. The next due date advances when the user logs a regular EMI. ClearNest records payments; it does not transfer money or confirm transactions with a bank.

### Prepayment lab

Compare the current plan with a hypothetical combination of:

- A one-time principal prepayment today.
- An additional amount paid with every future EMI.

The comparison shows interest saved, months saved, projected payoff dates, and a balance-over-time chart. Users can inspect a paginated amortization schedule and download it as CSV.

Prepayments keep the regular EMI constant and shorten tenure. Running a scenario does not change the loan or create payment records.

### Closure-date planner

Select a loan and a desired closure date. The server works backward from the deadline and compares two alternatives:

| Alternative | Suggested action | Result shown |
| --- | --- | --- |
| Monthly boost | Add a calculated amount to each upcoming EMI | Total monthly payment, payoff date, and interest saving |
| One-time prepayment | Prepay a calculated principal amount today, then continue regular EMIs | Upfront amount, payoff date, and interest saving |

The solver uses repeated amortization calculations and binary search to find the required amount, rounding the suggestion upward to paise. The two alternatives are separate plans, not amounts to combine.

If the current plan already meets the target, the app reports that no additional payment is needed. If the target falls before the next planned EMI, it shows an estimated settlement amount today instead of suggesting an infeasible monthly plan. Targets can be set from today through the next 50 years.

Users can save the target date and check it in Reports. Only the date is saved; hypothetical recurring extras are not committed to the loan or scheduled as actual payments. Users can open either suggested alternative in the prepayment lab for further exploration.

### Reports and progress insights

Reports include:

- Actual logged payment, principal, interest, and extra-payment totals.
- Filters for a specific loan or all loans, with last-six-month, last-twelve-month, and all-time payment periods.
- A trailing twelve-month chart separating principal and interest, subject to the selected payment-period filter.
- Principal repayment progress and the current projected household debt-free date.
- A loan summary showing balances, progress, forecast payoff dates, and saved targets.
- Projected annual principal, interest, and total payments on the current plan.
- CSV exports of actual payment history and loan summaries.

Progress insights show the next principal-repayment milestone, the highest-rate active loan in the selected group, and a daily equivalent of interest at current balances. The daily equivalent is an estimate, not a statement charge.

Payment-period filters affect recorded-payment figures. Current balances, overall progress, and future forecasts remain based on the full loan history. Reports are assembled in React from the authenticated user's loan, payment, and forecast data; there is no separate reporting API.

### EMI reminders

The app highlights upcoming and overdue EMIs. Download an `.ics` event and import it into a calendar application to receive a notification using the selected reminder offset: due date, one day, three days, or seven days beforehand.

Calendar exports are individual events. There is no email service, background push delivery, or automatic recurring calendar synchronization.

### Administration

The Admin page is visible only to administrators and supports:

- User search by name or email.
- Counts of registered users, active accounts, administrators, loans, and logged payments.
- Aggregate outstanding principal across the application.
- Enabling or disabling accounts while preserving their data.
- Granting or removing admin roles.
- Viewing the latest 50 account-permission changes, including actor, target, and timestamp.

An admin cannot disable or demote their own account, and at least one active admin must remain. Permission changes are checked again on subsequent requests, including requests from existing sessions.

Administrators manage accounts and aggregate statistics. Admin privileges do **not** bypass ownership checks on individual loans or payments.

## Interest and repayment calculations

Indian lenders use reducing-balance models, but their day-count rules, reset policies, fees, and rounding practices vary. ClearNest offers two explicit planning models rather than claiming an exact match to every bank statement.

### EMI calculation

For principal `P`, remaining months `n`, and monthly rate `r`:

```text
r = annual percentage rate / 1200
EMI = P × r / (1 − (1 + r)^(-n))
```

For a zero-interest loan, `EMI = P / n`. This formula estimates the initial EMI in both interest modes unless the user supplies the lender's EMI.

### Monthly reducing balance

```text
Monthly interest = outstanding principal × annual percentage rate / 1200
Principal repaid = regular EMI − monthly interest
```

Interest is rounded to paise. Each logged regular EMI incurs a monthly interest calculation; its principal portion and any extra principal payments reduce the balance. The monthly model does not prorate interest by the day of payment.

### Daily reducing balance: Actual/365

```text
Interest = outstanding principal × annual percentage rate × actual days / 36500
```

Interest accumulates between the opening balance date, payment dates, and projected EMI dates. A prepayment reduces principal on its recorded date; interest already accrued remains payable with the next EMI. Leap days count as actual days, while the denominator remains 365. Interest is rounded to paise when an EMI is recorded.

The final installment is capped at remaining principal plus interest. Estimated payoff dates can differ from the originally entered tenure because of prepayments, actual day counts, and EMI rounding. Monthly schedules preserve the original due-day where the calendar permits.

### Calculation assumptions

Start an existing loan from a principal balance and balance date without carried unpaid interest. The current forecast assumes:

- A constant annual interest rate and regular future monthly payments.
- No new borrowing, prepayment fees, penal charges, or unpaid-interest compounding.
- No automatic rate resets, lender-specific restrictions, or bank reconciliation.

For an overdue loan, the forecast starts no earlier than today; the reminder still shows the unpaid scheduled due date. These projections are planning estimates. Obtain a final closure quote and applicable prepayment terms from the lender before settling a real loan.

Reference explanations: [ICICI Bank's monthly reducing-balance explanation](https://www.icici.bank.in/personal-banking/blogs/loan/home-loan/what-is-the-monthly-reducing-balance-method-for-calculating-interest) and [SBI's home-loan terms describing daily reducing balances at monthly rests](https://homeloans.sbi/downloads/Terms-and-Conditions.pdf).

## Architecture

ClearNest is a single Spring Boot application with a React frontend. In Docker, the built React assets are packaged inside the Spring Boot JAR and served from the same origin as the REST API. MariaDB runs as a separate container on the Compose network.

```mermaid
flowchart LR
    Browser["Browser · React UI"]
    subgraph App["Spring Boot · Groovy · port 9088"]
        Static["Bundled frontend assets"]
        Security["Spring Security<br/>Session · CSRF · roles"]
        Controllers["REST controllers<br/>Auth · Loans · Admin"]
        Services["AuthService · PlannerService<br/>CurrentUser ownership checks"]
        Math["LoanMath · GoalPlanner<br/>Amortization and target solver"]
        Persistence["JPA repositories<br/>JdbcTemplate for admin/setup"]
        Security --> Controllers
        Controllers --> Services
        Services --> Math
        Services --> Persistence
        Controllers --> Persistence
    end
    DB[("MariaDB<br/>Persistent Docker volume")]
    Browser -->|"GET HTML / CSS / JS"| Static
    Browser -->|"JSON + session cookie<br/>CSRF header for mutations"| Security
    Persistence --> DB
```

### Component responsibilities

| Component | Responsibility |
| --- | --- |
| `main.jsx` | Loan overview, loan forms, payment history, reminders, and prepayment comparison |
| `Auth.jsx` / `api.js` | Sign-in and registration screens, session checks, CSRF-aware API requests |
| `Insights.jsx` | Reports, CSV exports, progress insights, and closure-goal UI |
| `Admin.jsx` | Account management, application totals, and audit display |
| `SecurityConfig` | Request authorization, session/CSRF configuration, and refresh of account status and roles |
| `AuthController` / `AuthService` | Setup, registration, credential verification, session creation, and failed-login/setup throttling |
| `PlannerController` / `PlannerService` | Validated loan operations, payment recording, editing rules, saved goals, and ownership enforcement |
| `LoanMath` | EMI calculation, daily accrual, and repayment schedules |
| `GoalPlanner` | Deadline-based calculation of extra monthly or upfront payments |
| `AdminController` | Admin-only aggregate queries, account changes, and audit records using JPA and JDBC |
| Repositories / Flyway | Persistence access and ordered database schema migrations |

### Example request flow: log an extra payment

1. React obtains a CSRF token and sends the payment with the session cookie.
2. Spring Security authenticates the session and checks account status.
3. The controller validates the request; the service verifies loan ownership.
4. A transaction locks the loan row to serialize balance-changing operations.
5. The service validates date order and amount, then stores the payment split.
6. The UI reloads the user's loans; the backend derives the balance and revised forecast from the recorded history.

The opening balance and payment records are persisted. Current outstanding principal and amortization schedules are derived when requested. Scenarios are calculated without changing persisted payments.

### Build and deployment flow

The Dockerfile has three stages:

1. **Node 22:** install locked frontend dependencies and build React with Vite.
2. **Gradle 8.13 / JDK 17:** compile Groovy and package frontend assets into the executable JAR.
3. **Temurin JRE 17:** run the JAR as the non-root `planner` user.

Compose waits for MariaDB's health check before starting the application. `/actuator/health` supplies the application health check. Only application port 9088 is published; MariaDB is internal to the Compose network.

## Technology stack

| Area | Technology | Purpose |
| --- | --- | --- |
| Backend language | Groovy 4.0.23 | Application code and backend tests |
| Runtime | Java 17 JVM | Runs Groovy and Spring Boot; no Java application/test source files remain |
| Application framework | Spring Boot 3.3.4 | REST API, configuration, and application lifecycle |
| Build | Gradle 8.13 wrapper | Groovy compilation, tests, and executable JAR packaging |
| Authentication | Spring Security, BCrypt | Session authentication, authorization, CSRF, and password hashing |
| Persistence | Spring Data JPA / Hibernate, JdbcTemplate | Loan/user persistence and admin/setup queries |
| Schema migrations | Flyway | Versioned SQL migrations and schema validation |
| Production database | MariaDB 11.4 | Durable accounts, loans, payments, and admin audit data |
| Frontend | React 19, JavaScript | Responsive browser application |
| Frontend build | Vite 6 | Development server, API proxy, and production assets |
| UI | CSS, Lucide React, SVG | Styling, icons, charts, and locally bundled favicon |
| Deployment | Docker / Docker Compose | App and database containers with a persistent volume |
| Testing | JUnit 5, Spring Boot Test, MockMvc, Spring Security Test, AssertJ | Calculation, API, and security tests |
| Test database | H2 in MySQL mode | Isolated backend integration tests |
| Runtime checks | Actuator health, Python smoke script | Health checks and MariaDB-backed API verification |

Backend dependency versions not explicitly pinned in `backend/build.gradle` are managed by Spring Boot. Frontend dependencies are resolved by `frontend/package-lock.json` and installed with `npm ci`.

## Data model

```mermaid
erDiagram
    APP_USERS ||--o{ LOANS : owns
    LOANS ||--o{ PAYMENTS : records
    APP_USERS ||--o{ ADMIN_AUDIT : acts
    APP_USERS ||--o{ ADMIN_AUDIT : targets
    APP_USERS {
        bigint id PK
        string display_name
        string email UK
        string password_hash
        string role
        boolean enabled
        timestamp created_at
    }
    LOANS {
        bigint id PK
        bigint owner_id FK
        string name
        string lender
        string category
        decimal principal
        decimal annual_rate
        int term_months
        decimal emi
        date opening_date
        date first_payment_date
        string interest_method
        int reminder_days
        date target_date
    }
    PAYMENTS {
        bigint id PK
        bigint loan_id FK
        string type
        decimal amount
        decimal principal_part
        decimal interest_part
        date paid_on
        string note
    }
    ADMIN_AUDIT {
        bigint id PK
        bigint actor_id
        bigint target_id
        string description
        timestamp created_at
    }
    APP_SETUP {
        int id PK
    }
```

Loan ownership and payment-to-loan relationships have database foreign keys. The audit actor/target relationships shown above are logical references; the current migration does not add foreign-key constraints for them. Monetary storage uses decimal columns. `owner_id` remains nullable to support migration of loans from the earlier unauthenticated version; new loans receive an owner in the service.

`app_setup` contains a singleton row used to serialize first-admin setup and account-permission updates. First-admin setup also checks that no admin already exists and validates the configured setup key.

| Migration | Change |
| --- | --- |
| `V1__loans_and_payments.sql` | Loans, payment records, and payment-to-loan relationship |
| `V2__accounts_and_ownership.sql` | Accounts, ownership, setup lock, and admin audit |
| `V3__payoff_goals.sql` | Saved target date on a loan |

Flyway applies pending migrations on startup. Hibernate uses `ddl-auto: validate`; it does not create or update the production schema independently.

## Project structure

```text
clear-nest/
├── README.md
├── settings.gradle
├── gradlew / gradlew.bat
├── gradle/wrapper/
├── Dockerfile
├── docker-compose.yml
├── .env.example
├── backend/
│   ├── build.gradle
│   └── src/
│       ├── main/
│       │   ├── groovy/com/household/planner/
│       │   │   ├── PlannerApplication.groovy
│       │   │   ├── SecurityConfig.groovy
│       │   │   ├── AuthController.groovy / AuthService.groovy
│       │   │   ├── PlannerController.groovy / PlannerService.groovy
│       │   │   ├── LoanMath.groovy / GoalPlanner.groovy
│       │   │   ├── AdminController.groovy / CurrentUser.groovy
│       │   │   ├── ApiErrors.groovy
│       │   │   ├── AppUser.groovy / Loan.groovy / Payment.groovy
│       │   │   └── *Repository.groovy
│       │   └── resources/
│       │       ├── application.yml
│       │       └── db/migration/
│       └── test/
│           ├── groovy/com/household/planner/
│           │   ├── LoanMathTest.groovy
│           │   ├── PlannerIntegrationTest.groovy
│           │   └── SecurityIntegrationTest.groovy
│           └── resources/application-test.yml
├── frontend/
│   ├── package.json / package-lock.json
│   ├── vite.config.js / index.html
│   ├── public/favicon.svg
│   └── src/
│       ├── main.jsx / styles.css
│       ├── Auth.jsx / api.js
│       ├── Admin.jsx
│       └── Insights.jsx
└── qa/smoke.py
```

Validated request DTOs use Groovy classes and tuple constructors. Read-only calculation and response types use Groovy's record support.

## Local prerequisites and dependencies

Choose either the Docker route or separate frontend/backend development:

| Dependency | Docker route | Separate local development |
| --- | --- | --- |
| Git | Required to clone the repository | Required to clone the repository |
| Docker Engine/Desktop + Compose v2 | Required; containers install the app runtime and database | Optional, useful for running the development database |
| Java 17 JDK | Included in the build container; no host installation needed | Required; verify with `java -version` |
| Node.js 22 and npm | Included in the frontend build container | Required; verify with `node --version` and `npm --version` |
| MariaDB 11.4 | Started automatically by Compose | Required, either installed locally or running in Docker |
| Gradle 8.13 | Included in the build container | Downloaded by `./gradlew`; no global Gradle installation needed |
| Groovy 4.0.23 | Resolved by Gradle | Resolved by Gradle; no separate Groovy installation needed |
| Python 3 | Optional for generating a setup key or running API smoke checks | Optional for generating a setup key or running API smoke checks |

Internet access is needed for the first dependency/image download. Backend dependencies are declared in `backend/build.gradle`; frontend dependencies are declared in `frontend/package.json` and locked in `frontend/package-lock.json`. See [Technology stack](#technology-stack) for their roles. Spring Boot's database driver, Flyway, security, validation, and test libraries are installed automatically through Gradle.

Clone the project:

```bash
git clone git@github.com:ShaikRaihan93/clear-nest.git
cd clear-nest
```

HTTPS alternative: `git clone https://github.com/ShaikRaihan93/clear-nest.git`.

## Run with Docker

Prerequisites: Docker Engine or Docker Desktop with Compose. Run commands from this project's directory so Compose uses its `.env` file.

### Fresh installation

```bash
# From the clear-nest repository root
cp .env.example .env
```

Edit `.env`: choose database passwords and replace `APP_SETUP_TOKEN` with a random key of at least 32 characters. Generate a key with:

```bash
python3 -c 'import secrets; print(secrets.token_urlsafe(32))'
```

Then start the stack:

```bash
docker compose up -d --build --wait
```

Open **http://localhost:9088**. Enter the setup key and choose the first admin's name, email, and password. Setup can complete only once. Afterward, the app shows normal sign-in and registration screens.

### Existing installation

Keep the existing `.env` and database volume; do not copy the example over working configuration. Database credentials in `.env` must continue to match the initialized database. Rebuild and start with:

```bash
docker compose up -d --build --wait
```

No preconfigured admin credentials or database contents are included in Git. Each fresh installation creates its own admin using the one-time setup flow. A provisioned local admin login, if present, is stored in `.admin-credentials`, which is excluded from Git and Docker. Do not copy local credential files into the repository history.

## Local development

Prerequisites: Java 17, Node 22, and MariaDB. Gradle downloads the Groovy compiler/runtime through the declared dependency; a separate Groovy installation is unnecessary.

Start a separate development database:

```bash
docker run --name loanplanner-dev-db \
  -e MARIADB_ROOT_PASSWORD=local_root_dev \
  -e MARIADB_DATABASE=loanplanner \
  -e MARIADB_USER=loanplanner \
  -e MARIADB_PASSWORD=loanplanner_dev \
  -p 3311:3306 \
  -d mariadb:11.4
```

These example database passwords are for local development. If the Docker application already occupies port 9088, stop its app container before starting a local backend on that port.

From the project root:

```bash
# First-time local setup: supply a generated key in the shell environment.
export APP_SETUP_TOKEN="$(python3 -c 'import secrets; print(secrets.token_urlsafe(32))')"
# Keep this value for the first-admin setup screen.
printf '%s\n' "$APP_SETUP_TOKEN"
./gradlew :backend:bootRun
```

Wait for the MariaDB development container to finish initialization before starting the backend. You can check its logs with `docker logs loanplanner-dev-db`.

The backend defaults to `localhost:9088` and MariaDB on `localhost:3311`. It does not automatically load the Compose `.env` file during `bootRun`; export any required overrides in your shell.

In a separate terminal:

```bash
cd frontend
npm ci
npm run dev
```

On Windows, use `gradlew.bat :backend:bootRun` in place of `./gradlew :backend:bootRun`, and set environment variables using PowerShell or your shell of choice.

Open the URL printed by Vite, usually **http://localhost:5173**. Vite proxies `/api` to `http://localhost:9088`, including authentication requests. Use the Vite origin for the browser UI throughout the development session.

## Configuration

| Variable | Default / behavior |
| --- | --- |
| `APP_SETUP_TOKEN` | No default. First-admin setup requires a random key of at least 32 characters. |
| `COOKIE_SECURE` | `false` for local HTTP; set `true` when serving through HTTPS. |
| `PORT` | Backend default `9088`. Compose publishes `9088:9088`; update mappings/health checks if changing it. |
| `DB_URL` | Local backend: `jdbc:mariadb://localhost:3311/loanplanner`. Compose sets `jdbc:mariadb://db:3306/loanplanner`. |
| `DB_USER` | `loanplanner`; also fixed to this value by Compose. |
| `DB_PASSWORD` | Local/example default `loanplanner_dev`; configure for the installation. |
| `DB_ROOT_PASSWORD` | Compose database root password; example default `local_root_dev`. |
| `TZ` / `JAVA_TOOL_OPTIONS` | Compose sets Asia/Kolkata for application date calculations. |

Sessions expire after eight hours of inactivity. Their cookies are HttpOnly and use SameSite=Lax. Server-side sessions are currently held in the application process, so users must sign in again after an application restart.

## API overview

All endpoints below are relative to the app origin. JSON requests and responses are used except for empty successful mutation responses. Authenticated APIs require the session cookie; mutations also require a CSRF header.

### Authentication

| Method | Endpoint | Purpose |
| --- | --- | --- |
| GET | `/api/auth/status` | Whether first-admin setup is required |
| GET | `/api/auth/csrf` | Obtain a session CSRF token and its header name |
| POST | `/api/auth/setup` | Create the first admin using the configured setup key |
| POST | `/api/auth/register` | Register a regular user and sign in |
| POST | `/api/auth/login` | Verify credentials and create an authenticated session |
| GET | `/api/auth/me` | Return the current user's safe profile |
| POST | `/api/auth/logout` | Invalidate the session |

### Loans, payments, and goals

| Method | Endpoint | Purpose |
| --- | --- | --- |
| GET | `/api/loans` | Owned loans with payment history, balances, and forecasts |
| POST | `/api/loans` | Create an owned loan |
| PUT | `/api/loans/{id}` | Edit loan details subject to payment-history rules |
| DELETE | `/api/loans/{id}` | Delete an owned loan and its payments |
| POST | `/api/loans/{id}/payments` | Record a regular EMI or extra payment |
| DELETE | `/api/loans/{id}/payments/{paymentId}` | Undo the latest payment |
| POST | `/api/loans/{id}/scenarios` | Compare a hypothetical prepayment plan |
| POST | `/api/loans/{id}/target-plan` | Calculate alternatives for a closure deadline |
| PUT | `/api/loans/{id}/goal` | Persist the selected target date |

Scenario request:

```json
{ "oneTime": 100000, "monthlyExtra": 5000 }
```

Target-plan and saved-goal request, using a present/future date:

```json
{ "targetDate": "2030-12-31" }
```

### Administration and health

| Method | Endpoint | Purpose |
| --- | --- | --- |
| GET | `/api/admin/dashboard` | Admin-only user list, aggregate totals, and audit history |
| PATCH | `/api/admin/users/{id}` | Admin-only role/status change: `enabled` and `role` |
| GET | `/actuator/health` | Public, database-aware health check |

To call a mutation, first obtain `/api/auth/csrf` with a cookie-aware client. Send the returned `token` under its returned `headerName`, retaining the same session cookie. Fetch a fresh token after login, registration, setup, or logout. The frontend handles this in `api.js`; it does not store bearer tokens in local storage.

Expected errors include `400` for invalid inputs, `401` for unauthenticated access, `403` for missing permissions or invalid CSRF, `404` for missing/unowned loans, `409` for conflicts, and `429` for throttled authentication attempts.

## Security and access control

- BCrypt hashes passwords with strength 12; plaintext passwords are not stored in MariaDB or returned by profile APIs.
- Passwords require at least 10 characters and are limited to 72 UTF-8 bytes.
- Every loan operation enforces ownership, including payments, editing, scenarios, and saved goals. An admin role does not override this boundary.
- CSRF protection covers login, registration, setup, logout, and other mutations.
- Login rotates an existing session ID; logout invalidates the session.
- Account status and roles are refreshed from the database during authenticated requests.
- Failed login/setup attempts are throttled per client IP in memory: ten failures block further attempts until the fifteen-minute failure window expires. The limiter is process-local and resets on restart.
- Database transactions and row locks serialize balance-changing operations. Setup/account-permission changes use the singleton setup row as their lock.
- `.env` and `.admin-credentials` are excluded from Git and Docker build context.

For deployment beyond local development, configure HTTPS, secure cookies, private database access, controlled secrets, and backups. Email verification, password recovery, password-change UI, and multi-factor authentication are not implemented yet.

## Testing and verification

Run backend tests from the project root:

```bash
./gradlew :backend:test
```

The current suite has **15 tests**, all written in Groovy:

| Suite | Tests | Coverage |
| --- | --- | --- |
| `LoanMathTest` | 6 | EMI math, principal/interest reconciliation, prepayment savings, zero interest, final repayment, leap-day accrual, negative-amortization rejection |
| `PlannerIntegrationTest` | 4 | Loan/payment APIs, interest splits, prepayment accrual, undo, deletion, and invalid inputs |
| `SecurityIntegrationTest` | 5 | Setup protection, password hashing, CSRF, authentication, ownership, admin permissions/revocation/audit, editing, and deadline plans |

Integration tests use isolated H2 databases in MySQL mode. They do not replace verification against MariaDB.

Build the frontend:

```bash
cd frontend
npm ci
npm run build
```

Against a configured running stack, provide an existing test account through `PLANNER_EMAIL` and `PLANNER_PASSWORD`, then run from the project root:

```bash
python3 qa/smoke.py
```

The script verifies health, authentication, both interest models, supplied bank EMI, prepayment comparisons, editing, target calculations, saved goals, payment logging, undo, validation, and logout. It creates temporary loans and removes only those loans during cleanup. Keep credentials out of committed scripts and command history.

At the last application verification, all 15 backend tests, the frontend production build, and the MariaDB smoke checks passed. Both Compose containers reported healthy. Documentation-only updates do not imply that a new application test run occurred.

## Operations and troubleshooting

Common commands, run from the project root:

```bash
docker compose ps
docker compose logs -f app
docker compose logs -f db
docker compose restart app
docker compose down
```

`docker compose down` preserves the database volume. **`docker compose down -v` deletes the stored database volume and its data.** Maintain backups before destructive maintenance or schema upgrades; the project does not currently automate backups or restores.

| Symptom | Checks |
| --- | --- |
| Port 9088 is unavailable | Stop another service using the port, or deliberately update the Compose mapping and related URLs. |
| Database authentication fails after changing `.env` | MariaDB initialization variables do not change users/passwords in an existing volume. Preserve the original credentials or rotate them in the database deliberately. |
| First-admin setup rejects the key | Confirm the app received `APP_SETUP_TOKEN`, that it is at least 32 characters, and that setup has not already completed. Recreate the app after changing environment configuration. |
| UI shows an old version | Rebuild the app image and reload the browser. |
| A mutation returns 403 | Refresh the CSRF token/session and verify the account has permission. |
| A user loses access | Check whether the account was disabled or its role changed; the session may also have expired or been lost on restart. |
| EMI date elapsed but balance did not change | This is expected: the user must log the actual EMI payment. |
| Financial fields cannot be edited | Payment history exists; only nonfinancial fields remain editable until those payments are undone. |
| Bank statement differs from the projection | Compare dates, entered EMI, rate, interest method, fees, and the model assumptions described above. |

## Current limitations

- No bank integration, payment execution, automatic transaction verification, or scheduled posting of EMIs.
- No floating-rate history, rate resets, partial regular EMI amounts, carried unpaid-interest opening balances, or lender-specific fee/penalty rules.
- Financial terms are locked after payments exist; changes cannot yet be applied prospectively from an effective date.
- Saved goals store a target date, not an executed or recurring repayment strategy. Scenarios are not persisted.
- Reminders rely on in-app indicators and individual calendar exports; no email or background push service exists.
- No email verification, password recovery/change UI, or multi-factor authentication.
- Sessions and authentication throttling are process-local; there is no shared session store for multiple app instances.
- Loan lists, payment histories, and forecast schedules are returned together without server pagination. Large portfolios will need more selective APIs.
- No automated backup/restore process, CI pipeline, or dedicated end-to-end browser test suite is included.
- Currency/display assumptions focus on INR and the Indian loan-planning use case. Optional Google Fonts need network access; system fonts provide a fallback.

## Future improvements

The following are **proposed enhancements**, not features already implemented.

| Priority | Improvement | Benefit |
| --- | --- | --- |
| Near term | Password change, verified email, password recovery, optional MFA | Complete account self-service and stronger account protection |
| Near term | Effective-dated rate/EMI changes with a terms history | Support floating-rate loans while preserving historical payment splits |
| Near term | Payment/statement CSV import with preview, validation, and reconciliation | Reduce manual entry while keeping payment confirmation under user control |
| Near term | Persistent scenario comparisons and recurring-extra plans | Save a chosen strategy and distinguish planned payments from completed payments |
| Near term | Email/web-push reminders and calendar subscription feeds | Deliver due-date reminders when the app is closed |
| Near term | MariaDB integration tests with Testcontainers and a CI build | Verify database behavior and regressions consistently |
| Next | Budget-aware closure planning | Suggest a feasible target when the desired deadline exceeds the user's extra-payment budget |
| Next | Combined upfront-plus-monthly goal optimization | Compare several ways to meet a deadline with different cash-flow commitments |
| Next | Multi-loan avalanche and snowball simulations | Compare payoff order by interest cost or balance size, with explicit assumptions |
| Next | Emergency-fund and affordability inputs | Make repayment comparisons more useful alongside household cash needs |
| Next | Prepayment fees, configurable day-count rules, and lender-specific rounding | Bring projections closer to actual loan contracts |
| Next | Shared household membership and explicit roles | Let partners collaborate without sharing credentials |
| Next | Mobile/PWA support and richer accessible charts | Improve everyday access and report exploration |
| Platform | Pagination, selective schedule endpoints, and server-side report aggregation | Handle larger payment histories without transferring every forecast |
| Platform | Shared sessions, distributed throttling, and centralized secrets | Support multiple application instances safely |
| Platform | Structured observability, broader audit coverage, automated backups and restore drills | Improve operation, traceability, and recovery |

Future automation should keep a clear distinction between **planned**, **due**, and **confirmed paid** installments. Reaching a due date alone should not silently turn a forecast into an actual bank payment.
