Weekend AI Practice- 🚀 Built this app in just 8 hours over the weekend; leveraging AGENTS.md, REQUIREMENTS.md, and TASKS.md throughout the development process. Commits attached as evidence ;) 

# Chemist Shop 

Local development setup for the Chemist Shop project: a Spring Boot WebFlux backend, React/Vite frontend, and PostgreSQL in Docker Compose. Local services bind to this computer only. The medicines catalog, supplier purchases, and batch stock are stored in the Chemist Shop PostgreSQL database.
![Screenshot 2026-12-07 013132.png](Screenshot%202026-12-07%20013132.png)

## Requirements

- Java JDK 25
- Node.js and npm
- Docker Desktop with Docker Compose v2

No separate Maven installation is needed; use the included Maven wrapper.

## Local configuration

Copy the placeholder settings file and replace the two database passwords with made-up local development values:

```powershell
Copy-Item .env.example .env
notepad .env
```

`.env` is ignored by Git. Never put real passwords in `.env.example` or commit `.env`.

## Start the services

Download dependencies and images once while internet access is available:

```powershell
cd frontend
npm ci
cd ..
docker compose pull postgres keycloak
```

Then start PostgreSQL and Keycloak:

```powershell
docker compose up -d postgres keycloak
docker compose ps
```

The application database is exposed at `127.0.0.1:5433`; Keycloak is at `http://127.0.0.1:8081`. The Keycloak realm definition is in `keycloak/realm/chemist-shop-realm.json`, and its database is stored separately from the Chemist Shop database.
When the backend starts, Flyway creates the catalog tables in the Chemist Shop database from the checked-in migrations.

### Medicines catalog

After signing in, use **Medicines** to add and edit entries or search by brand name or composition. Enter a brand name, composition, strength and dosage form. The backend derives the shop from the signed-in user's verified identity; it does not accept a shop ID from the form or request.

### Batches and supplier purchases

The owner can record a purchase using **Supplier purchases**. Enter the supplier name, supplier bill number and date, then add each medicine line with its batch number, expiry date, smallest sellable units per pack, number of packs, purchase price per smallest unit and MRP per smallest unit. For example, 5 packs of 10 convert to 50 stock units.

Saving creates a draft and does **not** change stock. Confirm the draft only after checking it against the supplier bill; confirmation adds its batch quantities to inventory in one database transaction. Confirming the same purchase again does not add stock twice. Reusing the same supplier bill number for the same supplier is blocked within a shop, ignoring case and surrounding spaces. A staff account may see batch inventory but cannot create or confirm purchases.

Use **Inventory and expiry** to review batch numbers, stock quantities, expiry dates and per-unit prices. Batches are ordered by expiry; expired stock remains visible and marked for review. These records are available to later billing and stock features through the shop-scoped backend API.

### Stock corrections and alerts

The **Inventory** section shows low-stock medicines, expired batches, and batches expiring within the configured window (90 days by default; change `NEAR_EXPIRY_DAYS` in `.env` to adjust it). Available stock totals exclude expired batches. The owner can set a minimum stock level per medicine and correct a batch's on-hand quantity after entering a reason. Corrections cannot set a negative or unchanged quantity. Each saved correction updates stock and records the old and new quantities, reason, owner username, and time together. The owner can view a batch's correction history; staff can view inventory and alerts but cannot change stock or minimum levels.

### Billing

The **Billing** section is available to owner and staff accounts. Select a medicine and batch; the earliest-expiring unexpired batch with stock is preselected. A sale can use multiple lines, including different batches of the same medicine, and each line keeps that batch's MRP per smallest unit. Expired and empty batches cannot be selected or sold.

Medicine records have an **Allow sale in loose smallest units** setting, off by default. When it is off, the bill must contain whole packs for that batch. Save the bill as a draft first; this does not change stock. Confirm it with cash, UPI or card to deduct stock and record payment together. Confirmation rechecks current batch expiry and quantity, and a repeated confirmation cannot deduct stock or record payment twice. Bill numbers are unique per shop and use `BILL-000001`, `BILL-000002`, and so on.

