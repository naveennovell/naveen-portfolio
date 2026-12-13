package com.assessment.coursewaitlist.service;

import com.assessment.coursewaitlist.config.CourseOfferingProperties;
import com.assessment.coursewaitlist.model.CourseSnapshot;
import com.assessment.coursewaitlist.model.EnrollmentResult;
import com.assessment.coursewaitlist.model.ResultCode;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EnrollmentServiceTest {
    @Test
    void eligibleLearnerEnrollsWhenCapacityIsAvailable() {
        EnrollmentService service = service(2, Set.of("CS-100"));
        EnrollmentResult result = service.register(" alice ", Set.of("CS-100"));
        assertEquals(ResultCode.ENROLLED, result.code());
        assertEquals(List.of("alice"), service.snapshot().enrolled());
        assertEquals(1, service.snapshot().seatsAvailable());
    }

    @Test
    void missingPrerequisiteIsRejectedWithoutUsingCapacity() {
        EnrollmentService service = service(1, Set.of("CS-100"));
        EnrollmentResult result = service.register("alice", Set.of());
        assertEquals(ResultCode.INELIGIBLE, result.code());
        assertEquals("alice is missing required prerequisite(s): CS-100.", result.message());
        assertTrue(service.snapshot().enrolled().isEmpty());
        assertTrue(service.snapshot().waitlist().isEmpty());
    }

    @Test
    void fullOfferingAddsEligibleLearnerToWaitlistOnlyOnce() {
        EnrollmentService service = service(1, Set.of());
        service.register("alice", Set.of());
        assertEquals(ResultCode.WAITLISTED, service.register("bob", Set.of()).code());
        assertEquals(ResultCode.ALREADY_WAITLISTED, service.register("bob", Set.of()).code());
        assertEquals(List.of("bob"), service.snapshot().waitlist());
    }

    @Test
    void enrolledDuplicateIsRejectedWithSeatsAvailableAndWhenFull() {
        EnrollmentService service = service(2, Set.of());
        service.register("alice", Set.of());
        CourseSnapshot withOpenSeat = service.snapshot();
        assertEquals(ResultCode.ALREADY_ENROLLED, service.register("alice", Set.of()).code());
        assertEquals(withOpenSeat, service.snapshot());

        service.register("bob", Set.of());
        CourseSnapshot atCapacity = service.snapshot();
        assertEquals(0, atCapacity.seatsAvailable());
        assertEquals(ResultCode.ALREADY_ENROLLED, service.register("alice", Set.of()).code());
        assertEquals(atCapacity, service.snapshot());
    }

    @Test
    void dropPromotesTheEarliestEligibleLearner() {
        EnrollmentService service = service(1, Set.of());
        service.register("alice", Set.of());
        service.register("bob", Set.of());
        service.register("carol", Set.of());
        EnrollmentResult result = service.drop("alice");
        assertEquals(ResultCode.DROPPED, result.code());
        assertEquals(List.of("bob"), result.promoted());
        assertEquals(List.of("bob"), service.snapshot().enrolled());
        assertEquals(List.of("carol"), service.snapshot().waitlist());
    }

    @Test
    void droppingWithEmptyWaitlistReleasesSeatWithoutPromotion() {
        EnrollmentService service = service(1, Set.of());
        service.register("alice", Set.of());

        EnrollmentResult result = service.drop("alice");

        assertEquals(ResultCode.DROPPED, result.code());
        assertTrue(result.promoted().isEmpty());
        assertEquals(1, service.snapshot().seatsAvailable());
        assertTrue(service.snapshot().enrolled().isEmpty());
        assertTrue(service.snapshot().waitlist().isEmpty());
    }

    @Test
    void droppingWaitlistedLearnerDoesNotRemoveThemOrReleaseASeat() {
        EnrollmentService service = service(1, Set.of());
        service.register("alice", Set.of());
        service.register("bob", Set.of());
        CourseSnapshot before = service.snapshot();

        EnrollmentResult result = service.drop("bob");

        assertEquals(ResultCode.NOT_ENROLLED, result.code());
        assertEquals(before, service.snapshot());
        assertEquals(List.of("bob"), service.snapshot().waitlist());
        assertEquals(0, service.snapshot().seatsAvailable());
    }

    @Test
    void ineligibleQueueHeadIsRemovedAndDoesNotBlockNextEligibleLearner() {
        EnrollmentService service = service(1, Set.of("CS-100"));
        service.register("alice", Set.of("CS-100"));
        service.register("bob", Set.of("CS-100"));
        service.register("carol", Set.of("CS-100"));
        service.updateWaitlistedPrerequisites("bob", Set.of());
        EnrollmentResult result = service.drop("alice");
        assertEquals(List.of("carol"), result.promoted());
        assertEquals(List.of("carol"), service.snapshot().enrolled());
        assertTrue(service.snapshot().waitlist().isEmpty());
    }

    @Test
    void prerequisiteUpdatePreservesWaitlistPosition() {
        EnrollmentService service = service(1, Set.of("CS-100"));
        service.register("alice", Set.of("CS-100"));
        service.register("bob", Set.of("CS-100"));
        service.register("carol", Set.of("CS-100"));
        EnrollmentResult result = service.updateWaitlistedPrerequisites("bob", Set.of());
        assertEquals(ResultCode.PREREQUISITES_UPDATED, result.code());
        assertEquals(List.of("bob", "carol"), service.snapshot().waitlist());
    }

    @Test
    void waitlistedLearnerCanCancelWithoutFreeingSeatOrReorderingOthers() {
        EnrollmentService service = service(1, Set.of());
        service.register("alice", Set.of());
        service.register("bob", Set.of());
        service.register("carol", Set.of());

        EnrollmentResult result = service.cancelWaitlist("bob");
        assertEquals(ResultCode.WAITLIST_CANCELLED, result.code());
        assertEquals("bob was removed from the waitlist; no seat was released.", result.message());
        assertEquals(List.of("alice"), service.snapshot().enrolled());
        assertEquals(0, service.snapshot().seatsAvailable());
        assertEquals(List.of("carol"), service.snapshot().waitlist());

        EnrollmentResult drop = service.drop("alice");
        assertEquals(List.of("carol"), drop.promoted());
        assertEquals(List.of("carol"), service.snapshot().enrolled());
    }

    @Test
    void repeatedWaitlistCancellationReturnsNotWaitlistedWithoutChangingState() {
        EnrollmentService service = service(1, Set.of());
        service.register("alice", Set.of());
        service.register("bob", Set.of());

        CourseSnapshot before = service.snapshot();
        assertEquals(ResultCode.INVALID_REQUEST, service.cancelWaitlist(" ").code());
        assertEquals(before, service.snapshot());
        assertEquals(ResultCode.WAITLIST_CANCELLED, service.cancelWaitlist("bob").code());
        CourseSnapshot afterCancellation = service.snapshot();
        EnrollmentResult repeated = service.cancelWaitlist("bob");
        assertEquals(ResultCode.NOT_WAITLISTED, repeated.code());
        assertEquals("bob is not on the waitlist; no state changed.", repeated.message());
        assertEquals(afterCancellation, service.snapshot());
    }

    @Test
    void invalidAndRepeatedDropsLeaveStateUnchanged() {
        EnrollmentService service = service(1, Set.of());
        service.register("alice", Set.of());
        CourseSnapshot before = service.snapshot();
        assertEquals(ResultCode.INVALID_REQUEST, service.drop(" ").code());
        assertEquals(ResultCode.NOT_ENROLLED, service.drop("unknown").code());
        assertEquals(before, service.snapshot());
        assertEquals(ResultCode.DROPPED, service.drop("alice").code());
        CourseSnapshot afterDrop = service.snapshot();
        assertEquals(ResultCode.NOT_ENROLLED, service.drop("alice").code());
        assertEquals(afterDrop, service.snapshot());
    }

    @Test
    void concurrentRegistrationNeverExceedsCapacity() throws Exception {
        EnrollmentService service = service(5, Set.of());
        ExecutorService pool = Executors.newFixedThreadPool(12);
        try {
            List<Future<EnrollmentResult>> futures = new ArrayList<>();
            for (int i = 0; i < 40; i++) {
                String learnerId = "learner-" + i;
                futures.add(pool.submit(() -> service.register(learnerId, Set.of())));
            }
            for (Future<EnrollmentResult> future : futures) future.get();
        } finally {
            pool.shutdownNow();
        }
        CourseSnapshot snapshot = service.snapshot();
        assertEquals(5, snapshot.enrolled().size());
        assertEquals(35, snapshot.waitlist().size());
        Set<String> allLearners = new HashSet<>(snapshot.enrolled());
        allLearners.addAll(snapshot.waitlist());
        Set<String> expectedLearners = new HashSet<>();
        for (int i = 0; i < 40; i++) expectedLearners.add("learner-" + i);
        assertEquals(expectedLearners, allLearners);
    }

    @Test
    void concurrentDuplicateRequestsCreateOneRecord() throws Exception {
        EnrollmentService service = service(1, Set.of());
        ExecutorService pool = Executors.newFixedThreadPool(10);
        try {
            List<Future<EnrollmentResult>> futures = new ArrayList<>();
            for (int i = 0; i < 30; i++) {
                futures.add(pool.submit(() -> service.register("same-learner", Set.of())));
            }
            for (Future<EnrollmentResult> future : futures) future.get();
        } finally {
            pool.shutdownNow();
        }
        assertEquals(List.of("same-learner"), service.snapshot().enrolled());
        assertTrue(service.snapshot().waitlist().isEmpty());
    }

    @Test
    void concurrentDropsPromoteDistinctFifoLearnersWithoutExceedingCapacity() throws Exception {
        EnrollmentService service = service(5, Set.of());
        for (int i = 0; i < 5; i++) service.register("enrolled-" + i, Set.of());
        for (int i = 0; i < 40; i++) service.register("waiting-" + i, Set.of());

        ExecutorService pool = Executors.newFixedThreadPool(8);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<EnrollmentResult>> futures = new ArrayList<>();
            for (int i = 0; i < 5; i++) {
                String learnerId = "enrolled-" + i;
                futures.add(pool.submit(() -> {
                    start.await();
                    return service.drop(learnerId);
                }));
            }
            start.countDown();
            for (Future<EnrollmentResult> future : futures) {
                assertEquals(ResultCode.DROPPED, future.get().code());
            }
        } finally {
            pool.shutdownNow();
        }

        CourseSnapshot snapshot = service.snapshot();
        assertConsistent(snapshot);
        assertEquals(Set.of("waiting-0", "waiting-1", "waiting-2", "waiting-3", "waiting-4"),
                new HashSet<>(snapshot.enrolled()));
        assertEquals(35, snapshot.waitlist().size());
        assertEquals("waiting-5", snapshot.waitlist().get(0));
    }

    @Test
    void concurrentMixedChangesAndSnapshotReadsPreserveStateInvariants() throws Exception {
        EnrollmentService service = service(3, Set.of("CS-100"));
        for (int i = 0; i < 3; i++) service.register("enrolled-" + i, Set.of("CS-100"));
        for (int i = 0; i < 12; i++) service.register("waiting-" + i, Set.of("CS-100"));

        ExecutorService pool = Executors.newFixedThreadPool(16);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < 20; i++) {
                String learnerId = "new-" + i;
                futures.add(pool.submit(() -> {
                    start.await();
                    return service.register(learnerId, Set.of("CS-100"));
                }));
            }
            for (int i = 0; i < 3; i++) {
                String learnerId = "enrolled-" + i;
                futures.add(pool.submit(() -> {
                    start.await();
                    return service.drop(learnerId);
                }));
            }
            for (int i = 0; i < 4; i++) {
                String learnerId = "waiting-" + i;
                futures.add(pool.submit(() -> {
                    start.await();
                    return service.cancelWaitlist(learnerId);
                }));
            }
            for (int i = 4; i < 8; i++) {
                String learnerId = "waiting-" + i;
                futures.add(pool.submit(() -> {
                    start.await();
                    return service.updateWaitlistedPrerequisites(learnerId, Set.of());
                }));
            }
            futures.add(pool.submit(() -> {
                start.await();
                for (int i = 0; i < 500; i++) assertConsistent(service.snapshot());
                return null;
            }));

            start.countDown();
            for (Future<?> future : futures) future.get();
        } finally {
            pool.shutdownNow();
        }

        assertConsistent(service.snapshot());
    }

    @Test
    void offeringRejectsInvalidCapacity() {
        assertThrows(IllegalArgumentException.class,
                () -> new CourseOfferingProperties("CS-101", 0, Set.of()));
        assertThrows(IllegalArgumentException.class,
                () -> new CourseOfferingProperties(" ", 1, Set.of()));
    }

    private static EnrollmentService service(int capacity, Set<String> prerequisites) {
        return new EnrollmentService(new CourseOfferingProperties("CS-101", capacity, prerequisites));
    }

    private static void assertConsistent(CourseSnapshot snapshot) {
        assertTrue(snapshot.enrolled().size() <= snapshot.capacity());
        assertEquals(snapshot.capacity() - snapshot.enrolled().size(), snapshot.seatsAvailable());
        Set<String> enrolled = new HashSet<>(snapshot.enrolled());
        Set<String> waiting = new HashSet<>(snapshot.waitlist());
        assertEquals(snapshot.enrolled().size(), enrolled.size());
        assertEquals(snapshot.waitlist().size(), waiting.size());
        assertTrue(java.util.Collections.disjoint(enrolled, waiting));
    }
}
