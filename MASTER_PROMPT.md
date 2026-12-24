# Master prompt: take Meridian HMS from local demo to a real hosted app

You are working in the Meridian HMS repository: React 18 + Vite (`frontend/`), Spring Boot 3.5 on Java 21 (`backend/`), and an optional Express gateway (`gateway/`). Implement the work below in order. Read the spec for a phase before you start it.

| Phase | Spec |
|---|---|
| 1. Email verification, password reset, single admin | `docs/build/01_AUTH_EMAIL_SPEC.md` |
| 2. PostgreSQL and sample data | `docs/build/02_DATABASE_SEED_SPEC.md` |
| 3. Security, feedback, Docker, CI/CD, hosting files | `docs/build/03_HOSTING_CICD_SPEC.md` |
| 4. Final checks | `docs/build/04_ACCEPTANCE_TESTS.md` |

The owner does the account sign-ups and dashboard steps in `docs/build/05_MANUAL_STEPS.md`. Do not attempt those yourself.

## Outcome

- Nobody can sign in until they have proved they own their email address with a code sent to it.
- Exactly one administrator exists: the owner. Nobody can become an administrator through the website.
- Doctors, receptionists and pharmacists still need administrator approval, exactly as today.
- The hosted app uses a permanent PostgreSQL database, starts with realistic Sri Lankan sample data, and costs nothing to run.
- Every push is tested automatically. Only a passing `main` is deployed.

## Decisions already made

| Topic | Decision |
|---|---|
| Hosted database | Neon PostgreSQL, free plan |
| Local database | H2 file, unchanged |
| Hosting | Render free web service, one Docker container. Spring Boot serves the built React app, so frontend and API share one URL |
| Email in production | Brevo HTTP API. Render's free plan blocks SMTP ports 25, 465 and 587 |
| CI/CD | GitHub Actions for tests, Render for deployment after checks pass |
| AI assistant | Existing `openai` provider mode, pointed at Groq by environment variables |
| Express gateway | Optional for local use. Not deployed |

MongoDB is ruled out: the backend is built on JPA and relational tables, so it would mean rewriting every repository.

## Must not change

- The staff approval workflow: `UserService.review`, the `PENDING` / `APPROVED` / `REJECTED` states, and the approvals page.
- The five roles and their access rules.
- Existing page design. New screens reuse the current components and CSS.
- `java -jar hospital-management-system.jar` must still work locally with H2 and no environment variables.
- The owner's `data/` folder. Never delete, reset or seed it. Test against in-memory or temporary databases.

## Working rules

1. Create a branch `feature/production-ready`. Do not commit to `main`.
2. Finish a phase, run its tests, then commit. Do not start the next phase while tests fail.
3. Update an existing test only where a requirement here deliberately changes the behaviour it checks. Never delete or weaken a test to get a pass.
4. Never commit secrets. Never print them in logs. List every new variable in `.env.example` with a blank value.
5. Do not put real people's contact details in sample data.
6. If a spec conflicts with the code, follow the code's conventions, meet the outcome, and report the difference.
7. Ask before pushing, opening a pull request, or doing anything on an external service.

## Final report

State what was built per phase, the test commands run with their real results, anything not tested and why, and which steps in `05_MANUAL_STEPS.md` the owner must do next.
