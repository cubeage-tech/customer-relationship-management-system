# Optimization roadmap

Nothing in this plan has been implemented. Each finding appears once, in the phase where it should start. Complexity is relative: low is a small, local change, and high affects several modules.

## Order inside Phase 1

1. Rotate credentials and check production variables. No code is needed for the first step.
2. Set mail timeouts. This is a small configuration change that stops endless waiting.
3. Add timing and health data, so that later work can be measured.
4. Then the remaining items of the phase.

## Phase 1: Critical fixes

11 items.

### [PERF-01](04_PERFORMANCE_AUDIT.md): Email is sent on the request thread with no SMTP timeout, so a request can block forever (CRITICAL)

- **Root cause:** JavaMail waits indefinitely by default. The afterCommit and @TransactionalEventListener hooks look asynchronous but still run on the caller's request thread.
- **Solution:** 1) Set mail.smtp.connectiontimeout, timeout and writetimeout (for example 5 to 10 s). 2) Write each email to the existing mail outbox inside the business transaction and let a background worker send it, so no request waits for SMTP.
- **Affected files:** [application.properties](../../../backend-v1/src/main/resources/application.properties), [MailService.java](../../../backend-v1/src/main/java/com/company/crm/common/mail/MailService.java), [EmailVerificationTokenService.java](../../../backend-v1/src/main/java/com/company/crm/auth/service/EmailVerificationTokenService.java), [AuthService.java](../../../backend-v1/src/main/java/com/company/crm/auth/service/AuthService.java), [CommunicationService.java](../../../backend-v1/src/main/java/com/company/crm/communication/service/CommunicationService.java), [interceptor.service.js](../../../frontend-v1/src/core/services/interceptor.service.js)
- **Dependencies:** None
- **Complexity:** Low (timeouts), Medium (outbox-first)
- **Expected outcome:** Removes the unbounded wait. After step 2, response time no longer depends on the mail server.
- **Verification:** Repeat the silent-server probe through the real endpoints; confirm sign-up returns promptly and the email arrives later from the outbox.
- **Risks:** Users see 'queued' where they saw 'sent'; the outbox worker must be monitored

### [SEC-01](07_SECURITY_AUDIT.md): Database, mail and payment credentials are committed to the repository (CRITICAL)

- **Root cause:** Real values were used as defaults or comments.
- **Solution:** Rotate all three now, then remove them from the file, check access logs and add secret scanning.
- **Affected files:** [application.properties](../../../backend-v1/src/main/resources/application.properties)
- **Dependencies:** None
- **Complexity:** Low
- **Expected outcome:** Ends the exposure.
- **Verification:** Confirm the old values are rejected, and that a secret scan of the current tree is clean.
- **Risks:** Every environment using the old values must be updated at the same time

### [PERF-03](04_PERFORMANCE_AUDIT.md): All scheduled jobs share one thread, so one stuck job stops all of them (HIGH)

- **Root cause:** Default scheduler size combined with network I/O inside jobs.
- **Solution:** Set a scheduler pool of roughly 4 to 8 threads, give campaign sending its own executor, and alert when a job has not completed on time.
- **Affected files:** [CampaignJobs.java](../../../backend-v1/src/main/java/com/company/crm/campaign/scheduler/CampaignJobs.java), [OutboundRetryJob.java](../../../backend-v1/src/main/java/com/company/crm/communication/scheduler/OutboundRetryJob.java), [TicketEscalationJob.java](../../../backend-v1/src/main/java/com/company/crm/support/scheduler/TicketEscalationJob.java), [IntegrationCallLog.java](../../../backend-v1/src/main/java/com/company/crm/integration/calllog/IntegrationCallLog.java), [CampaignDeliveryService.java](../../../backend-v1/src/main/java/com/company/crm/campaign/service/CampaignDeliveryService.java)
- **Dependencies:** PERF-01
- **Complexity:** Low
- **Expected outcome:** Isolates failures and lets reminders and escalations run on time.
- **Verification:** Make one job sleep in a test profile and confirm that the others still run.
- **Risks:** Parallel jobs use more connections; size the pool with PERF-02

### [DEP-01](05_VERCEL_RENDER_ANALYSIS.md): If the backend runs on Render's free plan, two platform limits each match the reported timeout (HIGH)

- **Root cause:** The plan type is not visible in the repository, so whether this applies is NOT VERIFIED.
- **Solution:** Check the plan first. If it is free, use a paid always-on instance for production, or send email through a provider's HTTPS API.
- **Affected files:** [application.properties](../../../backend-v1/src/main/resources/application.properties), [interceptor.service.js](../../../frontend-v1/src/core/services/interceptor.service.js)
- **Dependencies:** None
- **Complexity:** Low
- **Expected outcome:** Removes cold-start failures and restores email.
- **Verification:** Time a request after 20 idle minutes; check integration_calls for provider 'smtp'.
- **Risks:** Running cost

### [SEC-02](07_SECURITY_AUDIT.md): Built-in fallback values for the token-signing secret and the super-admin password (HIGH)

