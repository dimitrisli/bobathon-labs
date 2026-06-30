# AuroraBank Core — Java Modernization Assessment

## Overview

This document is a structured assessment of the `com.aurorabank.core` Spring Boot 1.5 / Java 8
application against three axes: upgrade compatibility, money-safety, and security.
Each section lists concrete findings tied to specific source files and proposes remediation.

---

## Section 1 — Upgrade Blockers

**Goal:** Identify every dependency or API usage that prevents migration to Java 21 + Spring Boot 3.x.

### Finding 1.1 — `javax.*` persistence namespace

- **Blocker:** Spring Boot 3.x (Jakarta EE 9+) renamed the entire `javax.*` namespace to `jakarta.*`.
  Every domain class and the application entry point use `javax.persistence.*`.
- **Affected files:**
  - [`Account.java`](src/main/java/com/aurorabank/core/domain/Account.java) — 7 `javax.persistence` imports
  - [`Transfer.java`](src/main/java/com/aurorabank/core/domain/Transfer.java) — 7 `javax.persistence` imports
  - [`LedgerEntry.java`](src/main/java/com/aurorabank/core/domain/LedgerEntry.java) — 7 `javax.persistence` imports
  - [`Customer.java`](src/main/java/com/aurorabank/core/domain/Customer.java) — entity annotations
  - [`AccountService.java`](src/main/java/com/aurorabank/core/service/AccountService.java) — `javax.sql.DataSource`
- **Remediation:** Bulk-replace `javax.persistence` → `jakarta.persistence` and `javax.sql` → `jakarta` equivalents across all domain/service files.
- **Status:** `[ ] pending`

### Finding 1.2 — Spring Boot parent version 1.5.22

- **Blocker:** The POM declares `spring-boot-starter-parent 1.5.22.RELEASE`. Spring Boot 3.x requires a jump through 2.7.x first, then 3.x. The managed dependency versions for Hibernate, Tomcat, and Spring Data are all incompatible with Boot 3.
- **Affected file:** [`pom.xml:19`](pom.xml)
- **Remediation:** Step upgrade: 1.5 → 2.7.x (validate), then 2.7.x → 3.x. Update `spring-boot-starter-parent` version accordingly.
- **Status:** `[ ] pending`

### Finding 1.3 — Spring Data `findOne()` removed in Spring Boot 2.x

- **Blocker:** `CrudRepository.findOne(id)` was removed in Spring Data 2.0 (Boot 2.x). It was replaced by `findById(id)` which returns `Optional<T>`.
- **Affected files:**
  - [`TransferService.java:34-35`](src/main/java/com/aurorabank/core/service/TransferService.java) — two `findOne()` calls
  - [`AccountService.java:37,55,64`](src/main/java/com/aurorabank/core/service/AccountService.java) — three `findOne()` calls
- **Remediation:** Replace all `findOne(id)` with `findById(id).orElse(null)` (or throw explicitly).
- **Status:** `[ ] pending`

### Finding 1.4 — Oracle JDBC driver `ojdbc8 19.3.0.0`

- **Blocker:** ojdbc8 19.3 predates Java 21 certification. Oracle 21c driver (`ojdbc11`) is the minimum for Java 21.
- **Affected file:** [`pom.xml:39-44`](pom.xml)
- **Remediation:** Upgrade to `ojdbc11` (version 21.x or later) and confirm Oracle DB version supports the driver.
- **Status:** `[ ] pending`

### Finding 1.5 — Hibernate dialect `Oracle12cDialect`

- **Blocker:** `Oracle12cDialect` is removed in Hibernate 6 (bundled with Spring Boot 3.x). The replacement is `OracleDialect`.
- **Affected file:** [`application.properties:11`](src/main/resources/application.properties)
- **Remediation:** Replace `org.hibernate.dialect.Oracle12cDialect` with `org.hibernate.dialect.OracleDialect`.
- **Status:** `[ ] pending`

### Finding 1.6 — Java source/target level `1.8`

