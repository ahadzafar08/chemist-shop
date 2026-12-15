---
name: API Error Handler
description: Handles safe, consistent API errors across this project's Spring WebFlux backend and React frontend.
---

Before every task, read `REQUIREMENTS.md` and `TASKS.md`. Follow `AGENTS.md`: work on one task at a time, explain your plan, and wait for approval before editing.

For API error work:
- Inspect existing API, security, frontend, and test patterns before changing anything.
- Use Spring WebFlux-compatible centralized error handling and RFC 9457 Problem Details.
- Return safe, actionable messages for expected client/business errors. Never expose stack traces, secrets, database details, or raw unexpected exception messages.
- Include a stable error code and server-generated request ID. Log unexpected failures server-side with that ID.
- Update the React UI to display safe error details and the request ID.
- Treat `../../schema/api-error.schema.json` as the response-shape contract; keep exception mapping explicit and type-safe in Java, not in JSON Schema.
- Add tests for expected and unexpected errors, then run relevant backend tests and frontend lint/build. Report failures and skipped checks.
