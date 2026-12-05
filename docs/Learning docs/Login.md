# INTERVIEW PREPARATION - Chemist Shop Project

# REACT, NODE, NPM, AND VITE

## Node.js

Node.js executes JavaScript tools and development processes on your computer.

## npm

Node Package Manager (npm):

- Installs packages
- Manages dependencies
- Runs scripts defined in `package.json`

Examples:

```bash
npm install
npm run dev
npm run build
```

## npx

Runs package commands without globally installing them.

Example:

```bash
npx create-vite@latest
```

## React

React is a JavaScript library used to build user interfaces.

## Vite

Vite is a development and build tool used by modern React applications.

Benefits:

- Fast startup
- Hot reload
- Efficient production builds

---

## Frontend Commands

### Install Dependencies

```bash
npm ci
```

Uses exact versions from:

```text
package-lock.json
```

### Start Development Server

```bash
npm run dev
```

### Create Production Build

```bash
npm run build
```

### Run Linter

```bash
npm run lint
```

Checks for common JavaScript and React issues.

---

## Project Location

```powershell
cd "C:\Ahad Work\WORK\AI PROJECTS\chemist-shop\frontend"
```

Always execute npm commands from this folder.

---

## Vite Starter Page Warning

If you see:

- "Get Started"
- Counter button
- Vite logo

then you are running the default React starter project.

### Fix

1. Stop current server:

```bash
Ctrl + C
```

2. Navigate to the Chemist Shop frontend:

```powershell
cd "C:\Ahad Work\WORK\AI PROJECTS\chemist-shop\frontend"
```

3. Start again:

```bash
npm run dev
```

---

# FRONTEND TO BACKEND FLOW

## Backend

Spring Boot backend runs on:

```text
http://localhost:8080
```

Health endpoint:

```text
GET /api/health
```

Response:

```json
{
  "status": "UP"
}
```

---

## Vite Proxy

The Vite development server automatically forwards requests beginning with:

```text
/api
```

to the backend.

---

## Check Backend Button

Workflow:

```text
React UI
   ↓
Request /api/health
   ↓
Vite Proxy
   ↓
Spring Boot Backend
   ↓
JSON Response
   ↓
Display Status
```

---

## Direct Backend Test

Open:

```text
http://localhost:8080/api/health
```

Expected:

```json
{
  "status": "UP"
}
```

### Verification Result

✅ React page loaded

✅ Proxy configuration worked

✅ Health endpoint returned HTTP 200

---

# JAVA, SPRING BOOT, AND TESTS

## Java

Java is the primary programming language used in the backend.

Current target version:

```text
Java 25
```

---

## Spring Boot

Spring Boot:

- Starts the application
- Configures dependencies
- Creates REST APIs
- Simplifies backend development

---

## WebFlux

WebFlux provides:

- Reactive programming support
- Non-blocking web requests
- Better scalability

---

## Maven Wrapper

The Maven Wrapper allows Maven commands without installing Maven globally.

File:

```text
mvnw.cmd
```

---

## Run Backend Tests

```powershell
.\mvnw.cmd test
```

Purpose:

- Compiles code
- Executes automated tests
- Validates application behavior

Result:

```text
1 test
0 failures
```

✅ Health endpoint test passed.

---

## Start Spring Boot Backend

```powershell
.\mvnw.cmd spring-boot:run
```

Starts the backend application.

---

## Frontend Validation Results

### Build

```bash
npm run build
```

✅ Passed

### Lint

```bash
npm run lint
```

✅ Passed

---

# CURRENT PROJECT STATUS

## Completed

### Backend

✅ Spring Boot application created

✅ Health endpoint implemented

✅ Automated test passed

✅ Java 25 configured

### Frontend

✅ React application created

✅ Vite development server running

✅ Proxy configuration working

✅ Build successful

✅ Lint successful

### Docker

✅ Docker installed

✅ Nginx container tested

✅ Docker Compose configuration created

✅ PostgreSQL service defined

✅ Health checks configured

✅ Persistent volume configured

---

## Still Pending

### PostgreSQL

⚠ Start PostgreSQL:

```bash
docker compose up -d postgres
```

⚠ Verify readiness:

```bash
docker compose exec -T postgres pg_isready -U chemist_dev -d chemist_shop
```

⚠ Execute test query:

```bash
docker compose exec -T postgres psql -U chemist_dev -d chemist_shop -c "SELECT 1;"
```

⚠ Connect backend to PostgreSQL database.

---

# The frontend 

is a small React app that checks whether the backend is reachable. Its flow is:
1. frontend/index.html provides the page shell and the root element where React is mounted.
2. frontend/src/main.jsx starts React and renders App.
3. frontend/src/App.jsx displays the local workspace. When you select Check backend, it requests /api/health, checks the response, and updates the page to show whether the backend is responding or an error occurred.
4. frontend/vite.config.js runs the development server on http://localhost:5173 and forwards /api requests to the backend at http://127.0.0.1:8080. So the browser can call the backend through the frontend’s address.
5. frontend/src/App.css and frontend/src/index.css control the appearance.

To see the flow working, start the backend and frontend, open http://localhost:5173, and click Check backend.