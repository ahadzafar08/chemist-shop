# Chemist Shop Software: Version 1 Requirements

Status: draft. Items under "Open questions" must not be guessed by AI tools.

## Scope
- Goal: a portfolio project that can later be piloted and sold
- One shop, one computer, one person billing at a time
- Core work must run **offline** (version 1), Later (AWS, Kubernetes, Kafka).
- Payment is taken at the time of purchase; no customer credit
- Keep each shop's records linked to a shop ID for future multi-shop support
- Later: email, SMS and WhatsApp bills, doctor appointments, multiple devices and shops
- Printer and barcode scanner models: decide later

## Roles and authentication

- The application has `OWNER` and `STAFF` roles. The backend enforces role permissions.
- Every user is linked to a shop ID.
- The owner can use all application features. Staff permissions are defined by the version 1 feature requirements.
- Only the owner can list, create, disable, enable, or reset STAFF accounts through the application, and only in their own shop. Do not give the owner any Keycloak administrative role. The backend uses a dedicated service account in the `chemist-shop` realm with only `realm-management/manage-users`; it must not receive `realm-admin`, `manage-realm`, or master-realm roles. The backend derives the shop from the signed-in owner and enforces the STAFF-only boundary. If it needs more than `manage-users`, stop and report before granting it.
- Use local Keycloak for phase 1, with its own persistent database separate from the application database.
- Login uses username and password through OpenID Connect Authorization Code flow with PKCE. The backend uses Spring Security WebFlux. The browser holds only an application session cookie, not access or refresh tokens.
- Keep CSRF protection enabled. The session cookie must be HttpOnly and use SameSite; make the Secure flag configurable for local HTTP and future HTTPS hosting.
- The shop ID comes only from the authenticated user's trusted identity, never from a browser request. A user without a shop ID or a recognized role has no application access.
- A disabled user's existing app session, or a user's session after a role change, must lose protected backend access within 5 seconds after the change is saved in Keycloak. The backend revalidates current authorization and fails closed if it cannot do so.
- Do not give the owner Keycloak admin permissions. A dedicated backend service account may use only `manage-users` in the `chemist-shop` realm. Document that this role can manage users across that entire realm; backend checks, not Keycloak scoping, enforce same-shop staff management.
- Local services bind to this computer only. Keep real secrets in a Git-ignored local secrets file and provide a placeholder example file without real values.
- Keep Keycloak realm settings reproducible from project files; do not include users or secrets in the realm configuration.
- Once images and dependencies are downloaded, application startup and login must work with internet access disconnected.
- The React interface supports sign-in, showing the current user and role, sign-out from both the app session and Keycloak session, and a clear access-denied message.
- Passwords must be at least 8 characters. Lock an account for 15 minutes after 5 failed login attempts. End the session after 30 minutes of inactivity.
- Create the first owner once through a local setup step on the shop computer. The owner enters the username and password. Re-running setup must not create another first owner. No default or committed passwords.
- Email-based owner password reset, using a UUID sent by email, is a phase 2 feature when email is available. It is not part of offline phase 1.

### Decision for offline owner recovery:

- Use a documented local procedure run on the shop computer, using Keycloak's supported admin recovery method for the version we pin. Verify the exact commands against that version's official documentation.
- It must require access to the computer's operating system account. No recovery page or API in the app.
- I type any password when prompted. Nothing is hardcoded, committed or logged.
- Set a temporary owner password that must be changed at next login, and clear any lockout.
- Remove any temporary recovery admin account afterwards.
- Do not delete or recreate users, roles or data.
- Record when recovery was done in a local log, without passwords.
- Test it on made-up data and give me plain-language steps.

## Version 1 features
- Owner and staff login
- Add, edit and search medicines
- Batch stock, purchases and stock corrections
- Billing, printing and PDF download
- Returns and cancellations
- Low-stock and near-expiry alerts
- Owner-only local backup and restore, plus spreadsheet import (the backup excludes Keycloak accounts and works without internet)
- Owner reports: daily sales summary, sales by item, low stock, returns, and month-end totals; CSV and PDF export
- Automated backups to a second drive or USB: daily after closing, weekly, and before updates
- Optional daily owner email containing only the net sales total; email may use internet but billing must not depend on it

## User stories and acceptance criteria

