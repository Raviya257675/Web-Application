# Phase 1: email verification, password reset, single administrator

## Current behaviour

- `AuthService.register` saves the user immediately. No email is ever sent, so a made-up address works.
- `ADMIN` can be chosen on the register page and is active immediately.
- `RoleMigration` approves any pending `ADMIN` at startup.
- `UserService.createStaff` accepts `ADMIN`, and staff and reception screens set a password for someone else's email address.
- There is no forgotten-password flow.

## 1. Registration with a code

Do not create the user until the code is confirmed. Otherwise anyone could reserve another person's address.

New table `pending_registrations`: random UUID `id`, `email`, `password_hash`, the remaining registration fields, `code_hash`, `expires_at`, `attempts`, `last_sent_at`, `created_at`.

| Endpoint | Behaviour |
|---|---|
| `POST /api/auth/register` | Runs all current validation, stores a pending registration, emails a code, returns `{registrationId, email, expiresAt}`. An address already in `app_users` still returns 409 `EMAIL_TAKEN` |
| `POST /api/auth/register/verify` | Takes `{registrationId, code}`. On success creates the user, patient or doctor rows using the existing logic, then deletes the pending row |
| `POST /api/auth/register/resend` | Takes `{registrationId}`. Sends a new code and invalidates the old one |

Rules:

- The code is bound to its `registrationId`. Two people registering the same address must not affect each other. The first to verify gets the address; the other then receives `EMAIL_TAKEN`.
- Verification must be safe against two simultaneous requests: lock the row and rely on the unique email constraint.
- After verification a patient can sign in. A doctor, receptionist or pharmacist becomes `PENDING`, and only then is the administrator notified.
- Purge expired pending rows when a new registration arrives. Do not add a polling job; it would keep the free database awake.

## 2. Code rules (registration and reset)

- Six digits from `SecureRandom`, stored only as a hash. Never log it outside the local `log` mail mode.
- Valid for 10 minutes. Five wrong attempts invalidate it. Failed attempts must persist even though the request returns an error, so watch transaction rollback.
- 60 seconds between sends, at most 5 per address per hour, and a configurable daily total (`APP_MAIL_DAILY_LIMIT`) so that abuse cannot use up the free email quota.
- Store the counters in the database. Render restarts would clear memory.
- Error codes: `CODE_INVALID`, `CODE_EXPIRED`, `TOO_MANY_ATTEMPTS`, `RESEND_TOO_SOON`, `MAIL_UNAVAILABLE`.

## 3. Forgotten password

- `POST /api/auth/password/forgot` takes `{email}` and always returns the same success message, whether or not the account exists.
- `POST /api/auth/password/reset` takes `{email, code, newPassword}`.
- Store `password_changed_at` on the user. Reject access and refresh tokens issued before it, allowing for JWT timestamps being whole seconds. Apply this to the existing change-password action too.

## 4. Accounts created by staff

When the administrator creates staff, or reception registers a patient, the creator must not choose the password.

- Remove the temporary password field from both screens and requests.
- Save an unusable random password hash and email the person a set-password code using the reset flow.
- Receiving that code proves they own the address.

## 5. One administrator

- Remove Administrator from the register page. The API must also reject `role=ADMIN` with 403 `ADMIN_REGISTRATION_DISABLED`.
- `createStaff` rejects `ADMIN`. Remove the option from the staff form, and change its default role, which is currently `ADMIN`.
- `AdminBootstrap` (`APP_ADMIN_EMAIL`, `APP_ADMIN_PASSWORD`) becomes the only way to create the administrator. If one already exists, it does nothing and logs that without the email address.
- Remove the `RoleMigration` statement that approves pending administrators.
- Keep the existing `LAST_ADMIN` protection.
- Update the wording in `Register.jsx`, `Staff.jsx`, `assistant-knowledge.txt`, `ACCOUNT_SETUP.md` and `docs/CURRENT_SETUP.md`.

## 6. Sending email

Create an `EmailSender` interface, chosen by `APP_MAIL_PROVIDER`:

| Value | Use |
|---|---|
| `log` | Local default. Writes the message to the backend console. Startup must fail if this is used with the `postgres` profile |
| `brevo` | Production. `POST https://api.brevo.com/v3/smtp/email` with header `api-key`, using `BREVO_API_KEY`, `APP_MAIL_FROM`, `APP_MAIL_FROM_NAME` |

- Use the JDK `HttpClient`, as `AssistantService` does, with connect and request timeouts.
- If sending fails, return 503 `MAIL_UNAVAILABLE`. Never say an email was sent when it was not. Log the status code, not the key, code or recipient.
- Messages contain plain text and simple HTML: hospital name, purpose, code, expiry, and "ignore this if it was not you". Escape user-supplied names.
- Also email staff applicants when they are approved or rejected. A failure here must not undo the decision.

## 7. Screens

- After registering, go to `/verify-email`: code box, resend button with a countdown, and clear errors. Keep `registrationId` in `sessionStorage` so that a refresh does not lose it.
- Add "Forgot password?" to `/login`, plus `/forgot-password` and `/reset-password`.
- Support paste, `inputMode="numeric"`, `autocomplete="one-time-code"`, mobile width and screen-reader error messages.

## 8. Tests

- Use a fake `EmailSender` that captures messages. Tests never send real email.
- Update `AuthIntegrationTest` and `RoleWorkflowTest` to go through verification, and to create their administrator as a fixture.
- Cover every rule above, including expiry, attempt limits, concurrent registrations, reset for an unknown address, old tokens after a reset, and administrator registration being refused.
