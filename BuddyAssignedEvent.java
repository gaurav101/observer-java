package com.company.buddy.observer;

import com.company.buddy.model.BuddyAssignment;
import lombok.Getter;
import org.springframework.context.ApplicationEvent;

import java.time.LocalDateTime;

/**
 * Domain event published whenever a buddy is successfully assigned to a new joiner.
 *
 * Observers (listeners) react to this event independently —
 * the BuddyService has zero knowledge of how notifications are delivered.
 *
 * Extends Spring's ApplicationEvent to plug into the built-in
 * ApplicationEventPublisher / @EventListener mechanism.
 */
@Getter
public class BuddyAssignedEvent extends ApplicationEvent {

    private final Long assignmentId;
    private final String newJoinerName;
    private final String newJoinerEmail;
    private final String newJoinerPhone;
    private final String buddyName;
    private final String buddyEmail;
    private final String buddyPhone;
    private final String department;
    private final LocalDateTime assignedAt;
    private final EventTrigger trigger; // Was this a fresh assign or a reassign?

    public BuddyAssignedEvent(Object source, BuddyAssignment assignment, EventTrigger trigger) {
        super(source);
        this.assignmentId   = assignment.getId();
        this.newJoinerName  = assignment.getNewJoiner().getName();
        this.newJoinerEmail = assignment.getNewJoiner().getEmail();
        this.newJoinerPhone = assignment.getNewJoiner().getPhone();
        this.buddyName      = assignment.getBuddy().getName();
        this.buddyEmail     = assignment.getBuddy().getEmail();
        this.buddyPhone     = assignment.getBuddy().getPhone();
        this.department     = assignment.getNewJoiner().getDepartment();
        this.assignedAt     = assignment.getAssignedAt();
        this.trigger        = trigger;
    }

    public enum EventTrigger {
        INITIAL_ASSIGNMENT,  // First time a buddy is assigned
        REASSIGNMENT         // A previous buddy was replaced
    }
}
