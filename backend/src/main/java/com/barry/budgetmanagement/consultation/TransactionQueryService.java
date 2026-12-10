package com.barry.budgetmanagement.consultation;

import com.barry.budgetmanagement.categorization.TransactionCategory;
import com.barry.budgetmanagement.categorization.TransactionCategoryRepository;
import com.barry.budgetmanagement.transaction.BankTransaction;
import com.barry.budgetmanagement.transaction.BankTransactionRepository;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lists the transactions with their category: two queries per page, whatever its size.
 */
@Service
@RequiredArgsConstructor
class TransactionQueryService {

    /**
     * Most recent first; created_at then id keep the order stable within a day.
     */
    static final Sort ORDER = Sort.by(Sort.Order.desc("bookingDate"), Sort.Order.desc("createdAt"),
            Sort.Order.desc("id"));

    private final BankTransactionRepository transactions;
    private final TransactionCategoryRepository assignments;

    @Transactional(readOnly = true)
    Page<TransactionView> find(TransactionFilter filter, int page, int size) {
        Page<BankTransaction> found = transactions.findAll(TransactionSpecifications.of(filter),
                PageRequest.of(page, size, ORDER));
        Map<UUID, TransactionCategory> categories = assignments
                .findByTransactionIdIn(found.map(BankTransaction::getId).getContent()).stream()
                .collect(Collectors.toMap(TransactionCategory::getTransactionId, Function.identity()));
        return found.map(transaction -> TransactionView.of(transaction, categories.get(transaction.getId())));
    }
}
