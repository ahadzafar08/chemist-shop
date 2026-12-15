*Weekend AI Practice- 🚀 Built this app in just 8 hours over the weekend; leveraging AGENTS.md, REQUIREMENTS.md, and TASKS.md throughout the development process. Commits attached as evidence ;)*

# **Chemist Shop**

A locally hosted medicine-shop application for managing medicine details, supplier purchases, batch stock, sales, returns, and shop data. It runs on one computer with a local database and identity provider; the application does not depend on a cloud service for billing.(Phase 1)

`NOTE :  Phase 2 will include Kafka integration for bill messaging, AWS integration, and DynamoDB Streams to support event-driven workflows. The application will be fully hosted on AWS.`

## Sample Webpage - 
![Chemist Shop screenshot](./Screenshot%202026-12-07%20013132.png)

## What it does

- **Medicines:** maintain a shop's medicine catalogue, including brand, composition, strength, dosage form, and price details.
- **Purchases and stock:** record supplier purchases and receive stock into batches, preserving batch and expiry information.
- **Stock corrections and alerts:** let the owner adjust batch quantities with a reason, prevent negative stock, and configure minimum stock levels to identify low-stock medicines.
- **Billing:** create sales from available batches, update stock as part of the sale, and print bills.
- **Returns and cancellations:** record returns against bills; restrict bill cancellation to the owner.
- **Backup, restore, and import:** create and restore shop-data backups and import batch-based CSV purchase data. Imports are validated as a whole before being applied.
- **Access control:** sign in through the locally hosted Keycloak identity provider. Owner and staff permissions are checked by the backend.

**Not included in this version:** prescriptions and owner-managed staff account administration. Staff administration requires additional Keycloak permission decisions and is not enabled.

## Architecture

| Component | Technology | Local address |
|---|---|---|
| Application API | Java 25, Spring Boot 3.5.8, WebFlux | `http://127.0.0.1:8080` |
| Shop data | PostgreSQL 17, R2DBC; Flyway migrations | `127.0.0.1:5433` |
| Identity provider | Keycloak 26.8.2, with a separate PostgreSQL database | `http://127.0.0.1:8081` |
| Web interface | React 19, Vite | `http://127.0.0.1:5173` |
| Local orchestration | Docker Compose | — |

Services bind to the local computer only. The shop database and Keycloak database are separate; Keycloak realm configuration is stored in the project.

## Run locally

Requirements: Docker Desktop with Docker Compose, Java 25, and Node.js/npm for frontend development and checks.

1. Copy `.env.example` to `.env` and set unique local values for the database and application settings. Do not commit `.env`; it is ignored by Git.
   Set `CHEMIST_BACKUP_HOST_PATH` to an existing folder on a second physical drive or USB drive. Set the SMTP variables and `APP_OWNER_EMAIL` if you want the daily net-sales-only email. Never put mail credentials in project files. A provider may offer a free tier, but its limits and continued free availability depend on that provider.
2. Start the local services from the project directory:

   ```powershell
   docker compose up --build
   ```

3. In a second PowerShell terminal, create the first owner using the local setup script. It prompts for the owner's credentials:

   ```powershell
   .\scripts\New-FirstOwner.ps1
   ```

   The setup is safe to rerun and does not create another first owner.

4. Open `http://127.0.0.1:5173` and sign in. To stop the services, press `Ctrl+C` in the Compose terminal.

The browser receives only an application session cookie; access and refresh tokens are not stored in browser storage. Set `SESSION_COOKIE_SECURE` according to whether the local app is served over HTTP or HTTPS.

### Database access

Connect a local database client such as DBeaver to the **shop** database using the `CHEMIST_DB_*` values in `.env`, host `127.0.0.1`, and port `5433`. Use the separate `KEYCLOAK_DB_*` settings only when you specifically need to inspect Keycloak's database. Do not change application tables directly unless you understand the consequences.

## Key design and data rules

