package com.company.buddy.notification;

import com.company.buddy.observer.BuddyAssignedEvent;
import com.company.buddy.observer.NotificationObserver;
import com.twilio.Twilio;
import com.twilio.rest.api.v2010.account.Message;
import com.twilio.type.PhoneNumber;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Concrete Observer — SMS channel via Twilio.
 *
 * Sends two SMS messages on every BuddyAssignedEvent:
 *   1. To the new joiner  → short welcome with buddy's name
 *   2. To the buddy       → short heads-up with joiner's name
 *
 * SMS is kept brief (under 160 chars each) to stay within a single segment.
 *
 * Configuration (application.properties):
 *   twilio.account-sid=ACxxxxxxxxxxxxxxxx
 *   twilio.auth-token=your_auth_token
 *   twilio.from-number=+1234567890
 */
@Slf4j
@Component
public class SmsNotificationObserver implements NotificationObserver {

    @Value("${twilio.account-sid}")
    private String accountSid;

    @Value("${twilio.auth-token}")
    private String authToken;

    @Value("${twilio.from-number}")
    private String fromNumber;

    @PostConstruct
    public void init() {
        Twilio.init(accountSid, authToken);
        log.info("[SmsObserver] Twilio initialised with from-number {}", fromNumber);
    }

    @Override
    public void onBuddyAssigned(BuddyAssignedEvent event) {
        log.info("[SmsObserver] Preparing SMS for assignment #{}", event.getAssignmentId());

        NotificationResult joinerResult = sendToNewJoiner(event);
        NotificationResult buddyResult  = sendToBuddy(event);

        List.of(joinerResult, buddyResult)
                .forEach(r -> log.info("[SmsObserver] {}", r));
    }

    // ─── SMS to the new joiner ────────────────────────────────────────────────

    private NotificationResult sendToNewJoiner(BuddyAssignedEvent event) {
        String body = "Hi %s! Welcome to %s. Your buddy partner is %s — reach out anytime you need help settling in!"
                .formatted(event.getNewJoinerName(), event.getDepartment(), event.getBuddyName());

        return sendSms(event.getNewJoinerPhone(), body);
    }

    // ─── SMS to the buddy ─────────────────────────────────────────────────────

    private NotificationResult sendToBuddy(BuddyAssignedEvent event) {
        String action = event.getTrigger() == BuddyAssignedEvent.EventTrigger.REASSIGNMENT
                ? "re-assigned" : "assigned";

        String body = "Hi %s! You've been %s as buddy to %s (%s). Please give them a warm welcome!"
                .formatted(event.getBuddyName(), action, event.getNewJoinerName(), event.getDepartment());

        return sendSms(event.getBuddyPhone(), body);
    }

    // ─── Shared send logic ────────────────────────────────────────────────────

    private NotificationResult sendSms(String toPhone, String body) {

        // Skip if phone number not configured for this employee
        if (!StringUtils.hasText(toPhone)) {
            log.warn("[SmsObserver] Phone number missing — skipping SMS.");
            return NotificationResult.builder()
                    .channel(NotificationResult.Channel.SMS)
                    .status(NotificationResult.Status.SKIPPED)
                    .recipient("unknown")
                    .errorMessage("Phone number not set for employee")
                    .sentAt(LocalDateTime.now())
                    .build();
        }

        try {
            Message message = Message.creator(
                    new PhoneNumber(toPhone),
                    new PhoneNumber(fromNumber),
                    body
            ).create();

            log.info("[SmsObserver] SMS sent. SID={}", message.getSid());
            return NotificationResult.builder()
                    .channel(NotificationResult.Channel.SMS)
                    .status(NotificationResult.Status.SENT)
                    .recipient(toPhone)
                    .sentAt(LocalDateTime.now())
                    .build();

        } catch (Exception ex) {
            log.error("[SmsObserver] Failed to send SMS to {}: {}", toPhone, ex.getMessage());
            return NotificationResult.builder()
                    .channel(NotificationResult.Channel.SMS)
                    .status(NotificationResult.Status.FAILED)
                    .recipient(toPhone)
                    .errorMessage(ex.getMessage())
                    .sentAt(LocalDateTime.now())
                    .build();
        }
    }
}
