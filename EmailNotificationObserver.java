package com.company.buddy.notification;

import com.company.buddy.observer.BuddyAssignedEvent;
import com.company.buddy.observer.NotificationObserver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Concrete Observer — Email channel.
 *
 * Sends two emails on every BuddyAssignedEvent:
 *   1. To the new joiner  → "Welcome! Meet your buddy."
 *   2. To the buddy       → "You've been assigned a new joiner."
 *
 * Uses Spring's JavaMailSender. Configure SMTP in application.properties.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class EmailNotificationObserver implements NotificationObserver {

    private final JavaMailSender mailSender;

    @Override
    public void onBuddyAssigned(BuddyAssignedEvent event) {
        log.info("[EmailObserver] Preparing emails for assignment #{}", event.getAssignmentId());

        NotificationResult joinerResult = sendToNewJoiner(event);
        NotificationResult buddyResult  = sendToBuddy(event);

        List.of(joinerResult, buddyResult)
                .forEach(r -> log.info("[EmailObserver] {}", r));
    }

    // ─── Email to the new joiner ──────────────────────────────────────────────

    private NotificationResult sendToNewJoiner(BuddyAssignedEvent event) {
        String subject = "Welcome to the team! Meet your buddy, " + event.getBuddyName();
        String body = buildNewJoinerEmailBody(event);
        return send(event.getNewJoinerEmail(), subject, body);
    }

    private String buildNewJoinerEmailBody(BuddyAssignedEvent event) {
        String intro = event.getTrigger() == BuddyAssignedEvent.EventTrigger.REASSIGNMENT
                ? "We've updated your buddy assignment."
                : "We're thrilled to have you joining the team!";

        return """
                Hi %s,

                %s

                Your buddy partner is: %s
                They'll be your go-to person for any questions as you settle in —
                whether it's about team processes, tools, or just grabbing a coffee!

                Assignment details:
                  • Buddy:      %s
                  • Department: %s
                  • Assigned:   %s

                Don't hesitate to reach out to %s — they're here to help you thrive.

                Welcome aboard!
                The People Team
                """.formatted(
                event.getNewJoinerName(),
                intro,
                event.getBuddyName(),
                event.getBuddyName(),
                event.getDepartment(),
                event.getAssignedAt(),
                event.getBuddyName()
        );
    }

    // ─── Email to the buddy ───────────────────────────────────────────────────

    private NotificationResult sendToBuddy(BuddyAssignedEvent event) {
        String action = event.getTrigger() == BuddyAssignedEvent.EventTrigger.REASSIGNMENT
                ? "Re-assignment" : "New Assignment";
        String subject = "Buddy " + action + ": Please welcome " + event.getNewJoinerName();
        String body = buildBuddyEmailBody(event);
        return send(event.getBuddyEmail(), subject, body);
    }

    private String buildBuddyEmailBody(BuddyAssignedEvent event) {
        return """
                Hi %s,

                You've been assigned as a buddy partner to a new team member joining us!

                New joiner details:
                  • Name:       %s
                  • Department: %s
                  • Start date: %s

                As their buddy, your role is to help them feel welcome, answer questions,
                and guide them through their first few weeks.

                Please reach out to say hello — a warm welcome makes all the difference!

                Thank you for supporting our team culture.
                The People Team
                """.formatted(
                event.getBuddyName(),
                event.getNewJoinerName(),
                event.getDepartment(),
                event.getAssignedAt().toLocalDate()
        );
    }

    // ─── Shared send logic ────────────────────────────────────────────────────

    private NotificationResult send(String to, String subject, String body) {
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom("people-team@company.com");
            message.setTo(to);
            message.setSubject(subject);
            message.setText(body);
            mailSender.send(message);

            return NotificationResult.builder()
                    .channel(NotificationResult.Channel.EMAIL)
                    .status(NotificationResult.Status.SENT)
                    .recipient(to)
                    .subject(subject)
                    .sentAt(LocalDateTime.now())
                    .build();

        } catch (MailException ex) {
            log.error("[EmailObserver] Failed to send email to {}: {}", to, ex.getMessage());
            return NotificationResult.builder()
                    .channel(NotificationResult.Channel.EMAIL)
                    .status(NotificationResult.Status.FAILED)
                    .recipient(to)
                    .subject(subject)
                    .errorMessage(ex.getMessage())
                    .sentAt(LocalDateTime.now())
                    .build();
        }
    }
}
