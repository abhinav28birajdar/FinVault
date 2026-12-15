# FinVault delivery status

## Verified locally

- [x] Spring Boot build and startup, PostgreSQL persistence and Flyway migrations
- [x] React type check, build and browser transfer flow
- [x] Verification by SMTP capture, login, password reset, session access and logout
- [x] Account opening, virtual cash movement, balanced journals, concurrent spending and replay checks
- [x] Beneficiary creation, card toggle, fraud review, loan approval and repayment, fixed maturity calculation, reversal
- [x] CSV and PDF response checks, ledger reconciliation, notification persistence
- [x] Mailpit delivery, demo SQL, Swagger UI availability and Compose syntax

## Implemented with remaining verification

- [ ] Exercise monthly payment scheduling, failure paths and hold expiry over time
- [ ] Verify KYC, support, role management, budgets, search, administration and account restrictions across devices
- [ ] Run Compose with Redis, Nginx, Prometheus and Grafana and verify the remote CI pipeline

## Remaining scope from the master brief

- [ ] JWT rotation, device management, stronger backend role isolation, comprehensive validation and security tests
- [ ] Full onboarding, synthetic document storage, photo and account closure workflows
- [ ] Recurring deposits, early closure penalties, product-specific account limits, beneficiary delays and full card controls
- [ ] Configurable risk strategies, eligibility estimation, richer budgets, categorization and monthly reporting
- [ ] WebSocket delivery, notification retries, email preferences, loan reminders and periodic reconciliation reports
- [ ] Domain package split, repository abstractions, broader audit coverage and transient failure retries
- [ ] Testcontainers, frontend unit tests, expanded browser matrix, load testing and 85% critical coverage
- [ ] Grafana provisioning, application metrics, hardened deployment and dependency scanning

The current implementation uses Spring JDBC, server sessions, plain CSS and polling. It covers a subset of the requested stack. See [verification evidence](docs/testing.md).
