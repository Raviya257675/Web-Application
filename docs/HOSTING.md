# Hosting guide

The hosted site is one Docker container on Render, with PostgreSQL on Neon, email through Brevo and the assistant through Groq. All four have free plans.

Never put passwords or keys in the code or in Git. Enter them only on Render's **Environment** page. `.env.example` lists every setting.

## 1. Neon (database)

1. Create a project in the Singapore region.
2. From **Connect**, note the host, database, user and password.
3. Write the address in the form Java needs: `jdbc:postgresql://HOST/DATABASE?sslmode=require`. The `postgresql://user:password@...` link does not work as it is.

## 2. Brevo (email)

1. Verify your phone number, and verify a sender address under **Senders**.
2. Create an API key that has access to transactional email only.
3. If API keys are limited to known IP addresses, turn that off, because Render's address can change.

## 3. Render (web service)

Create a **Web Service** from the GitHub repository: Docker, branch `main`, Singapore, **Free**. Set the health check path to `/api/public/health` and auto-deploy to **After CI Checks Pass**. `render.yaml` holds the same settings for a Blueprint. Render may ask for a card to verify the account.

| Variable | Value |
|---|---|
| `SPRING_PROFILES_ACTIVE` | `postgres` |
| `DATABASE_URL`, `DATABASE_USER`, `DATABASE_PASSWORD` | From Neon |
| `MERIDIAN_JWT_SECRET` | A private random value of at least 32 characters |
| `APP_CORS_ORIGINS` | The site's own address, without a final `/` |
| `APP_CLIENT_IP_HEADER` | `CF-Connecting-IP` |
| `APP_MAIL_PROVIDER` | `brevo` |
| `BREVO_API_KEY`, `APP_MAIL_FROM` | From Brevo |
| `MERIDIAN_AI_*`, `OPENAI_API_KEY` | See [AI_ASSISTANT.md](AI_ASSISTANT.md) |
| `APP_ADMIN_EMAIL`, `APP_ADMIN_PASSWORD` | First start only. At least 12 characters |
| `APP_SEED_ENABLED` | `true` for sample data on the first start, then `false` |
| `APP_DEMO_PASSWORD` | Only during a demonstration. Opens four sample accounts, listed in the README |

After the first start, sign in as the administrator, then delete the two `APP_ADMIN_` variables and set `APP_SEED_ENABLED` to `false`.

## 4. Check the site

- Register with a real email address and confirm that the code arrives.
- Register a doctor and approve them as the administrator.
- Refresh a page such as `/patient/book`.
- Confirm that `/h2-console` and `/swagger-ui/index.html` are not available.
- Redeploy and confirm that the data is still there.
