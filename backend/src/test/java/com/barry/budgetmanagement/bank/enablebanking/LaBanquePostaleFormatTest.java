package com.barry.budgetmanagement.bank.enablebanking;

import static org.assertj.core.api.Assertions.assertThat;

import com.barry.budgetmanagement.transaction.TransactionStatus;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Labels are invented, in the shape observed for La Banque Postale.
 */
class LaBanquePostaleFormatTest {

    @Test
    void joinsLabelLinesOnOneLine() {
        assertThat(LaBanquePostaleFormat.label(List.of("ACHAT CB FAKE SHOP ", "  10.01.30   CARTE 0000")))
                .isEqualTo("ACHAT CB FAKE SHOP 10.01.30 CARTE 0000");
    }

    @Test
    void dropsBlankAndMissingLines() {
        assertThat(LaBanquePostaleFormat.label(Arrays.asList("PRELEVEMENT DE FAKE ENERGY", "", null, "  ", "REF 0000")))
                .isEqualTo("PRELEVEMENT DE FAKE ENERGY REF 0000");
    }

    @ParameterizedTest
    @CsvSource({
            "'ACHAT CB FAKE SHOP 10.01.30 CARTE 0000', ACHAT CB",
            "'PRELEVEMENT DE FAKE ENERGY', PRELEVEMENT DE",
            "'VIREMENT DE FAKE EMPLOYER', VIREMENT DE",
            "'VIREMENT POUR FAKE FRIEND', VIREMENT POUR",
            "'VIREMENT INSTANTANE DE FAKE FRIEND', VIREMENT INSTANTANE",
            "'FRAIS', FRAIS",
            "'FRAIS TENUE DE COMPTE', FRAIS",
            "'COTISATION FAKE CARD', COTISATION",
            "'CARTE FAKE SHOP', CARTE",
            "'achat cb fake shop', ACHAT CB",
            "'PRÉLÈVEMENT DE FAKE ENERGY', PRELEVEMENT DE"
    })
    void readsOperationTypeFromFirstWords(String label, String expected) {
        assertThat(LaBanquePostaleFormat.operationType(label)).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({
            "'FAKE SHOP ACHAT CB'",
            "'ACHATS FAKE SHOP'",
            "'FRAISE FAKE SHOP'",
            "''"
    })
    void returnsNullWithoutKnownOperationType(String label) {
        assertThat(LaBanquePostaleFormat.operationType(label)).isNull();
    }

    @Test
    void mapsStatuses() {
        assertThat(LaBanquePostaleFormat.status("BOOK")).contains(TransactionStatus.BOOKED);
        assertThat(LaBanquePostaleFormat.status("PDNG")).contains(TransactionStatus.PENDING);
        assertThat(LaBanquePostaleFormat.status("OTHR")).contains(TransactionStatus.SCHEDULED);
        assertThat(LaBanquePostaleFormat.status("CNCL")).isEmpty();
        assertThat(LaBanquePostaleFormat.status(null)).isEmpty();
    }
}