- **Root cause:** Convenience defaults without a production check.
- **Solution:** Remove the defaults and refuse to start without them, as DATA_ENCRYPTION_KEY already does. Check the production variables today.
- **Affected files:** [application.properties](../../../backend-v1/src/main/resources/application.properties), [DataSeeder.java](../../../backend-v1/src/main/java/com/company/crm/common/config/DataSeeder.java)
- **Dependencies:** None
- **Complexity:** Low
- **Expected outcome:** Removes a full-takeover path.
- **Verification:** Start without the variables and confirm that startup fails.
- **Risks:** Local setups need the variables

### [FUN-01](03_FUNCTIONAL_AUDIT.md): Discount approval can be bypassed by recording the customer's approval (HIGH)

- **Root cause:** The status change does not check the current state.
- **Solution:** Define the allowed status changes in one place and require a sent quotation with a cleared discount before Approved.
- **Affected files:** [QuotationService.java](../../../backend-v1/src/main/java/com/company/crm/quotation/service/QuotationService.java)
- **Dependencies:** None
- **Complexity:** Low
- **Expected outcome:** Enforces BR-3 everywhere.
- **Verification:** Integration test for each forbidden change.
- **Risks:** Low; covered by regression tests

### [FUN-03](03_FUNCTIONAL_AUDIT.md): Deleting an opportunity also deletes its commission record, even if paid (HIGH)

- **Root cause:** Hard delete combined with a cascading foreign key.
- **Solution:** Block deletion of won deals and deals with commission, archive instead, and change the constraint to RESTRICT.
- **Affected files:** [OpportunityService.java](../../../backend-v1/src/main/java/com/company/crm/sales/service/OpportunityService.java), [V34__add_sales_force_management.sql](../../../backend-v1/src/main/resources/db/migration/V34__add_sales_force_management.sql)
- **Dependencies:** None
- **Complexity:** Low
- **Expected outcome:** Protects financial history.
- **Verification:** Test: deleting a deal with commission is refused.
- **Risks:** Needs a schema migration

### [FUN-04](03_FUNCTIONAL_AUDIT.md): There is no way to edit, deactivate or change the role of a user (HIGH)

- **Root cause:** User lifecycle was not built.
- **Solution:** Add edit, role change, deactivate and reactivate, with audit entries, token revocation and record reassignment.
- **Affected files:** [UserController.java](../../../backend-v1/src/main/java/com/company/crm/user/controller/UserController.java)
- **Dependencies:** SEC-03
- **Complexity:** Medium
- **Expected outcome:** Safe off-boarding.
- **Verification:** Deactivate a user and confirm immediate loss of access.
- **Risks:** Low; covered by regression tests

### [DAT-01](06_DATABASE_AUDIT.md): Uploaded files are stored on the server's local disk (HIGH)

- **Root cause:** Cloud storage was not implemented.
- **Solution:** Implement the existing DocumentStorage interface for S3-compatible storage with encryption, and migrate files. Until then attach a persistent disk.
- **Affected files:** [application.properties](../../../backend-v1/src/main/resources/application.properties), [LocalDocumentStorage.java](../../../backend-v1/src/main/java/com/company/crm/common/storage/LocalDocumentStorage.java)
- **Dependencies:** None
- **Complexity:** Medium
- **Expected outcome:** Durable files and horizontal scaling.
- **Verification:** Upload, redeploy, download.
- **Risks:** Existing files must be copied

### [PERF-11](04_PERFORMANCE_AUDIT.md): There is no request timing or health data to locate slow endpoints (MEDIUM)

- **Root cause:** Observability was not part of the build.
- **Solution:** Add Actuator health and metrics (secured), log each request's duration with its request ID, and set log_min_duration_statement.
- **Affected files:** [pom.xml](../../../backend-v1/pom.xml), [IntegrationCallLog.java](../../../backend-v1/src/main/java/com/company/crm/integration/calllog/IntegrationCallLog.java)
- **Dependencies:** None
- **Complexity:** Low
- **Expected outcome:** Every later fix can be measured.
- **Verification:** Find one slow request by its ID in the logs and break down its time.
- **Risks:** Low; covered by regression tests

### [SEC-06](07_SECURITY_AUDIT.md): Names are inserted unescaped into verification and password-reset emails (MEDIUM)

- **Root cause:** The existing escape() helper is not used in these two templates.
- **Solution:** Escape the name in both templates and limit its length and characters.
- **Affected files:** [MailService.java](../../../backend-v1/src/main/java/com/company/crm/common/mail/MailService.java), [AdminSignupRequest.java](../../../backend-v1/src/main/java/com/company/crm/auth/dto/request/AdminSignupRequest.java)
- **Dependencies:** None
- **Complexity:** Low
- **Expected outcome:** Closes a phishing route.
- **Verification:** Unit test with <a> in the name.
- **Risks:** Low; covered by regression tests

## Phase 2: High-priority improvements

21 items.

### [PERF-02](04_PERFORMANCE_AUDIT.md): Database connections are held while waiting for external services, with a default-sized pool (HIGH)

