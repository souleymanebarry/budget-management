package com.barry.budgetmanagement.categorization;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Read access to the categories.
 */
@RestController
@RequestMapping("/api/categories")
@RequiredArgsConstructor
class CategoryController {

    private final CategoryRepository categories;

    /**
     * @return every category by name, roots and children
     */
    @GetMapping
    List<CategorySummary> list() {
        return categories.findAllSummaries();
    }
}