### 1. Find a medicine
- Search by brand name or composition, offline
- Show strength, form, available stock, expiry and price

### 2. Full packs and loose units
- Store stock in the smallest sellable unit (a tablet; a bottle is one unit)
- Selling 3 tablets reduces stock by exactly 3
- A medicine can be marked as not available for loose sale
- Unit price = strip price / tablets per strip
- Proposed rounding: calculate the whole line, then round half-up to 2 decimals. Use decimal arithmetic, not floating point. Example: strip of 15 at 100, 3 tablets = 20.00

### 3. Batches
- Suggest the earliest-expiring unexpired batch
- Block expired batches
- A quantity can be split across batches, each with its own price

### 4. Prescriptions
- A medicine can be marked "prescription required"
- The bill cannot be confirmed without the required details
- Draft fields (verify against current rules): patient name, doctor name, doctor registration number, prescription date
- A prescription can be used for only one bill; any unsold quantity cannot be billed on it later
- Warn staff about matching past records. Matching typed details cannot catch every reuse
- No photo needed

### 5. Confirm a bill
- Record payment as cash, UPI or card (no payment integration)
- Bill, payment and stock change all succeed or all fail
- Confirming twice creates only one sale
- Bill numbers are unique
- Works offline; saved bills remain after restart

### 6. Print or save
- Print or download PDF offline
- A print failure keeps the sale; reprinting creates no new bill

### 7. Purchases (owner)
- Record supplier, supplier bill number and date
- Per item: medicine, batch, expiry, pack size, number of packs, purchase price, MRP
- Convert to units (5 strips of 10 = 50)
- Stock changes only on confirmation
- Block a repeated bill number from the same supplier

### 8. Stock corrections (owner)
- Select batch, enter change and reason
- Stock cannot go below zero
- Keep old quantity, new quantity, user and time

### 9. Alerts
- Minimum quantity per medicine
- Expired stock is not available stock
- Near-expiry period is configurable, default 90 days
- Works offline

### 10. Returns (owner or counter staff)
- Find the original bill; choose items and quantities
- **Loose tablet returns are not allowed.** Return only complete packs that were sold as complete packs
- **Expired items cannot be returned**
- No return time limit
- Total returns cannot exceed the quantity sold
- Refund uses the amount actually paid, including discount and tax
- Record reason, user and time
- For this release, accepted returns always add stock to the original batch as sellable stock; expired items remain non-returnable
- Return, refund record and stock change all succeed or all fail
- Submitting a return twice records it only once

### 11. Cancel a bill (owner)
- Only for a sale entered by mistake
- Keep the original bill, marked cancelled
- Reverse stock and payment records together
- A bill cannot be cancelled twice, or if it has returns

### 12. Sign in and manage user access
- Sign in with username and password using OpenID Connect Authorization Code flow with PKCE.
- Use local Keycloak and Spring Security WebFlux. The browser stores no access or refresh tokens; it holds only an HttpOnly, SameSite session cookie with a configurable Secure flag.
- CSRF protection remains enabled.
- The React interface supports signing in, showing the current user and role, signing out of both the application and Keycloak sessions, and displaying an access-denied message.
- Enforce `OWNER` and `STAFF` roles in the backend. A user without a recognized role or shop ID has no access.
- The authenticated user's trusted identity supplies the shop ID. Ignore or reject shop IDs supplied by the browser.
- Disablement or role changes in Keycloak revoke protected backend access for an existing session within 5 seconds after the change is saved. Fail closed if current authorization cannot be checked.
- Enforce an 8-character minimum password, 15-minute lockout after 5 failed attempts, and 30-minute inactivity timeout.
- Test successful login, role-based access, missing role/shop ID, CSRF, disabled users, lockout, session revocation after disablement and role changes, and persistence after restart.
- The first owner is created once through a local setup step using credentials entered by the owner. Re-running setup does not create another owner.
- The owner manages staff in Keycloak with permissions restricted to staff management and no server-admin, realm-admin, or broad admin roles. Document how to create, disable, and reset staff accounts.
- Test the owner permissions and verify that they cannot gain full Keycloak administrative privileges. If this restriction cannot be achieved on the pinned version, stop before implementing staff administration and report the limitation.
- Keep Keycloak realm settings reproducible from project files without users or secrets. Keep actual service addresses and secrets in local configuration excluded from Git, and provide a placeholder example file.
- Bind local services to the shop computer only.
- After images and dependencies are downloaded, verify startup and login while the computer has no internet access.
- Clearly separate automated test results from checks the owner must perform manually. Report every failure and skipped check.
- Document the offline owner-recovery process and verify it on made-up data. Recovery requires access to the shop computer's operating-system account, uses the pinned Keycloak version's supported recovery method, accepts a password typed at a prompt, sets a temporary password requiring change at next login, clears lockout, removes any temporary recovery admin account, preserves users/roles/data, and records the recovery time without passwords. No application recovery page or API is added.
- Email-based owner password reset using a UUID sent by email is deferred to phase 2, when email is available.

