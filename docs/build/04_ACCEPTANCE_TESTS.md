# Phase 4: acceptance tests

Tick an item only after seeing it work. Record the result beside anything that fails.

## Automated

- [x] `frontend`: `npm ci` and `npm run build`
- [x] `backend`: `.\mvnw.cmd verify` with H2
- [x] `backend`: the same tests with PostgreSQL
- [x] `gateway`: `npm ci` and `npm test`
- [ ] Docker image starts within 512 MB
- [ ] GitHub Actions is green on the pull request
- [x] No secrets in the Git history of the branch

## Accounts

- [ ] A made-up email address cannot sign in, because the code never arrives
- [ ] A real address receives a code, verifies and signs in
- [x] Wrong, expired and reused codes are refused
- [x] Two different email addresses create two separate accounts with separate data
- [x] The same email address cannot be registered twice
- [x] Forgotten password works, and the old password and old session stop working
- [x] Administrator is not on the register page, and the API refuses it
- [x] Exactly one administrator exists

## Staff approval (unchanged)

- [x] A doctor verifies their email but still cannot sign in
- [x] The administrator sees the application and approves it
- [x] The doctor can then sign in
- [x] A rejected applicant cannot sign in

## Full patient journey

- [x] Doctor publishes availability
- [x] Patient books a visit, and the slot is no longer offered
- [x] Appointment time is correct in Sri Lankan time
- [x] Doctor completes the visit and writes a record and prescription
- [x] Pharmacist dispenses it, and stock goes down
- [x] Invoice is created, payment recorded and PDF downloaded
- [x] Patient sees only their own records

## Hosted site

- [ ] Data is still there after a manual redeploy
- [ ] Restarting does not duplicate sample data
- [ ] Refreshing a page such as `/patient/book` works
- [ ] `/h2-console` and `/swagger-ui.html` are not available
- [ ] The assistant replies without `**` marks and names the right provider
- [ ] Feedback is saved, and the administrator can see it
- [ ] The site works on a phone
- [ ] A failing test on a branch blocks deployment

## Results, 24 December 2026

Run on Windows 11 with Java 21, on H2 and PostgreSQL 17.6:

- Backend tests: 41 of 41 on H2, 40 of 40 on PostgreSQL. The one left out covers old H2 files only.
- Gateway tests: 2 of 2. `npm audit`: no known vulnerabilities in either package.
- `scripts/check-isolated-workflows.py`: 83 checks passed against the packaged JAR with the hosted profile, PostgreSQL, a stand-in for Brevo and the server clock in UTC.
- Browser (Edge): registration with a wrong and a right code, sign-in, feedback, and all 48 sidebar pages across the five roles, without JavaScript errors.
- A database made by the previous version opened in this one, and its accounts could sign in.
- With the memory settings used in the Dockerfile, the application used about 320 MB and started in about 11 seconds on this computer. Render's 0.1 CPU will be slower.

Not run yet: the Docker image, GitHub Actions, real email delivery through Brevo, Neon, Render, and the assistant's replies through Groq in this version. The unticked items above depend on these. Before relying on the login limit, confirm on Render that `CF-Connecting-IP` holds the visitor's address and cannot be forged.
