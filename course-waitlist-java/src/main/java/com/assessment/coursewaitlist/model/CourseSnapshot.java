package com.assessment.coursewaitlist.model;

import java.util.List;

public record CourseSnapshot(
        String courseId,
        int capacity,
        int seatsAvailable,
        List<String> enrolled,
        List<String> waitlist) {

    public CourseSnapshot {
        enrolled = List.copyOf(enrolled);
        waitlist = List.copyOf(waitlist);
    }
}
