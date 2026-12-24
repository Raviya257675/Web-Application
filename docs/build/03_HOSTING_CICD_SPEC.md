# Phase 3: security, feedback, Docker, CI/CD and hosting files

```
Browser -> Render (Docker: Spring Boot + React) -> Neon PostgreSQL
                                                -> Brevo (email)
                                                -> Groq (AI assistant)
GitHub push -> GitHub Actions tests -> Render deploys main if they pass
```

## 1. Production security (`postgres` profile)

- `MERIDIAN_JWT_SECRET` is required. Startup fails if it is missing, under 32 bytes, or equal to the default in `application.properties`.
- H2 console and Swagger are off. In `SecurityConfig`, permit `/h2-console/**` and disable frame protection only when the H2 console is enabled.
- Allowed origins come from `APP_CORS_ORIGINS`.
- Set `server.forward-headers-strategy` so that Spring sees Render's HTTPS address and the visitor's IP address. Confirm that the assistant's rate limit no longer treats all visitors as one, and that a forged `X-Forwarded-For` cannot bypass it.
- Add rate limits to login, register, verify and reset. The gateway's limits will not exist in production.
- Set a Content-Security-Policy that works with the current pages, and never return stack traces.

## 2. Feedback and Support

Feedback is saved to `gateway/data/feedback.json`. The gateway is not deployed, and Render's free disk is wiped on restart.

- Move it to Spring: a `feedback` table and `/api/feedback` endpoints with the same rules as `gateway/src/app.js`. Signed-in users create and list their own; the administrator lists all and changes status.
- Keep the same categories, statuses and length limits.
- Build `/support` as a React page and link to it from the app. The floating "Help & feedback" button currently overlaps the assistant button; fix that.
- Remove the gateway's own feedback code and page so that there is only one store. The gateway remains a proxy.
- Do not delete an existing `feedback.json`. Document how to import it.

## 3. AI assistant wording

- Replies show raw `**` marks. Remove Markdown markers or render bold safely, without injecting HTML.
- The chat says "Messages are sent to OpenAI" even when Groq is used. Take the name from `MERIDIAN_AI_LABEL`.

## 4. Docker

Multi-stage `Dockerfile` at the repository root:

1. Node 22: `npm ci` and `npm run build` in `frontend`. Vite writes to `backend/src/main/resources/static`.
2. JDK 21: build the JAR with the Maven wrapper. `backend/mvnw` is not marked executable in Git, so call it with `sh`, and make sure it has LF line endings through `.gitattributes`.
3. JRE 21: run as a non-root user.

- Listen on `PORT`: `server.port=${PORT:8080}`.
- Fit Render's free plan of 512 MB RAM and 0.1 CPU. Limit heap to leave room for non-heap memory, and use the serial collector.
- Set the time zone to `Asia/Colombo`.
- Add `.dockerignore` covering `data`, `node_modules`, `target`, `.git` and `.env*`.
- Test with `docker run --memory=512m` and report the startup time and memory use.

Add `GET /api/public/health`, returning 200 without touching the database.

## 5. GitHub Actions

`.github/workflows/ci.yml`, for pull requests and pushes to `main`. Run these jobs in parallel:

| Job | Steps |
|---|---|
| frontend | `npm ci`, `npm run build` |
| backend-h2 | `sh ./mvnw -B verify` |
| backend-postgres | The same tests against a PostgreSQL service container |
| gateway | `npm ci`, `npm test` |
| docker | Build the image, start it with PostgreSQL and test-only secrets, check the health endpoint and home page |

- Use Java 21 and Node 22, with Maven and npm caching.
- Give the workflow `contents: read` only. It needs no production secrets.
- The Docker test needs a mail option that is neither `log` nor real. Point the Brevo base URL at a local stub through configuration.

## 6. Render

Add `render.yaml` with one free Docker web service in Singapore, health check `/api/public/health`, and automatic deployment only after GitHub checks pass. Check the current field names in Render's Blueprint reference. Mark every secret `sync: false`.

| Variable | Value |
|---|---|
| `SPRING_PROFILES_ACTIVE` | `postgres` |
| `DATABASE_URL`, `DATABASE_USER`, `DATABASE_PASSWORD` | From Neon |
| `MERIDIAN_JWT_SECRET` | Long random value |
| `APP_CORS_ORIGINS` | The Render address |
| `APP_MAIL_PROVIDER` | `brevo` |
| `BREVO_API_KEY`, `APP_MAIL_FROM`, `APP_MAIL_FROM_NAME` | From Brevo |
| `APP_MAIL_DAILY_LIMIT` | Below the Brevo plan's daily limit |
| `APP_ADMIN_EMAIL`, `APP_ADMIN_PASSWORD` | First start only, then removed |
| `APP_SEED_ENABLED` | `true` for the first start, then `false` |
| `MERIDIAN_AI_PROVIDER` | `openai` |
| `MERIDIAN_AI_ENDPOINT` | `https://api.groq.com/openai/v1/responses` |
| `MERIDIAN_AI_MODEL` | `openai/gpt-oss-20b` |
| `MERIDIAN_AI_LABEL` | `Groq` |
| `OPENAI_API_KEY` | The Groq key |

## 7. Free plan limits to document in the README

- Render sleeps after 15 idle minutes, and the next visit takes about a minute. The frontend's 30-second request timeout must not turn this into a confusing error.
- Render allows 750 hours a month.
- Neon allows 1 GB of storage and 100 compute hours a month for each project.
- This suits a university project or demonstration. It is not suitable for real patient records, which need backups, legal compliance and a security review.
