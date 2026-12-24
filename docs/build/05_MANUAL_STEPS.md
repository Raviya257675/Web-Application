# Oya karanna one steps

Accounts hadana eka saha keys ganna eka oyatama karanna one. Keys chat ekakata, code ekata, GitHub ekata danna epa. Render eke **Environment** page ekata witharak danna.

## A. Patan ganna kalin

1. C: drive eke adu gane **5 GB** free karanna.
2. `D:\MeridianAI` folder eka File Explorer eken delete karanna. Eka dan one na.

## B. Code eka hadana kota

Email, database, hosting account mukuth thama one na. Local run weddi email code eka backend terminal eke pennanawa.

## C. Neon (database)

1. [neon.com](https://neon.com) eken GitHub account eken sign up wenna. Card ekak one na.
2. Project ekak hadanna. Region: **Singapore** (thiyenawa nam).
3. **Connect** eken host, database, user, password ganna.
4. `DATABASE_URL` eka me widiyata hadaganna: `jdbc:postgresql://HOST/DATABASE?sslmode=require`

Neon eken dena `postgresql://user:password@...` link eka kelinma danna epa, Java ekata eka wada karanne na.

## D. Brevo (email)

1. [brevo.com](https://www.brevo.com) eke account ekak hadanna.
2. **Senders** walata mail yawana address eka add karala verify karanna.
3. **SMTP & API** eken **API key** ekak hadanna.
4. Meka balanna: free plan eke dawasakata mails keeyak puluwanda, domain ekak nathuwa Gmail address ekakin yawanna denawada. Me deka Brevo site eken confirm karaganna bari una.
5. Oyagema wena email ekakata test mail ekak yawanna. Spam folder ekath balanna.

## E. JWT secret eka

Mukuth karanna one na. Render eka `MERIDIAN_JWT_SECRET` eka auto hadanawa (`render.yaml`).

## F. GitHub

1. Pull request eke tests okkoma green nam merge karanna.
2. **Settings > Branches** eken `main` ekata "Require status checks to pass" danna.

## G. Render (hosting)

1. [render.com](https://render.com) eken GitHub account eken sign up wenna.
2. **New > Blueprint** eken `Web-Application` repo eka thoranna.
3. Render ahana values danna: `DATABASE_URL`, `DATABASE_USER`, `DATABASE_PASSWORD` (Neon), `BREVO_API_KEY`, `APP_MAIL_FROM` (Brevo), `OPENAI_API_KEY` (**Groq key eka**). Anith ewa `render.yaml` eken auto enawa. `APP_CORS_ORIGINS` ekata danata `https://meridian-hms.onrender.com` danna.
4. Palaweni start ekata witharak:
   - `APP_ADMIN_EMAIL`: oyage email eka
   - `APP_ADMIN_PASSWORD`: akuru 12kata wadi aluth password ekak
   - `APP_SEED_ENABLED`: `true`
5. Site eke address eka `https://meridian-hms.onrender.com` nemei nam, `APP_CORS_ORIGINS` eka aththa address ekata maru karanna (anthimata `/` nathuwa).
6. Admin widiyata login wela balanna.
7. **`APP_ADMIN_EMAIL` saha `APP_ADMIN_PASSWORD` makala, `APP_SEED_ENABLED` eka `false` karanna.**

## H. Test karanna

1. Wena email ekakin patient kenek widiyata register wenna.
2. Thawa email ekakin doctor kenek widiyata register wenna.
3. Admin widiyata doctor wa approve karanna.
4. `04_ACCEPTANCE_TESTS.md` list eka tick karanna.

## Danaganna

- Minithu 15k kawuruth awe nathnam site eka sleep wenawa. Aye open wenna minithuwak witara yanawa. Presentation ekata kalin site eka open karala thiyanna.
- Sample doctors la, patients la aththa minissu nemei. Ayata login wenna ba.
- Aththa patients lage details me free site ekata danna epa.
