package com.barry.budgetmanagement.categorization;

import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.mapping;
import static java.util.stream.Collectors.toSet;
import static org.assertj.core.api.Assertions.assertThat;

import com.barry.budgetmanagement.TestcontainersConfiguration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

/**
 * Initial categories loaded by the Liquibase migration.
 */
@DataJpaTest
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class CategorySeedIntegrationTest {

    @Autowired
    CategoryRepository categories;

    @Test
    void migrationLoadsFlatInitialCategories() {
        List<Category> seeded = categories.findAll();

        assertThat(seeded).hasSize(16).allSatisfy(category -> assertThat(category.getParent()).isNull());
        Map<CategoryKind, Set<String>> namesByKind = seeded.stream()
                .collect(groupingBy(Category::getKind, mapping(Category::getName, toSet())));
        assertThat(namesByKind).containsOnly(
                Map.entry(CategoryKind.STANDARD, Set.of("Courses", "Restaurants", "Transport", "Santé", "Loisirs",
                        "Shopping", "Frais bancaires", "Divers")),
                Map.entry(CategoryKind.FIXED_CHARGE, Set.of("Logement", "Énergie", "Assurances", "Impôts", "Télécom")),
                Map.entry(CategoryKind.SUBSCRIPTION, Set.of("Abonnements")),
                Map.entry(CategoryKind.INTERNAL_TRANSFER, Set.of("Virements internes")),
                Map.entry(CategoryKind.INCOME, Set.of("Revenus")));
    }
}