For this billing milestone, as decided by the owner, totals use exact batch-MRP multiplication and addition: no GST, discounts or bill-total rounding are applied. GST, discounts and any rounding needed for later tasks remain open decisions; use made-up data until tax rules are confirmed.

### Print and save bills

After confirming a bill, choose **Print / Save PDF** in its saved-bills row. The browser's local print dialog formats the bill with its number, time, medicines, batches, quantities, unit prices, payment method and amount paid. Print to an available local printer, or choose **Save as PDF** in the print dialog; this does not need internet access. Printing or cancelling the print dialog does not change the confirmed sale, and the same saved bill can be printed again without creating another bill.

Prescription-required sales are deferred because the required prescription fields and rules are still unconfirmed. This milestone does not mark medicines as prescription-required or collect prescription details.

### Create the first owner

Run this once from a PowerShell window in the project folder, after `docker compose up -d` is healthy:

```powershell
Set-ExecutionPolicy -Scope Process -ExecutionPolicy Bypass
.\scripts\New-FirstOwner.ps1
```

The script uses `APP_SHOP_ID` from your ignored `.env` file. If it is still the example placeholder, setup generates a stable local ID and saves it there; it does not print that ID. It asks you to confirm before briefly stopping and restarting Keycloak. It generates a temporary Keycloak setup administrator in memory, uses it only for this setup, and removes it afterward. The script never prints or saves the temporary or owner password. If no owner exists, it asks for:

1. **Setup confirmation** — type `Y` to permit the brief Keycloak restart and owner setup; anything else cancels without creating an account.
2. **Owner username** — the username you will enter on the shop sign-in page.
3. **Owner password** — type your own password; PowerShell hides the input. It must be at least 8 characters.
4. **Password confirmation** — type the same password again to catch typing mistakes.

The owner account is enabled only after the script assigns the `OWNER` role and configured shop ID and verifies both. Running the command again will detect an existing `OWNER`, create no additional owner, and remove its temporary setup administrator. If setup is interrupted, the script attempts to restore Keycloak and clean up its temporary administrator; read any warning it prints before signing in. Start or restart the backend after setup so it loads the saved shop ID from `.env`.

When it reports that the first owner was created and verified, return to `http://127.0.0.1:5173/`, choose **Sign in**, and enter the username and password you supplied. The app should show your username and `OWNER` role.

### Owner staff management status

Staff management is **deferred and not implemented**. During investigation on Keycloak 26.8.2, an earlier disposable test reported HTTP 403 creating a user with only `realm-management/manage-users`; a later isolated probe returned HTTP 401 instead. The cause was not resolved, so the 403 is not considered reproducible evidence. No additional Keycloak permission was granted. The unused `chemist-shop-staff-admin` service client has been removed from the realm import, and new setups will not create it.

Do not add a service-account secret to `.env` or use Keycloak admin roles as a workaround. Any further permission investigation requires the owner's approval first.

Start the backend from the project folder:

```powershell
.\mvnw.cmd spring-boot:run
```

Start the frontend in another PowerShell window:

```powershell
cd frontend
npm run dev
```

Open `http://127.0.0.1:5173/`. The React app proxies API and OIDC routes to the local backend. The medicine catalog is available after signing in. The login flow, role checks, CSRF, local session cookie, and logout are implemented, but actual Keycloak sign-in has not been verified in this environment.

## Automated checks

Run backend tests:

```powershell
.\mvnw.cmd test
```

The standard backend test run does not connect to a database. To additionally test migrations and repositories against a disposable PostgreSQL instance, use `chemist_test` on a port other than `5433`, set `MEDICINE_DB_INTEGRATION=true`, `PURCHASE_DB_INTEGRATION=true` and `BILLING_DB_INTEGRATION=true`, and override both database connection variables for that test process. Purchase and billing integration tests verify draft behavior, unit conversion, duplicate protection, idempotent confirmation, stock correction audit history, transaction rollback and concurrent sales. Do not point tests at the shop's data database.

Run frontend checks:

```powershell
cd frontend
npm run build
npm run lint
```

