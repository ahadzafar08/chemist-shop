# Chemist Shop

Local development setup for the Chemist Shop project: a Spring Boot WebFlux backend, React/Vite frontend, and PostgreSQL in Docker Compose. Local services bind to this computer only. The backend is not yet connected to the Chemist Shop database.

## Requirements

- Java JDK 25
- Node.js and npm
- Docker Desktop with Docker Compose v2

No separate Maven installation is needed; use the included Maven wrapper.

## Local configuration

Copy the placeholder settings file and replace the database passwords and shop ID with made-up local development values:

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

**Authentication setup is not ready for real accounts.** The current implementation does not provision the first owner or configure and verify restricted staff-administration permissions. Do not use real credentials or rely on staff administration until those steps have been completed and tested. In particular, do not grant the owner `realm-admin`, `manage-users`, `map-roles`, or server-admin permissions as a workaround.

Start the backend from the project folder:

```powershell
.\mvnw.cmd spring-boot:run
```

Start the frontend in another PowerShell window:

```powershell
cd frontend
npm run dev
```

Open `http://127.0.0.1:5173/`. The React app proxies API and OIDC routes to the local backend. The login flow, role checks, CSRF, local session cookie, and logout are implemented, but actual Keycloak sign-in has not been verified in this environment.

## Automated checks

Run backend tests:

```powershell
.\mvnw.cmd test
```

Run frontend checks:

```powershell
cd frontend
npm run build
npm run lint
```

The backend tests cover the public health endpoint, unauthenticated access, CSRF behavior, cookie attributes, shop/role claim validation, owner-only route authorization, role changes reflected in a new token, and fail-closed claim handling. These unit and web-slice tests do not replace tests against a running Keycloak server.

## Manual checks still required

The following checks have not been completed:

- Keycloak realm import, first-owner setup, and idempotent rerun behavior.
- Successful login, owner/staff role access, disabled-user handling, five-failure lockout, and persistence after restarting containers.
- Staff-management permission testing, including attempts to promote staff to owner or gain broader Keycloak administration.
- Measuring disable/role-change revocation time against a running Keycloak instance. The realm requests a five-second access-token lifetime; the five-second maximum is not yet verified.
- Starting and logging in while disconnected from the internet after all images and dependencies are cached.
- Frontend build and lint in this environment (Node.js/npm were unavailable here).

Do not treat Task 2 as complete until these checks pass. Do not remove Docker volumes when stopping services; they contain the local database data.

## Local Path setup
- Docker
  - setx PATH "$env:PATH;C:\Users\Ahad Zafar\AppData\Local\Programs\DockerDesktop\resources\bin"
- Node js
  - setx PATH "$env:PATH;C:\Program Files\nodejs"
  
