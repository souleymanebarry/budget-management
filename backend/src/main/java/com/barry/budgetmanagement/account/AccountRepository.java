package com.barry.budgetmanagement.account;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AccountRepository extends JpaRepository<Account, UUID> {

    Optional<Account> findByProviderAndExternalAccountKey(BankProvider provider, String externalAccountKey);
}
