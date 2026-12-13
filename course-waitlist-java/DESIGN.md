# Design Specification

## Service boundary

`EnrollmentService` is the application service for one configured offering. `EnrollmentController` exposes it as a versioned REST API. Spring Boot Actuator provides health/readiness signals. The service does not include a course catalog, authentication, payment, frontend, or multi-term registration.

## API

Base path: `/api/v1/offerings/{courseId}`. The configured course ID is the only supported offering.

| Method | Path | Behavior |
|---|---|---|
| `POST` | `/enrollments` | Enroll an eligible learner or append them to the waitlist |
| `DELETE` | `/enrollments/{learnerId}` | Drop an enrolled learner and promote eligible waitlisted learners |
| `DELETE` | `/waitlist/{learnerId}` | Cancel a learner's waitlist request without freeing a seat |
| `PUT` | `/waitlist/{learnerId}/prerequisites` | Refresh a waitlisted learner's prerequisite snapshot without changing their position |
| `GET` | `/` | Return capacity, enrolled learners, and FIFO queue state |

Registration returns `201` for a new enrollment, `200` for a waitlist or idempotent duplicate, `422` when prerequisites are missing, and `400` for invalid input. The `422` JSON response lists the missing prerequisite IDs. A missing course, non-enrolled drop, non-waitlisted cancellation, or non-waitlisted prerequisite update returns `404`. Repeating a waitlist cancellation returns `404` with a `NOT_WAITLISTED` result and leaves state unchanged.

## Data model and invariants

- Offering configuration: course ID, positive capacity, and required prerequisite IDs.
- Enrolled learner IDs use an insertion-ordered set.
- The FIFO waitlist uses a deque plus a membership set to prevent duplicates.
- Each active learner's completed prerequisites are kept as an immutable snapshot.
- A learner appears at most once and cannot be both enrolled and waiting.
- Enrollment never exceeds capacity.
- Only learners who completed all configured prerequisites can enroll or join the queue.
- Dropping an enrolled learner creates a seat and promotes the earliest eligible queued learner.
- Cancelling a waitlisted learner removes only that learner and their prerequisite snapshot; it does not release a seat or promote anyone.
- An ineligible queue head is skipped and removed; it does not block the next eligible learner.
- Invalid or repeated enrolled drops and waitlist cancellations return a clear result without changing state.

## Concurrency and persistence

One `ReentrantLock` protects every state-changing operation and snapshot read. Registration, drops/promotions, waitlist cancellations, and prerequisite updates are atomic within this service instance. Focused contention tests cover concurrent drops, mixed mutations, and snapshots while writes are active. This is adequate for the assignment's in-memory fallback, but does not coordinate multiple service replicas.

State is process-local and lost on restart. A production multi-replica service would need durable storage and a transaction or database locking/constraint strategy that preserves capacity and FIFO rules across instances.

## Assumptions and tradeoffs

- The assessment does not prescribe how prerequisites are represented; this service uses prerequisite IDs and requires all configured IDs.
- An ineligible learner is removed when a promotion checks them. They can register again after completing the missing prerequisite and join the tail if the course is still full.
- No starter project or scoring rubric was provided. The minimal implementation is limited to one offering and the listed workflow.
- Actuator liveness/readiness endpoints support cloud platform probes without adding a deployment or cloud-provider dependency.

## Limitations and follow-up risks

- In-memory state is not durable and is unsafe across multiple replicas without shared transactional storage.
- Learner identity and prerequisite data are caller-supplied; production integration would require trusted identity and prerequisite sources.
- Capacity changes, authentication, rate limiting, and audit persistence are outside this bounded feature.
