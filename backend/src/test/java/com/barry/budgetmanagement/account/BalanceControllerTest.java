package com.barry.budgetmanagement.account;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.SneakyThrows;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

// The consent advice needs beans outside this slice.
@WebMvcTest(value = BalanceController.class, excludeFilters = @ComponentScan.Filter(type = FilterType.REGEX,
        pattern = "com\\.barry\\.budgetmanagement\\.consent\\..*"))
class BalanceControllerTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    AccountRepository accounts;
    @MockitoBean
    BalanceRepository balances;

    @Test
    @SneakyThrows
    void listsLatestBalanceOfAccountsThatHaveOne() {
        Account withBalance = account("00000000-0000-7000-8000-000000000001");
        Account withoutBalance = account("00000000-0000-7000-8000-000000000002");
        Balance balance = mock(Balance.class);
        when(balance.getBalanceType()).thenReturn("XPCD");
        when(balance.getAmount()).thenReturn(new BigDecimal("1234.56"));
        when(balance.getCurrency()).thenReturn("EUR");
        when(balance.getObservedAt()).thenReturn(Instant.parse("2030-03-10T10:00:00Z"));
        when(accounts.findAll()).thenReturn(List.of(withBalance, withoutBalance));
        when(balances.findFirstByAccountOrderByObservedAtDesc(withBalance)).thenReturn(Optional.of(balance));
        when(balances.findFirstByAccountOrderByObservedAtDesc(withoutBalance)).thenReturn(Optional.empty());

        mvc.perform(get("/api/balances"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].accountId").value("00000000-0000-7000-8000-000000000001"))
                .andExpect(jsonPath("$[0].accountName").value("Fake account"))
                .andExpect(jsonPath("$[0].amount").value(1234.56))
                .andExpect(jsonPath("$[0].observedAt").value("2030-03-10T10:00:00Z"));
    }

    private static Account account(String id) {
        Account account = mock(Account.class);
        when(account.getId()).thenReturn(UUID.fromString(id));
        when(account.getDisplayName()).thenReturn("Fake account");
        return account;
    }
}
