package com.assessment.coursewaitlist.api;

import jakarta.validation.constraints.NotBlank;
import java.util.Set;

public record EnrollmentRequest(@NotBlank String learnerId, Set<String> completedPrerequisites) {
}
