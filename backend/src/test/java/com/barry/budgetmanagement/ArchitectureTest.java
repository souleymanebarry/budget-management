package com.barry.budgetmanagement;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/**
 * Architecture rules from AGENTS.md, checked at each build.
 */
@AnalyzeClasses(packages = "com.barry.budgetmanagement", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    /**
     * Adding or changing a bank must not touch anything outside its adapter package.
     */
    @ArchTest
    static final ArchRule enableBankingTypesStayInTheirAdapter = noClasses()
            .that().resideOutsideOfPackage("..bank.enablebanking..")
            .should().dependOnClassesThat().resideInAPackage("..bank.enablebanking..")
            .as("No Enable Banking type outside the bank.enablebanking package");

    /**
     * Bank adapters only fetch data: storing it is the job of the sync.
     */
    @ArchTest
    static final ArchRule bankAdaptersDoNotTouchPersistence = noClasses()
            .that().resideInAPackage("..bank..")
            .should().dependOnClassesThat().resideInAnyPackage("jakarta.persistence..", "org.springframework.data..")
            .as("Bank adapters do not depend on JPA or Spring Data");
}
