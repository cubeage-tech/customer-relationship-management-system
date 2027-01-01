# Testing and verification

Everything ran on 2026-12-31 on a Windows developer computer, without writing to the project: tests used a copy, and build output went to a temporary folder. The shared database was not used, and no email, message or payment was sent.

## Results

| Check | Command | Result |
|---|---|---|
| Backend compile and tests | `mvnw -o test`, JDK 25, embedded PostgreSQL | **FAILED**: 388 tests in 59 classes: 386 passed, 2 failed, 0 errors, 0 skipped |
| Web app build | `npx vite build` | PASSED in 13.25 s |
| Web app lint | `npx eslint .` | **FAILED:** 2 errors ([TST-02](08_ARCHITECTURE_CODE_QUALITY.md)) |
| Web app tests | none exist | NOT RUN ([TST-01](08_ARCHITECTURE_CODE_QUALITY.md)) |
| Dependency check | `npm audit` | **FAILED:** 20 packages affected: 3 critical, 11 high, 6 moderate ([SEC-07](07_SECURITY_AUDIT.md)) |
| Mobile tests | `flutter test` | PASSED: 11 of 11 |
| Mobile analysis | `flutter analyze` | PASSED: no issues |
| Mail timeout, current settings | local program with a silent server | Blocked for the full 40 s, twice ([PERF-01](04_PERFORMANCE_AUDIT.md)) |
| Mail timeout, 5 s limit | same program | Ended with an error after 5.3 s |
| Foreign-key index check | read-only query on the temporary test database | 86 of 160 keys without a leading index ([DB-01](06_DATABASE_AUDIT.md)) |

## Failed backend tests

- `DashboardIndexUsageTest.agentQueueUsesTenantTechnicianStatusIndex`
- `ScalePerformanceTest.searchFiltersAndStatisticalAiAnswerWithinTwoSecondsAtScale`

- The index test fails because the database picks a different index than expected ([DB-02](06_DATABASE_AUDIT.md)). It was run a second time alone and failed in the same way.
- The scale test fails because three AI calls exceeded 2 s ([PERF-12](04_PERFORMANCE_AUDIT.md)). It was run once. All search and filter calls were within the target.

## Limits

- The backend suite ran with less than 1 GB of free memory, so timings are pessimistic.
- Backend tests ran on Java 25, as in the container. The build file targets Java 17.
- Mail, payment and AI providers were replaced by stand-ins in the tests.

## Not run

| Check | Reason |
|---|---|
| Browser tests of screens | No live environment or test accounts; none exist in the project |
| Load test | Needs an isolated environment, and uncontrolled load tests were not allowed |
| Penetration test | Outside a read-only audit |
| Container build | Not run. The Dockerfile was reviewed only |
| Real email, SMS, WhatsApp, push, payment and AI calls | Not allowed or no accounts |
| Android and iOS builds, device tests | No devices or signing setup |
| Dependency check for the backend | No scanner is set up in the project |
