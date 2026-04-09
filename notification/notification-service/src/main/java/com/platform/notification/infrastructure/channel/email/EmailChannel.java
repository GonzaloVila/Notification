package com.platform.notification.infrastructure.channel.email;

import com.platform.notification.domain.notification.Notification;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.retry.annotation.Backoff;
import org.springframework.retry.annotation.Recover;
import org.springframework.retry.annotation.Retryable;
import org.springframework.stereotype.Component;

/**
 * Sends email notifications via SMTP (Mailtrap in dev, real provider in prod).
 * Spring Retry handles transient SMTP failures with exponential back-off.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class EmailChannel {

    private final JavaMailSender mailSender;

    @Value("${app.mail.from}")
    private String fromAddress;

    @Value("${app.mail.from-name}")
    private String fromName;

    @Retryable(
        retryFor = Exception.class,
        maxAttempts = 3,
        backoff = @Backoff(delay = 2000, multiplier = 2.0)
    )
    public void send(Notification notification) {
        log.info("Sending email to [{}] subject [{}]", notification.getRecipient(), notification.getSubject());

        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(String.format("%s <%s>", fromName, fromAddress));
        message.setTo(notification.getRecipient());
        message.setSubject(notification.getSubject());
        message.setText(buildEmailBody(notification));

        mailSender.send(message);
        log.info("Email sent successfully to [{}]", notification.getRecipient());
    }

    @Recover
    public void recover(Exception ex, Notification notification) {
        log.error("All email retry attempts exhausted for notification [{}]: {}",
                notification.getId(), ex.getMessage());
        throw new EmailDeliveryException("Email delivery failed after retries: " + ex.getMessage(), ex);
    }

    private String buildEmailBody(Notification notification) {
        String eventType = notification.getEventType();

        if ("UserRegisteredEvent".equals(eventType)) {
            return buildWelcomeEmail(notification);
        } else if ("PasswordChangedEvent".equals(eventType)) {
            return buildPasswordChangedEmail(notification);
        }

        return "You have a new notification from the platform.\n\nDetails:\n" + notification.getPayload();
    }

    private String buildWelcomeEmail(Notification notification) {
        return """
                Welcome to Notification Platform!

                Your account has been created successfully.

                You can now log in and start using the platform.

                If you didn't create this account, please contact support immediately.

                Best regards,
                The Platform Team
                """;
    }

    private String buildPasswordChangedEmail(Notification notification) {
        return """
                Security Notice: Password Changed

                Your account password was recently changed.

                If you made this change, no action is required.

                If you did NOT make this change, please contact support immediately
                and secure your account.

                Best regards,
                The Platform Team
                """;
    }
}
