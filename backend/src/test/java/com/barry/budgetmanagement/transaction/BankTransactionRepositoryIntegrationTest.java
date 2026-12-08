package com.barry.budgetmanagement.transaction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.barry.budgetmanagement.TestcontainersConfiguration;
import com.barry.budgetmanagement.account.Account;
import com.barry.budgetmanagement.account.AccountRepository;
import com.barry.budgetmanagement.account.BankProvider;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.test.context.ActiveProfiles;

/**
 * Insertion of booked transactions against PostgreSQL. All data is invented.
 */
@DataJpaTest
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class BankTransactionRepositoryIntegrationTest {

    @Autowired
    BankTransactionRepository transactions;
    @Autowired
    AccountRepository accounts;

    private Account account;

    @BeforeEach
    void setUp() {
        account = accounts.save(Account.builder().provider(BankProvider.ENABLE_BANKING)
                .externalAccountKey("fake-hash").currency("EUR").build());
    }

    @Test
    void insertIfAbsentInsertsBookedTransactionOnce() {
        BankTransaction transaction = transaction(TransactionStatus.BOOKED, "fake-ref-1");

        assertThat(transactions.insertIfAbsent(transaction)).isTrue();
        assertThat(transactions.insertIfAbsent(transaction)).isFalse();
        assertThat(transactions.findAll()).singleElement().satisfies(stored -> {
            assertThat(stored.getId()).isNotNull();
            assertThat(stored.getCreatedAt()).isNotNull();
            assertThat(stored.getRawPayload()).isNull();
        });
    }

    @Test
    void insertIfAbsentRefusesPendingTransaction() {
        assertThatThrownBy(() -> transactions.insertIfAbsent(transaction(TransactionStatus.PENDING, null)))
                // Translated by Spring Data, like any exception of a repository.
                .isInstanceOf(InvalidDataAccessApiUsageException.class)
                .hasMessageContaining("Not a booked transaction");
    }

    private BankTransaction transaction(TransactionStatus status, String reference) {
        return BankTransaction.builder()
                .account(account).status(status).direction(Direction.DEBIT)
                .amount(new BigDecimal("12.50")).currency("EUR").bookingDate(LocalDate.parse("2030-03-10"))
                .rawLabel("FAKE SHOP").label("FAKE SHOP").entryReference(reference).build();
    }
}