- **Root cause:** Transaction boundaries wrap network I/O. REQUIRES_NEW work, such as queueing a failed email, needs a second connection while the first is still held.
- **Solution:** Move external calls outside transactions: save, commit, call, then save the outcome. Set an explicit pool size that fits the database plan, a connection-timeout well below 30 s, and leak detection.
- **Affected files:** [CommunicationService.java](../../../backend-v1/src/main/java/com/company/crm/communication/service/CommunicationService.java), [PaymentService.java](../../../backend-v1/src/main/java/com/company/crm/payment/service/PaymentService.java), [AiAssistantService.java](../../../backend-v1/src/main/java/com/company/crm/ai/service/AiAssistantService.java), [QuotationLinkEmailer.java](../../../backend-v1/src/main/java/com/company/crm/quotation/service/QuotationLinkEmailer.java), [MailOutboxService.java](../../../backend-v1/src/main/java/com/company/crm/common/mail/MailOutboxService.java)
- **Dependencies:** PERF-01
- **Complexity:** Medium
- **Expected outcome:** Contains a third-party slowdown to the feature that uses it.
- **Verification:** Hold 10 calls against a slow stub and confirm that list endpoints still respond; watch Hikari pending-thread metrics.
- **Risks:** Low; covered by regression tests

### [PERF-04](04_PERFORMANCE_AUDIT.md): Screens load complete, unpaged data sets, and the Opportunities page repeats this every 10 seconds (HIGH)

- **Root cause:** Paging is optional on the API, and these screens do not request it.
- **Solution:** Page every list. Replace full-table dropdowns with a search-as-you-type picker (RecordPicker already works this way, but should also request a single page). Use the summary endpoints for counts. Poll less often, or send 'changed since' requests.
- **Affected files:** [Opportunities.jsx](../../../frontend-v1/src/pages/opportunities/Opportunities.jsx), [Quotations.jsx](../../../frontend-v1/src/pages/quotations/Quotations.jsx), [ServiceTickets.jsx](../../../frontend-v1/src/pages/service/ServiceTickets.jsx), [AdminDashboard.jsx](../../../frontend-v1/src/pages/dashboard/AdminDashboard.jsx)
- **Dependencies:** None
- **Complexity:** Medium
- **Expected outcome:** Response size becomes constant instead of proportional to tenant size.
- **Verification:** Compare request count and transferred size in the browser network panel before and after, on a tenant with 10,000+ records.
- **Risks:** Low; covered by regression tests

### [PERF-05](04_PERFORMANCE_AUDIT.md): Server lists are loaded completely and filtered in Java (HIGH)

- **Root cause:** Filtering was written with Java streams instead of database queries.
- **Solution:** Use the Specification and Pageable pattern already used for leads and customers.
- **Affected files:** [QuotationService.java](../../../backend-v1/src/main/java/com/company/crm/quotation/service/QuotationService.java), [ServiceTicketService.java](../../../backend-v1/src/main/java/com/company/crm/support/service/ServiceTicketService.java), [CampaignService.java](../../../backend-v1/src/main/java/com/company/crm/campaign/service/CampaignService.java), [ProductService.java](../../../backend-v1/src/main/java/com/company/crm/quotation/service/ProductService.java), [ErpSyncService.java](../../../backend-v1/src/main/java/com/company/crm/integration/service/ErpSyncService.java)
- **Dependencies:** None
- **Complexity:** Medium
- **Expected outcome:** Bounded queries and memory use.
- **Verification:** Extend ScalePerformanceTest to quotations and tickets with the 2 s budget.
- **Risks:** Low; covered by regression tests

### [PERF-06](04_PERFORMANCE_AUDIT.md): Launching a campaign inserts one row per customer inside the web request (HIGH)

- **Root cause:** Audience creation runs in the request instead of a background job.
- **Solution:** Create recipients with one INSERT ... SELECT, or mark the campaign 'preparing' and build the audience in the background.
- **Affected files:** [CampaignDeliveryService.java](../../../backend-v1/src/main/java/com/company/crm/campaign/service/CampaignDeliveryService.java), [CampaignService.java](../../../backend-v1/src/main/java/com/company/crm/campaign/service/CampaignService.java)
- **Dependencies:** None
- **Complexity:** Medium
- **Expected outcome:** Request time becomes independent of audience size.
- **Verification:** Time a launch with a 10,000-customer segment in a test environment.
- **Risks:** Low; covered by regression tests

### [DEP-02](05_VERCEL_RENDER_ANALYSIS.md): No automated build, test or lint runs, and one workflow merges and pushes unchecked code (HIGH)

- **Root cause:** The pipeline was never extended to verification.
- **Solution:** Run backend tests, frontend lint and build, and Flutter tests on every pull request, make them required, and remove the unconditional merge.
- **Affected files:** [auto-merge.yml](../../../.github/workflows/auto-merge.yml)
- **Dependencies:** None
- **Complexity:** Low
- **Expected outcome:** Regressions are caught before merging.
- **Verification:** Open a pull request with a failing test and confirm it is blocked.
- **Risks:** Low; covered by regression tests

### [SEC-03](07_SECURITY_AUDIT.md): Access tokens stay valid for 24 hours after logout or password reset (HIGH)

- **Root cause:** A long lifetime without a token version.
- **Solution:** Lower the default to about 15 minutes, since refresh already works, and add a token version on the user that is raised on reset.
- **Affected files:** [application.properties](../../../backend-v1/src/main/resources/application.properties), [AuthService.java](../../../backend-v1/src/main/java/com/company/crm/auth/service/AuthService.java), [JwtAuthFilter.java](../../../backend-v1/src/main/java/com/company/crm/common/security/JwtAuthFilter.java)
- **Dependencies:** SEC-05
- **Complexity:** Low
- **Expected outcome:** Resets take effect quickly.
- **Verification:** Integration test: the old token returns 401 after a reset.
- **Risks:** Low; covered by regression tests

