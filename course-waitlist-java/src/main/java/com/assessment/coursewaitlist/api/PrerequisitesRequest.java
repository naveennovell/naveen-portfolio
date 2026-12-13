package com.assessment.coursewaitlist.api;

import java.util.Set;

public record PrerequisitesRequest(Set<String> completedPrerequisites) {
}