The backend tests cover the public health endpoint, unauthenticated access, CSRF behavior, cookie attributes, shop/role claim validation, role changes reflected in a new token, fail-closed claim handling, medicine catalog behavior, purchase conversion and duplicate handling, bill totals, pack-only sales, batch splitting and pricing, expired-batch blocking, atomic stock/payment confirmation, idempotency, concurrent oversell prevention, and role authorization.

## Manual checks still required

The following checks are not part of the automated local suites and must still be performed by hand:

- Successful login, owner/staff role access, disabled-user handling, five-failure lockout, and persistence after restarting containers.
- Measuring disable/role-change revocation time against a running Keycloak instance. The realm requests a five-second access-token lifetime; the five-second maximum is not yet verified.
- Starting and logging in while disconnected from the internet after all images and dependencies are cached.
- Successful login, owner/staff role access, disabled-user handling, five-failure lockout, and persistence after restarting containers.

Do not treat Task 2 as complete until these checks pass. Do not remove Docker volumes when stopping services; they contain the local database data.

### Task 4 manual checks

After signing in as the owner and adding a made-up medicine:

1. Save a purchase draft for a made-up supplier with 5 packs of 10 units. Confirm that inventory still shows no new batch and the purchase is marked `DRAFT`.
2. Try saving another purchase with the same supplier and bill number, changing only letter case or surrounding spaces. Confirm that it is rejected. A different supplier may use the same bill number.
3. Confirm the original draft once. Inventory should show the batch with 50 units, its expiry date and the entered per-unit prices. Confirm it again and verify the quantity remains 50.
4. Sign in as staff and verify inventory is visible but supplier purchases cannot be created or confirmed.

Automated purchase unit tests run in `.\mvnw.cmd test`. The database-backed purchase tests are skipped unless the disposable `chemist_test` configuration is explicitly supplied; do not report transaction rollback as verified until those integration tests have run successfully.

### Task 5 manual checks

Using made-up medicines, supplier bills and sales only:

1. Add a medicine and leave **Allow sale in loose smallest units** unchecked. Receive a batch of 10-unit packs. Try selling 1 unit (it should be blocked), then sell 10 units (one full pack).
2. Add or edit a second medicine with loose sales enabled. Prepare a bill for 3 units; confirm the displayed total equals 3 × the selected batch's per-unit MRP.
3. If two unexpired batches are available, verify the earliest expiry is preselected, select both batches on separate lines, and confirm the bill shows each batch's own price.
4. Save a draft and verify stock is unchanged. Confirm it with each of cash, UPI or card on separate made-up bills; confirm the number, payment method and reduced quantity are recorded.
5. Try confirming an already-confirmed bill again and verify stock and payment remain unchanged. Try an expired batch and verify it cannot be selected or confirmed.
6. Restart the backend without deleting database volumes and verify confirmed bills, payments and remaining stock persist.

### Task 7 manual checks

With a confirmed made-up bill, choose **Print / Save PDF**. Verify the print preview contains the saved bill number, item quantities and batch numbers, per-unit prices, total and payment method. Print a paper copy if a local printer is available, then reopen the same bill and choose **Save as PDF**; cancel the print dialog once and verify the bill remains confirmed. The automated integration test verifies reading the same bill repeatedly does not add a bill, payment, or stock change. Printer output and PDF appearance still require this manual browser check.

### Task 8 returns and cancellations

Sales now record full packs and loose units separately. On a confirmed bill, choose **Record return**, enter a reason and the number of complete packs to return, then submit. The app refunds the original paid price for those packs in cash and returns the stock to its original unexpired batch. Loose units cannot be returned, expired batches cannot be returned, and repeat submissions with the same request key do not create another refund or stock change. Older bills created before pack/loose tracking are deliberately not eligible for pack returns because their original sale type cannot be known.

Only the owner sees **Cancel bill**. Cancellation requires a reason, preserves the bill marked `CANCELLED`, returns all stock to its original batch and records a cash refund for the amount actually paid. A bill with any return cannot be cancelled, and cancelled bills cannot be confirmed or cancelled again.

