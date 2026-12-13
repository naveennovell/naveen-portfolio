package com.assessment.coursewaitlist.api;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class EnrollmentControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @Test
    void registrationWaitlistDropAndHealthEndpointsWork() throws Exception {
        mockMvc.perform(get("/api/v1/offerings/NO-SUCH-COURSE"))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v1/offerings/NO-SUCH-COURSE/enrollments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"learnerId\":\"ignored\",\"completedPrerequisites\":[\"CS-100\"]}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v1/offerings/CS-101/enrollments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"learnerId\":\" \",\"completedPrerequisites\":[\"CS-100\"]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.message").value("learnerId must not be blank"));

        enroll("api-alice", "ENROLLED", 201);
        enroll("api-bob", "ENROLLED", 201);
        enroll("api-carol", "WAITLISTED", 200);
        mockMvc.perform(put("/api/v1/offerings/CS-101/waitlist/api-carol/prerequisites")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"completedPrerequisites\":[]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("PREREQUISITES_UPDATED"));
        mockMvc.perform(put("/api/v1/offerings/CS-101/waitlist/api-carol/prerequisites")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"completedPrerequisites\":[\"CS-100\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("PREREQUISITES_UPDATED"));
        mockMvc.perform(get("/api/v1/offerings/CS-101"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enrolled.length()").value(2))
                .andExpect(jsonPath("$.waitlist[0]").value("api-carol"));
        enroll("api-dan", "WAITLISTED", 200);
        mockMvc.perform(delete("/api/v1/offerings/CS-101/enrollments/api-dan"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_ENROLLED"));
        mockMvc.perform(get("/api/v1/offerings/CS-101"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enrolled.length()").value(2))
                .andExpect(jsonPath("$.seatsAvailable").value(0))
                .andExpect(jsonPath("$.waitlist[0]").value("api-carol"))
                .andExpect(jsonPath("$.waitlist[1]").value("api-dan"));
        mockMvc.perform(delete("/api/v1/offerings/CS-101/waitlist/api-dan"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("WAITLIST_CANCELLED"))
                .andExpect(jsonPath("$.message").value(
                        "api-dan was removed from the waitlist; no seat was released."));
        mockMvc.perform(get("/api/v1/offerings/CS-101"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enrolled.length()").value(2))
                .andExpect(jsonPath("$.seatsAvailable").value(0))
                .andExpect(jsonPath("$.waitlist.length()").value(1))
                .andExpect(jsonPath("$.waitlist[0]").value("api-carol"));
        mockMvc.perform(delete("/api/v1/offerings/CS-101/enrollments/api-alice"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("DROPPED"))
                .andExpect(jsonPath("$.promoted[0]").value("api-carol"));
        mockMvc.perform(get("/actuator/health/liveness"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
        mockMvc.perform(get("/actuator/health/readiness"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        mockMvc.perform(post("/api/v1/offerings/CS-101/enrollments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"learnerId\":\"api-ineligible\",\"completedPrerequisites\":[\"CS-101\"]}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("INELIGIBLE"))
                .andExpect(jsonPath("$.message")
                        .value("api-ineligible is missing required prerequisite(s): CS-100."));
    }

    private void enroll(String learnerId, String expectedCode, int expectedStatus) throws Exception {
        String body = "{\"learnerId\":\"" + learnerId
                + "\",\"completedPrerequisites\":[\"CS-100\"]}";
        mockMvc.perform(post("/api/v1/offerings/CS-101/enrollments")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().is(expectedStatus))
                .andExpect(jsonPath("$.code").value(expectedCode));
    }
}
