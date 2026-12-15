# FinVault interview guide

FinVault is a Java banking simulator. The React portal submits commands to Spring MVC. Ledger keeps postings, holds and balances consistent inside PostgreSQL transactions.

## Resume examples

- Implemented double-entry virtual transfers using Java 21, Spring transactions and ordered PostgreSQL row locks.
- Tested concurrent spending, duplicate requests, account ownership and hold release against PostgreSQL.

## Java skills

The implementation uses records for typed command inputs, BigDecimal for monetary values and Java time types for installment dates. Constructor injection makes the dependencies of each service explicit. The race test uses a CyclicBarrier and two executor tasks to exercise concurrent database writers. The maturity job combines Spring scheduling with TransactionTemplate to separate the commits of individual products.

## Questions

1. **Why Java 21?**  
   Records express command and amortization values. BigDecimal gives explicit decimal rounding and JDBC binds it to NUMERIC.

2. **Why Spring Boot?**  
   It assembles MVC, transaction management, Flyway, mail and Actuator around one application entry point.

3. **Why a modular monolith?**  
   A single database transaction covers account projections, postings and notices. There is no remote service in the posting path.

4. **How does dependency injection work?**  
   Spring constructs Ledger with JdbcTemplate and injects the ledger into Portal and Jobs.

5. **How is Spring Security used?**  
   Bank requires an email session attribute on private API routes. Access reloads verified membership and the session revision.

6. **How does JWT authentication work here?**  
   There is no JWT. A servlet session cookie identifies server state. A JWT migration would require signature, audience and expiry checks plus refresh revocation.

7. **How are transfers processed?**  
   Portal selects both endpoints. Ledger locks them, checks funds and risk, then settles immediately or reserves the amount.

8. **What is double entry?**  
   A negative source delta and equal positive destination delta share one movement UUID. The journal sum is zero.

9. **Why BigDecimal?**  
   Decimal values such as 0.01 must survive addition and comparison exactly. Ledger rejects excess scale.

10. **How is atomicity maintained?**  
   Runtime exceptions leave the Spring transactional boundary and roll back the SQL changes together.

11. **How is a race prevented?**  
   SELECT FOR UPDATE makes the second withdrawal read the balance after the first writer commits.

12. **How are deadlocks handled?**  
   The account lock query sorts IDs. PostgreSQL can abort a remaining deadlock. There is no automatic retry loop.

13. **What is idempotency?**  
   An actor and request key identify one movement. A retry with matching fields reads the stored result.

14. **What prevents duplicate transactions?**  
   The movement uniqueness constraint also guards simultaneous requests that lock different accounts.

15. **What does Redis store?**  
   When enabled, Throttle increments short-lived per-address authentication counters.

16. **What drives fraud detection?**  
   Large amounts and recent outgoing velocity trigger a reason string and manual hold.

17. **How do notifications work?**  
   Ledger inserts notices in the posting transaction. React reloads the inbox every fifteen seconds.

18. **How is the database normalized?**  
   Member, account, movement and posting have separate keys. The shared item table trades product-specific constraints for fewer tables.

19. **How are APIs secured?**  
   Session checks precede role and owner checks. The API also requires a custom request header.

20. **How would you scale to 100,000 users?**  
   Measure lock waits first. Split the clearing account, paginate history and move session state to a shared store before adding replicas.

21. **How would you extract services?**  
   Start with notification delivery through a transactional outbox. Keep both sides of each posting in one consistency boundary.

22. **Why JDBC?**  
   The lock order and conditional state changes remain visible in SQL.

23. **What is a projection?**  
   Account.balance is a stored total for fast reads. The reconciliation view independently sums postings.

24. **How is available balance calculated?**  
   Subtract held from balance. Ledger repeats this on a locked row.

25. **Can the clearing account be negative?**  
   Yes. Its null owner exempts it from the customer balance constraint.

26. **How is interest rounded?**  
   Amortization and fixed maturity round to two places with HALF_EVEN.

27. **What happens at zero APR?**  
   The schedule divides principal by term and adjusts the last installment.

28. **Why adjust the final installment?**  
   Rounded regular payments can leave a residual. The last principal component clears it.

29. **How is a loan approved?**  
   A reviewer locks a pending item. Approval credits the customer through Ledger and sets the next due date.

30. **How does early payoff work?**  
   It posts the remaining principal and one monthly interest charge and closes the item.

31. **How is a fixed deposit funded?**  
   A posting moves the principal to clearing when the product opens.

32. **What happens at maturity?**  
   Jobs returns the principal and posts simple interest using distinct keys.

33. **How are jobs coordinated?**  
   The job transaction locks the due item with SKIP LOCKED and checks its active state.

34. **Why include a due date in a payment key?**  
   It distinguishes successive installments while identifying retries of the same occurrence.

35. **What expires a hold?**  
   Jobs rejects outstanding holds older than 24 hours on its minute scan.

36. **What stops double review?**  
   Settlement locks the movement and requires UNDER_REVIEW before releasing its reservation.

37. **How does a reversal work?**  
   An admin creates a new movement in the opposite direction and marks the original REVERSED.

38. **What is a transaction proxy?**  
   Spring wraps calls into annotated beans. Settlement invoked within move already runs in the outer transaction.

39. **Why TransactionTemplate?**  
   Jobs controls each due item in a separate transaction from the scheduler loop.

40. **What protects password storage?**  
   BCrypt hashes both passwords and verification codes.

41. **How do reset codes expire?**  
   The database checks expiry and the code update clears the stored hash.

42. **How are sessions revoked?**  
   Role and password changes increment revision. A stale session fails the next membership lookup.

43. **What limits SQL injection?**  
   JdbcTemplate binds request values as parameters in fixed queries.

44. **What is the role of Flyway?**  
   Versioned SQL creates the schema before application services use it.

45. **How is CSV produced?**  
   Statements selects controlled posting fields and writes UTF-8 rows for one owned account.

46. **How are PDFs generated?**  
   PDFBox renders up to 48 transaction lines per page.

47. **Why use a barrier in the race test?**  
   Both tasks wait at the same point before submitting their competing debits.

48. **How is authorization tested?**  
   LedgerTest attempts a debit as another actor. The API smoke script tries customer approval of a hold.

49. **How is the frontend checked?**  
   The TypeScript build checks source and Playwright drives Chrome through a transfer and logout.

50. **What is the main production limitation?**  
   The local mailbox exposes all codes to anyone with mailbox access. The simulation must stay isolated.