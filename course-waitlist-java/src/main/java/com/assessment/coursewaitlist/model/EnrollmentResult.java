package com.assessment.coursewaitlist.model;

import java.util.List;

public record EnrollmentResult(ResultCode code, String message, List<String> promoted) {
    public EnrollmentResult {
        promoted = promoted == null ? List.of() : List.copyOf(promoted);
    }
}
