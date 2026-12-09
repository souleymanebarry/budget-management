package com.barry.budgetmanagement.categorization;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Normalizes a transaction label so that the operations of one merchant compare equal: the base of the
 * categorization rules, of the rule suggestions and of the recurrence detection.
 *
 * <p>Bank-independent: applied to the label already joined on one line by the bank adapter, which keeps
 * dates and references on purpose. Steps:
 * <ol>
 *   <li>upper case, accents removed;</li>
 *   <li>punctuation replaced by spaces ({@code FAKE.SHOP*PARIS} becomes {@code FAKE SHOP PARIS});</li>
 *   <li>every word holding a digit removed: dates, masked card numbers, references, times, amounts;</li>
 *   <li>spaces collapsed.</li>
 * </ol>
 * The operation type stays at the start ({@code ACHAT CB FAKE SHOP}): rules can still match on it, and the
 * recurrence detection tells a direct debit from a card payment at the same merchant.
 *
 * <p>Known limit: a merchant name holding a digit loses that word.
 */
public final class LabelNormalizer {

    private static final Pattern ACCENTS = Pattern.compile("\\p{M}+");
    private static final Pattern SEPARATORS = Pattern.compile("[^\\p{L}\\p{N}]+");
    private static final Pattern DIGIT = Pattern.compile("\\p{N}");

    private LabelNormalizer() {
    }

    /**
     * Normalizes a label.
     *
     * @param label label on one line, as stored with the transaction
     * @return the normalized label, empty if nothing but digits and punctuation is left
     */
    public static String normalize(String label) {
        Objects.requireNonNull(label, "label");
        String text = ACCENTS.matcher(Normalizer.normalize(label, Normalizer.Form.NFD)).replaceAll("")
                .toUpperCase(Locale.ROOT);
        return Arrays.stream(SEPARATORS.split(text))
                .filter(word -> !word.isEmpty() && !DIGIT.matcher(word).find())
                .collect(Collectors.joining(" "));
    }
}
