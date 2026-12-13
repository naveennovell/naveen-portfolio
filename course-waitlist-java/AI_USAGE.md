# AI Prompts, Responses, and Verification Record

This record summarizes the assessment-related questions, AI responses, decisions, and checks in this conversation. Long source material (the assessment PDF, recruiter email, and job description) is summarized rather than reproduced.

## Prompt and response log

### 1. Understand the assessment

**Prompt:** The user attached the assessment PDF and asked, “understand this requirement i got this assignment”.

**AI response summary:** Explained the one-course enrollment/drop/FIFO waitlist feature, acceptance criteria, deliverables, exclusions, and open assumptions. Identified that the prerequisite rule and ineligible-at-promotion policy must be stated.

**Disposition:** Used the PDF as the product specification. Chose an all-required-prerequisites rule and a skip-and-remove policy for an ineligible learner when promotion reaches them.

### 2. Add the recruiter deadline

**Prompt:** The user pasted the recruiter email asking for submission by December 13, 2026.

**AI response summary:** Recorded the email's due date separately from the PDF's suggested 7–8 hour effort estimate. Treated the all-caps attachment line as an email reminder, not an engineering requirement.

**Disposition:** Deadline added to task context; implementation scope unchanged.

### 3. Build the assessment

**Prompt:** “can u do it?”

**AI response summary:** Inspected the workspace, found no starter project, and initially prepared a Python in-memory fallback because the PDF permits one when no starter is supplied.

**Disposition:** This first implementation was later replaced at the user's direction; it is not included in the Java ZIP.

### 4. Match the Java/Spring Boot role

**Prompt:** “use java that assignement i applied for java springboot microservices, cloud positon”

**AI response summary:** Replaced the Python draft with a Java Spring Boot REST microservice, Gradle build, service/API tests, and Actuator liveness/readiness endpoints. Kept the data store in memory and left deployment/cloud resources out of scope.

**Disposition:** Accepted. Java 17-compatible bytecode was selected; Spring Boot 3.5.16 and Gradle 8.10.2 were used.

### 5. Incorporate the job description

**Prompt:** The user pasted the Schwab India Senior Software Engineer job description, including Java 17, AI-assisted engineering, testing, ownership, and cloud preferences.

**AI response summary:** Aligned the package with Java 17 compatibility, spec/design notes, test coverage, AI-use reporting, and cloud health probes without adding a deployment or database.

**Disposition:** Accepted within the assessment's scope boundaries.

### 6. Explain the tech stack

**Prompt:** “what is the tech stack u have used?”

**AI response summary:** Listed Java 17-compatible code, Spring Boot, Spring MVC, Gradle, Actuator, JUnit 5/MockMvc, and in-memory storage.

**Disposition:** No code change.

### 7. Explain testing

**Prompt:** “what i have to test how should i have to test it?”

**AI response summary:** Gave commands for the automated suite and a manual REST flow for enrollment, waitlisting, drop/promotion, prerequisites, and health probes.

**Disposition:** Added practical run instructions in `README.md`; tests cover the stated acceptance cases and thread-level concurrency.

### 8. Troubleshoot Gradle downloads

**Prompt:** The user pasted Gradle Wrapper timeout errors downloading `gradle-8.10.2-bin.zip`.

**AI response summary:** Explained that the wrapper must download the pinned Gradle distribution before building. Raised `networkTimeout` from 10 to 120 seconds in the packaged wrapper properties, then, after a repeated connection timeout, recommended using the already-installed local Gradle or a reachable internal mirror.

**Disposition:** Timeout increase retained as a slow-network allowance; it cannot fix a blocked/unreachable host. The project build itself had already passed with local Gradle 8.10.2.

### 9. Troubleshoot the PowerShell/curl request

**Prompt:** The user pasted HTTP 400 and `curl: (3) bad range specification` output, then clarified “iam using the cmd” and later attached a screenshot.

**AI response summary:** The screenshot showed a Windows PowerShell prompt. The pasted command used CMD-style backslash escaping, which PowerShell passed through, corrupting the JSON and causing curl to parse `[` as a URL range. Recommended PowerShell `Invoke-RestMethod` with `ConvertTo-Json` instead. The 400 was a malformed-body issue, not a service capacity issue.

**Disposition:** Corrected shell-specific guidance after seeing the screenshot. No product-code change for this quoting issue.

### 10. Explain drop and state queries

