package com.barry.budgetmanagement.categorization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * All labels are invented: same shape as the bank's, no real merchant, reference or amount.
 */
class LabelNormalizerTest {

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', textBlock = """
            ACHAT CB FAKE SHOP 01.12.26 CARTE NUMERO 1234      | ACHAT CB FAKE SHOP CARTE NUMERO
            PRELEVEMENT DE FAKE TELECOM REF:ABC123456 ICS FR00ZZZ000000 | PRELEVEMENT DE FAKE TELECOM REF ICS
            VIREMENT DE FAKE EMPLOYER SALAIRE 11/2026          | VIREMENT DE FAKE EMPLOYER SALAIRE
            VIREMENT POUR FAKE LANDLORD LOYER DECEMBRE         | VIREMENT POUR FAKE LANDLORD LOYER DECEMBRE
            VIREMENT INSTANTANE A FAKE FRIEND 02/12/2026 14H32 | VIREMENT INSTANTANE A FAKE FRIEND
            CARTE X1234 RETRAIT DAB 03/12 FAKE CITY            | CARTE RETRAIT DAB FAKE CITY
            FRAIS TENUE DE COMPTE                              | FRAIS TENUE DE COMPTE
            COTISATION FAKE CARD OFFER 2026                    | COTISATION FAKE CARD OFFER
            """)
    void normalizesEachOperationType(String label, String expected) {
        assertThat(LabelNormalizer.normalize(label)).isEqualTo(expected);
    }

    @Test
    void sameMerchantGivesSameLabelWhateverDateAndReference() {
        String first = LabelNormalizer.normalize("ACHAT CB FAKE SHOP 01.12.26 CARTE NUMERO 1234");
        String second = LabelNormalizer.normalize("ACHAT CB  Fake Shop 28.02.27 CARTE NUMERO 5678");

        assertThat(first).isEqualTo(second).isEqualTo("ACHAT CB FAKE SHOP CARTE NUMERO");
    }

    @Test
    void removesAccentsAndSplitsOnPunctuation() {
        assertThat(LabelNormalizer.normalize("achat cb Café-Crème*Fake.Shop l'Été"))
                .isEqualTo("ACHAT CB CAFE CREME FAKE SHOP L ETE");
    }

    @Test
    void removesDatesInEveryShape() {
        assertThat(LabelNormalizer.normalize("FAKE 01/12 02/12/26 03.12.2026 2026-12-04 05DEC SHOP"))
                .isEqualTo("FAKE SHOP");
    }

    @Test
    void keepsNothingFromDigitsAndPunctuationOnly() {
        assertThat(LabelNormalizer.normalize("")).isEmpty();
        assertThat(LabelNormalizer.normalize("   ")).isEmpty();
        assertThat(LabelNormalizer.normalize("01/12/26 *** 1234,56")).isEmpty();
    }

    @Test
    void knownLimitDropsMerchantWordHoldingADigit() {
        assertThat(LabelNormalizer.normalize("ACHAT CB FAKE24 SHOP")).isEqualTo("ACHAT CB SHOP");
    }

    @Test
    void refusesNull() {
        assertThatNullPointerException().isThrownBy(() -> LabelNormalizer.normalize(null));
    }
}
