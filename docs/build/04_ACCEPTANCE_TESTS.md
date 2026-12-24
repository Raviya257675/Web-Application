# Phase 4: acceptance tests

Tick an item only after seeing it work. Record the result beside anything that fails.

## Automated

- [ ] `frontend`: `npm ci` and `npm run build`
- [ ] `backend`: `.\mvnw.cmd verify` with H2
- [ ] `backend`: the same tests with PostgreSQL
- [ ] `gateway`: `npm ci` and `npm test`
- [ ] Docker image starts within 512 MB
- [ ] GitHub Actions is green on the pull request
- [ ] No secrets in the Git history of the branch

## Accounts

- [ ] A made-up email address cannot sign in, because the code never arrives
- [ ] A real address receives a code, verifies and signs in
- [ ] Wrong, expired and reused codes are refused
- [ ] Two different email addresses create two separate accounts with separate data
- [ ] The same email address cannot be registered twice
- [ ] Forgotten password works, and the old password and old session stop working
- [ ] Administrator is not on the register page, and the API refuses it
- [ ] Exactly one administrator exists

## Staff approval (unchanged)

- [ ] A doctor verifies their email but still cannot sign in
- [ ] The administrator sees the application and approves it
- [ ] The doctor can then sign in
- [ ] A rejected applicant cannot sign in

## Full patient journey

- [ ] Doctor publishes availability
- [ ] Patient books a visit, and the slot is no longer offered
- [ ] Appointment time is correct in Sri Lankan time
- [ ] Doctor completes the visit and writes a record and prescription
- [ ] Pharmacist dispenses it, and stock goes down
- [ ] Invoice is created, payment recorded and PDF downloaded
- [ ] Patient sees only their own records

## Hosted site

- [ ] Data is still there after a manual redeploy
- [ ] Restarting does not duplicate sample data
- [ ] Refreshing a page such as `/patient/book` works
- [ ] `/h2-console` and `/swagger-ui.html` are not available
- [ ] The assistant replies without `**` marks and names the right provider
- [ ] Feedback is saved, and the administrator can see it
- [ ] The site works on a phone
- [ ] A failing test on a branch blocks deployment
