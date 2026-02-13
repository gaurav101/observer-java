package com.company.buddy.observer;

/**
 * Observer interface — every notification channel (Email, SMS, Slack, etc.)
 * implements this contract.
 *
 * The pattern:
 *   Subject  → BuddyService (publishes BuddyAssignedEvent)
 *   Observer → NotificationObserver (each concrete channel)
 *
 * Adding a new channel = add a new class implementing this interface.
 * Zero changes needed in BuddyService or any other observer.
 */
public interface NotificationObserver {

    /**
     * Called by the event dispatcher when a buddy is assigned.
     * Each observer decides independently what to do with the event.
     *
     * @param event the rich domain event carrying all assignment details
     */
    void onBuddyAssigned(BuddyAssignedEvent event);
}
