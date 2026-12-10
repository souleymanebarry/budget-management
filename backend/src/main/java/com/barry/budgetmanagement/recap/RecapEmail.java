package com.barry.budgetmanagement.recap;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import lombok.NonNull;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.MessageSource;
import org.springframework.context.support.AbstractApplicationContext;
import org.springframework.stereotype.Component;

/**
 * Writes the recap email as plain text, with texts from {@code messages.properties}.
 */
@Component
class RecapEmail {

    /**
     * Language of the single user. Fixed: the recap is not an answer to a request, it will be sent by a
     * scheduled task (#41).
     */
    private static final Locale LOCALE = Locale.FRENCH;

    /**
     * Indentation of the category lines, kept here: a properties file drops the leading spaces of a value.
     */
    private static final String INDENT = "  ";

    private final MessageSource messages;

    /**
     * Creates the writer.
     *
     * @param messages source of the texts, named because the application context is a {@link MessageSource} too
     */
    RecapEmail(@Qualifier(AbstractApplicationContext.MESSAGE_SOURCE_BEAN_NAME) MessageSource messages) {
        this.messages = messages;
    }

    /**
     * Returns the subject: the week and its total.
     *
     * @param recap the recap
     * @return the subject
     */
    String subject(@NonNull WeeklyRecap recap) {
        return text("recap.subject", date(recap.week().monday()), date(recap.week().sunday()),
                recap.total());
    }

    /**
     * Returns the body: total and top category first, then each section with its categories.
     *
     * @param recap the recap
     * @return the plain text body
     */
    String body(@NonNull WeeklyRecap recap) {
        List<String> lines = new ArrayList<>();
        lines.add(text("recap.week", date(recap.week().monday()), date(recap.week().sunday())));
        lines.add("");
        lines.add(text("recap.total", recap.total()));
        WeeklyRecap.CategorySpending top = recap.topCategory();
        lines.add(top == null ? text("recap.nothing-spent") : text("recap.top-category", top.name(), top.amount()));
        lines.add("");
        lines.add(text("recap.variable", recap.variable().total()));
        addCategories(lines, recap.variable());
        if (recap.uncategorized().count() > 0) {
            lines.add(INDENT + text("recap.uncategorized", recap.uncategorized().amount(), recap.uncategorized().count()));
        }
        lines.add(text("recap.fixed-charges", recap.fixedCharges().total()));
        addCategories(lines, recap.fixedCharges());
        lines.add(text("recap.subscriptions", recap.subscriptions().total()));
        addCategories(lines, recap.subscriptions());
        lines.add("");
        lines.add(text("recap.footer"));
        return String.join("\n", lines) + "\n";
    }

    private void addCategories(List<String> lines, WeeklyRecap.Section section) {
        section.categories().forEach(category -> lines.add(INDENT + text("recap.category", category.name(), category.amount())));
    }

    private String date(LocalDate day) {
        return day.format(DateTimeFormatter.ofPattern(text("recap.date-pattern"), LOCALE));
    }

    private String text(String key, Object... args) {
        return messages.getMessage(key, args, LOCALE);
    }
}
