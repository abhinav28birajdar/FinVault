# HTTP API

Use [OpenAPI JSON](http://localhost:8080/v3/api-docs) or [Swagger UI](http://localhost:8080/swagger-ui/index.html). The portal sends the session cookie and the header `X-FinVault: 1` on all requests. Include Content-Type application/json when posting. Use the same origin through Vite or Nginx.

- POST /api/auth/{action} accepts register, verify, resend, forgot, reset, login and logout. Register with name, email and password. Verify and reset with email, password and code. The password requires a letter and digit and at least ten characters within 72 UTF-8 bytes.
- GET /api/home returns the member, accounts, history, products and notices. Staff receive additional collections according to role.
- POST /api/{action} accepts case-sensitive commands. Generate a UUID key once per money operation and reuse it only when retrying the same payload.
- GET /api/schedule?amount=10000&months=12 returns monthly payment, interest and remaining principal at 12% annual interest.
- GET /api/statement/pdf?account=FVDEMO1A and the csv equivalent return statement bytes for an owned account.

Example JSON body for POST /api/Transfer

```json
{"account":"FVDEMO1A","target":"FVDEMO1B","amount":"100.00","label":"Travel","key":"450ca267-5707-439b-a6f0-e3d624ee2f97"}
```

| Command | Inputs |
| --- | --- |
| Open | label, target of Savings, Current or Student |
| Deposit, Withdraw, Bill, External | account, amount, key and optional label |
| Scheduled | account, target, amount, due in ISO date format, months, label |
| Beneficiary | label and target |
| Loan, Fixed | account, amount, months, label, note and key |
| Accept, Deny | application or ticket id and note |
| Repay, Payoff | loan id and key |
| Card | account, label and amount for spending limit |
| Toggle, Remove | item id |
| Approve, Reject, Reverse | movement id and optional note |
| Role | target email and role label |

Invalid state transitions and denied domain actions return 400. Missing sessions return 401. Authentication throttling can return 429 or 503. The smoke script exercises the API against a real server.
