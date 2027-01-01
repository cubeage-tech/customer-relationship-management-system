package com.company.crm.common.mail;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.mail.MailSenderAutoConfiguration;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.test.util.ReflectionTestUtils;

import java.net.InetAddress;
import java.net.ServerSocket;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/** FR-5.1: with the application's own mail settings, a mail server that never answers can't hold up the user. */
class MailTimeoutTest {

    private final ApplicationContextRunner context = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withConfiguration(AutoConfigurations.of(MailSenderAutoConfiguration.class));

    @Test
    void everyStepHasALimitByDefault() {
        context.run(c -> assertThat(c.getBean(JavaMailSenderImpl.class).getJavaMailProperties())
                .containsEntry("mail.smtp.connectiontimeout", "5000")
                .containsEntry("mail.smtp.timeout", "10000")
                .containsEntry("mail.smtp.writetimeout", "10000"));
    }

    @Test
    void aSilentServerQueuesTheEmailInsteadOfBlocking() throws Exception {
        try (ServerSocket silent = new ServerSocket(0, 5, InetAddress.getLoopbackAddress())) { // accepts, never answers
            context.withPropertyValues("MAIL_HOST=127.0.0.1", "MAIL_PORT=" + silent.getLocalPort(), "MAIL_READ_TIMEOUT_MS=500").run(c -> {
                JavaMailSender sender = c.getBean(JavaMailSender.class);
                MailOutboxRepository outbox = mock(MailOutboxRepository.class);
                MailService mail = new MailService(sender, new MailOutboxService(outbox, sender, mock(ApplicationEventPublisher.class)));
                ReflectionTestUtils.setField(mail, "customerEmailFrom", "crm@crm.test");
                ReflectionTestUtils.setField(mail, "customerEmailReplyTo", "");

                assertTimeoutPreemptively(Duration.ofSeconds(8), () -> assertThatThrownBy(() ->
                        mail.sendCustomerEmail("buyer@crm.test", "Hello", "Body", "<crm.1.a@smartcrm>")).isInstanceOf(MailQueuedException.class));
                verify(outbox).save(any(MailOutboxEntry.class));
            });
        }
    }
}
