# Local verification report

The Java 21 build used Maven 3.9.9, Spring Boot 3.5.7 and a local PostgreSQL process on Windows. Flyway applied V1 and V2. Use a dedicated database for tests. Do not run the scripts against a shared instance.

| Check | Observed result |
| --- | --- |
| Maven package | Passed with 7 tests, no skips or failures |
| LedgerTest | Race, replay and payload conflict, foreign owner denial, hold and release passed |
| ProductTest | EMI including zero interest, maturity replay and monetary validation passed |
| JaCoCo 0.8.13 | 148 of 495 Java lines covered (29.9%). Ledger 75/75, Amortization 19/19, Access 5/75. Separate HTTP and browser processes excluded. |
| TypeScript and Vite | Production build succeeded |
| API smoke | Passed with local SMTP capture, registration, verification, login, deposit, withdrawal, reversal, duplicate reversal rejection, transfer, hold authorization, approval, loan, repayments, card toggles, fixed opening, statements, notices, reconciliation and logout |
| Chrome | Playwright passed registration through transfer and logout. Overview had no horizontal page overflow at 390px. |
| Seed | 200 completed and 10 held demo movements. Reconciliation guard passed. |
| Mailpit | Password reset request returned 200 and one message arrived |
| Compose | Configuration validation passed. Engine unavailable for runtime testing. |

The race starts two ₹800 requests against ₹1,000. The test requires one success, one insufficient-funds exception, ₹200 remaining and no unbalanced posting pair.

## Repeat the HTTP and browser checks

Start Spring on 8080 with ADMIN_EMAIL set to admin@finvault.test and a clean disposable database. Leave SMTP port 1025 **free** for the capture server. Run Vite on localhost port 5173. Install Chrome or set BROWSER_CHANNEL for Playwright.

```sh
python -m pip install requests playwright
python tests/smoke.py
python tests/browser.py
```

The smoke script creates a temporary admin. On repeated runs only in this isolated test environment, REUSE_TEST_ADMIN=1 resets that test admin's password. Restart Mailpit after both scripts exit. See backend/target/site/jacoco/index.html after Maven test.

## Troubleshooting

- If registration reports a mail error, check MAIL_HOST, port 1025 and then use Resend code.
- If Flyway cannot connect, confirm DB_URL includes the correct port, database and owner. A changed environment password does not change an existing PostgreSQL volume.
- If Compose cannot connect to the engine, check Docker Desktop and use the native setup in the README.
- For HTTP 401, sign in again. Role changes and password resets invalidate prior revision numbers.
- For HTTP 503 on authentication with throttling enabled, check Redis connectivity.

No load test, formal security assessment, deployed monitoring test or successful remote CI run was verified.
