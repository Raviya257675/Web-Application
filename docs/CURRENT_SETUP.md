# Current setup and GitHub source checkout

## Existing PC

In the project folder, run `powershell -NoProfile -ExecutionPolicy Bypass -File .\START-LOCAL-AI.ps1`.
Keep that terminal open. In a second terminal, run `cd frontend` then `npm run dev`.
Open http://localhost:5173/login. Do not launch duplicate backend/frontend processes.
Vite deliberately fails if port 5173 is occupied rather than moving to a disallowed origin.
H2 starts with the backend; no separate database service is needed.

## Fresh GitHub checkout

Use Java 21 and Node.js 20 or newer. Install the dependencies and build from the project directory:

```powershell
cd frontend
npm ci
npm run build
cd ..\backend
.\mvnw.cmd verify
cd ..
Copy-Item .\backend\target\hospital-management-system.jar .\hospital-management-system-local-ai.jar
java -jar .\hospital-management-system-local-ai.jar
```

Open http://localhost:8080. Running from the project folder preserves the same `data/meridian` database location.
For development, also run `npm run dev` in `frontend` and open http://localhost:5173.
Help & feedback is a normal page of the application at `/support`. The Node gateway in `gateway` is optional: it only
serves the pages and forwards `/api` on http://localhost:5000.

The portable `.tools` runtime/model folder on the original PC is deliberately not committed. On another PC,
install Ollama separately, run `ollama pull qwen3:1.7b`, and keep Ollama serving on http://127.0.0.1:11434.
The backend defaults to this local model. It runs without paid API credits. The original PC's `START-LOCAL-AI.ps1`
expects its adjacent portable `.tools` folder; use the Java command above on a normal source checkout.
Model installation requires internet and adequate storage/RAM. Local AI replies are fallible, especially for Sinhala/Singlish.

## Accounts and data

See [ACCOUNT_SETUP.md](../ACCOUNT_SETUP.md). Every new account confirms its email address, staff also need approval, and the
single administrator is created with `SETUP-ADMIN.ps1`. Existing accounts and data remain intact.
For a disposable demonstration, set `APP_SEED_ENABLED=true` with an empty database.
Never delete the real `data` folder to make a test pass.

The default JWT signing secret is for local use only. The hosted `postgres` profile refuses to start with it, and closes the
H2 console and Swagger. See [build/03_HOSTING_CICD_SPEC.md](build/03_HOSTING_CICD_SPEC.md) and `.env.example`.

## Verify before committing

Run `powershell -NoProfile -ExecutionPolicy Bypass -File .\VERIFY-PRECOMMIT.ps1`.
It does not create a Git commit or push. For a real AI check, start the backend/Ollama then run `CHECK-LOCAL-AI.ps1`.
Read [PRECOMMIT_REVIEW.md](PRECOMMIT_REVIEW.md) for coverage and limitations.

Never commit private patient data, API keys or model downloads.
