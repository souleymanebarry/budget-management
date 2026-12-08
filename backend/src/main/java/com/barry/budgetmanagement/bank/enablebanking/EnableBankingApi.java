package com.barry.budgetmanagement.bank.enablebanking;

import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import tools.jackson.databind.JsonNode;

/**
 * Request and response bodies of the Enable Banking API, limited to the fields we use.
 *
 * <p>Field names are mapped to snake_case by the client's JSON mapper; unknown fields are ignored.
 * These types stay inside the adapter package: the rest of the application only sees the internal
 * format ({@code FetchedAccount}, {@code FetchedTransaction}…). Their {@code toString()} exposes bank
 * data: never log them.
 */
final class EnableBankingApi {

    private EnableBankingApi() {
    }

    // ---------------------------------------------------------------- banks and consent

    /**
     * Response of {@code GET /aspsps}.
     *
     * @param aspsps the banks matching the query
     */
    record AspspsResponse(List<Aspsp> aspsps) {
    }

    /**
     * A bank (ASPSP) available through Enable Banking.
     *
     * @param name                   exact bank name, used to start a consent
     * @param country                ISO 3166 country code
     * @param maximumConsentValidity longest consent the bank accepts, in seconds
     * @param psuTypes               supported customer types ({@code personal}, {@code business})
     * @param beta                   {@code true} if the connector is still in beta
     */
    record Aspsp(String name, String country, Long maximumConsentValidity, List<String> psuTypes, Boolean beta) {
    }

    /**
     * Body of {@code POST /auth}, which starts a consent.
     *
     * @param access      requested consent validity
     * @param aspsp       bank to connect
     * @param state       random value sent back on the redirect, checked against forgery
     * @param redirectUrl URL the bank redirects to, registered for the application
     * @param psuType     {@code personal} or {@code business}
     */
    record AuthRequest(Access access, AspspReference aspsp, String state, URI redirectUrl, String psuType) {
    }

    /**
     * Consent validity.
     *
     * @param validUntil end of the consent
     */
    record Access(OffsetDateTime validUntil) {
    }

    /**
     * Reference to a bank in a request.
     *
     * @param name    exact bank name
     * @param country ISO 3166 country code
     */
    record AspspReference(String name, String country) {
    }

    /**
     * Response of {@code POST /auth}.
     *
     * @param url             bank URL where the user authenticates
     * @param authorizationId id of the started authorization
     */
    record AuthResponse(URI url, String authorizationId) {
    }

    /**
     * Body of {@code POST /sessions}.
     *
     * @param code authorization code received on the redirect URL
     */
    record SessionRequest(String code) {
    }

    /**
     * Session created after the consent.
     *
     * @param sessionId session id, used to read or close the session
     * @param accounts  accounts covered by the consent; their {@code uid} is only valid for this session
     * @param access    consent validity ({@code valid_until})
     * @param aspsp     bank of the consent
     */
    record SessionResponse(String sessionId, List<AccountResource> accounts, Access access, AspspReference aspsp) {
    }

    /**
     * Response of {@code GET /sessions/{session_id}}: an existing session.
     *
     * @param accounts {@code uid} of the accounts covered by the consent, only valid for this session
     * @param access   consent validity ({@code valid_until})
     * @param status   session status, e.g. {@code AUTHORIZED}
     */
    record SessionDetails(List<String> accounts, Access access, String status) {
    }

    // ---------------------------------------------------------------- accounts

    /**
     * A bank account as returned by a session or the account details.
     *
     * @param uid                account id for API calls, only valid for the current session: never store it as a key
     * @param identificationHash stable account key across sessions and consents
     * @param accountId          account identification (IBAN)
     * @param name               account name given by the bank
     * @param cashAccountType    account type ({@code CACC} for a current account)
     * @param currency           ISO 4217 currency code
     * @param product            product name given by the bank, often absent
     * @param usage              {@code PRIV} (personal) or {@code ORGA} (business)
     */
    record AccountResource(
            String uid,
            String identificationHash,
            AccountIdentification accountId,
            String name,
            String cashAccountType,
            String currency,
            String product,
            String usage) {
    }

    /**
     * Account identification.
     *
     * @param iban account IBAN, never logged
     */
    record AccountIdentification(String iban) {
    }

    /**
     * Response of {@code GET /accounts/{uid}/balances}.
     *
     * @param balances the account balances
     */
    record BalancesResponse(List<BalanceResource> balances) {
    }

    /**
     * A balance of an account.
     *
     * @param name               balance name given by the bank
     * @param balanceAmount      amount and currency
     * @param balanceType        {@code XPCD} (expected), {@code CLBD} (closing booked)…
     * @param lastChangeDateTime last change, often absent
     * @param referenceDate      reference date, absent for La Banque Postale
     */
    record BalanceResource(
            String name,
            Amount balanceAmount,
            String balanceType,
            OffsetDateTime lastChangeDateTime,
            LocalDate referenceDate) {
    }

    /**
     * An amount with its currency.
     *
     * @param amount   amount, sent as a string by the API
     * @param currency ISO 4217 currency code
     */
    record Amount(BigDecimal amount, String currency) {
    }

    // ---------------------------------------------------------------- transactions

    /**
     * One page of transactions.
     *
     * @param transactions    transactions of the page, kept as JSON trees to preserve the raw payload
     * @param continuationKey key of the next page, absent or blank on the last page
     */
    record TransactionsPage(List<JsonNode> transactions, String continuationKey) {
    }

    /**
     * A transaction with the JSON it was read from.
     *
     * @param data the fields we use
     * @param json the transaction exactly as received (all fields), stored as the raw payload
     */
    record RawTransaction(TransactionResource data, String json) {
    }

    /**
     * A transaction as sent by the bank, before conversion to the internal format.
     *
     * @param entryReference        stable reference of a booked transaction, absent for {@code PDNG} and {@code OTHR}
     * @param transactionAmount     amount, always positive, and currency
     * @param creditDebitIndicator  {@code CRDT} (money in) or {@code DBIT} (money out)
     * @param status                {@code BOOK}, {@code PDNG}, {@code OTHR}…
     * @param bookingDate           booking date, the only date the bank provides
     * @param valueDate             value date, absent in practice
     * @param transactionDate       transaction date, absent in practice
     * @param remittanceInformation label lines, to be concatenated
     */
    record TransactionResource(
            String entryReference,
            Amount transactionAmount,
            String creditDebitIndicator,
            String status,
            LocalDate bookingDate,
            LocalDate valueDate,
            LocalDate transactionDate,
            List<String> remittanceInformation) {
    }

    // ---------------------------------------------------------------- errors

    /**
     * Error body returned by the API.
     *
     * @param message human-readable description
     * @param code    HTTP status, repeated
     * @param error   text code ({@code EXPIRED_SESSION}, {@code WRONG_TRANSACTIONS_PERIOD}…)
     */
    record ErrorResponse(String message, Integer code, String error) {
    }
}
