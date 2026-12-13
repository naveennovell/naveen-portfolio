# Course Waitlist Service

A small Java Spring Boot REST microservice for enrollment, dropping, prerequisite checks, and FIFO waitlist promotion for one course offering. No starter project was supplied, so this uses the assessment's permitted in-memory fallback.

## Stack

- Java 17 or newer (compiled for Java 17)
- Spring Boot 3.5.16
- Gradle 8.10.2 or a compatible Gradle 8.x release
- Spring MVC, Jakarta Bean Validation, Spring Boot Actuator
- JUnit 5 and Spring MockMvc
- In-memory state; no database or third-party runtime service

## Run

From this directory, with Java 17 or newer available (the wrapper downloads Gradle 8.10.2 on first use):

```powershell
.\gradlew.bat bootRun
```

If `services.gradle.org` is unreachable, use an installed compatible Gradle 8.x with `gradle bootRun` / `gradle test`, or configure your approved proxy/internal mirror. The first build also needs Spring dependencies from Maven Central unless they are already cached.

The default offering is `CS-101`, with capacity 2 and prerequisite `CS-100`. Change these values in `src/main/resources/application.yml`.

## API examples

Enroll a learner:

```powershell
curl.exe -X POST http://localhost:8080/api/v1/offerings/CS-101/enrollments `
  -H "Content-Type: application/json" `
  -d '{"learnerId":"learner-1","completedPrerequisites":["CS-100"]}'
```

Read offering state:

```powershell
curl.exe http://localhost:8080/api/v1/offerings/CS-101
```

Drop an enrolled learner:

```powershell
curl.exe -X DELETE http://localhost:8080/api/v1/offerings/CS-101/enrollments/learner-1
```

Cancel a learner's waitlist request (this does not free an enrolled seat):

```powershell
curl.exe -X DELETE http://localhost:8080/api/v1/offerings/CS-101/waitlist/learner-2
```

Refresh a waitlisted learner's prerequisite record without changing their position:

```powershell
curl.exe -X PUT http://localhost:8080/api/v1/offerings/CS-101/waitlist/learner-2/prerequisites `
  -H "Content-Type: application/json" `
  -d '{"completedPrerequisites":["CS-100"]}'
```

## Tests

```powershell
.\gradlew.bat test
```

Tests cover available/full capacity, duplicate enrollment of enrolled and waiting learners, FIFO promotion, prerequisite failures and updates, enrolled and waitlisted drops, empty-queue drops, invalid/repeated drops and cancellations, unsupported courses, blank REST payloads, concurrent registration and drops, mixed concurrent changes, snapshot reads under contention, and health endpoints.

An enrollment request with missing prerequisites returns HTTP `422` and names the missing IDs in its JSON response. When calling the API with PowerShell, `Invoke-RestMethod` throws on HTTP 4xx; read the response body in a `catch` block with `$_.ErrorDetails.Message`.

## Cloud readiness and scope

Actuator exposes `/actuator/health`, `/actuator/health/liveness`, and `/actuator/health/readiness` for platform probes. The HTTP port reads the `PORT` environment variable. The assessment excludes deployment work, so this package does not add a container image, cloud resources, or CI pipeline. See [DESIGN.md](DESIGN.md) for the service contract, rules, concurrency choice, and limitations. See [AI_USAGE.md](AI_USAGE.md) for the prompt/use record and verification status.
