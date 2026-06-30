package com.aurorabank.ui.client;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * Java record types that mirror the AuroraBank REST API contract
 * (derived from specs/SPEC.md).
 */
public class ApiRecords {

    public record Customer(
            Long id,
            String fullName,
            String email,
            String status
    ) {}

    public record Account(
            Long id,
            String accountNumber,
            Long customerId,
            String accountType,
            String currency,
            BigDecimal balance,
            String status,
            OffsetDateTime openedAt
    ) {}

    public record Transfer(
            Long id,
            String reference,
            Long fromAccountId,
            Long toAccountId,
            BigDecimal amount,
            String status,
            OffsetDateTime createdAt
    ) {}

    public record TransferRequest(
            Long fromAccountId,
            Long toAccountId,
            BigDecimal amount,
            String memo
    ) {}

    /** Flat row returned by GET /api/accounts/search */
    public record AccountSearchRow(
            String accountNumber,
            String accountType,
            BigDecimal balance,
            String customerName
    ) {}
}
