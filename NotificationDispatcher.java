package com.company.buddy.observer;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * The Subject / Event Dispatcher in the Observer pattern.
 *
 * Responsibilities:
 *  - Holds a reference to ALL registered NotificationObserver beans
 *  - Listens for BuddyAssignedEvent via Spring's @EventListener
 *  - Fans the event out to every observer in order
 *  - Runs @Async so notifications never block the HTTP response
 *
 * Spring auto-discovers every NotificationObserver @Component and
 * injects them here — no manual registration needed.
 */
@Slf4j
@Component
public class NotificationDispatcher {

    private final List<NotificationObserver> observers;

    public NotificationDispatcher(List<NotificationObserver> observers) {
        this.observers = observers;
        log.info("NotificationDispatcher initialised with {} observer(s): {}",
                observers.size(),
                observers.stream()
                        .map(o -> o.getClass().getSimpleName())
                        .toList()
        );
    }

    /**
     * Receives the BuddyAssignedEvent after the DB transaction commits,
     * then notifies every registered observer.
     *
     * @Async ensures this runs on a separate thread pool —
     * the REST response is returned to the caller immediately.
     */
    @Async
    @EventListener
    public void dispatch(BuddyAssignedEvent event) {
        log.info("[Dispatcher] Received BuddyAssignedEvent for assignment #{} (trigger={})",
                event.getAssignmentId(), event.getTrigger());

        for (NotificationObserver observer : observers) {
            try {
                observer.onBuddyAssigned(event);
            } catch (Exception ex) {
                // One failing observer must never block the rest
                log.error("[Dispatcher] Observer '{}' threw an exception — skipping.",
                        observer.getClass().getSimpleName(), ex);
            }
        }
    }
}
