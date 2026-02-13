package com.company.buddy.service;

import com.company.buddy.dto.BuddyDto;
import com.company.buddy.exception.BuddySystemException;
import com.company.buddy.exception.ResourceNotFoundException;
import com.company.buddy.model.BuddyAssignment;
import com.company.buddy.model.Employee;
import com.company.buddy.observer.BuddyAssignedEvent;
import com.company.buddy.repository.BuddyAssignmentRepository;
import com.company.buddy.repository.EmployeeRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Random;

@Slf4j
@Service
@RequiredArgsConstructor
public class BuddyService {

    private final EmployeeRepository employeeRepository;
    private final BuddyAssignmentRepository assignmentRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final Random random = new Random();

    // ─── Register a new employee ─────────────────────────────────────────────

    @Transactional
    public BuddyDto.EmployeeResponse registerEmployee(BuddyDto.EmployeeRequest request) {

        // Prevent duplicate registrations
        if (employeeRepository.findByEmail(request.getEmail()).isPresent()) {
            throw new BuddySystemException("An employee with email '" + request.getEmail() + "' already exists.");
        }

        Employee.EmployeeStatus initialStatus = request.getEmployeeType() == Employee.EmployeeType.NEW_JOINER
                ? Employee.EmployeeStatus.ONBOARDING
                : Employee.EmployeeStatus.ACTIVE;

        Employee employee = Employee.builder()
                .name(request.getName())
                .email(request.getEmail())
                .role(request.getRole())
                .department(request.getDepartment())
                .joiningDate(request.getJoiningDate())
                .status(initialStatus)
                .employeeType(request.getEmployeeType())
                .build();

        Employee saved = employeeRepository.save(employee);
        log.info("Registered new employee: {} ({})", saved.getName(), saved.getEmployeeType());
        return toEmployeeResponse(saved);
    }

    // ─── Randomly assign a buddy to a new joiner ─────────────────────────────

    @Transactional
    public BuddyDto.AssignmentResponse assignBuddy(Long newJoinerId) {
        return assignBuddy(newJoinerId, BuddyAssignedEvent.EventTrigger.INITIAL_ASSIGNMENT);
    }

    @Transactional
    public BuddyDto.AssignmentResponse assignBuddy(Long newJoinerId, BuddyAssignedEvent.EventTrigger trigger) {

        Employee newJoiner = findEmployeeById(newJoinerId);

        // Guard: only NEW_JOINER employees need a buddy
        if (newJoiner.getEmployeeType() != Employee.EmployeeType.NEW_JOINER) {
            throw new BuddySystemException("Employee '" + newJoiner.getName() + "' is not a new joiner.");
        }

        // Guard: don't re-assign if one is already active
        assignmentRepository
                .findByNewJoinerIdAndStatus(newJoinerId, BuddyAssignment.AssignmentStatus.ACTIVE)
                .ifPresent(existing -> {
                    throw new BuddySystemException(
                            "New joiner already has an active buddy: " + existing.getBuddy().getName()
                    );
                });

        // Pick a random available buddy (ACTIVE REGULAR employees with no current assignment)
        List<Employee> availableBuddies = employeeRepository.findAvailableBuddies();
        if (availableBuddies.isEmpty()) {
            throw new BuddySystemException(
                    "No available buddies at the moment. All active employees are currently assigned."
            );
        }

        Employee selectedBuddy = availableBuddies.get(random.nextInt(availableBuddies.size()));

        BuddyAssignment assignment = BuddyAssignment.builder()
                .newJoiner(newJoiner)
                .buddy(selectedBuddy)
                .assignedAt(LocalDateTime.now())
                .status(BuddyAssignment.AssignmentStatus.ACTIVE)
                .build();

        BuddyAssignment saved = assignmentRepository.save(assignment);
        log.info("Assigned buddy '{}' to new joiner '{}'", selectedBuddy.getName(), newJoiner.getName());

        // ── Fire Observer event — all notification channels react independently ──
        eventPublisher.publishEvent(new BuddyAssignedEvent(this, saved, trigger));

        return toAssignmentResponse(saved,
                "Buddy successfully assigned! " + selectedBuddy.getName() + " will help " + newJoiner.getName() + " get settled in."
        );
    }

