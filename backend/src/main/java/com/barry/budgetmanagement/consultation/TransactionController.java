package com.barry.budgetmanagement.consultation;

import com.barry.budgetmanagement.transaction.TransactionStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.data.web.PagedModel;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.annotation.DateTimeFormat.ISO;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Read access to the transactions, with their category. A read model across the transaction and
 * categorization features, hence its own package.
 */
@RestController
@RequestMapping("/api/transactions")
class TransactionController {

    static final int MAX_PAGE_SIZE = 200;

    private final TransactionQueryService queries;

    TransactionController(TransactionQueryService queries) {
        this.queries = queries;
    }

    /**
     * Lists the transactions, most recent first. Every filter is optional; dates are ISO ({@code 2030-03-31}).
     *
     * @return a page of transactions; 400 if the filters contradict each other or the page is out of range
     */
    @GetMapping
    PagedModel<TransactionView> list(@RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate from,
                                     @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate to,
                                     @RequestParam(required = false) UUID categoryId,
                                     @RequestParam(required = false) Boolean uncategorized,
                                     @RequestParam(required = false) TransactionStatus status,
                                     @RequestParam(defaultValue = "0") @Min(0) int page,
                                     @RequestParam(defaultValue = "50") @Min(1) @Max(MAX_PAGE_SIZE) int size) {
        TransactionFilter filter;
        try {
            filter = new TransactionFilter(from, to, categoryId, uncategorized, status);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage(), e);
        }
        return new PagedModel<>(queries.find(filter, page, size));
    }
}