### [FUN-02](03_FUNCTIONAL_AUDIT.md): Approved quotations can be edited or sent again (HIGH)

- **Root cause:** No locking after the customer's answer.
- **Solution:** Lock quotations after a response and create a new revision for changes.
- **Affected files:** [QuotationService.java](../../../backend-v1/src/main/java/com/company/crm/quotation/service/QuotationService.java)
- **Dependencies:** FUN-01
- **Complexity:** Medium
- **Expected outcome:** Trustworthy records.
- **Verification:** Tests: editing or resending an approved quotation returns an error.
- **Risks:** Low; covered by regression tests

### [PERF-09](04_PERFORMANCE_AUDIT.md): Search boxes send a request per keystroke, and old responses can overwrite new ones (MEDIUM)

- **Root cause:** Data is fetched in useEffect instead of through React Query, which is installed.
- **Solution:** Use the existing debounce hook and React Query with cancellation on these pages.
- **Affected files:** [Leads.jsx](../../../frontend-v1/src/pages/leads/Leads.jsx), [Customers.jsx](../../../frontend-v1/src/pages/customers/Customers.jsx), [Quotations.jsx](../../../frontend-v1/src/pages/quotations/Quotations.jsx), [Opportunities.jsx](../../../frontend-v1/src/pages/opportunities/Opportunities.jsx)
- **Dependencies:** None
- **Complexity:** Low
- **Expected outcome:** Fewer requests and correct results.
- **Verification:** Type a 10-letter term and count requests in the network panel.
- **Risks:** Low; covered by regression tests

### [DEP-03](05_VERCEL_RENDER_ANALYSIS.md): The container image is not production-ready (MEDIUM)

- **Root cause:** A development-style Dockerfile is used for deployment.
- **Solution:** Use a multi-stage build with a JRE image, a non-root user, .dockerignore, -XX:MaxRAMPercentage and a health check.
- **Affected files:** [Dockerfile](../../../backend-v1/Dockerfile)
- **Dependencies:** None
- **Complexity:** Low
- **Expected outcome:** Smaller, safer and more predictable deployments.
- **Verification:** Build the image and inspect its size, user and contents.
- **Risks:** Low; covered by regression tests

### [DEP-04](05_VERCEL_RENDER_ANALYSIS.md): Missing deployment basics: health endpoint, configurable port and graceful shutdown (MEDIUM)

- **Root cause:** Platform integration was not configured.
- **Solution:** Use server.port=${PORT:8080}, add an Actuator readiness check and enable graceful shutdown.
- **Affected files:** [application.properties](../../../backend-v1/src/main/resources/application.properties)
- **Dependencies:** PERF-11
- **Complexity:** Low
- **Expected outcome:** Safer deploys.
- **Verification:** Deploy to staging during a long request and confirm it completes.
- **Risks:** Low; covered by regression tests

### [SEC-04](07_SECURITY_AUDIT.md): Public endpoints have no rate limiting, and login lockout can be used against a victim (MEDIUM)

- **Root cause:** No IP-based or global limiter.
- **Solution:** Limit by IP address and by email on public endpoints, at the edge or in the app.
- **Affected files:** [AuthService.java](../../../backend-v1/src/main/java/com/company/crm/auth/service/AuthService.java), [Security.java](../../../backend-v1/src/main/java/com/company/crm/common/security/Security.java)
- **Dependencies:** None
- **Complexity:** Medium
- **Expected outcome:** Reduces abuse and outages.
- **Verification:** Exceed the limit in staging and expect HTTP 429.
- **Risks:** Low; covered by regression tests

### [SEC-05](07_SECURITY_AUDIT.md): Renewing the session can sign users out by mistake (MEDIUM)

- **Root cause:** Temporary errors are not separated from a rejected token, and tabs are not coordinated.
- **Solution:** Sign out only on an explicit 401 from refresh. Coordinate tabs with the Web Locks API, or allow a few seconds of grace for the previous token.
- **Affected files:** [interceptor.service.js](../../../frontend-v1/src/core/services/interceptor.service.js), [RefreshTokenService.java](../../../backend-v1/src/main/java/com/company/crm/auth/service/RefreshTokenService.java)
- **Dependencies:** None
- **Complexity:** Medium
- **Expected outcome:** Stable sessions.
- **Verification:** Block /auth/refresh in the browser and confirm that the session is kept.
- **Risks:** Low; covered by regression tests

### [SEC-07](07_SECURITY_AUDIT.md): Known vulnerabilities in frontend dependencies (MEDIUM)

- **Root cause:** No update routine.
- **Solution:** Update axios, react-router-dom, firebase and vite, then rerun the build and audit. Add an audit step to CI.
- **Affected files:** [package.json](../../../frontend-v1/package.json)
- **Dependencies:** None
- **Complexity:** Low
- **Expected outcome:** Fewer known weaknesses.
- **Verification:** npm audit is clean and the build passes.
- **Risks:** Low; covered by regression tests

### [FUN-08](03_FUNCTIONAL_AUDIT.md): Discount approval has no self-approval or team check (MEDIUM)