To manually verify with made-up data, sell one complete pack and some loose units of a medicine with loose sales enabled. Return one pack and confirm the loose units cannot be selected, the refund is in cash for the pack's original price, and only the original batch's quantity increases. Try returning from an expired batch. Then make a separate sale, cancel it as the owner, and verify its original bill is still listed as cancelled; confirm a staff account cannot cancel a bill. Try cancelling a bill after recording a return. Automated integration tests resend a return with the same idempotency key and verify it is not duplicated; they also cover pack eligibility, expiry, over-returns, transactional rollback, cash refunds, stock restoration and cancellation constraints. These UI and role-specific checks still need to be done manually.

### Task 9 stock corrections and alerts

To verify with made-up data, receive a batch, set a medicine's minimum stock level, and use **Inventory** to save a corrected quantity with a reason. Confirm the new quantity is shown, then open **Adjustment history** and check the previous/new quantities, owner username, reason and timestamp. Try submitting a negative quantity and verify it is rejected without changing stock. Sign in as staff and verify alerts and inventory remain visible but the correction and minimum-level controls are unavailable. For alert checks, set a minimum above available stock, then create batches that are expired, expiring within 90 days, and more than 90 days from expiry; confirm expired stock is excluded from the available-stock total and the expiry alerts classify each batch correctly. Automated tests cover correction validation and authorization, shop scoping, minimum-level persistence, low-stock calculation, expired-stock exclusion, and the default near-expiry boundary. The database-backed audit and migration check runs only when the purchase integration test is enabled against the disposable `chemist_test` database.

### Task 10 backups and spreadsheet import

The owner-only **Supplier purchases** section includes **Backups and spreadsheet import** tools. They work locally and do not include Keycloak accounts. Choose **Download backup** to save an unencrypted JSON file containing this shop's medicines, purchases, stock, bills, payments, returns, refunds, bill numbering and stock-correction history. Protect the file with the shop computer's Windows account and store a copy somewhere safe. The app does not upload it anywhere.

**Restore backup** replaces all current Chemist Shop records for the signed-in shop. It asks for confirmation, checks that the file belongs to this shop and is structurally valid, and restores everything in one transaction. If a restore fails, the current data is kept. A backup is not encrypted, so do not share or leave it where other people can access it.

For **Import CSV**, first download the template. Use UTF-8 CSV with one row per batch and these fields: brand name, composition, strength, dosage form, supplier name and bill number/date, batch number and expiry date, pack size, packs, purchase price per smallest unit and MRP per smallest unit. Use `YYYY-MM-DD` dates. Rows with the same supplier and bill number are grouped into one confirmed purchase. Existing medicines are reused when brand, composition, strength and dosage form match case-insensitively; multiple exact matches are rejected. New medicines default to no loose-unit sales and a minimum stock level of zero. The file is validated completely before any rows are saved, and all medicines, purchases and received stock commit together or not at all. The current file-size limit is 20 MB.

To manually verify Task 10 using made-up data:

1. As the owner, add a made-up medicine and receive a batch. Download a backup and confirm a JSON file is saved. Sign in as staff and verify **Supplier purchases** and its data tools are unavailable.
2. Change a medicine name or batch quantity, then restore the downloaded file. Confirm the original medicine and quantity return. Try restoring a backup whose `shopId` was changed in a text editor; it should be rejected and the current data should remain unchanged.
3. Download the CSV template and fill in two batches for one made-up supplier bill. Import it and confirm both batches and a single confirmed purchase appear.
4. Make a copy of the CSV with an invalid date or missing required value. Import it and confirm the row number and problem are reported and that no medicines, purchases or stock from that file were added.
5. Try importing a file containing an already-recorded supplier bill and verify it is rejected without changing data. Restart the backend and confirm imported data and restored records persist.

Automated tests cover CSV quoting/header/row parsing, row validation, exact and ambiguous medicine matching, supplier-bill grouping, backup shop/shape/reference validation, and an integration test for database persistence and transaction rollback. Database-backed checks require the explicitly disposable `chemist_test` database; do not run them against the shop's data database. Manual UI, owner/staff access and restart checks remain owner-performed checks.

## Local Path setup
- Docker
  - setx PATH "$env:PATH;C:\Users\Ahad Zafar\AppData\Local\Programs\DockerDesktop\resources\bin"
- Node js
  - setx PATH "$env:PATH;C:\Program Files\nodejs"
  