- The backend derives the shop scope and role from the authenticated identity. Requests from the browser cannot select a shop or grant themselves a role.
- Protected requests check current account and authorization state; authorization failures are denied rather than trusted from an old browser session.
- Spring Security WebFlux uses OpenID Connect Authorization Code flow with PKCE, CSRF protection, and an HttpOnly, SameSite application session cookie.
- Money uses decimal-safe types. Billing and related stock changes are performed transactionally so a failed sale cannot leave its stock update partially applied.
- Stock is tracked by batch, including expiry. Corrections require a reason and quantities cannot go below zero.
- CSV purchase import expects one row per batch. Rows with the same supplier and bill are grouped; medicine matching uses a case-insensitive exact match across brand, composition, strength, and dosage form. Invalid files are rejected without partially importing rows.
- Backups contain shop application data, not Keycloak users or credentials. Restoring replaces the shop data in the target database; keep a safe copy before restoring.
- The app writes daily JSON backups at 11:05 pm and weekly JSON backups on Sunday at 11:10 pm, retaining 14 daily and 8 weekly files on the configured external drive. If that drive is unavailable, the scheduled backup fails visibly in the owner backup panel and application logs; it does not fall back to the computer's main disk.
- Run `.\scripts\Update-ChemistShop.ps1` for updates. It creates a PostgreSQL custom-format pre-update dump on the configured external drive before rebuilding or starting updated containers. The pre-update dump can be restored with `pg_restore`; preserve it if an update fails.
- When SMTP is configured, a daily email after closing contains only the report date and net sales total (payments less refunds). Mail failure is logged and does not affect billing; the report stays available in the app.
- Core billing runs locally. No AWS, Kafka, Kubernetes, or cloud dependency is used.

## Tests and verification

Run backend tests:

```powershell
.\mvnw.cmd test
```

Run frontend checks from the `frontend` directory:

```powershell
npm run lint
npm run build
```

### Reports

The owner Reports tab provides daily sales summary, sales by item, low stock, returns, and month-end totals. Each report can be exported as CSV; use **Print / Save PDF** for a PDF copy through the computer's print dialog. Daily/monthly sales totals show gross payments, refunds, and net sales. Configure `CHEMIST_SHOP_TIME_ZONE` in `.env` for the shop's local date and scheduled job times.

Database integration tests are opt-in. They require a disposable PostgreSQL database named `chemist_test`, configured on a port other than the normal local shop-database port. The test groups are enabled with `MEDICINE_DB_INTEGRATION`, `PURCHASE_DB_INTEGRATION`, `BILLING_DB_INTEGRATION`, and `DATA_DB_INTEGRATION`; see the test configuration for the required database connection settings. Do not point integration tests at a shop containing real data.

Automated tests cover application behavior, including access rules and transaction-sensitive operations. Live Keycloak login, service startup with internet disconnected, and the complete owner workflow still require manual verification on the shop computer; do not treat them as verified solely because automated tests pass.

### Owner manual checks

Use made-up shop data for these checks:

1. Start the services, sign in as the owner, and confirm the current user/role is shown. Sign out and confirm protected pages require sign-in again.
2. Sign in as a staff account and confirm owner-only actions are denied. Confirm a disabled account cannot sign in.
3. Submit an invalid CSRF-protected state-changing request and confirm it is rejected.
4. Make five failed login attempts and confirm the account is locked for 15 minutes; confirm a successful login is possible after the lock expires.
5. Create a medicine, purchase stock, make a sale, and record a return. Confirm the batch quantities and bill totals are correct, including after restarting the services.
6. Disable a user or change their role in Keycloak while they have an application session. Confirm protected API access is revoked within five seconds.
7. Create a backup, import a valid CSV, try an invalid CSV and confirm no partial import, then restore the backup and confirm the shop data matches the saved copy.
8. After images and dependencies have been downloaded, disconnect internet access and repeat startup and login.
9. Configure a second drive or USB folder, verify a daily and Sunday weekly archive is created there, and confirm only the newest 14 daily and 8 weekly archives remain after enough runs.
10. Run `.\scripts\Update-ChemistShop.ps1` against made-up data and verify the pre-update `.dump` is created before containers are rebuilt.
11. Compare each owner report against made-up sales, returns, and stock; export CSV and use the print dialog to save a PDF.
12. Configure an SMTP provider, verify the daily email contains only the date and net sales total, then make the SMTP service unavailable and confirm billing still works.

Record which checks were completed and any failures; checks not performed are skipped, not passed.

## Current scope and open items

- Prescriptions are out of scope for this version.
- Staff account listing, creation, disabling, enabling, and password reset by the owner are not implemented.
- Email-based owner password recovery is deferred. Recovery must use the documented local Keycloak procedure when that procedure is completed and verified for the pinned version.
- Full offline startup/login, live session-revocation timing, and the manual checks above must be verified on the target computer.
- Confirm applicable tax, rounding, and data-protection requirements before using real shop data.

The project task checklist is in [`TASKS.md`](./TASKS.md), and product/security requirements are in [`REQUIREMENTS.md`](./REQUIREMENTS.md).
