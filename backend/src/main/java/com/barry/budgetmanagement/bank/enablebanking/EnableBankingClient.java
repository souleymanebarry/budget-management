package com.barry.budgetmanagement.bank.enablebanking;

import com.barry.budgetmanagement.bank.BankAccessException;
import com.barry.budgetmanagement.bank.BankConsentExpiredException;
import com.barry.budgetmanagement.bank.BankRateLimitedException;
import com.barry.budgetmanagement.bank.BankUnavailableException;
import com.barry.budgetmanagement.bank.enablebanking.EnableBankingApi.AccountResource;
import com.barry.budgetmanagement.bank.enablebanking.EnableBankingApi.Aspsp;
import com.barry.budgetmanagement.bank.enablebanking.EnableBankingApi.AspspsResponse;
import com.barry.budgetmanagement.bank.enablebanking.EnableBankingApi.AuthRequest;
import com.barry.budgetmanagement.bank.enablebanking.EnableBankingApi.AuthResponse;
import com.barry.budgetmanagement.bank.enablebanking.EnableBankingApi.BalanceResource;
import com.barry.budgetmanagement.bank.enablebanking.EnableBankingApi.BalancesResponse;
import com.barry.budgetmanagement.bank.enablebanking.EnableBankingApi.ErrorResponse;
import com.barry.budgetmanagement.bank.enablebanking.EnableBankingApi.SessionRequest;
import com.barry.budgetmanagement.bank.enablebanking.EnableBankingApi.SessionResponse;
import com.barry.budgetmanagement.bank.enablebanking.EnableBankingApi.RawTransaction;
import com.barry.budgetmanagement.bank.enablebanking.EnableBankingApi.SessionDetails;
import com.barry.budgetmanagement.bank.enablebanking.EnableBankingApi.TransactionResource;
import com.barry.budgetmanagement.bank.enablebanking.EnableBankingApi.TransactionsPage;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;
import lombok.extern.log4j.Log4j2;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriBuilder;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.json.JsonMapper;

/**
 * Low-level client of the Enable Banking API: authentication, calls, pagination and error translation.
 *
 * <p>Errors are translated into the bank-neutral exceptions: HTTP 429 into {@link BankRateLimitedException}
 * (wait for the next sync), an expired or revoked session into {@link BankConsentExpiredException}, an
 * outage or timeout into {@link BankUnavailableException}. Any other error raises
 * {@link EnableBankingApiException}.
 *
 * <p>Nothing here logs bank data, account ids, tokens or continuation keys.
 */
@Log4j2
class EnableBankingClient {

    /**
     * Days of history the bank serves; an older {@code date_from} is refused with HTTP 422.
     */
    static final int MAX_HISTORY_DAYS = 90;

    /**
     * Maximum number of pages read for one call, against a continuation key that never ends.
     */
    static final int MAX_PAGES = 100;

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(60);

    private static final Set<String> CONSENT_ERRORS = Set.of("EXPIRED_SESSION", "REVOKED_SESSION", "CLOSED_SESSION");
    private static final Set<String> RATE_LIMIT_ERRORS = Set.of("ASPSP_RATE_LIMIT_EXCEEDED");
    private static final Set<String> UNAVAILABLE_ERRORS = Set.of("ASPSP_ERROR", "ASPSP_TIMEOUT");

    private final RestClient restClient;
    private final JsonMapper mapper;
    private final Clock clock;

