package com.barry.budgetmanagement.bank;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.barry.budgetmanagement.transaction.Direction;
import com.barry.budgetmanagement.transaction.TransactionStatus;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * All data is invented.
 */
class FetchedTransactionTest {

    @Test
    void buildsABookedTransaction() {
        FetchedTransaction transaction = booked().build();

        assertThat(transaction.status()).isEqualTo(TransactionStatus.BOOKED);
        assertThat(transaction.label()).isEqualTo("ACHAT CB TEST MARKET 01.12.26");
    }

    @Test
    void acceptsAPendingTransactionWithoutReference() {
        FetchedTransaction transaction = booked().status(TransactionStatus.PENDING).entryReference(null).build();

        assertThat(transaction.entryReference()).isNull();
    }

    @Test
    void rejectsABookedTransactionWithoutReference() {
        assertThatThrownBy(() -> booked().entryReference(null).build())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("entry reference");
    }

    @Test
    void rejectsANegativeAmount() {
        assertThatThrownBy(() -> booked().amount(new BigDecimal("-1.00")).build())
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsAnEmptyLabel() {
        assertThatThrownBy(() -> booked().rawLabelLines(List.of()).build())
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsAMissingRequiredField() {
        assertThatThrownBy(() -> booked().bookingDate(null).build())
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("bookingDate");
    }

    @Test
    void keepsAnImmutableCopyOfTheLabelLines() {
        List<String> lines = new ArrayList<>(List.of("ACHAT CB TEST MARKET", "01.12.26"));
        FetchedTransaction transaction = booked().rawLabelLines(lines).build();

        lines.add("CHANGED");

        assertThat(transaction.rawLabelLines()).containsExactly("ACHAT CB TEST MARKET", "01.12.26");
        assertThatThrownBy(() -> transaction.rawLabelLines().add("OTHER"))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    private static FetchedTransaction.FetchedTransactionBuilder booked() {
        return FetchedTransaction.builder()
                .status(TransactionStatus.BOOKED)
                .direction(Direction.DEBIT)
                .amount(new BigDecimal("42.50"))
                .currency("EUR")
                .bookingDate(LocalDate.parse("2026-12-01"))
                .rawLabelLines(List.of("ACHAT CB TEST MARKET", "01.12.26"))
                .label("ACHAT CB TEST MARKET 01.12.26")
                .operationType("ACHAT CB")
                .entryReference("REF000000001");
    }
}