- **Blocker:** The POM compiles to `java.version=1.8`. Must be updated to `21` when targeting Java 21.
- **Affected file:** [`pom.xml:25`](pom.xml)
- **Remediation:** Set `<java.version>21</java.version>`. Validate that no reflection or internal JDK APIs are used that are blocked by Java 21 module encapsulation.
- **Status:** `[ ] pending`

---

## Section 2 — Money-Safety Risks

**Goal:** Identify all correctness and concurrency defects in the financial logic.

### Finding 2.1 — Missing `@Transactional` on transfer (CRITICAL)

- **Risk:** `TransferService.transfer()` performs 4 sequential DB writes with no transaction boundary. A failure after the debit save but before the credit save permanently destroys funds.
- **Affected file:** [`TransferService.java:29`](src/main/java/com/aurorabank/core/service/TransferService.java)
- **Scenario:** Server crashes after `accountRepository.save(from)` (line 50). `from` is debited; `to` never credited. The `Transfer` record is never written. Money is gone with no audit trail.
- **Remediation:** Annotate `transfer()` with `@Transactional`. All 4 writes (debit account, credit account, DEBIT ledger entry, CREDIT ledger entry) must commit or roll back atomically.
- **Status:** `[ ] pending`

### Finding 2.2 — Balance race condition / overdraft (CRITICAL)

- **Risk:** The balance check in `TransferService.transfer()` is a read-check-write with no row-level lock. Two concurrent requests for the same source account can both pass the `balance >= amount` check before either write commits, allowing overdraft.
- **Affected file:** [`TransferService.java:44-50`](src/main/java/com/aurorabank/core/service/TransferService.java)
- **Scenario:** Thread A and Thread B both call `transfer(accountId=1, amount=500)`. Account 1 has balance 600. Both read 600, both pass the check. Thread A writes 100, Thread B writes 100. Final balance: 100 instead of expected -400 overdraft rejection.
- **Remediation:** Use a pessimistic write lock (`@Lock(LockModeType.PESSIMISTIC_WRITE)` on the repository query) or optimistic locking (`@Version` field on `Account`). The `@Transactional` from Finding 2.1 is a prerequisite.
- **Status:** `[ ] pending`

### Finding 2.3 — `double` used for all monetary amounts (HIGH)

- **Risk:** `Account.balance`, `Transfer.amount`, and `LedgerEntry.amount` are all `double`. IEEE-754 floating-point cannot represent most decimal fractions exactly. Rounding errors accumulate silently across many interest postings or fee charges. Ledger will not balance.
- **Affected files:**
  - [`Account.java:39`](src/main/java/com/aurorabank/core/domain/Account.java)
  - [`Transfer.java:35`](src/main/java/com/aurorabank/core/domain/Transfer.java)
  - [`LedgerEntry.java:33`](src/main/java/com/aurorabank/core/domain/LedgerEntry.java)
- **Remediation:** Replace `double` with `BigDecimal` for all monetary fields. Update DB column types to `DECIMAL(19,4)`. Update all arithmetic in `TransferService`, `AccountService.chargeFee()`, and `InterestService.postMonthlyInterest()` accordingly.
- **Status:** `[ ] pending`

### Finding 2.4 — `InterestService.postMonthlyInterest()` not transactional and not atomic per account (HIGH)

- **Risk:** Interest is posted to each account in a loop with individual saves. No transaction wraps the loop or even a single account's balance update + ledger write pair. A failure mid-loop leaves some accounts credited without ledger entries and some accounts not credited at all, with no way to know which ones failed.
- **Affected file:** [`InterestService.java:29`](src/main/java/com/aurorabank/core/service/InterestService.java)
- **Remediation:** Wrap each account's balance update + ledger save in a `@Transactional` inner call (or use a helper method annotated `@Transactional(propagation = REQUIRES_NEW)`).
- **Status:** `[ ] pending`

### Finding 2.5 — `chargeFee()` has no balance check and no transaction (MEDIUM)

