# AuroraBank Core — API Specification

## Current API Contract

All endpoints are served on `http://localhost:8080`. There is no authentication.
Responses are JSON unless otherwise noted. Errors return a plain-text body (not JSON).

---

### Customers

#### `GET /api/customers`

Returns every customer in the database.

- **Parameters:** none
- **Success `200`:** JSON array of Customer objects.
  ```json
  [
    { "id": 1, "fullName": "Jane Smith", "email": "jane@example.com", "status": "ACTIVE" }
  ]
  ```
- **Error cases:** none enforced; returns empty array `[]` if no customers exist.

---

#### `GET /api/customers/{id}`

Returns a single customer by primary key.

- **Path parameter:** `id` — Long, the customer's primary key.
- **Success `200`:** Single Customer JSON object.
- **Error cases:** Returns `null` / empty body if the id does not exist (no 404 is thrown — `findOne` returns null).

---

#### `POST /api/customers`

Creates a new customer. The `status` field is always force-set to `"ACTIVE"` regardless of what is sent.

- **Body (JSON):**

  | Field      | Type   | Required | Notes                             |
  |------------|--------|----------|-----------------------------------|
  | `fullName` | String | yes      | Customer's full name              |
  | `email`    | String | yes      | Email address (no format check)   |
  | `status`   | String | no       | Ignored — always saved as ACTIVE  |

- **Success `200`:** The saved Customer object including the generated `id`.
- **Error cases:** No validation; missing fields are saved as `null`.

---

### Accounts

#### `GET /api/accounts/{id}`

Returns a single account by primary key.

- **Path parameter:** `id` — Long, the account's primary key.
- **Success `200`:** Single Account JSON object.
  ```json
  {
    "id": 10, "accountNumber": "ACC-20240101120000000",
    "customerId": 1, "accountType": "SAVINGS",
    "currency": "EUR", "balance": 1500.0,
    "status": "ACTIVE", "openedAt": "2024-01-01T12:00:00.000+0000"
  }
  ```
- **Error cases:** Returns `null` / empty body if the id does not exist (no 404 thrown).

---

#### `GET /api/accounts/customer/{customerId}`

Returns all accounts belonging to a customer.

- **Path parameter:** `customerId` — Long.
- **Success `200`:** JSON array of Account objects; empty array if none found.
- **Error cases:** none enforced.

---

#### `GET /api/accounts/search?name={fragment}`

Free-text search for accounts by customer name fragment.

- **Query parameter:** `name` — String, substring to match against `CUSTOMER.FULL_NAME`.
- **Success `200`:** JSON array of flat row maps, each containing:
  `ACCOUNT_NUMBER`, `ACCOUNT_TYPE`, `BALANCE`, `FULL_NAME`.
- **Error cases:**
  - ⚠️ **SQL injection risk** — `name` is concatenated directly into the SQL query. No sanitisation is performed.
  - Returns empty array if no matches.

---

#### `POST /api/accounts?customerId={id}&type={type}&currency={currency}`

Opens a new account for an existing customer with a zero starting balance.

- **Query parameters:**

  | Parameter    | Type   | Required | Notes                                    |
  |--------------|--------|----------|------------------------------------------|
  | `customerId` | Long   | yes      | Must refer to an existing customer       |
  | `type`       | String | yes      | Intended values: `CHECKING` or `SAVINGS` (free text, not validated) |
  | `currency`   | String | yes      | ISO currency code e.g. `EUR` (not validated) |

- **Success `200`:** The saved Account object including the generated `id` and `accountNumber`.
- **Error cases:**
  - Throws `RuntimeException("Unknown customer: {id}")` → unhandled, results in `500` if customer not found.
  - ⚠️ Account number generation uses a non-thread-safe `SimpleDateFormat`; duplicates possible under concurrent load.

---

#### `POST /api/accounts/{id}/fee?amount={amount}`

Charges a maintenance fee against an account by reducing its balance.

- **Path parameter:** `id` — Long, account primary key.
- **Query parameter:** `amount` — double, the fee amount to deduct.
- **Success `200`:** Empty body (`void`).
- **Error cases:**
  - No balance floor check — can drive the balance negative silently.
  - No `@Transactional` — no ledger entry is written; fee is not audited.
  - `NullPointerException` if account id does not exist (no guard; results in `500`).

---

### Transfers

#### `POST /api/transfers`

Moves funds from one account to another and records double-entry ledger postings.

- **Body (JSON):**

  | Field           | Type   | Required | Notes                        |
  |-----------------|--------|----------|------------------------------|
  | `fromAccountId` | Long   | yes      | Source account primary key   |
  | `toAccountId`   | Long   | yes      | Destination account PK       |
  | `amount`        | double | yes      | Must be positive             |
  | `memo`          | String | no       | Stored as ledger description |

- **Success `200`:** The saved Transfer object.
  ```json
  {
    "id": 5, "reference": "TRF-1719825600000",
    "fromAccountId": 10, "toAccountId": 11,
    "amount": 250.0, "status": "POSTED",
    "createdAt": "2024-07-01T12:00:00.000+0000"
  }
  ```
