package com.assessment.coursewaitlist.service;

import com.assessment.coursewaitlist.config.CourseOfferingProperties;
import com.assessment.coursewaitlist.model.CourseSnapshot;
import com.assessment.coursewaitlist.model.EnrollmentResult;
import com.assessment.coursewaitlist.model.ResultCode;
import org.springframework.stereotype.Service;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.locks.ReentrantLock;

@Service
public class EnrollmentService {

    private final CourseOfferingProperties offering;
    private final Set<String> enrolled = new LinkedHashSet<>();
    private final Deque<String> waitlist = new ArrayDeque<>();
    private final Set<String> waiting = new HashSet<>();
    private final Map<String, Set<String>> completedPrerequisites = new HashMap<>();
    private final ReentrantLock lock = new ReentrantLock();

    public EnrollmentService(CourseOfferingProperties offering) {
        this.offering = offering;
    }

    public EnrollmentResult register(String learnerId, Set<String> completed) {
        String normalizedId = normalizeLearnerId(learnerId);
        if (normalizedId == null) {
            return result(ResultCode.INVALID_REQUEST, "Learner ID must not be blank.");
        }
        Set<String> normalizedCompleted = normalizePrerequisites(completed);
        if (normalizedCompleted == null) {
            return result(ResultCode.INVALID_REQUEST, "Prerequisite IDs must not be blank.");
        }

        lock.lock();
        try {
            if (enrolled.contains(normalizedId)) {
                return result(ResultCode.ALREADY_ENROLLED, normalizedId + " is already enrolled.");
            }
            if (waiting.contains(normalizedId)) {
                return result(ResultCode.ALREADY_WAITLISTED, normalizedId + " is already on the waitlist.");
            }

            completedPrerequisites.put(normalizedId, normalizedCompleted);
            if (!isEligible(normalizedId)) {
                List<String> missing = offering.requiredPrerequisites().stream()
                        .filter(prerequisite -> !normalizedCompleted.contains(prerequisite))
                        .sorted()
                        .toList();
                verifyInvariants();
                return result(
                        ResultCode.INELIGIBLE,
                        normalizedId + " is missing required prerequisite(s): " + String.join(", ", missing) + ".");
            }

            if (enrolled.size() < offering.capacity() && waitlist.isEmpty()) {
                enrolled.add(normalizedId);
                verifyInvariants();
                return result(ResultCode.ENROLLED, normalizedId + " was enrolled.");
            }

            waitlist.addLast(normalizedId);
            waiting.add(normalizedId);
            verifyInvariants();
            return result(ResultCode.WAITLISTED, normalizedId + " joined the end of the waitlist.");
        } finally {
            lock.unlock();
        }
    }

    public EnrollmentResult drop(String learnerId) {
        String normalizedId = normalizeLearnerId(learnerId);
        if (normalizedId == null) {
            return result(ResultCode.INVALID_REQUEST, "Learner ID must not be blank.");
        }

        lock.lock();
        try {
            if (!enrolled.remove(normalizedId)) {
                return result(ResultCode.NOT_ENROLLED, normalizedId + " is not enrolled; no state changed.");
            }
            completedPrerequisites.remove(normalizedId);
            List<String> promoted = promoteAvailable();
            verifyInvariants();
            return new EnrollmentResult(ResultCode.DROPPED, normalizedId + " was dropped.", promoted);
        } finally {
            lock.unlock();
        }
    }

    public EnrollmentResult cancelWaitlist(String learnerId) {
        String normalizedId = normalizeLearnerId(learnerId);
        if (normalizedId == null) {
            return result(ResultCode.INVALID_REQUEST, "Learner ID must not be blank.");
        }

        lock.lock();
        try {
            if (!waiting.remove(normalizedId)) {
                return result(ResultCode.NOT_WAITLISTED,
                        normalizedId + " is not on the waitlist; no state changed.");
            }
            if (!waitlist.remove(normalizedId)) {
                throw new IllegalStateException("Waitlist membership index is inconsistent.");
            }
            completedPrerequisites.remove(normalizedId);
            verifyInvariants();
            return result(ResultCode.WAITLIST_CANCELLED,
                    normalizedId + " was removed from the waitlist; no seat was released.");
        } finally {
            lock.unlock();
        }
    }

    public EnrollmentResult updateWaitlistedPrerequisites(String learnerId, Set<String> completed) {
        String normalizedId = normalizeLearnerId(learnerId);
        if (normalizedId == null) {
            return result(ResultCode.INVALID_REQUEST, "Learner ID must not be blank.");
        }
        Set<String> normalizedCompleted = normalizePrerequisites(completed);
        if (normalizedCompleted == null) {
            return result(ResultCode.INVALID_REQUEST, "Prerequisite IDs must not be blank.");
        }

        lock.lock();
        try {
            if (!waiting.contains(normalizedId)) {
                return result(ResultCode.NOT_WAITLISTED, normalizedId + " is not on the waitlist.");
            }
            completedPrerequisites.put(normalizedId, normalizedCompleted);
            List<String> promoted = promoteAvailable();
            verifyInvariants();
            return new EnrollmentResult(
                    ResultCode.PREREQUISITES_UPDATED,
                    "Prerequisites were updated for " + normalizedId + "; queue position was preserved.",
                    promoted);
        } finally {
            lock.unlock();
        }
    }

    public CourseSnapshot snapshot() {
        lock.lock();
        try {
            return new CourseSnapshot(
                    offering.courseId(),
                    offering.capacity(),
                    offering.capacity() - enrolled.size(),
                    new ArrayList<>(enrolled),
                    new ArrayList<>(waitlist));
        } finally {
            lock.unlock();
        }
    }

    public boolean supportsCourse(String courseId) {
        return offering.courseId().equals(courseId);
    }

    private List<String> promoteAvailable() {
        List<String> promoted = new ArrayList<>();
        while (enrolled.size() < offering.capacity() && !waitlist.isEmpty()) {
            String learnerId = waitlist.removeFirst();
            if (!waiting.remove(learnerId)) {
                throw new IllegalStateException("Waitlist membership index is inconsistent.");
            }
            if (isEligible(learnerId)) {
                enrolled.add(learnerId);
                promoted.add(learnerId);
            }
            // Ineligible entries are removed, so they cannot block later eligible learners.
        }
        return List.copyOf(promoted);
    }

    private boolean isEligible(String learnerId) {
        Set<String> completed = completedPrerequisites.getOrDefault(learnerId, Set.of());
        return completed.containsAll(offering.requiredPrerequisites());
    }

    private static String normalizeLearnerId(String learnerId) {
        if (learnerId == null || learnerId.isBlank()) {
            return null;
        }
        return learnerId.trim();
    }

    private static Set<String> normalizePrerequisites(Set<String> values) {
        if (values == null) {
            return Set.of();
        }
        Set<String> normalized = new LinkedHashSet<>();
        for (String value : values) {
            if (value == null || value.isBlank()) {
                return null;
            }
            normalized.add(value.trim());
        }
        return Collections.unmodifiableSet(normalized);
    }

    private static EnrollmentResult result(ResultCode code, String message) {
        return new EnrollmentResult(code, message, List.of());
    }

    private void verifyInvariants() {
        Set<String> queueIds = new HashSet<>(waitlist);
        if (enrolled.size() > offering.capacity()
                || enrolled.stream().anyMatch(waiting::contains)
                || !queueIds.equals(waiting)
                || waitlist.size() != waiting.size()
                || queueIds.size() != waitlist.size()) {
            throw new IllegalStateException("Enrollment or waitlist invariants were violated.");
        }
    }
}
