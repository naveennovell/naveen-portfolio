package com.assessment.coursewaitlist.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

@Validated
@ConfigurationProperties(prefix = "course-offering")
public record CourseOfferingProperties(
        @NotBlank String courseId,
        @Positive int capacity,
        Set<String> requiredPrerequisites) {

    public CourseOfferingProperties {
        courseId = courseId == null ? null : courseId.trim();
        if (courseId == null || courseId.isBlank()) {
            throw new IllegalArgumentException("courseId must not be blank");
        }
        if (capacity <= 0) {
            throw new IllegalArgumentException("capacity must be a positive integer");
        }
        if (requiredPrerequisites == null) {
            requiredPrerequisites = Set.of();
        } else {
            var normalized = new LinkedHashSet<String>();
            for (String prerequisite : requiredPrerequisites) {
                if (prerequisite == null || prerequisite.isBlank()) {
                    throw new IllegalArgumentException("prerequisite IDs must not be blank");
                }
                normalized.add(prerequisite.trim());
            }
            requiredPrerequisites = Collections.unmodifiableSet(normalized);
        }
    }
}
