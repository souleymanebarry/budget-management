package com.barry.budgetmanagement.categorization;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CategoryKindTest {

    @ParameterizedTest
    @CsvSource({
            "STANDARD, true",
            "FIXED_CHARGE, true",
            "SUBSCRIPTION, true",
            "INTERNAL_TRANSFER, false",
            "INCOME, false"
    })
    void internalTransfersAndIncomeAreExcludedFromSpending(CategoryKind kind, boolean countsAsSpending) {
        assertThat(kind.countsAsSpending()).isEqualTo(countsAsSpending);
    }
}