    /**
     * Creates the client and its HTTP stack (timeouts, snake_case JSON, bearer token).
     *
     * @param properties API base URL
     * @param jwtFactory source of the bearer token added to every request
     * @param clock      clock giving today's date, for the 90-day limit
     */
    EnableBankingClient(EnableBankingProperties properties, EnableBankingJwtFactory jwtFactory, Clock clock) {
        this.clock = clock;
        this.mapper = JsonMapper.builder()
                .propertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .changeDefaultPropertyInclusion(inclusion -> inclusion.withValueInclusion(JsonInclude.Include.NON_NULL))
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build());
        requestFactory.setReadTimeout(READ_TIMEOUT);
        this.restClient = RestClient.builder()
                .baseUrl(properties.apiBaseUrl())
                .requestFactory(requestFactory)
                .configureMessageConverters(converters ->
                        converters.withJsonConverter(new JacksonJsonHttpMessageConverter(mapper)))
                .defaultHeaders(headers -> headers.setAccept(List.of(MediaType.APPLICATION_JSON)))
                // A fresh (or cached) token on every request.
                .requestInterceptor((request, body, execution) -> {
                    request.getHeaders().setBearerAuth(jwtFactory.token());
                    return execution.execute(request, body);
                })
                .build();
    }

    /**
     * Lists the banks available in a country.
     *
     * @param country ISO 3166 country code, e.g. {@code FR}
     * @return the banks, empty if none
     * @throws com.barry.budgetmanagement.bank.BankAccessException if the API is rate limited or unavailable
     * @throws EnableBankingApiException                          for any other API error
     */
    List<Aspsp> aspsps(String country) {
        AspspsResponse response = call("GET /aspsps", () -> restClient.get()
                .uri(uri -> uri.path("/aspsps").queryParam("country", country).build())
                .retrieve()
                .body(AspspsResponse.class));
        return response == null || response.aspsps() == null ? List.of() : response.aspsps();
    }

    /**
     * Starts a consent.
     *
     * @param request bank, requested validity, redirect URL and anti-forgery state
     * @return the bank URL where the user authenticates
     * @throws com.barry.budgetmanagement.bank.BankAccessException if the API is rate limited or unavailable
     * @throws EnableBankingApiException                          for any other API error
     */
    AuthResponse startAuthorization(AuthRequest request) {
        return call("POST /auth", () -> restClient.post()
                .uri("/auth")
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(AuthResponse.class));
    }

    /**
     * Exchanges the code received on the redirect URL for a session.
     *
     * @param code authorization code from the {@code code} parameter of the redirect
     * @return the session, with its accounts and consent validity
     * @throws com.barry.budgetmanagement.bank.BankAccessException if the API is rate limited or unavailable
     * @throws EnableBankingApiException                          for any other API error, e.g. an expired code
     */
    SessionResponse createSession(String code) {
        return call("POST /sessions", () -> restClient.post()
                .uri("/sessions")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new SessionRequest(code))
                .retrieve()
                .body(SessionResponse.class));
    }

    /**
     * Reads an existing session.
     *
     * @param sessionId session id returned when the session was created
     * @return {@code uid} of the accounts covered by the consent, empty if none
     * @throws com.barry.budgetmanagement.bank.BankAccessException if the API is rate limited, the consent expired
     *                                                            or the API is unavailable
     * @throws EnableBankingApiException                          for any other API error
     */
    List<String> sessionAccounts(String sessionId) {
        SessionDetails response = call("GET /sessions/{id}", () -> restClient.get()
                .uri("/sessions/{id}", sessionId)
                .retrieve()
                .body(SessionDetails.class));
        return response == null || response.accounts() == null ? List.of() : response.accounts();
    }

    /**
     * Reads the details of an account.
     *
     * @param accountUid account id, only valid for the current session
     * @return the account, with its stable {@code identification_hash}
     * @throws com.barry.budgetmanagement.bank.BankAccessException if the API is rate limited, the consent expired
     *                                                            or the API is unavailable
     * @throws EnableBankingApiException                          for any other API error
     */
    AccountResource accountDetails(String accountUid) {
        return call("GET /accounts/{uid}/details", () -> restClient.get()
                .uri("/accounts/{uid}/details", accountUid)
                .retrieve()
                .body(AccountResource.class));
    }

    /**
     * Reads the balances of an account.
     *
     * @param accountUid account id, only valid for the current session
     * @return the balances, empty if none ({@code XPCD} only for La Banque Postale)
     * @throws com.barry.budgetmanagement.bank.BankAccessException if the API is rate limited, the consent expired
     *                                                            or the API is unavailable
     * @throws EnableBankingApiException                          for any other API error
     */
    List<BalanceResource> balances(String accountUid) {
        BalancesResponse response = call("GET /accounts/{uid}/balances", () -> restClient.get()
                .uri("/accounts/{uid}/balances", accountUid)
                .retrieve()
                .body(BalancesResponse.class));
        return response == null || response.balances() == null ? List.of() : response.balances();
    }

    /**
     * Reads all transactions between two dates (inclusive), following {@code continuation_key} across pages.
     * A start date older than {@value #MAX_HISTORY_DAYS} days is moved forward, as the bank refuses it.
     *
     * @param accountUid account id, only valid for the current session
     * @param from       start date
     * @param to         end date, or {@code null} for the bank's default (today and scheduled operations)
     * @return the transactions of every page, in the bank's order, each with its raw JSON
     * @throws com.barry.budgetmanagement.bank.BankAccessException if the API is rate limited, the consent expired
     *                                                            or the API is unavailable
     * @throws EnableBankingApiException                          for any other API error
     * @throws IllegalStateException                              beyond {@value #MAX_PAGES} pages
     */
    List<RawTransaction> transactions(String accountUid, LocalDate from, LocalDate to) {
        Objects.requireNonNull(from, "from");
        LocalDate oldest = LocalDate.now(clock).minusDays(MAX_HISTORY_DAYS);
        LocalDate dateFrom = from.isBefore(oldest) ? oldest : from;
        if (!dateFrom.equals(from)) {
            log.debug("Transactions start date moved forward to {} (maximum history: {} days)", dateFrom, MAX_HISTORY_DAYS);
        }

        List<RawTransaction> transactions = new ArrayList<>();
        String continuationKey = null;
        int pages = 0;
        do {
            if (++pages > MAX_PAGES) {
                throw new IllegalStateException("Enable Banking transactions: more than " + MAX_PAGES + " pages");
            }
            String key = continuationKey;
            TransactionsPage page = call("GET /accounts/{uid}/transactions", () -> restClient.get()
                    .uri(uri -> transactionsUri(uri, accountUid, dateFrom, to, key))
                    .retrieve()
                    .body(TransactionsPage.class));
            if (page == null) {
                break;
            }
            if (page.transactions() != null) {
                page.transactions().forEach(node -> transactions.add(
                        new RawTransaction(mapper.treeToValue(node, TransactionResource.class), node.toString())));
            }
            continuationKey = page.continuationKey() == null || page.continuationKey().isBlank()
                    ? null : page.continuationKey();
        } while (continuationKey != null);

        log.debug("Fetched {} transaction(s) in {} page(s)", transactions.size(), pages);
        return transactions;
    }

    private static URI transactionsUri(UriBuilder uri, String accountUid, LocalDate from, LocalDate to,
                                                String continuationKey) {
        uri.path("/accounts/{uid}/transactions").queryParam("date_from", from);
        if (to != null) {
            uri.queryParam("date_to", to);
        }
        if (continuationKey != null) {
            uri.queryParam("continuation_key", continuationKey);
        }
        return uri.build(accountUid);
    }

    // ---------------------------------------------------------------- error translation

    private static <T> T call(String operation, Supplier<T> request) {
        try {
            return request.get();
        } catch (RestClientResponseException e) {
            throw translate(operation, e);
        } catch (ResourceAccessException e) {
            // Connection refused, timeout…
            throw new BankUnavailableException("Enable Banking " + operation + " failed: no response", e);
        }
    }

    private static RuntimeException translate(String operation, RestClientResponseException e) {
        int status = e.getStatusCode().value();
        String errorCode = errorCode(e);
        // Set.of(...).contains(null) throws: compare against an empty code instead.
        String code = errorCode == null ? "" : errorCode;
        String message = "Enable Banking " + operation + " failed: HTTP " + status
                + (errorCode == null ? "" : " " + errorCode);
        BankAccessException bankException = null;
        if (status == 429 || RATE_LIMIT_ERRORS.contains(code)) {
            bankException = new BankRateLimitedException(message, e);
        } else if (CONSENT_ERRORS.contains(code)) {
            bankException = new BankConsentExpiredException(message, e);
        } else if (status >= 500 || status == 408 || UNAVAILABLE_ERRORS.contains(code)) {
            bankException = new BankUnavailableException(message, e);
        }
        return bankException != null ? bankException : new EnableBankingApiException(operation, status, errorCode, e);
    }

    /**
     * Reads the text code of an error body.
     *
     * @param e the HTTP error
     * @return the code, or {@code null} if the body is missing or not JSON
     */
    private static String errorCode(RestClientResponseException e) {
        try {
            ErrorResponse body = e.getResponseBodyAs(ErrorResponse.class);
            return body == null ? null : body.error();
        } catch (RuntimeException unreadable) {
            return null;
        }
    }
}