- **Error cases (all return `400` with a plain-text message):**

  | Condition | Response body |
  |-----------|---------------|
  | `amount <= 0` | `"Amount must be positive."` |
  | Either account id not found | `"Account not found."` |
  | Either account not `ACTIVE` | `"Both accounts must be ACTIVE."` |
  | Insufficient balance on source | `"Insufficient funds."` |

- **Known defects:**
  - ⚠️ **No `@Transactional`** — a crash between the debit save and credit save permanently loses funds.
  - ⚠️ **No row lock** — concurrent transfers from the same account can both pass the balance check and overdraft it.

---

## Target API Contract

### 1. Upgrade Targets

- Bump `spring-boot-starter-parent` to `3.x` in [`pom.xml`](../pom.xml), stepping through `2.7.x` first to validate compatibility.
- Set `<java.version>21</java.version>` in [`pom.xml`](../pom.xml) and ensure no internal JDK APIs are accessed.
- Replace `ojdbc8 19.3.0.0` with `ojdbc11 21.x+` in [`pom.xml`](../pom.xml) for Java 21 certification.
- Bulk-replace every `javax.persistence.*` import with `jakarta.persistence.*` across all domain classes.
- Replace all `repository.findOne(id)` calls with `repository.findById(id).orElse(null)` (Spring Data 2.0 removed `findOne`).
- Replace `org.hibernate.dialect.Oracle12cDialect` with `org.hibernate.dialect.OracleDialect` in [`application.properties`](../src/main/resources/application.properties) (removed in Hibernate 6).
- Replace the non-thread-safe `static final SimpleDateFormat` in [`AccountService`](../src/main/java/com/aurorabank/core/service/AccountService.java) with `DateTimeFormatter` or a DB sequence.

---

### 2. Money-Safety Fixes

- Annotate `TransferService.transfer()` with `@Transactional` so all four DB writes (debit, credit, two ledger entries) are atomic.
- Add a `@Lock(LockModeType.PESSIMISTIC_WRITE)` repository query for account reads inside `transfer()` to prevent concurrent overdraft.
- Replace `double` with `BigDecimal` for `Account.balance`, `Transfer.amount`, and `LedgerEntry.amount`; use explicit `RoundingMode` in all arithmetic.
- Update the `TransferRequest` DTO and the `chargeFee` `@RequestParam` to accept `BigDecimal` instead of `double`.
- Extract the per-account credit logic in `InterestService.postMonthlyInterest()` into a `@Transactional(propagation = REQUIRES_NEW)` helper so each account's balance update and ledger entry are atomic independently.
- Annotate `AccountService.chargeFee()` with `@Transactional` and throw if the resulting balance would be negative.
- Write a `LedgerEntry` of type `DEBIT` inside `chargeFee()` so fee charges appear in the audit trail.

---

### 3. Security Fixes

- Replace the string-concatenated SQL in `AccountService.searchByCustomerName()` with a parameterised `JdbcTemplate` call using `?` placeholders to eliminate SQL injection.
- Add `spring-boot-starter-security` to [`pom.xml`](../pom.xml) and protect all `/api/**` endpoints with at minimum HTTP Basic authentication.
- Restrict `POST /api/accounts/{id}/fee` to a privileged role (e.g. `ROLE_FEE_ADMIN`) using `@PreAuthorize`.
- Replace plaintext `spring.datasource.username` / `spring.datasource.password` in [`application.properties`](../src/main/resources/application.properties) with `${AURORA_DB_USER}` / `${AURORA_DB_PASS}` environment variable references.
- Replace the raw `List<Map<String, Object>>` return type of `GET /api/accounts/search` with a typed DTO projection to avoid leaking unexpected columns.
- Add `@Valid` and Bean Validation constraints (`@NotBlank`, `@Pattern`) to `accountType` and `currency` on the `POST /api/accounts` endpoint to reject invalid free-text values at the controller boundary.

---

### 4. API Contract Changes

- `POST /api/transfers` body field `amount` changes type from `double` to `BigDecimal`; clients must send a JSON number with no loss of precision (e.g. `"amount": 250.00`).
- `POST /api/accounts/{id}/fee` query parameter `amount` changes type from `double` to `BigDecimal`.
- `GET /api/accounts/{id}` response field `balance` changes from a JSON floating-point number to a fixed-decimal number (e.g. `1500.00` instead of `1500.0`).
- `GET /api/accounts/search` response changes from a raw column-map array to a typed DTO array with fields `accountNumber`, `accountType`, `balance`, `customerName`.
- `GET /api/customers/{id}` and `GET /api/accounts/{id}` must return `404` when the resource does not exist, instead of silently returning `null`.
- `POST /api/accounts` must return `400` with a descriptive message when `customerId` does not exist, instead of an unhandled `500`.
- All endpoints require an `Authorization` header once Spring Security is added; unauthenticated requests receive `401`.
