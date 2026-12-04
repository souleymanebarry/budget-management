package com.barry.budgetmanagement.account;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BankConsentRepository extends JpaRepository<BankConsent, UUID> {
}