- **Root cause:** Missing owner and scope checks.
- **Solution:** Reject approval by the owner or creator and apply the manager's team scope.
- **Affected files:** [QuotationService.java](../../../backend-v1/src/main/java/com/company/crm/quotation/service/QuotationService.java), [QuotationController.java](../../../backend-v1/src/main/java/com/company/crm/quotation/controller/QuotationController.java)
- **Dependencies:** None
- **Complexity:** Low
- **Expected outcome:** Real separation of duties.
- **Verification:** Test: self-approval returns 403.
- **Risks:** Low; covered by regression tests

### [FUN-09](03_FUNCTIONAL_AUDIT.md): Two quotations created at the same moment can get the same number, and one fails (MEDIUM)

- **Root cause:** Count-based numbering without a lock.
- **Solution:** Use a per-tenant counter row or a retry on conflict.
- **Affected files:** [QuotationService.java](../../../backend-v1/src/main/java/com/company/crm/quotation/service/QuotationService.java), [GlobalExceptionHandler.java](../../../backend-v1/src/main/java/com/company/crm/common/exception/GlobalExceptionHandler.java)
- **Dependencies:** None
- **Complexity:** Low
- **Expected outcome:** No lost quotations.
- **Verification:** Create 20 quotations in parallel in a test.
- **Risks:** Low; covered by regression tests

### [FUN-10](03_FUNCTIONAL_AUDIT.md): The inbox can hide a salesperson's messages (MEDIUM)

- **Root cause:** The limit is applied before the filter.
- **Solution:** Filter in the query and add paging.
- **Affected files:** [CommunicationService.java](../../../backend-v1/src/main/java/com/company/crm/communication/service/CommunicationService.java)
- **Dependencies:** None
- **Complexity:** Medium
- **Expected outcome:** A complete inbox.
- **Verification:** Seed 600 newer messages of other users and check the inbox.
- **Risks:** Low; covered by regression tests

### [FUN-11](03_FUNCTIONAL_AUDIT.md): A sales manager without a team sees the whole company's data (MEDIUM)

- **Root cause:** Fail-open default.
- **Solution:** Fall back to own records and show an 'assign a team' message.
- **Affected files:** [DataScopeResolver.java](../../../backend-v1/src/main/java/com/company/crm/common/scope/DataScopeResolver.java)
- **Dependencies:** None
- **Complexity:** Low
- **Expected outcome:** Least privilege.
- **Verification:** Test with a manager who has no team.
- **Risks:** Managers without a team lose visibility until assigned

### [FUN-12](03_FUNCTIONAL_AUDIT.md): Sales executives can assign records to other people (MEDIUM)

- **Root cause:** The field is not checked against the role.
- **Solution:** Ignore or reject ownerId unless the user may assign.
- **Affected files:** [LeadService.java](../../../backend-v1/src/main/java/com/company/crm/lead/service/LeadService.java), [OpportunityService.java](../../../backend-v1/src/main/java/com/company/crm/sales/service/OpportunityService.java), [QuotationService.java](../../../backend-v1/src/main/java/com/company/crm/quotation/service/QuotationService.java)
- **Dependencies:** None
- **Complexity:** Low
- **Expected outcome:** Correct ownership and commission.
- **Verification:** Test: a sales executive sending another ownerId gets 403.
- **Risks:** Low; covered by regression tests

### [FUN-13](03_FUNCTIONAL_AUDIT.md): Email addresses are case-sensitive at sign-in (MEDIUM)

- **Root cause:** No normalisation.
- **Solution:** Store addresses in lower case and add a unique index on lower(email) after checking for collisions.
- **Affected files:** [AuthService.java](../../../backend-v1/src/main/java/com/company/crm/auth/service/AuthService.java), [UserRepository.java](../../../backend-v1/src/main/java/com/company/crm/user/repository/UserRepository.java)
- **Dependencies:** None
- **Complexity:** Low
- **Expected outcome:** Fewer login problems.
- **Verification:** Sign up in mixed case and sign in in lower case.
- **Risks:** Existing case-only duplicates must be resolved first

### [DAT-03](06_DATABASE_AUDIT.md): No backup or restore procedure is documented (MEDIUM)

- **Root cause:** Not documented.
- **Solution:** Document schedule and retention, back up the encryption key separately, and test a restore.
- **Affected files:** [docker-compose.yml](../../../backend-v1/docker-compose.yml)
- **Dependencies:** None
- **Complexity:** Low
- **Expected outcome:** Known recovery path.
- **Verification:** Restore into a separate database and compare counts.
- **Risks:** Low; covered by regression tests

### [PERF-12](04_PERFORMANCE_AUDIT.md): Three statistical AI endpoints exceeded the 2-second target in the large-data test (MEDIUM)

- **Root cause:** These endpoints score every open record and return the complete list in one response.
- **Solution:** Page these lists, store calculated scores (lead scores are already refreshed in the background), and calculate the forecast with SQL aggregates.
- **Affected files:** [AiController.java](../../../backend-v1/src/main/java/com/company/crm/ai/controller/AiController.java), [ScalePerformanceTest.java](../../../backend-v1/src/test/java/com/company/crm/performance/ScalePerformanceTest.java)
- **Dependencies:** None
- **Complexity:** Medium
- **Expected outcome:** Meets the SRS target at scale.
- **Verification:** ScalePerformanceTest passes on a dedicated build machine.
- **Risks:** Low; covered by regression tests

