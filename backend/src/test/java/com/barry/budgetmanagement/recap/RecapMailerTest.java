package com.barry.budgetmanagement.recap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.mail.MailSender;
import org.springframework.mail.SimpleMailMessage;

class RecapMailerTest {

    private static final RecapProperties PROPERTIES =
            new RecapProperties(new RecapProperties.Mail("budget@example.test", "me@example.test"));

    @Test
    void sendsPlainTextFromAndToTheConfiguredAddresses() {
        MailSender sender = mock(MailSender.class);
        RecapMailer mailer = new RecapMailer(providerOf(sender), PROPERTIES);

        mailer.send("Récap de la semaine", "Total : 12,34 €");

        ArgumentCaptor<SimpleMailMessage> sent = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(sender).send(sent.capture());
        assertThat(sent.getValue().getFrom()).isEqualTo("budget@example.test");
        assertThat(sent.getValue().getTo()).containsExactly("me@example.test");
        assertThat(sent.getValue().getSubject()).isEqualTo("Récap de la semaine");
        assertThat(sent.getValue().getText()).isEqualTo("Total : 12,34 €");
    }

    @Test
    void refusesToSendWithoutMailServer() {
        RecapMailer mailer = new RecapMailer(new StaticListableBeanFactory().getBeanProvider(MailSender.class),
                PROPERTIES);

        assertThatIllegalStateException().isThrownBy(() -> mailer.send("Sujet", "Corps"))
                .withMessageContaining("spring.mail.host");
    }

    private static ObjectProvider<MailSender> providerOf(MailSender sender) {
        StaticListableBeanFactory beans = new StaticListableBeanFactory();
        beans.addBean("mailSender", sender);
        return beans.getBeanProvider(MailSender.class);
    }
}
