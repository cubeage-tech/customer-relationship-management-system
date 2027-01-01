# Architecture and code quality

## Assessment

The backend has a clear structure: one package per business module, thin controllers, services with rules, and shared code for permissions, audit and errors. The main weakness is that **slow external calls are not separated from requests and transactions**. The web app is well divided by module, but loads data in two different ways and has no tests.

| Topic | Assessment |
|---|---|
| Modularity | Good |
| Error handling | Good: one handler with request IDs. Database conflicts are missing: [FUN-09](03_FUNCTIONAL_AUDIT.md) |
| Data loading in the web app | Mixed. React Query is installed but used on few screens: [PERF-09](04_PERFORMANCE_AUDIT.md) |
| Scaling to several servers | Blocked by local files ([DAT-01](06_DATABASE_AUDIT.md)) and unlocked jobs ([ARC-05](08_ARCHITECTURE_CODE_QUALITY.md)) |
| Observability | Weak: [PERF-11](04_PERFORMANCE_AUDIT.md) |
| Automated checks before merging | None: [DEP-02](05_VERCEL_RENDER_ANALYSIS.md) |
| Backend tests | Broad: 59 test classes, on a real PostgreSQL. Three more files are empty: [TST-03](08_ARCHITECTURE_CODE_QUALITY.md) |
| Mobile tests | Two files, mainly for synchronisation |

## Findings

### TST-01: The web app has no automated tests, and there are no end-to-end tests

**MEDIUM** · Confidence: High · Effort: Medium · Phase 3 · SRS §22.1