## Phase 3: Medium-priority optimizations

15 items.

### [FUN-05](03_FUNCTIONAL_AUDIT.md): Duplicate customers cannot be merged (HIGH)

- **Root cause:** Not implemented.
- **Solution:** Build a guided merge that moves contacts, deals, quotations, tickets, messages and files to the surviving record in one audited transaction.
- **Affected files:** [AiController.java](../../../backend-v1/src/main/java/com/company/crm/ai/controller/AiController.java)
- **Dependencies:** None
- **Complexity:** High
- **Expected outcome:** Clean customer data.
- **Verification:** Merge two customers and compare record counts before and after.
- **Risks:** Irreversible data change; store an undo snapshot

### [PERF-07](04_PERFORMANCE_AUDIT.md): AI requests can exceed the 8-second target because calls are chained (MEDIUM)

- **Root cause:** The time limit applies per call, not per request.
- **Solution:** Give the whole request one 8 s budget, build the wording from a template when time is short, and release the connection during the calls.
- **Affected files:** [AiAssistantService.java](../../../backend-v1/src/main/java/com/company/crm/ai/service/AiAssistantService.java), [application.properties](../../../backend-v1/src/main/resources/application.properties)
- **Dependencies:** PERF-02
- **Complexity:** Medium
- **Expected outcome:** Meets the SRS response target.
- **Verification:** Check p95 on the existing /api/ai/performance endpoint.
- **Risks:** Low; covered by regression tests

### [PERF-08](06_DATABASE_AUDIT.md): Text searches cannot use an index (MEDIUM)

- **Root cause:** A leading wildcard cannot use an ordinary index.
- **Solution:** Measure with production volumes first. If needed, add pg_trgm GIN indexes, plus a stored normalised name for duplicate checks.
- **Affected files:** [ScopeSpecifications.java](../../../backend-v1/src/main/java/com/company/crm/common/scope/ScopeSpecifications.java), [LeadSpecifications.java](../../../backend-v1/src/main/java/com/company/crm/lead/repository/LeadSpecifications.java), [DuplicateCheckService.java](../../../backend-v1/src/main/java/com/company/crm/customer/service/DuplicateCheckService.java)
- **Dependencies:** None
- **Complexity:** Low
- **Expected outcome:** Faster search on large tenants.
- **Verification:** EXPLAIN (ANALYZE, BUFFERS) before and after.
- **Risks:** Indexes slow writes slightly; build them CONCURRENTLY

### [DEP-05](05_VERCEL_RENDER_ANALYSIS.md): The mobile release build is signed with the debug key and defaults to an emulator address (MEDIUM)

- **Root cause:** Release setup is unfinished.
- **Solution:** Create a release keystore held outside the repository, and make release builds fail if API_BASE_URL is missing or not HTTPS.
- **Affected files:** [build.gradle.kts](../../../mobile-v1/android/app/build.gradle.kts), [config.dart](../../../mobile-v1/lib/config.dart)
- **Dependencies:** None
- **Complexity:** Low
- **Expected outcome:** A publishable build.
- **Verification:** Build a release and check its signing certificate.
- **Risks:** Low; covered by regression tests

### [SEC-08](07_SECURITY_AUDIT.md): The web app sets no browser security headers although tokens are stored in web storage (MEDIUM)

- **Root cause:** Headers were not configured.
- **Solution:** Add a CSP, frame-ancestors, Referrer-Policy and X-Content-Type-Options in vercel.json. Consider an HttpOnly cookie for the refresh token.
- **Affected files:** [vercel.json](../../../frontend-v1/vercel.json), [authStore.js](../../../frontend-v1/src/store/authStore.js)
- **Dependencies:** None
- **Complexity:** Low
- **Expected outcome:** Defence in depth.
- **Verification:** Check the headers on a preview deployment.
- **Risks:** A strict CSP can block Firebase or Razorpay; start in report-only mode

### [FUN-06](03_FUNCTIONAL_AUDIT.md): Existing records with incorrect or incomplete data are not flagged (MEDIUM)

- **Root cause:** Not implemented.
- **Solution:** Add a data-quality list with missing or invalid fields per record.
- **Affected files:** [AiController.java](../../../backend-v1/src/main/java/com/company/crm/ai/controller/AiController.java)
- **Dependencies:** None
- **Complexity:** Medium
- **Expected outcome:** Better data.
- **Verification:** Seed invalid records and confirm they are listed.
- **Risks:** Low; covered by regression tests

### [FUN-07](03_FUNCTIONAL_AUDIT.md): Converting a lead loses its history, value and plan check (MEDIUM)

- **Root cause:** Only basic fields are copied.
- **Solution:** Include the original lead's history in the customer timeline, copy the budget, and check limits and duplicates.
- **Affected files:** [LeadService.java](../../../backend-v1/src/main/java/com/company/crm/lead/service/LeadService.java), [OpportunityService.java](../../../backend-v1/src/main/java/com/company/crm/sales/service/OpportunityService.java), [CommunicationService.java](../../../backend-v1/src/main/java/com/company/crm/communication/service/CommunicationService.java)
- **Dependencies:** None
- **Complexity:** Medium
- **Expected outcome:** Continuous customer history.
- **Verification:** Convert a lead with messages and check the customer timeline.
- **Risks:** Low; covered by regression tests