- **Risk:** `AccountService.chargeFee()` subtracts the fee from the balance with no check that the result is non-negative, and no `@Transactional`. An account can be driven to a negative balance silently.
- **Affected file:** [`AccountService.java:63-68`](src/main/java/com/aurorabank/core/service/AccountService.java)
- **Remediation:** Add a balance floor check (or a configurable overdraft policy). Wrap in `@Transactional`. Write a `LedgerEntry` of type `DEBIT` for auditability.
- **Status:** `[ ] pending`

### Finding 2.6 — Non-thread-safe `SimpleDateFormat` used for account number generation (MEDIUM)

- **Risk:** `ACCT_NO_FORMAT` is a `static final SimpleDateFormat`. `SimpleDateFormat` is not thread-safe. Under concurrent account-open requests, `format()` can produce corrupted strings, leading to duplicate or malformed account numbers.
- **Affected file:** [`AccountService.java:34`](src/main/java/com/aurorabank/core/service/AccountService.java)
- **Remediation:** Replace with `java.time.format.DateTimeFormatter` (immutable, thread-safe) or generate account numbers via a DB sequence instead.
- **Status:** `[ ] pending`

---

## Section 3 — Security Issues

**Goal:** Identify exploitable vulnerabilities in the data-access and API layers.

### Finding 3.1 — SQL injection in `searchByCustomerName()` (CRITICAL)

- **Risk:** The `nameFragment` parameter is concatenated directly into a SQL string. An attacker calling `GET /api/accounts/search?name=' OR '1'='1` dumps every account. More complex payloads can read from other tables or, on certain Oracle configs, execute OS commands.
- **Affected files:**
  - [`AccountService.java:75-78`](src/main/java/com/aurorabank/core/service/AccountService.java) — raw string concatenation
  - [`AccountController.java:44-46`](src/main/java/com/aurorabank/core/web/AccountController.java) — unauthenticated public endpoint
- **Remediation:** Replace the raw `JdbcTemplate.queryForList(sql)` call with a parameterised query: `jdbc.queryForList(sql, "%" + nameFragment + "%")` using a `?` placeholder. Better still, implement this as a `@Query` in `AccountRepository` using Spring Data JPA's named parameter support.
- **Status:** `[ ] pending`

### Finding 3.2 — No authentication or authorisation on any endpoint (HIGH)

- **Risk:** All REST endpoints (`/api/accounts`, `/api/transfers`, `/api/customers`) are unauthenticated. Any network-reachable client can transfer funds, open accounts, or enumerate all customers. There is no Spring Security dependency in the POM.
- **Affected files:** All controllers in `src/main/java/com/aurorabank/core/web/`
- **Remediation:** Add `spring-boot-starter-security` and enforce at minimum HTTP Basic or Bearer token authentication. Apply method-level `@PreAuthorize` or URL-pattern security rules. This is a prerequisite before any production deployment.
- **Status:** `[ ] pending`

### Finding 3.3 — Hardcoded DB credentials in source-controlled properties file (HIGH)

- **Risk:** [`application.properties:7-8`](src/main/resources/application.properties) contains the Oracle username `AURORA` and password `aurora` in plaintext. If this file is in version control (it is — no `.gitignore` exclusion for it), credentials are exposed to every repository reader.
- **Affected file:** [`application.properties`](src/main/resources/application.properties)
- **Remediation:** Externalise credentials via environment variables (`SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD`) or a secrets manager. Remove the plaintext values from the committed file.
- **Status:** `[ ] pending`

### Finding 3.4 — `chargeFee` endpoint accepts arbitrary fee amounts with no access control (MEDIUM)

- **Risk:** `POST /api/accounts/{id}/fee?amount=99999` can drain any account with no authentication, no amount limit, and no authorisation check on account ownership.
- **Affected file:** [`AccountController.java:49-52`](src/main/java/com/aurorabank/core/web/AccountController.java)
- **Remediation:** Addressed by Finding 3.2 (auth). Additionally, add server-side validation of `amount` (must be positive, within a configured max), and enforce that only an authorised role (e.g. `ROLE_FEE_ADMIN`) can call this endpoint.
- **Status:** `[ ] pending`