**Prompts:** “how do i drop the learner?”, “how do i see who are enrolled currently?”, and the A/B/C scenario asking what happens when A is dropped.

**AI response summary:** Provided the DELETE endpoint and GET snapshot query. Explained that if A and B are enrolled and eligible C is waiting, dropping A promotes C, leaving B and C enrolled.

**Disposition:** No code change.

### 11. Explain the 422 prerequisite response

**Prompt:** The user submitted learner `test-d` with `completedPrerequisites` set to `CS-101` and asked about the 422 response and error clarity.

**AI response summary:** The configured offering is `CS-101`, whose required prerequisite is `CS-100`. Therefore `CS-101` in the learner's completed list does not satisfy eligibility. PowerShell's `Invoke-RestMethod` throws on 422 and may hide the response body unless caught.

**Disposition:** Accepted a clearer business message that names missing prerequisite IDs. The service now reports, for example, `test-d is missing required prerequisite(s): CS-100.` The HTTP 422 status remains because the request is valid JSON but fails the business rule.

### 12. Add waitlist cancellation

**Prompt:** “we need dropping of learner from waiting list as well”

**AI response summary:** Added a separate cancellation operation for learners who are waiting. Cancellation removes the learner from the FIFO queue and clears their prerequisite snapshot; it does not release a seat or trigger promotion. A repeated cancellation returns a clear `NOT_WAITLISTED` result without mutating state.

**Disposition:** Accepted. Added `DELETE /api/v1/offerings/{courseId}/waitlist/{learnerId}` and updated the service contract, README, and tests.

### 13. Check concurrent-operation coverage

**Prompt:** “Missing concurrency scenarios to double-check: `README.md` highlights concurrent registration; also make sure you test concurrent drops, concurrent register + drop + waitlist cancellation/prerequisite updates, and `snapshot()` reads under contention. did we covered above?”

**AI response summary:** The existing suite covered concurrent registration and duplicate registration, but did not cover concurrent drops, mixed mutations, or snapshots during writes. Added tests for simultaneous drops with FIFO promotion, concurrent registration/drop/cancellation/prerequisite updates, and repeated consistent snapshots under that load.

**Disposition:** Accepted. Updated the service tests and README/design coverage notes.

### 14. Add enrollment, drop, and REST edge cases

**Prompt:** The user listed missing cases: duplicate registration for an already-enrolled learner with seats open and when full; dropping with an empty queue; using the enrolled-drop operation on a waitlisted learner; unsupported course IDs; blank learner IDs through validation; and the waitlist prerequisite-update endpoint with promotion after eligibility is restored and a seat opens.

**AI response summary:** Added service tests for those state transitions and expanded the MockMvc test to cover unsupported offerings, a blank learner payload mapped to `400 INVALID_REQUEST`, dropping a waitlisted learner without changing state, prerequisite updates, and subsequent FIFO promotion.

**Disposition:** Accepted. Preserved the existing skip-and-remove policy: restoring a waitlisted learner's eligibility keeps their queue position, and the learner is promoted when a seat opens. A queued learner with an already-open seat is not reachable under the current invariant because seat-opening promotion drains or removes the queue.

## Suggestion disposition

- **Accepted:** One-offering in-memory fallback; all configured prerequisites required; ineligible queue entries are skipped and removed; Java/Spring Boot REST service; Actuator health probes; explicit missing-prerequisite details.
- **Edited:** The initial Python draft was replaced by Java after the user clarified the target role. Shell instructions were revised after the screenshot identified PowerShell. The wrapper timeout was increased, then local Gradle was recommended when the host remained unreachable.
- **Omitted:** Frontend, database, payment/identity integration, cloud deployment, and extra course-registration features remain out of scope per the assessment.

## Verification evidence

- Direct `javac --release 17` compilation succeeded for all application sources and both service and MockMvc test sources. The JUnit Platform run executed all 17 `EnrollmentServiceTest` cases successfully in five consecutive runs. This includes the new duplicate/drop edge cases and the concurrent mutation/snapshot scenarios. The full Gradle suite could not start because Gradle failed to load `native-platform.dll`; the MockMvc integration test sources compile but were not executed in this environment. The ZIP contains source and wrapper files only, with no executable JAR.
- No candidate-authored or human review is claimed. The candidate should rerun the build, read the Java service and assumptions, and add their own review outcome before submitting.

## Data handling

No credentials or secrets were used. Test learners are synthetic IDs.
