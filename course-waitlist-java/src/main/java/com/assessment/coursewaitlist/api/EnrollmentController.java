package com.assessment.coursewaitlist.api;

import com.assessment.coursewaitlist.model.CourseSnapshot;
import com.assessment.coursewaitlist.model.EnrollmentResult;
import com.assessment.coursewaitlist.model.ResultCode;
import com.assessment.coursewaitlist.service.EnrollmentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Set;

@RestController
@RequestMapping("/api/v1/offerings/{courseId}")
public class EnrollmentController {
    private final EnrollmentService enrollmentService;

    public EnrollmentController(EnrollmentService enrollmentService) {
        this.enrollmentService = enrollmentService;
    }

    @PostMapping("/enrollments")
    public ResponseEntity<EnrollmentResult> register(
            @PathVariable String courseId, @Valid @RequestBody EnrollmentRequest request) {
        if (!enrollmentService.supportsCourse(courseId)) {
            return ResponseEntity.notFound().build();
        }
        return responseFor(enrollmentService.register(request.learnerId(), request.completedPrerequisites()));
    }

    @DeleteMapping("/enrollments/{learnerId}")
    public ResponseEntity<EnrollmentResult> drop(
            @PathVariable String courseId, @PathVariable String learnerId) {
        if (!enrollmentService.supportsCourse(courseId)) {
            return ResponseEntity.notFound().build();
        }
        return responseFor(enrollmentService.drop(learnerId));
    }

    @DeleteMapping("/waitlist/{learnerId}")
    public ResponseEntity<EnrollmentResult> cancelWaitlist(
            @PathVariable String courseId, @PathVariable String learnerId) {
        if (!enrollmentService.supportsCourse(courseId)) {
            return ResponseEntity.notFound().build();
        }
        return responseFor(enrollmentService.cancelWaitlist(learnerId));
    }

    @PutMapping("/waitlist/{learnerId}/prerequisites")
    public ResponseEntity<EnrollmentResult> updatePrerequisites(
            @PathVariable String courseId,
            @PathVariable String learnerId,
            @RequestBody PrerequisitesRequest request) {
        if (!enrollmentService.supportsCourse(courseId)) {
            return ResponseEntity.notFound().build();
        }
        Set<String> completed = request == null ? Set.of() : request.completedPrerequisites();
        return responseFor(enrollmentService.updateWaitlistedPrerequisites(learnerId, completed));
    }

    @GetMapping
    public ResponseEntity<CourseSnapshot> snapshot(@PathVariable String courseId) {
        if (!enrollmentService.supportsCourse(courseId)) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(enrollmentService.snapshot());
    }

    private static ResponseEntity<EnrollmentResult> responseFor(EnrollmentResult result) {
        HttpStatus status = switch (result.code()) {
            case ENROLLED -> HttpStatus.CREATED;
            case INELIGIBLE -> HttpStatus.UNPROCESSABLE_ENTITY;
            case NOT_ENROLLED, NOT_WAITLISTED -> HttpStatus.NOT_FOUND;
            case INVALID_REQUEST -> HttpStatus.BAD_REQUEST;
            case WAITLISTED, ALREADY_ENROLLED, ALREADY_WAITLISTED,
                    DROPPED, WAITLIST_CANCELLED, PREREQUISITES_UPDATED -> HttpStatus.OK;
        };
        return ResponseEntity.status(status).body(result);
    }
}