### [DAT-02](06_DATABASE_AUDIT.md): ERP synchronisation can stall on records with equal timestamps (MEDIUM)

- **Root cause:** The cursor contains only the time, not the record ID.
- **Solution:** Use a cursor of timestamp plus ID, in the database query.
- **Affected files:** [ErpSyncService.java](../../../backend-v1/src/main/java/com/company/crm/integration/service/ErpSyncService.java)
- **Dependencies:** PERF-05
- **Complexity:** Medium
- **Expected outcome:** Complete synchronisation.
- **Verification:** Test with 600 rows sharing one timestamp.
- **Risks:** Low; covered by regression tests

### [TST-01](08_ARCHITECTURE_CODE_QUALITY.md): The web app has no automated tests, and there are no end-to-end tests (MEDIUM)

- **Root cause:** Not set up.
- **Solution:** Start with browser tests for login, lead to customer, quotation and ticket flows.
- **Affected files:** [package.json](../../../frontend-v1/package.json)
- **Dependencies:** DEP-02
- **Complexity:** Medium
- **Expected outcome:** Safer releases.
- **Verification:** Suite runs in CI.
- **Risks:** Low; covered by regression tests

### [DB-01](06_DATABASE_AUDIT.md): 86 of 160 foreign keys have no index that starts with the key column (MEDIUM)

- **Root cause:** Indexes were designed for screen queries, not for deletes.
- **Solution:** Add indexes for the keys whose parents are deleted in normal use: references to leads, opportunities, customers and meetings first. Not all 86 are needed.
- **Affected files:** [V8__add_opportunities.sql](../../../backend-v1/src/main/resources/db/migration/V8__add_opportunities.sql), [V9__add_quotations.sql](../../../backend-v1/src/main/resources/db/migration/V9__add_quotations.sql), [V21__add_communication_logs.sql](../../../backend-v1/src/main/resources/db/migration/V21__add_communication_logs.sql), [V31__add_meetings.sql](../../../backend-v1/src/main/resources/db/migration/V31__add_meetings.sql)
- **Dependencies:** None
- **Complexity:** Low
- **Expected outcome:** Fast deletes and data-erasure requests.
- **Verification:** Time a bulk delete before and after in a test database.
- **Risks:** Each index slows writes slightly; build CONCURRENTLY

### [SEC-09](07_SECURITY_AUDIT.md): API documentation is public (LOW)

- **Root cause:** Permitted for all environments.
- **Solution:** Disable it in production or require an administrator login.
- **Affected files:** [Security.java](../../../backend-v1/src/main/java/com/company/crm/common/security/Security.java)
- **Dependencies:** None
- **Complexity:** Low
- **Expected outcome:** Less exposure.
- **Verification:** Request /v3/api-docs anonymously and expect 401 or 404.
- **Risks:** Low; covered by regression tests

### [FUN-14](03_FUNCTIONAL_AUDIT.md): Smaller validation gaps (LOW)

- **Root cause:** Incomplete checks.
- **Solution:** Add the three checks, and keep the current owner when ownerId is missing.
- **Affected files:** [QuotationLineItemReqDto.java](../../../backend-v1/src/main/java/com/company/crm/quotation/dto/request/QuotationLineItemReqDto.java), [ServiceTicketService.java](../../../backend-v1/src/main/java/com/company/crm/support/service/ServiceTicketService.java), [CustomerService.java](../../../backend-v1/src/main/java/com/company/crm/customer/service/CustomerService.java)
- **Dependencies:** None
- **Complexity:** Low
- **Expected outcome:** Cleaner data.
- **Verification:** Unit tests for each rule.
- **Risks:** Low; covered by regression tests

### [TST-02](08_ARCHITECTURE_CODE_QUALITY.md): The frontend lint check fails (LOW)

- **Root cause:** Not enforced.
- **Solution:** Fix both when adding CI.
- **Affected files:** [auth.service.js](../../../frontend-v1/src/core/services/auth.service.js), [SubscriptionPlans.jsx](../../../frontend-v1/src/pages/platform/SubscriptionPlans.jsx)
- **Dependencies:** None
- **Complexity:** Low
- **Expected outcome:** Clean baseline.
- **Verification:** ESLint exits 0.
- **Risks:** Low; covered by regression tests

### [DB-02](06_DATABASE_AUDIT.md): The queue of unassigned tickets does not use the index built for it (LOW)

- **Root cause:** The planner estimated the general index as cheaper with the test data.
- **Solution:** Compare the plans on production-like data, then either drop the redundant index or correct the test's expectation.
- **Affected files:** [V18__add_dashboard_and_queue_indexes.sql](../../../backend-v1/src/main/resources/db/migration/V18__add_dashboard_and_queue_indexes.sql), [DashboardIndexUsageTest.java](../../../backend-v1/src/test/java/com/company/crm/dashboard/DashboardIndexUsageTest.java)
- **Dependencies:** None
- **Complexity:** Low
- **Expected outcome:** A predictable plan and a passing test suite.
- **Verification:** DashboardIndexUsageTest passes; EXPLAIN shows the intended plan.
- **Risks:** Other queries may rely on the general index

### [TST-03](08_ARCHITECTURE_CODE_QUALITY.md): Three backend test files are empty (LOW)

