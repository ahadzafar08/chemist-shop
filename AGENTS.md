# Instructions for AI Agents

## Read REQUIREMENTS.md and TASKS.md Before Any Work

## Stack

### Now (Version 1, One Computer, Offline)

- Java
- Spring Boot WebFlux
- R2DBC
- PostgreSQL
- Flyway

- React, built and served locally; no CDN or online assets.
- Docker Compose to run everything.

### Later (Add Only When the Owner Asks)

- Kafka
- Kubernetes
- AWS

**Core billing must never depend on internet access.**

---

## Technical Rules

### Authentication and Security Rules

- Use local Keycloak for authentication, with a persistent database separate from the Chemist Shop application database.
- Use OpenID Connect Authorization Code flow with PKCE. Use Spring Security WebFlux in the backend.
- The browser must hold only an application session cookie; do not store access or refresh tokens in browser storage. The cookie must be HttpOnly and SameSite, with its Secure flag configurable for local HTTP and future HTTPS.
- Keep CSRF protection enabled. Configure the session cookie as HttpOnly and SameSite; make its Secure flag configurable for local HTTP and future HTTPS deployments.
- Enforce `OWNER` and `STAFF` authorization in the backend. Link every user to a shop ID.
- Derive the shop ID only from the authenticated user's trusted identity; never accept it from a browser request. Deny access if the user has no shop ID or no recognized role.
- Create the first owner through a local setup step. The owner enters their own username and password.
  - The step must be safe to run again without creating another first owner.
  - Never add default or committed passwords.
- Only the owner may list, create, disable, enable, or reset STAFF accounts in their own shop through the backend.
  - Do not give the owner any Keycloak administrative role.
  - The backend uses a dedicated `chemist-shop` realm service account with only `realm-management/manage-users`. Do not grant `realm-admin`, `manage-realm`, or any role in the master realm.
  - Enforce shop, role, owner, admin, and self-management restrictions in the backend. The browser cannot provide a role, shop ID, or group.
  - If the backend needs more Keycloak permissions than `manage-users`, stop and report before adding them.
- A disabled user's existing app session and a user's existing session after a role change must lose protected backend access within 5 seconds of the change being saved in Keycloak. Revalidate authorization against current account state; fail closed if that check cannot be completed. Test disable and role-change revocation and report measured delay.
- Require passwords of at least 8 characters.
- Lock an account for 15 minutes after 5 failed login attempts.
- End the session after 30 minutes of inactivity.
- Keep service addresses and secrets in configuration, not source code.
- Bind local services to this computer only. Ignore the local secrets file in Git and provide a placeholder example file with no real values.
- Keep Keycloak realm configuration reproducible from project files; do not include users or secrets in the realm export.
- After container images and dependencies are downloaded, verify local startup and login with internet access disconnected.
- The React interface must support sign-in, showing the current user and role, sign-out from both the app and Keycloak sessions, and a clear access-denied message.
- Email-based owner password reset is deferred until Phase 2, when email is available.
  - Do not assume email works offline.
- Phase 1 owner recovery is a documented local procedure on the shop computer, using the pinned Keycloak version's supported recovery method. Verify exact commands against that version's official documentation.
  - Require access to the computer's operating-system account; do not add an application recovery page or API.
  - Prompt for a temporary password; do not hardcode, commit, or log it. Require the owner to change it at next login and clear any lockout.
  - Remove any temporary recovery admin account afterward. Do not delete or recreate users, roles, or data.
  - Record the recovery time in a local log without recording passwords. Test with made-up data and provide plain-language steps.
- Do not add AWS, Kubernetes, or Kafka unless the owner asks.
- Complete Task 2 only; do not start Task 3.
- Test:
  - Login
  - Role-based access
  - Disabled users
  - Lockout behavior
  - Persistence after restart
  - CSRF protection
  - Session revocation after a user is disabled or their role changes
- Explain how the owner can manually verify each behavior.
- Clearly separate automated test results from checks the owner must perform manually. Report failures and skipped checks.

### Reactive and Transactional Rules

- Never block the WebFlux event loop.
- Use `BigDecimal` for money.
- Use reactive transactions for stock, bill, and payment changes.
- Test rollback behavior and simultaneous sales scenarios.
- Keep modules separate:
  - Medicines
  - Stock
  - Billing
  - Returns

This separation allows events to be added later.

---

## Project Rules

- Do one task from `TASKS.md` at a time.
- Explain your plan and wait for approval.
- Never guess anything listed under **Open Questions**. Ask the owner.
- Stock, bill, and payment changes must happen in one database transaction.
- Write automated tests for every acceptance criterion.
- Run the tests and show the results.
- Use made-up data only.
- The owner does not write code:
  - Explain in plain language how to run each task.
  - Explain how to verify each task.
- After the owner approves:
  1. Tick off the task.
  2. Commit the changes to Git.