- **Where:** [package.json:6](../../../frontend-v1/package.json#L6)
- **Current behaviour:** The frontend has no test script or framework. The SRS asks for complete workflow tests.
- **Root cause:** Not set up.
- **Business impact:** Screen regressions are found by users.
- **Technical impact:** Only the backend and mobile app have tests.
- **Evidence and reproducibility:** By inspection.
- **Recommendation:** Start with browser tests for login, lead to customer, quotation and ticket flows.
- **Expected benefit:** Safer releases.

### ARC-05: Scheduled jobs are not protected against running on two servers at once

**MEDIUM** · Confidence: Medium · Effort: Low · Phase 4 · SRS §7.3

- **Where:** [CampaignJobs.java:25](../../../backend-v1/src/main/java/com/company/crm/campaign/scheduler/CampaignJobs.java#L25), [ReportScheduleJob.java:19](../../../backend-v1/src/main/java/com/company/crm/analytics/scheduler/ReportScheduleJob.java#L19)
- **Current behaviour:** Jobs run in every application instance. No shared lock exists; only some jobs claim their records first.
- **Root cause:** Built for a single server.
- **Business impact:** After scaling out, some reminders or reports may be sent twice.
- **Technical impact:** Also applies briefly during a rolling deployment.
- **Evidence and reproducibility:** By inspection. Two instances were not run.
- **Recommendation:** Use a database lock per job (for example ShedLock or PostgreSQL advisory locks).
- **Expected benefit:** Safe scaling.

### ARC-01: The API is not versioned

**LOW** · Confidence: High · Effort: Medium · Phase 4 · SRS §10.1

- **Where:** [AiController.java:51](../../../backend-v1/src/main/java/com/company/crm/ai/controller/AiController.java#L51)
- **Current behaviour:** Endpoints use /api/... instead of /api/v1/....
- **Root cause:** Not implemented.
- **Business impact:** Installed mobile apps could break when the API changes.
- **Technical impact:** No compatibility path.
- **Evidence and reproducibility:** By inspection.
- **Recommendation:** Add /api/v1 as an alias and move clients gradually.
- **Expected benefit:** Safe evolution.

### ARC-03: Java versions are inconsistent

**LOW** · Confidence: High · Effort: Low · Phase 4 · SRS §7.6

- **Where:** [pom.xml:23](../../../backend-v1/pom.xml#L23), [Dockerfile:1](../../../backend-v1/Dockerfile#L1)
- **Current behaviour:** The build targets Java 17, the README says 21 and the container uses 25.
- **Root cause:** Drift.
- **Business impact:** Confusing setup.
- **Technical impact:** Tests may run on a different runtime than production.
- **Evidence and reproducibility:** By inspection.
- **Recommendation:** Choose one LTS version everywhere.
- **Expected benefit:** Predictable builds.

### ARC-04: Crash logs lie in the project folder

**LOW** · Confidence: High · Effort: Low · Phase 4 · SRS §7.6

- **Where:** [hs_err_pid20944.log:1](../../../hs_err_pid20944.log#L1)
- **Current behaviour:** Five JVM crash logs and five replay files are untracked in the working tree. The one whose header was read reports that the machine ran out of memory.
- **Root cause:** Local memory shortage.
- **Business impact:** None in production.
- **Technical impact:** Such files can contain environment details and should not be committed.
- **Evidence and reproducibility:** Files present, dated 2026-12-14.
- **Recommendation:** Add the patterns to .gitignore. Deleting them is the owner's decision.
- **Expected benefit:** Clean repository.

### TST-02: The frontend lint check fails

**LOW** · Confidence: High · Effort: Low · Phase 3 · SRS §7.6

- **Where:** [auth.service.js:24](../../../frontend-v1/src/core/services/auth.service.js#L24), [SubscriptionPlans.jsx:50](../../../frontend-v1/src/pages/platform/SubscriptionPlans.jsx#L50)
- **Current behaviour:** ESLint reports 2 errors: an unused variable, and state set directly in an effect.
- **Root cause:** Not enforced.
- **Business impact:** None visible.
- **Technical impact:** Would block a CI lint gate.
- **Evidence and reproducibility:** npx eslint . on 2026-12-31.
- **Recommendation:** Fix both when adding CI.
- **Expected benefit:** Clean baseline.

### TST-03: Three backend test files are empty

**LOW** · Confidence: High · Effort: Low · Phase 3 · SRS §22.1

- **Where:** [UserServiceTest.java](../../../backend-v1/src/test/java/com/company/crm/user/UserServiceTest.java), [UserControllerIntegrationTest.java](../../../backend-v1/src/test/java/com/company/crm/user/UserControllerIntegrationTest.java), [DateUtilsTest.java](../../../backend-v1/src/test/java/com/company/crm/common/util/DateUtilsTest.java)
- **Current behaviour:** UserServiceTest, UserControllerIntegrationTest and DateUtilsTest are 0-byte files.
- **Root cause:** Placeholders were committed.
- **Business impact:** None directly.
- **Technical impact:** They suggest coverage of user management that does not exist.
- **Evidence and reproducibility:** File sizes checked; the test run reports no such classes.
- **Recommendation:** Write the tests with FUN-04, or remove the files.
- **Expected benefit:** Honest coverage.

### ARC-02: The technology stack differs from the SRS

**INFORMATIONAL** · Confidence: High · Effort: Low · Phase 4 · SRS §8, §9.1

- **Where:** [pom.xml:10](../../../backend-v1/pom.xml#L10), [package.json:35](../../../frontend-v1/package.json#L35)
- **Current behaviour:** SRS: Next.js/TypeScript, NestJS/FastAPI, PostgreSQL + MongoDB, OpenAI. Built: React/Vite in JavaScript, Spring Boot, PostgreSQL only, Claude and Grok.
- **Root cause:** A design decision that is not recorded in the SRS.
- **Business impact:** None directly, but the contract document is inaccurate.
- **Technical impact:** PostgreSQL alone suits the present volume; no evidence calls for MongoDB.
- **Evidence and reproducibility:** By inspection.
- **Recommendation:** Record the decision and update the SRS.
- **Expected benefit:** Documents match reality.
