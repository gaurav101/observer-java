package com.company.buddy.notification;

import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

/**
 * Value object representing the outcome of a single notification attempt.
 * Used for logging, auditing, and future retry logic.
 */
@Getter
@Builder
public class NotificationResult {

    public enum Channel { EMAIL, SMS }
    public enum Status  { SENT, FAILED, SKIPPED }

    private final Channel channel;
    private final Status status;
    private final String recipient;       // email address or phone number
    private final String subject;         // meaningful for email
    private final String errorMessage;    // populated on failure
    private final LocalDateTime sentAt;

    public boolean isSuccessful() {
        return status == Status.SENT;
    }

    @Override
    public String toString() {
        return "[%s → %s] status=%s %s".formatted(
                channel, recipient, status,
                errorMessage != null ? "| error: " + errorMessage : ""
        );
    }
}