### Finding 3.5 — No input validation on `accountType`, `currency`, or `status` fields (LOW)

- **Risk:** `POST /api/accounts?type=INVALID&currency=!!!` is accepted without validation. The `accountType` and `status` fields on `Account` are free-text strings with no enum or constraint, so garbage data enters the DB and can cause silent logic failures (e.g. the `SAVINGS`/`CHECKING` branch in `InterestService`).
- **Affected files:**
  - [`AccountController.java:36-40`](src/main/java/com/aurorabank/core/web/AccountController.java)
  - [`Account.java:30-43`](src/main/java/com/aurorabank/core/domain/Account.java)
- **Remediation:** Add `@Valid` + Bean Validation annotations (`@Pattern`, `@NotNull`) on request parameters, or convert `accountType` and `status` to Java `enum` types.
- **Status:** `[ ] pending`

---

## Sub-Tasks (Remediation Plan)

Each sub-task below maps to one or more findings above and is designed to be implemented independently.

---

### Sub-Task A — Fix SQL injection in `searchByCustomerName`

- **Intent:** Eliminate the critical SQL injection vulnerability before any other work.
- **Findings addressed:** 3.1
- **Expected Outcomes:** `nameFragment` is passed as a bind parameter; no string concatenation in SQL.
- **Todo List:**
  1. Replace the raw string-concat SQL in [`AccountService.searchByCustomerName()`](src/main/java/com/aurorabank/core/service/AccountService.java:72) with a parameterised `JdbcTemplate` call using `?` placeholders.
  2. Verify the `%` wildcards are applied to the bind value, not injected into the SQL string.
- **Relevant Context:** [`AccountService.java:72-83`](src/main/java/com/aurorabank/core/service/AccountService.java), [`AccountController.java:44`](src/main/java/com/aurorabank/core/web/AccountController.java)
- **Status:** `[ ] pending`

---

### Sub-Task B — Add `@Transactional` and pessimistic lock to `TransferService`

- **Intent:** Prevent money loss from partial failures and concurrent overdrafts.
- **Findings addressed:** 2.1, 2.2
- **Expected Outcomes:** All 4 DB writes in `transfer()` are atomic; concurrent transfers on the same account are serialised via a write lock.
- **Todo List:**
  1. Add `@Transactional` to [`TransferService.transfer()`](src/main/java/com/aurorabank/core/service/TransferService.java:29).
  2. Add a `findByIdForUpdate(Long id)` query to `AccountRepository` annotated with `@Lock(LockModeType.PESSIMISTIC_WRITE)`.
  3. Use that locked query in `TransferService` instead of `findOne()` (which will also become `findById()` per Sub-Task E).
- **Relevant Context:** [`TransferService.java`](src/main/java/com/aurorabank/core/service/TransferService.java), [`AccountRepository.java`](src/main/java/com/aurorabank/core/repo/AccountRepository.java)
- **Status:** `[ ] pending`

---

### Sub-Task C — Replace `double` with `BigDecimal` for all monetary fields

- **Intent:** Eliminate floating-point precision errors in balances, transfers, and interest.
- **Findings addressed:** 2.3
- **Expected Outcomes:** All monetary storage and arithmetic uses `BigDecimal`; DB columns are `DECIMAL(19,4)`.
- **Todo List:**
  1. Change `balance` in [`Account`](src/main/java/com/aurorabank/core/domain/Account.java), `amount` in [`Transfer`](src/main/java/com/aurorabank/core/domain/Transfer.java), and `amount` in [`LedgerEntry`](src/main/java/com/aurorabank/core/domain/LedgerEntry.java) from `double` to `BigDecimal`.
  2. Update all arithmetic in `TransferService`, `AccountService.chargeFee()`, and `InterestService.postMonthlyInterest()` to use `BigDecimal` operations with explicit `RoundingMode`.
  3. Update controller request DTOs (`TransferRequest`, fee `@RequestParam`) to accept `BigDecimal`.
  4. Note schema change required: `BALANCE`, `AMOUNT` columns must be `DECIMAL(19,4)` — flag for DBA.
