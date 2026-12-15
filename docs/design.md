# Requirements, design and threat model

Customers need private access to simulated balances, payments and products. Reviewers need an explainable decision queue. Financial acceptance requires balanced postings, no overdraft and safe retries. The service runs in one JVM with one relational transaction boundary.

```mermaid
erDiagram
 MEMBER ||--o{ ACCOUNT : owns
 MEMBER ||--o{ ITEM : requests
 ACCOUNT ||--o{ MOVEMENT : sends
 ACCOUNT ||--o{ MOVEMENT : receives
 MOVEMENT ||--o{ POSTING : posts
 ACCOUNT ||--o{ POSTING : records
 ACCOUNT o|--o{ ITEM : funds
```

## Decisions

1. Use explicit JDBC queries for lock ordering and conditional writes. PostgreSQL stores money as NUMERIC(19,2). All financial decisions use BigDecimal. The browser only summarizes returned results.
2. Use a modular monolith with Ledger as the posting boundary. Portal coordinates ownership, role checks and product state. Jobs wraps each due item in a transaction. An ordered FOR UPDATE query serializes conflicting accounts under the database default isolation. The actor and key identify a payment. The command_key table guards fixed opening and repayments.
3. Separate movement status from posting data. Under-review movements reserve funds without postings. Approval writes two postings and releases the hold atomically. Rejection releases the hold. Reconciliation compares account.balance with the sum of posting.delta. No API updates existing postings.
4. Use a single clearing account for simulation. It limits throughput on concurrent deposits. A scaled design needs partitioning, pagination, distributed sessions and delivery retries.
5. Use session cookies for this same-origin application. Revision checks revoke old sessions after password or role changes. Authentication codes expire after 15 minutes. The custom header and strict same-site cookie are required because Spring's standard CSRF token filter is disabled. Never enable permissive credentialed CORS.

## Threats and residual risks

| Threat | Controls and remaining work |
| --- | --- |
| Mailbox takeover | BCrypt secrets and single-use codes. Mailpit grants access to every account. Keep ports private. |
| Unauthorized transfers | Account ownership checks, locks, positive two-decimal amounts and a daily ₹200,000 debit ceiling. Transfers of at least ₹50,000 and bursts of payments enter review. |
| Replay | Reuse the request UUID after a timeout. A fresh submission with a new key is a new order. |
| Privileged misuse | Separate staff roles and audit records. Add independent approvals for sensitive admin changes and tamper-resistant storage before wider use. |
| Uploads | The KYC simulator accepts fictional text only. There is no file upload surface. |
| Notification disclosure | The inbox is filtered by session owner. Isolate SMTP and management endpoints. |
| Brute force | Five failures trigger a timed lockout. Optional Redis throttling counts by direct peer address, which is shared behind Nginx. |

Loan disbursement credits clearing-backed virtual funds. The repayment schedule uses a monthly rate of 1%, HALF_EVEN rounding and a final residual adjustment. Fixed deposits accrue simple annual interest of 6%. A scheduled scan handles due payments, maturities and expired holds. These are simulation rules only.
