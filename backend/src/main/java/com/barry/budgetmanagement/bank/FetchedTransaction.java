package com.barry.budgetmanagement.bank;

import com.barry.budgetmanagement.transaction.Direction;
import com.barry.budgetmanagement.transaction.TransactionStatus;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import lombok.Builder;
import lombok.NonNull;

/**
 * Transaction in the bank-independent format. Each adapter maps its own codes and fields to it.
 *
 * @param status         bank-independent status (booked, pending, scheduled)
 * @param direction      money in or out
 * @param amount         always positive, the sign is given by {@code direction}
 * @param currency       ISO 4217 currency code
 * @param bookingDate    booking date, the only date every bank provides
 * @param rawLabelLines  label lines exactly as received
 * @param label          label lines joined on one line by the adapter
 * @param operationType  operation type when the bank gives or implies one (e.g. "ACHAT CB"), else null
 * @param entryReference stable bank reference, required for booked transactions
 * @param rawPayload     bank payload as received (JSON), kept to recompute derived fields later
 */
@Builder
public record FetchedTransaction(
        @NonNull TransactionStatus status,
        @NonNull Direction direction,
        @NonNull BigDecimal amount,
        @NonNull String currency,
        @NonNull LocalDate bookingDate,
        @NonNull List<String> rawLabelLines,
        @NonNull String label,
        String operationType,
        String entryReference,
        String rawPayload) {

    public FetchedTransaction {
        if (amount.signum() < 0) {
            throw new IllegalArgumentException("amount must be positive, the sign is given by direction");
        }
        if (rawLabelLines.isEmpty()) {
            throw new IllegalArgumentException("rawLabelLines must not be empty");
        }
        if (status == TransactionStatus.BOOKED && entryReference == null) {
            throw new IllegalArgumentException("a booked transaction needs an entry reference");
        }
        rawLabelLines = List.copyOf(rawLabelLines);
    }
}
