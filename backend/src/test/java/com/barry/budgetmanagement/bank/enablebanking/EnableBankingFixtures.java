package com.barry.budgetmanagement.bank.enablebanking;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

/**
 * Invented Enable Banking responses of the end-to-end scenario, in {@code enable-banking/fixtures/} (see the
 * README there). Response bodies only: each test sets its own WireMock stubs.
 */
public final class EnableBankingFixtures {

    private static final String FOLDER = "/enable-banking/fixtures/";

    private EnableBankingFixtures() {
    }

    /**
     * Reads a fixture.
     *
     * @param name file name, e.g. {@code day-1-balances.json}
     * @return the JSON body
     * @throws IllegalArgumentException if there is no such fixture
     */
    public static String json(String name) {
        try (InputStream in = EnableBankingFixtures.class.getResourceAsStream(FOLDER + name)) {
            if (in == null) {
                throw new IllegalArgumentException("No Enable Banking fixture " + name);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