    // ─── Reassign buddy (e.g., original buddy is unavailable) ────────────────

    @Transactional
    public BuddyDto.AssignmentResponse reassignBuddy(Long newJoinerId) {

        // Mark the existing assignment as REASSIGNED
        BuddyAssignment existing = assignmentRepository
                .findByNewJoinerIdAndStatus(newJoinerId, BuddyAssignment.AssignmentStatus.ACTIVE)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No active buddy assignment found for new joiner ID: " + newJoinerId
                ));

        existing.setStatus(BuddyAssignment.AssignmentStatus.REASSIGNED);
        assignmentRepository.save(existing);
        log.info("Marked previous buddy assignment as REASSIGNED for joiner ID {}", newJoinerId);

        // Now assign a fresh buddy with REASSIGNMENT trigger so observers can tailor their messages
        return assignBuddy(newJoinerId, BuddyAssignedEvent.EventTrigger.REASSIGNMENT);
    }

    // ─── Complete onboarding ──────────────────────────────────────────────────

    @Transactional
    public BuddyDto.AssignmentResponse completeOnboarding(Long newJoinerId) {

        BuddyAssignment assignment = assignmentRepository
                .findByNewJoinerIdAndStatus(newJoinerId, BuddyAssignment.AssignmentStatus.ACTIVE)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No active buddy assignment found for new joiner ID: " + newJoinerId
                ));

        assignment.setStatus(BuddyAssignment.AssignmentStatus.COMPLETED);
        assignmentRepository.save(assignment);

        // Graduate the new joiner to a regular ACTIVE employee
        Employee joiner = assignment.getNewJoiner();
        joiner.setStatus(Employee.EmployeeStatus.ACTIVE);
        joiner.setEmployeeType(Employee.EmployeeType.REGULAR);
        employeeRepository.save(joiner);

        log.info("Onboarding completed for '{}'. They are now a full team member.", joiner.getName());
        return toAssignmentResponse(assignment,
                joiner.getName() + " has completed onboarding and is now a full team member!"
        );
    }

    // ─── Queries ──────────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<BuddyDto.AssignmentResponse> getAllActiveAssignments() {
        return assignmentRepository.findByStatus(BuddyAssignment.AssignmentStatus.ACTIVE)
                .stream()
                .map(a -> toAssignmentResponse(a, null))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<BuddyDto.AssignmentResponse> getAssignmentsForBuddy(Long buddyId) {
        findEmployeeById(buddyId); // validate buddy exists
        return assignmentRepository.findByBuddyId(buddyId)
                .stream()
                .map(a -> toAssignmentResponse(a, null))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<BuddyDto.EmployeeResponse> getAllAvailableBuddies() {
        return employeeRepository.findAvailableBuddies()
                .stream()
                .map(this::toEmployeeResponse)
                .toList();
    }

    // ─── Mappers ──────────────────────────────────────────────────────────────

    private Employee findEmployeeById(Long id) {
        return employeeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found with ID: " + id));
    }

    private BuddyDto.EmployeeResponse toEmployeeResponse(Employee e) {
        return BuddyDto.EmployeeResponse.builder()
                .id(e.getId())
                .name(e.getName())
                .email(e.getEmail())
                .role(e.getRole())
                .department(e.getDepartment())
                .joiningDate(e.getJoiningDate())
                .status(e.getStatus())
                .employeeType(e.getEmployeeType())
                .build();
    }

    private BuddyDto.AssignmentResponse toAssignmentResponse(BuddyAssignment a, String message) {
        return BuddyDto.AssignmentResponse.builder()
                .assignmentId(a.getId())
                .newJoiner(toEmployeeResponse(a.getNewJoiner()))
                .buddy(toEmployeeResponse(a.getBuddy()))
                .assignedAt(a.getAssignedAt())
                .status(a.getStatus())
                .message(message)
                .build();
    }
}
