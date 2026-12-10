package com.barry.budgetmanagement;

import static org.assertj.core.api.Assertions.assertThat;

import com.barry.budgetmanagement.account.Account;
import com.barry.budgetmanagement.account.AccountRepository;
import com.barry.budgetmanagement.account.BankProvider;
import com.barry.budgetmanagement.categorization.Category;
import com.barry.budgetmanagement.categorization.CategoryKind;
import com.barry.budgetmanagement.categorization.CategoryRepository;
import com.barry.budgetmanagement.categorization.CategorySummary;
import com.barry.budgetmanagement.sync.LastSuccess;
import com.barry.budgetmanagement.sync.SyncRun;
import com.barry.budgetmanagement.sync.SyncRunRepository;
import com.barry.budgetmanagement.sync.SyncStatus;
import com.barry.budgetmanagement.sync.SyncTrigger;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

/**
 * Projections read by the API, against PostgreSQL. All data is invented.
 */
@DataJpaTest
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class ReadQueriesIntegrationTest {

    @Autowired
    CategoryRepository categories;
    @Autowired
    AccountRepository accounts;
    @Autowired
    SyncRunRepository runs;

    @Test
    void categorySummariesKeepRootsAndGiveTheParentOfChildren() {
        Category parent = categories.save(Category.builder().name("Fake parent").kind(CategoryKind.STANDARD).build());
        Category child = categories.save(Category.builder().name("Fake child").parent(parent)
                .kind(CategoryKind.FIXED_CHARGE).build());

        assertThat(categories.findAllSummaries())
                .contains(new CategorySummary(parent.getId(), "Fake parent", CategoryKind.STANDARD, null),
                        new CategorySummary(child.getId(), "Fake child", CategoryKind.FIXED_CHARGE, parent.getId()))
                // The 16 seeded categories are roots too.
                .hasSize(18);
    }

    @Test
    void lastSuccessIgnoresFailedSyncs() {
        Account account = accounts.save(Account.builder().provider(BankProvider.ENABLE_BANKING)
                .externalAccountKey("fake-hash").currency("EUR").build());
        Account neverSynced = accounts.save(Account.builder().provider(BankProvider.ENABLE_BANKING)
                .externalAccountKey("fake-hash-2").currency("EUR").build());
        run(account, "2030-03-10T00:00:00Z", true);
        run(account, "2030-03-10T06:00:00Z", true);
        run(account, "2030-03-10T12:00:00Z", false);
        run(neverSynced, "2030-03-10T12:00:00Z", false);

        assertThat(runs.findLastSuccessPerAccount())
                .containsExactly(new LastSuccess(account.getId(), Instant.parse("2030-03-10T06:00:02Z")));
        assertThat(runs.findTop20ByOrderByStartedAtDesc()).hasSize(4).first()
                .extracting(SyncRun::getStatus).isEqualTo(SyncStatus.FAILED);
    }

    private void run(Account account, String startedAt, boolean success) {
        Instant start = Instant.parse(startedAt);
        SyncRun run = runs.save(SyncRun.builder().account(account).triggerType(SyncTrigger.SCHEDULED)
                .startedAt(start).build());
        if (success) {
            run.succeed(start.plusSeconds(2), 0, 0, 0);
        } else {
            run.fail(SyncStatus.FAILED, start.plusSeconds(2), "Bank unavailable");
        }
        runs.save(run);
    }
}
