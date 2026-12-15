# FinVault

A Java 21 banking simulation with virtual INR, a PostgreSQL double-entry ledger and a React portal for customers and bank staff. All identities, cards and transfers are fictional. Keep this development system private and use synthetic data only.

![FinVault overview captured by the Chrome test](screenshots/overview.png)

## Run locally

The verified native path uses Java 21, Maven 3.9.9, Node 26, PostgreSQL and Mailpit. The same Maven and npm commands work in PowerShell, Linux and macOS shells.

1. Create a local PostgreSQL role named `finvault` with a new password and a database named `finvault` owned by that role. Start Mailpit with SMTP on localhost port 1025 and its web UI on 8025.
2. Set the environment in the terminal where Spring will run. Use the correct PostgreSQL port. The default test port is 55432.

PowerShell

```powershell
$env:DB_PASSWORD = Read-Host "Local DB password" -MaskInput
$env:DB_URL = "jdbc:postgresql://localhost:5432/finvault"
$env:ADMIN_EMAIL = "admin@finvault.test"
```

Bash

```bash
read -rs -p "Local DB password " DB_PASSWORD
export DB_PASSWORD
export DB_URL=jdbc:postgresql://localhost:5432/finvault
export ADMIN_EMAIL=admin@finvault.test
```

3. From the repository root, build and start the backend. Flyway applies V1 and V2. Use a dedicated empty development database. Tests create their own records and should run against an isolated database.

```sh
mvn -f backend/pom.xml package -DskipTests
java -jar backend/target/bank-1.0.jar
```

4. In a second terminal run the following commands.

```sh
cd frontend
npm ci
npm run dev
```

Open [FinVault](http://localhost:5173), register a fictional email, then enter the verification code from [Mailpit](http://localhost:8025) with the same email and your chosen password. Open two accounts, deposit virtual funds, then transfer using the second FV account ID. Find statements under Accounts. A transfer of ₹50,000 or more enters review.

## Demo accounts

After startup, optionally run `psql -U finvault -d finvault -h localhost -p 5432 -v ON_ERROR_STOP=1 -f scripts/demo.sql` against the disposable local database. Change the port as needed. The script skips existing demo emails. It creates 20 customers, 40 accounts, 200 balanced movements, 10 holds and sample products.

Use **Forgot password** with one of these emails. Copy the single-use code from Mailpit, choose a password and log in. No shared password is shipped.

| Email | Access |
| --- | --- |
| demo1@finvault.test | Customer |
| employee@finvault.test | KYC, loans and tickets |
| analyst@finvault.test | Fraud holds |
| admin@finvault.test | Super administrator and role management |

An existing account with the configured ADMIN_EMAIL receives its role at registration, so configure the value before registering. Only run the seed on isolated development databases.

## Docker Compose

Copy `.env.example` to `.env` and generate distinct random values for DB_PASSWORD and GRAFANA_PASSWORD. Stop conflicting native processes before switching to Compose.

```sh
docker compose up --build -d
docker compose ps
docker compose logs bank
```

Open [Nginx](http://localhost:3000), [Mailpit](http://localhost:8025), [Swagger](http://localhost:8080/swagger-ui/index.html), [Prometheus](http://localhost:9090) or [Grafana](http://localhost:3001). Add http://prometheus:9090 as a Grafana data source. Compose enables Redis throttling. Manual setup can enable it via BANK_THROTTLE=true and REDIS_HOST. SMTP host uses MAIL_HOST. Database data persists in a named volume. Compose configuration was checked locally. The Docker engine was unavailable for a full deployment test.

## Architecture

```mermaid
flowchart LR
  Browser[React 19 / TypeScript] --> Proxy[Vite or Nginx]
  Proxy --> API[Spring MVC / Security]
  API --> Access[Access and sessions]
  API --> Portal[Portal commands and queries]
  Portal --> Ledger
  Jobs --> Ledger
  Ledger --> PG[(PostgreSQL)]
  Portal --> PG
  Access --> PG
  Access --> Mailpit
  API --> Redis[Optional Redis throttle]
  Prometheus --> Actuator
```

Spring Boot 3.5.7 manages Spring JDBC, Flyway, Mail, Security and Actuator. PDFBox 3.0.5 generates statements. Springdoc 2.8.13 provides API discovery. The frontend uses React 19.2.3, TypeScript 5.9.3 and Vite 7.3.2. See the Maven POM and npm lockfile for exact dependencies.

**Posting model.** A deposit debits clearing and credits a customer. A withdrawal does the opposite. An internal transfer posts equal and opposite customer deltas. A reservation reduces available funds until settlement. An administrator reversal records a compensating movement. See [design and threat model](docs/design.md) for locking, storage and trust boundaries.

## Verification and scope

```sh
mvn -f backend/pom.xml test
cd frontend
npm ci
npm run build
```

See [test instructions and measured results](docs/testing.md), [API examples](docs/api.md), [delivery checklist and limitations](TASKS.md) and [50 interview questions](docs/interview-guide.md). This project is a local simulation under development. It has no payment network integration or certification. No distribution license has been selected.