## General rules
- Stock never goes below zero
- Confirmed bills are never edited or deleted
- Old bills keep their original prices and tax details
- Every stock change records who, when and why

## Decisions (owner's answers)
- Phase 1 authentication: local Keycloak with its own persistent database; Spring Security WebFlux; OpenID Connect Authorization Code flow with PKCE; secure session cookie in the browser.
- Roles: `OWNER` and `STAFF`, enforced in the backend; each user is linked to a shop ID.
- First owner: provisioned once by a local setup step using credentials entered by the owner. No default or committed passwords. Re-running setup must not create another first owner.
- Staff administration: owner creates, disables, and resets staff accounts in Keycloak’s admin console, with only the permissions required for those actions.
- Login security: minimum password length 8; lockout for 15 minutes after 5 failed attempts; session ends after 30 minutes of inactivity.
- Email-based owner password reset using a UUID sent by email is deferred to phase 2, when email is available.
- Offline phase 1 owner recovery: use the documented local procedure on the shop computer. It requires the operating-system account, uses the pinned Keycloak version's supported admin recovery method, prompts the owner to enter a password, sets a temporary password that must be changed at next login, clears lockout, removes any temporary recovery admin account, preserves users/roles/data, and records the recovery time without recording passwords. No app recovery page or API.
- Service addresses and secrets come from configuration, not source code.
- Do not add AWS, Kubernetes, or Kafka yet; do not start Task 3.
- Cancelled bill: nothing happens to the prescription; it stays used (interpretation, to confirm)
- Other non-returnable medicines: none beyond the rules in story 10
- Manual owner-only backup downloads and restores remain available on the shop computer; backup files are unencrypted, restore replaces the current Chemist Shop records for that shop, and Keycloak accounts are excluded. CSV import uses one row per batch, validates the whole file with row-level problems, and writes all or none.
- Automated backup schedule: daily at 11:05 pm and weekly on Sunday at 11:10 pm in the configured shop time zone. Keep 14 daily and 8 weekly copies on a second physical drive or USB, never only on the system drive. Create a PostgreSQL backup before each update.
- Daily sales email is sent after closing to the configured owner address and contains the date and net sales total (payments less refunds), with no customer or item details. SMTP failures must never interrupt billing.
- Rounding examples: 243 becomes 240; 247 becomes 245 (round down to a multiple of 5)
- Task 5 billing: use the selected batch's MRP per smallest unit; no GST or discounts; keep totals exact with no bill rounding; assign sequential per-shop numbers such as `BILL-000001`; loose sales default off until enabled on the medicine
- Task 8 returns: record complete-pack and loose-unit quantities separately on each new sale line; return only complete packs sold as packs; always restock an accepted return to its original batch; issue cash refunds regardless of the original payment method
- Prescription-required sales are deferred until the owner specifies the required prescription fields and rules; do not mark medicines as prescription-required or block sales for prescription details in this milestone

## Open questions
- [ ] Prescription fields and retention: owner answered "none required", but Schedule H1 sales need a separate register (prescriber name and address, patient, drug, quantity), reported as kept for 3 years. Verify before real use
- [ ] GST: billing, discounts, rounding, returns, cancellations and bill numbering (decide later)
- [ ] Rounding: bill total or each line? Always down (248 to 245, 244 to 240)? Optional or automatic?
- [ ] Has a chemist confirmed the prescription and rounding rules?
- [ ] Data protection law (DPDP Act and Rules, main duties reported to start May 2027): check before real use

## Before real use
Use made-up data until legal, tax and data protection checks are complete.
