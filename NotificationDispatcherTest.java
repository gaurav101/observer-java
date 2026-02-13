package com.company.buddy.observer;

import com.company.buddy.model.BuddyAssignment;
import com.company.buddy.model.Employee;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NotificationDispatcherTest {

    @Mock
    private NotificationObserver observerOne;

    @Mock
    private NotificationObserver observerTwo;

    private NotificationDispatcher dispatcher;
    private BuddyAssignedEvent event;

    @BeforeEach
    void setUp() {
        dispatcher = new NotificationDispatcher(List.of(observerOne, observerTwo));

        Employee joiner = Employee.builder()
                .id(1L).name("Alice New").email("alice@company.com").phone("+10000000001")
                .role("Engineer").department("Engineering")
                .joiningDate(LocalDate.now())
                .status(Employee.EmployeeStatus.ONBOARDING)
                .employeeType(Employee.EmployeeType.NEW_JOINER)
                .build();

        Employee buddy = Employee.builder()
                .id(2L).name("Bob Senior").email("bob@company.com").phone("+10000000002")
                .role("Senior Engineer").department("Engineering")
                .joiningDate(LocalDate.now().minusYears(2))
                .status(Employee.EmployeeStatus.ACTIVE)
                .employeeType(Employee.EmployeeType.REGULAR)
                .build();

        BuddyAssignment assignment = BuddyAssignment.builder()
                .id(10L).newJoiner(joiner).buddy(buddy)
                .assignedAt(LocalDateTime.now())
                .status(BuddyAssignment.AssignmentStatus.ACTIVE)
                .build();

        event = new BuddyAssignedEvent(this, assignment, BuddyAssignedEvent.EventTrigger.INITIAL_ASSIGNMENT);
    }

    @Test
    @DisplayName("Dispatcher should notify all registered observers")
    void shouldNotifyAllObservers() {
        dispatcher.dispatch(event);

        verify(observerOne, times(1)).onBuddyAssigned(event);
        verify(observerTwo, times(1)).onBuddyAssigned(event);
    }

    @Test
    @DisplayName("Dispatcher should continue notifying remaining observers if one throws")
    void shouldContinueWhenOneObserverFails() {
        doThrow(new RuntimeException("Email server down"))
                .when(observerOne).onBuddyAssigned(event);

        // Should not throw — exception is caught and logged internally
        dispatcher.dispatch(event);

        // observerTwo must still be called despite observerOne failing
        verify(observerTwo, times(1)).onBuddyAssigned(event);
    }

    @Test
    @DisplayName("Event carries correct assignment details")
    void eventShouldCarryCorrectDetails() {
        org.assertj.core.api.Assertions.assertThat(event.getNewJoinerName()).isEqualTo("Alice New");
        org.assertj.core.api.Assertions.assertThat(event.getBuddyName()).isEqualTo("Bob Senior");
        org.assertj.core.api.Assertions.assertThat(event.getDepartment()).isEqualTo("Engineering");
        org.assertj.core.api.Assertions.assertThat(event.getTrigger())
                .isEqualTo(BuddyAssignedEvent.EventTrigger.INITIAL_ASSIGNMENT);
    }

    @Test
    @DisplayName("Dispatcher works with zero observers registered")
    void shouldHandleEmptyObserverList() {
        NotificationDispatcher emptyDispatcher = new NotificationDispatcher(List.of());

        // Must not throw
        org.assertj.core.api.Assertions.assertThatNoException()
                .isThrownBy(() -> emptyDispatcher.dispatch(event));
    }
}
