# Phase 2: PostgreSQL and sample data

## 1. PostgreSQL support

- Add the `org.postgresql:postgresql` runtime dependency. Keep H2 and MySQL.
- Add `application-postgres.properties`, activated by `SPRING_PROFILES_ACTIVE=postgres`.
- Read `DATABASE_URL`, `DATABASE_USER` and `DATABASE_PASSWORD`. The URL is in JDBC form: `jdbc:postgresql://HOST/DB?sslmode=require`. Fail at startup with a clear message if any is missing.
- Set the driver class explicitly, because the default properties name the H2 driver.
- Turn the H2 console off in this profile.
- Suit Neon's free plan, which suspends the database after 5 idle minutes: Hikari maximum pool 5, minimum idle 0, short idle timeout, 30-second connection timeout.
- Keep `ddl-auto=update` for the first release. Note in the README that Flyway is the next step before real patient data is stored.
- Any column added to an existing table must work on a populated H2 database. Use a nullable column or a database default.

Check that all `TEXT` columns, enum check constraints, `lockById`, case-insensitive searches and the dashboard queries work on PostgreSQL. Run the test suite against a real PostgreSQL container in CI, not only H2.

## 2. Time zone

The code calls `LocalDateTime.now()` and `LocalDate.now()` in about 50 places, and Render servers run in UTC. Without a fix, appointments and cancellation windows would be 5 hours 30 minutes out. Set the JVM time zone to `Asia/Colombo` in the container and add a test or startup check.

## 3. Sample data

Rewrite the contents of `DataSeeder`. It already creates linked records through helper methods; keep those.

### When it runs

- Only when `APP_SEED_ENABLED=true`.
- Only when there are no departments. The current check is "no users", which would skip seeding once the administrator exists.
- In one transaction, so a failure leaves nothing half-written. Restarting never creates duplicates.
- It never creates an administrator.

### Accounts

- Sample people use `@example.com` addresses, which are reserved and cannot reach anyone.
- Each gets a random, unusable password. No sample account can sign in and no shared password exists. Remove `app.seed.password`.
- To demonstrate a role, the owner registers a real account with a real email and approves it.
- Names are invented combinations. Phone numbers are clearly placeholders, and licence numbers start with `SAMPLE-`.

### Volume

| Data | Amount |
|---|---|
| Departments | 8 |
| Doctors | 12, all with weekly availability |
| Reception and pharmacy staff | 2 each |
| Patients | 40, varied ages, towns and blood groups |
| Appointments | About 120: past 60 days and next 14 days, all statuses |
| Medical records and prescriptions | One for most completed visits |
| Invoices | Paid, partly paid and pending |
| Medicines | 30, with batches, some low in stock and some near expiry |
| Lab tests and orders | 15 tests, 30 orders in all statuses |
| Wards and beds | 5 wards, 40 beds, about 60% occupied |
| Leave, notifications, audit entries | Enough to fill each page |

### Names

Mix Sinhala, Tamil, Muslim and Burgher names so that the data reflects Sri Lanka. Examples:

- Doctors: Dr. Nimal Jayawardena, Dr. Tharushi Wickramasinghe, Dr. Kavindu Rathnayake, Dr. Sivakumar Rajendran, Dr. Fathima Rizwan, Dr. Dilani Gunasekara, Dr. Arjun Selvanathan, Dr. Michelle de Kretser
- Patients: Sanduni Perera, Kasun Bandara, Ishara Dissanayake, Priyanka Nadarajah, Mohamed Irfan, Chamari Herath, Tharindu Senanayake, Kavitha Sivapalan, Nuwan Karunaratne, Zainab Farook, Dinesh Kumarasinghe, Rochelle Jansz
- Towns: Colombo, Kandy, Galle, Jaffna, Negombo, Kurunegala, Matara, Batticaloa, Anuradhapura, Badulla

### Consistency

- No doctor has overlapping appointments, or appointments outside availability or during approved leave.
- Invoice totals, tax, payments and status agree. Use `BillingService`.
- Stock equals batches in minus stock out.
- An occupied bed has exactly one active admission, and each patient has at most one.
- Diagnosis, prescription, department and patient age make medical sense together.
- Prices are in LKR and dates are relative to today.
- Generate data with a fixed random seed so that every run gives the same result.

## 4. Tests

- Seed an empty database, then assert the counts and every consistency rule.
- Start twice and confirm that the counts do not change.
- Create an administrator first and confirm that seeding still runs.
- Confirm that no seeded user is an administrator.
