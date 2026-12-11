package com.barry.budgetmanagement;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigInteger;
import java.nio.charset.MalformedInputException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Guard against real bank data in the repository: no source or resource of the backend may hold an IBAN whose
 * check digits are valid. Invented IBANs must have wrong check digits (e.g. {@code FR76 0000 … 1234}).
 *
 * <p>Only IBANs are detected; amounts and labels cannot be told apart from invented ones and stay the job of
 * the review. The offending IBANs are reported masked, never in full.
 */
class NoRealBankDataTest {

    private static final List<Path> SCANNED = List.of(Path.of("src/main"), Path.of("src/test"));

    /**
     * IBAN length per country, for the countries an account could come from. Other countries are not checked.
     */
    private static final Map<String, Integer> IBAN_LENGTHS = Map.ofEntries(
            Map.entry("FR", 27), Map.entry("MC", 27), Map.entry("BE", 16), Map.entry("LU", 20),
            Map.entry("DE", 22), Map.entry("NL", 18), Map.entry("ES", 24), Map.entry("IT", 27),
            Map.entry("PT", 25), Map.entry("CH", 21), Map.entry("GB", 22));

    /**
     * Country code, check digits, then letters and digits, optionally grouped by spaces.
     */
    private static final Pattern CANDIDATE = Pattern.compile("\\b([A-Z]{2})([0-9]{2})((?: ?[A-Z0-9]){10,30})");

    @Test
    void noValidIbanInTheSources() throws IOException {
        List<String> found = new ArrayList<>();
        for (Path root : SCANNED) {
            try (Stream<Path> files = Files.walk(root)) {
                files.filter(Files::isRegularFile).forEach(file -> found.addAll(validIbansIn(file)));
            }
        }

        assertThat(found).as("valid IBANs (real bank data?) in the sources").isEmpty();
    }

    @Test
    void detectsAValidIbanAndIgnoresInventedOnes() {
        // Built at run time: a valid IBAN written here would be found by the guard itself.
        String valid = withCheckDigits("FR", "00000000000000000000000");

        assertThat(validIbans("account " + valid + " end")).hasSize(1);
        assertThat(validIbans("FR76 0000 0000 0000 0000 0001 234")).isEmpty();
        assertThat(validIbans("FR76 **** 1234")).isEmpty();
        assertThat(validIbans("ACHAT CB FAKE MARKET 11.03.30")).isEmpty();
    }

    @Test
    void detectsAValidIbanWrittenWithSpaces() {
        String valid = withCheckDigits("FR", "00000000000000000000000");
        String grouped = valid.replaceAll("(.{4})", "$1 ").strip();

        assertThat(validIbans(grouped + " CARTE")).hasSize(1);
    }

    private static List<String> validIbansIn(Path file) {
        String content;
        try {
            content = Files.readString(file, StandardCharsets.UTF_8);
        } catch (MalformedInputException e) {
            // Binary file (keystore, image...): no text to scan.
            return List.of();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return validIbans(content).stream().map(iban -> file + ": " + iban).toList();
    }

    /**
     * Returns the valid IBANs of a text, masked: country, check digits and last 4 characters only.
     */
    static List<String> validIbans(String text) {
        List<String> found = new ArrayList<>();
        Matcher matcher = CANDIDATE.matcher(text);
        while (matcher.find()) {
            Integer length = IBAN_LENGTHS.get(matcher.group(1));
            String compact = (matcher.group(1) + matcher.group(2) + matcher.group(3)).replace(" ", "");
            if (length != null && compact.length() >= length && isValid(compact.substring(0, length))) {
                String iban = compact.substring(0, length);
                found.add(iban.substring(0, 4) + " **** " + iban.substring(length - 4));
            }
        }
        return found;
    }

    /**
     * ISO 13616 check: first 4 characters moved to the end, letters as numbers (A = 10), remainder by 97 is 1.
     */
    private static boolean isValid(String iban) {
        return toNumber(iban.substring(4) + iban.substring(0, 4)).mod(BigInteger.valueOf(97)).intValue() == 1;
    }

    private static String withCheckDigits(String country, String bban) {
        int check = 98 - toNumber(bban + country + "00").mod(BigInteger.valueOf(97)).intValue();
        return country + String.format("%02d", check) + bban;
    }

    private static BigInteger toNumber(String text) {
        StringBuilder digits = new StringBuilder();
        for (char c : text.toCharArray()) {
            digits.append(Character.isLetter(c) ? String.valueOf(c - 'A' + 10) : String.valueOf(c));
        }
        return new BigInteger(digits.toString());
    }
}
