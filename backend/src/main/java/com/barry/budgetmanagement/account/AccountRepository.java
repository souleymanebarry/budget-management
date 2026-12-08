package com.barry.budgetmanagement.account;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface AccountRepository extends JpaRepository<Account, UUID> {

    Optional<Account> findByProviderAndExternalAccountKey(BankProvider provider, String externalAccountKey);

    /**
     * Finds the accounts that can be synchronized: attached to an active consent that has not ended.
     *
     * @param now current time
     * @return the accounts, with their consent loaded
     */
    @Query("""
            select a from Account a join fetch a.consent c
            where c.status = com.barry.budgetmanagement.account.ConsentStatus.ACTIVE
              and c.validUntil > :now and a.externalAccountId is not null
            order by a.createdAt
            """)
    List<Account> findSyncable(Instant now);

    /**
     * Reads an account and locks its row until the end of the transaction, so that two syncs of the same
     * account write one after the other.
     *
     * @param id account id
     * @return the locked account
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Account a where a.id = :id")
    Optional<Account> findAndLockById(UUID id);
}
