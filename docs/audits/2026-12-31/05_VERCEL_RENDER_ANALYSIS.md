# Vercel and Render analysis

No dashboard, log or metric was available. The table separates what the repository shows from what the providers document.

## Conclusion

- **Vercel is not the source of the 30 s limit.** It serves static files only.
- **Render may contribute, depending on the plan.** This must be checked in the dashboard.
- **The main confirmed cause is in the application** ([PERF-01](04_PERFORMANCE_AUDIT.md)).

## Vercel

| Topic | Result | Basis |
|---|---|---|
| Role | Static web app with one rewrite rule. No functions | Repository |
| API traffic | Goes from the browser straight to the backend through `VITE_API_URL` | Repository |
| Time limit for proxied requests | 120 s, not relevant here | [Vercel limits](https://vercel.com/docs/limits) |
| Production build | Succeeds. Largest file 401 kB, 125 kB compressed | Tested |
| Security headers | None configured: [SEC-08](07_SECURITY_AUDIT.md) | Repository |

## Render

| Topic | Result | Basis |
|---|---|---|
| Plan, region, memory | **NOT VERIFIED** | Needs the dashboard |
| Free services sleep after 15 idle minutes and need about a minute to wake | Longer than the 30 s limit | [Render free plan](https://render.com/docs/free) |
| Free services cannot use SMTP ports 25, 465 and 587 | The application's default port is 587 | [Render announcement](https://render.com/changelog/free-web-services-will-no-longer-allow-outbound-traffic-to-smtp-ports) |
| Files on the local disk are lost on restart or deploy unless a persistent disk is attached | Uploaded files are stored there: [DAT-01](06_DATABASE_AUDIT.md) | [Render free plan](https://render.com/docs/free) |
| Distance between backend and database | NOT VERIFIED. Different regions would slow every query | Needs both dashboards |

## Dashboard checks

1. Instance type, region and memory graph, including restarts
2. Whether a persistent disk is attached, and at which path
3. Whether `JWT_SECRET`, `SUPER_ADMIN_PASSWORD`, `DATA_ENCRYPTION_KEY` and all mail settings are set (check presence only)
4. Database region, connection limit and backup schedule
5. Log entries about connection timeouts or memory

## Findings

### DEP-01: If the backend runs on Render's free plan, two platform limits each match the reported timeout

**HIGH** · Infrastructure limitation · Confidence: Medium · Effort: Low · Phase 1 · SRS §7.5, §21

- **Where:** [application.properties:75](../../../backend-v1/src/main/resources/application.properties#L75), [interceptor.service.js:143](../../../frontend-v1/src/core/services/interceptor.service.js#L143), [interceptor.service.js:126](../../../frontend-v1/src/core/services/interceptor.service.js#L126)
- **Current behaviour:** The app defaults to SMTP port 587. Render documents that free web services cannot reach ports 25, 465 or 587, that they sleep after 15 idle minutes, and that waking takes about a minute. The browser waits 30 s.
- **Root cause:** The plan type is not visible in the repository, so whether this applies is NOT VERIFIED.
- **Business impact:** The first visitor after a quiet period sees a timeout, and emails never leave.
- **Technical impact:** A one-minute wake-up cannot fit in 30 s. A blocked SMTP port combined with PERF-01 may hang rather than fail.
- **Evidence and reproducibility:** Requires Render dashboard access or a timed first request after 15+ idle minutes.
- **Recommendation:** Check the plan first. If it is free, use a paid always-on instance for production, or send email through a provider's HTTPS API.
- **Expected benefit:** Removes cold-start failures and restores email.

### DEP-02: No automated build, test or lint runs, and one workflow merges and pushes unchecked code

**HIGH** · Confidence: High · Effort: Low · Phase 2 · SRS §21, §22.1

- **Where:** [auto-merge.yml:27](../../../.github/workflows/auto-merge.yml#L27), [auto-merge.yml:6](../../../.github/workflows/auto-merge.yml#L6)
- **Current behaviour:** The three workflows only open pull requests or merge branches. auto-merge.yml merges any dev-* push into development.
- **Root cause:** The pipeline was never extended to verification.
- **Business impact:** Broken code can reach shared environments unnoticed.
- **Technical impact:** The backend has 388 tests, but nothing in the repository runs them automatically.
- **Evidence and reproducibility:** By inspection.
- **Recommendation:** Run backend tests, frontend lint and build, and Flutter tests on every pull request, make them required, and remove the unconditional merge.
- **Expected benefit:** Regressions are caught before merging.

### DEP-03: The container image is not production-ready

**MEDIUM** · Configuration issue · Confidence: High · Effort: Low · Phase 2 · SRS §21

- **Where:** [Dockerfile:1](../../../backend-v1/Dockerfile#L1), [Dockerfile:5](../../../backend-v1/Dockerfile#L5), [Dockerfile:8](../../../backend-v1/Dockerfile#L8), [Dockerfile:12](../../../backend-v1/Dockerfile#L12)
- **Current behaviour:** Single-stage image with the full JDK and sources, runs as root, has no memory settings or health check, and skips tests. There is no .dockerignore, so a local .env would be copied into an image built on a developer's machine.
- **Root cause:** A development-style Dockerfile is used for deployment.
- **Business impact:** Slower deploys and a larger attack surface.
- **Technical impact:** On a small instance, default JVM sizing may exceed the memory limit and cause restarts.
- **Evidence and reproducibility:** By inspection. No image was built.
- **Recommendation:** Use a multi-stage build with a JRE image, a non-root user, .dockerignore, -XX:MaxRAMPercentage and a health check.
- **Expected benefit:** Smaller, safer and more predictable deployments.

### DEP-04: Missing deployment basics: health endpoint, configurable port and graceful shutdown

**MEDIUM** · Configuration issue · Confidence: High · Effort: Low · Phase 2 · SRS §7.5, §21

- **Where:** [application.properties:5](../../../backend-v1/src/main/resources/application.properties#L5)
- **Current behaviour:** The port is fixed at 8080, there is no health endpoint, and server.shutdown=graceful is not set.
- **Root cause:** Platform integration was not configured.
- **Business impact:** Users may see errors during a deploy.
- **Technical impact:** The platform can only check that the port is open, not that the database works. In-flight requests can be cut off.
- **Evidence and reproducibility:** By inspection.
- **Recommendation:** Use server.port=${PORT:8080}, add an Actuator readiness check and enable graceful shutdown.
- **Expected benefit:** Safer deploys.

### DEP-05: The mobile release build is signed with the debug key and defaults to an emulator address

**MEDIUM** · Confidence: High · Effort: Low · Phase 3 · SRS §21, §6.11

- **Where:** [build.gradle.kts:43](../../../mobile-v1/android/app/build.gradle.kts#L43), [config.dart:4](../../../mobile-v1/lib/config.dart#L4)
- **Current behaviour:** The release build type uses the debug signing configuration. Without a build flag the app calls http://10.0.2.2:8080.
- **Root cause:** Release setup is unfinished.
- **Business impact:** The app cannot be published to Google Play in this state.
- **Technical impact:** A build made without the flag cannot reach any server.
- **Evidence and reproducibility:** By inspection.
- **Recommendation:** Create a release keystore held outside the repository, and make release builds fail if API_BASE_URL is missing or not HTTPS.
- **Expected benefit:** A publishable build.
