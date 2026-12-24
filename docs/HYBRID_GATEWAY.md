# Optional Express gateway (local use)

```
Browser -> http://localhost:5000 (Node.js + Express) -> http://127.0.0.1:8080 (Spring Boot)
```

The gateway serves the built React pages, forwards `/api/*` to Spring Boot unchanged, limits request rates and reports `GET /health`. It stores nothing. The hosted site does not use it, because Spring Boot serves the pages itself.

## Run

Start the backend first, then:

```powershell
cd gateway
npm.cmd ci
npm.cmd start
```

Settings are listed in `gateway/.env.example`. Test with `npm test`.

## Feedback from older versions

Feedback used to be saved in `gateway/data/feedback.json`. It is now stored in the hospital database and managed at `/support`. An old file is left untouched but is no longer read. To keep its requests, enter them again on the `/support` page.