- **Root cause:** Placeholders were committed.
- **Solution:** Write the tests with FUN-04, or remove the files.
- **Affected files:** [UserServiceTest.java](../../../backend-v1/src/test/java/com/company/crm/user/UserServiceTest.java), [UserControllerIntegrationTest.java](../../../backend-v1/src/test/java/com/company/crm/user/UserControllerIntegrationTest.java), [DateUtilsTest.java](../../../backend-v1/src/test/java/com/company/crm/common/util/DateUtilsTest.java)
- **Dependencies:** FUN-04
- **Complexity:** Low
- **Expected outcome:** Honest coverage.
- **Verification:** Each test file contains at least one test.
- **Risks:** Low; covered by regression tests

## Phase 4: Long-term improvements

7 items.

### [ARC-05](08_ARCHITECTURE_CODE_QUALITY.md): Scheduled jobs are not protected against running on two servers at once (MEDIUM)

- **Root cause:** Built for a single server.
- **Solution:** Use a database lock per job (for example ShedLock or PostgreSQL advisory locks).
- **Affected files:** [CampaignJobs.java](../../../backend-v1/src/main/java/com/company/crm/campaign/scheduler/CampaignJobs.java), [ReportScheduleJob.java](../../../backend-v1/src/main/java/com/company/crm/analytics/scheduler/ReportScheduleJob.java)
- **Dependencies:** PERF-03
- **Complexity:** Low
- **Expected outcome:** Safe scaling.
- **Verification:** Run two instances in a test environment and count sent reminders.
- **Risks:** Low; covered by regression tests

### [PERF-10](04_PERFORMANCE_AUDIT.md): Background refreshes do unnecessary work (LOW)

- **Root cause:** No visibility check, and full recalculation instead of changed records only.
- **Solution:** Pause polling in hidden tabs and recalculate only records that changed.
- **Affected files:** [NotificationBell.jsx](../../../frontend-v1/src/components/notification/NotificationBell.jsx), [ChurnRiskRefreshJob.java](../../../backend-v1/src/main/java/com/company/crm/ai/scheduler/ChurnRiskRefreshJob.java), [LeadScoreRefreshJob.java](../../../backend-v1/src/main/java/com/company/crm/ai/scheduler/LeadScoreRefreshJob.java)
- **Dependencies:** None
- **Complexity:** Low
- **Expected outcome:** Less idle load.
- **Verification:** Count requests from a hidden tab.
- **Risks:** Low; covered by regression tests

### [SEC-10](07_SECURITY_AUDIT.md): Responses reveal whether an email address is registered (LOW)

- **Root cause:** No dummy hash; email addresses are unique across the whole platform.
- **Solution:** Run a dummy hash for unknown users and use a neutral message.
- **Affected files:** [AuthService.java](../../../backend-v1/src/main/java/com/company/crm/auth/service/AuthService.java), [UserService.java](../../../backend-v1/src/main/java/com/company/crm/user/service/UserService.java)
- **Dependencies:** None
- **Complexity:** Low
- **Expected outcome:** Less information leakage.
- **Verification:** Compare timings for known and unknown addresses.
- **Risks:** Low; covered by regression tests

### [ARC-01](08_ARCHITECTURE_CODE_QUALITY.md): The API is not versioned (LOW)

- **Root cause:** Not implemented.
- **Solution:** Add /api/v1 as an alias and move clients gradually.
- **Affected files:** [AiController.java](../../../backend-v1/src/main/java/com/company/crm/ai/controller/AiController.java)
- **Dependencies:** None
- **Complexity:** Medium
- **Expected outcome:** Safe evolution.
- **Verification:** Contract test on both paths.
- **Risks:** Low; covered by regression tests

### [ARC-03](08_ARCHITECTURE_CODE_QUALITY.md): Java versions are inconsistent (LOW)

- **Root cause:** Drift.
- **Solution:** Choose one LTS version everywhere.
- **Affected files:** [pom.xml](../../../backend-v1/pom.xml), [Dockerfile](../../../backend-v1/Dockerfile)
- **Dependencies:** None
- **Complexity:** Low
- **Expected outcome:** Predictable builds.
- **Verification:** CI, Docker and README agree.
- **Risks:** Low; covered by regression tests

### [ARC-04](08_ARCHITECTURE_CODE_QUALITY.md): Crash logs lie in the project folder (LOW)

- **Root cause:** Local memory shortage.
- **Solution:** Add the patterns to .gitignore. Deleting them is the owner's decision.
- **Affected files:** [hs_err_pid20944.log](../../../hs_err_pid20944.log)
- **Dependencies:** None
- **Complexity:** Low
- **Expected outcome:** Clean repository.
- **Verification:** git status is clean.
- **Risks:** Low; covered by regression tests

### [ARC-02](08_ARCHITECTURE_CODE_QUALITY.md): The technology stack differs from the SRS (INFORMATIONAL)

- **Root cause:** A design decision that is not recorded in the SRS.
- **Solution:** Record the decision and update the SRS.
- **Affected files:** [pom.xml](../../../backend-v1/pom.xml), [package.json](../../../frontend-v1/package.json)
- **Dependencies:** None
- **Complexity:** Low
- **Expected outcome:** Documents match reality.
- **Verification:** Signed-off SRS revision.
- **Risks:** Low; covered by regression tests