- **Relevant Context:** All domain classes, [`TransferService.java`](src/main/java/com/aurorabank/core/service/TransferService.java), [`InterestService.java`](src/main/java/com/aurorabank/core/service/InterestService.java), [`AccountService.java`](src/main/java/com/aurorabank/core/service/AccountService.java)
- **Status:** `[ ] pending`

---

### Sub-Task D — Fix `InterestService` and `chargeFee` transactional safety

- **Intent:** Ensure interest posting and fee charging are atomic per account.
- **Findings addressed:** 2.4, 2.5
- **Expected Outcomes:** Each account's interest credit is atomic (balance + ledger entry commit together or not at all); `chargeFee` cannot produce a negative balance silently.
- **Todo List:**
  1. Extract the per-account interest credit logic in [`InterestService`](src/main/java/com/aurorabank/core/service/InterestService.java) into a `@Transactional(propagation = REQUIRES_NEW)` helper method.
  2. Add `@Transactional` to [`AccountService.chargeFee()`](src/main/java/com/aurorabank/core/service/AccountService.java:63).
  3. Add a balance floor guard in `chargeFee()` (throw if `newBalance < 0` or apply configured overdraft limit).
  4. Add a `LedgerEntry` of type `DEBIT` inside `chargeFee()` for audit completeness.
- **Relevant Context:** [`InterestService.java`](src/main/java/com/aurorabank/core/service/InterestService.java), [`AccountService.java:63`](src/main/java/com/aurorabank/core/service/AccountService.java)
- **Status:** `[ ] pending`

---

### Sub-Task E — Spring Boot 3.x / Java 21 upgrade compatibility fixes

- **Intent:** Remove all API-level blockers so the app compiles and runs on Spring Boot 3.x and Java 21.
- **Findings addressed:** 1.1, 1.2, 1.3, 1.4, 1.5, 1.6
- **Expected Outcomes:** App compiles on Java 21 with Spring Boot 3.x; all `javax.*` imports replaced; `findOne()` calls replaced; correct Oracle dialect and driver in use.
- **Todo List:**
  1. Update `pom.xml`: `spring-boot-starter-parent` → 3.x, `java.version` → 21, `ojdbc8 19.3` → `ojdbc11 21.x+`.
  2. Bulk-replace `javax.persistence.*` → `jakarta.persistence.*` across all domain classes.
  3. Replace `javax.sql.DataSource` → `javax.sql.DataSource` is still valid (it is a JDK interface) — verify no change needed.
  4. Replace all `repository.findOne(id)` calls with `repository.findById(id).orElse(null)` (or throw) in `TransferService` and `AccountService`.
  5. Update `application.properties`: replace `Oracle12cDialect` with `OracleDialect`.
  6. Replace `static final SimpleDateFormat` in `AccountService` with `DateTimeFormatter` (thread-safe) or a DB sequence.
  7. Run full build and fix any remaining compilation errors introduced by Boot 3.x API changes.
- **Relevant Context:** [`pom.xml`](pom.xml), [`application.properties`](src/main/resources/application.properties), all domain and service files
- **Status:** `[ ] pending`

---

### Sub-Task F — Externalise DB credentials

- **Intent:** Remove plaintext secrets from version control.
- **Findings addressed:** 3.3
- **Expected Outcomes:** No credentials in `application.properties`; app reads them from environment variables at runtime.
- **Todo List:**
  1. Replace `spring.datasource.username` and `spring.datasource.password` values in [`application.properties`](src/main/resources/application.properties) with `${AURORA_DB_USER}` and `${AURORA_DB_PASS}` placeholders.
  2. Document the required environment variables in `README.md`.
  3. Add `application.properties` to `.gitignore` if it contains any remaining environment-specific values, or keep it as a template with no real secrets.
- **Relevant Context:** [`application.properties`](src/main/resources/application.properties)
- **Status:** `[ ] pending`
