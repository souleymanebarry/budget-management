package com.barry.budgetmanagement.recap;

import lombok.NonNull;
import lombok.extern.log4j.Log4j2;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.MailSender;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.stereotype.Component;

/**
 * Sends the recap by email, as plain text, to the single user.
 */
@Log4j2
@Component
class RecapMailer {

    private final ObjectProvider<MailSender> mailSender;
    private final RecapProperties.Mail addresses;

    /**
     * Creates the mailer.
     *
     * @param mailSender the mail sender, only defined when {@code spring.mail.host} is set
     * @param properties sender and recipient
     */
    RecapMailer(ObjectProvider<MailSender> mailSender, RecapProperties properties) {
        this.mailSender = mailSender;
        this.addresses = properties.mail();
    }

    /**
     * Sends one email.
     *
     * @param subject the subject
     * @param body    the plain text body
     * @throws IllegalStateException if no mail server is configured
     * @throws org.springframework.mail.MailException if the mail server refuses or cannot be reached
     */
    void send(@NonNull String subject, @NonNull String body) {
        MailSender sender = mailSender.getIfAvailable();
        if (sender == null) {
            throw new IllegalStateException("No mail server configured: set spring.mail.host");
        }
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(addresses.from());
        message.setTo(addresses.to());
        message.setSubject(subject);
        message.setText(body);
        sender.send(message);
        // Subject only: the body holds amounts, kept out of the logs.
        log.info("Recap email sent: {}", subject);
    }
}
