package com.barry.budgetmanagement.bank.enablebanking;

import com.barry.budgetmanagement.transaction.TransactionStatus;
import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * How La Banque Postale fills the Enable Banking fields, as observed during the spike: everything that is
 * specific to this bank, so that the internal format stays bank-independent.
 *
 * <ul>
 *   <li>the label comes as 2 to 4 lines in {@code remittance_information[]}, to join;</li>
 *   <li>there is no operation code: the type is given by the first words of the label;</li>
 *   <li>statuses are {@code BOOK}, {@code PDNG} and {@code OTHR} (a scheduled operation dated in the future).</li>
 * </ul>
 */
final class LaBanquePostaleFormat {

    /**
     * Operation types seen at the start of the label, longest first so that the most precise one wins.
     */
    static final List<String> OPERATION_TYPES = List.of(
            "VIREMENT INSTANTANE",
            "PRELEVEMENT DE",
            "VIREMENT POUR",
            "VIREMENT DE",
            "COTISATION",
            "ACHAT CB",
            "CARTE",
            "FRAIS");

    private LaBanquePostaleFormat() {
    }

    /**
     * Joins the label lines on one line: lines trimmed, blank lines dropped, whitespace collapsed.
     * Dates and references are kept: normalizing the label is the job of the categorization.
     *
     * @param lines {@code remittance_information[]} as received
     * @return the label on one line, empty if every line is blank
     */
    static String label(List<String> lines) {
        return lines.stream()
                .filter(Objects::nonNull)
                .map(String::strip)
                .filter(line -> !line.isEmpty())
                .collect(Collectors.joining(" "))
                .replaceAll("\\s+", " ");
    }

    /**
     * Reads the operation type from the first words of the label.
     *
     * @param label label on one line
     * @return one of {@link #OPERATION_TYPES}, or {@code null} if the label starts with none of them
     */
    static String operationType(String label) {
        String text = withoutAccents(label).toUpperCase(Locale.ROOT);
        return OPERATION_TYPES.stream()
                .filter(type -> text.equals(type) || text.startsWith(type + " "))
                .findFirst()
                .orElse(null);
    }

    /**
     * Maps an Enable Banking status to the internal one.
     *
     * @param code {@code status} of the transaction
     * @return the internal status, or empty for a status this bank is not known to send
     */
    static Optional<TransactionStatus> status(String code) {
        return switch (code == null ? "" : code) {
            case "BOOK" -> Optional.of(TransactionStatus.BOOKED);
            case "PDNG" -> Optional.of(TransactionStatus.PENDING);
            case "OTHR" -> Optional.of(TransactionStatus.SCHEDULED);
            default -> Optional.empty();
        };
    }

    private static String withoutAccents(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    }
}
