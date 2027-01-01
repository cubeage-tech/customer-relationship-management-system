# Performance audit

## The 30,000 ms timeout

**Finding:** the message comes from the web app's own limit in [interceptor.service.js:143](../../../frontend-v1/src/core/services/interceptor.service.js#L143). It means that the server had not answered in 30 s, not that a host ended the request. Raising the limit would only make users wait longer.

### Time limits along the request path

| Step | Limit | Source |
|---|---|---|
| Browser request | **30 s** | Repository |
| Browser session refresh | 15 s | Repository |
| Mobile app request | 20 s | Repository |
| Vercel | Not in the path: the browser calls the backend directly | Repository |
| Render wake-up on the free plan | About 60 s after 15 idle minutes | Render documentation; plan not verified |
| Wait for a database connection | 30 s by default | No setting in the repository |
| Database query | None set | Repository |
| **Sending email (SMTP)** | **None: waits without end** | Repository, reproduced |
| Reading email (IMAP) | 10 s to connect, 20 s to read | Repository |
| Twilio and Firebase | 5 s to connect, 10 s in total | Repository |
| AI provider | 8 s per call | Repository |
| Razorpay | No explicit limit; up to 3 attempts. Library default not verified | Repository |

SMTP is the only one of these calls that was shown to have no time limit.

### Reproduction

A small program outside the project used the same library versions and mail settings as the application, with a local server that accepts connections but never answers. No email was sent.

| Settings | Result |
|---|---|
| As in the application | Still blocked at 40.0 s, when the test was stopped (two runs) |
| With 5 s timeouts | Failed with a clear error after 5.3 s |

This proves the mechanism. It does not prove how often it happens in production.

### Actions that wait for email

Sign-up, resend verification, add user, forgot password, send an email, send a quotation, schedule a meeting, ticket updates, and staff or customer notifications. If the timeout appears mainly on these actions, [PERF-01](04_PERFORMANCE_AUDIT.md) is the cause.

### How to confirm the cause in production

| Observation | Likely cause |
|---|---|
| Only actions that send email fail, but the data was saved | [PERF-01](04_PERFORMANCE_AUDIT.md) |
| The first request after a quiet period fails, then everything is fast | Render instance was asleep: [DEP-01](05_VERCEL_RENDER_ANALYSIS.md) |
| Many unrelated pages fail at the same moment | Connection pool is exhausted: [PERF-02](04_PERFORMANCE_AUDIT.md) |
| One page gets slower as a customer's data grows | [PERF-04](04_PERFORMANCE_AUDIT.md), [PERF-05](04_PERFORMANCE_AUDIT.md) |
| Only AI pages are slow | [PERF-07](04_PERFORMANCE_AUDIT.md), [PERF-12](04_PERFORMANCE_AUDIT.md) |

Two checks take minutes. In the Render log, look for "Connection is not available, request timed out". In the database, read `duration_ms` for provider `smtp` in table `integration_calls`. A missing entry for a known email attempt suggests that the call hung.

### Is Redis, a queue or a separate worker needed?

Not on this evidence. The database already has a mail outbox and retry job. Using them before the first attempt, instead of after a failure, solves the confirmed problem. Reconsider when measurements after Phase 2 show a remaining limit.

## Measured response times

These come from the project's own scale test: 50,000 leads and 30,000 customers and deals, on a developer laptop with little free memory. They include neither network time nor concurrent users.

| Request | Time (ms) | Target (ms) |
|---|---|---|
| Leads, first page | 87 | 2,000 |
| Leads, search | 214 | 2,000 |
| Leads, stage and source | 76 | 2,000 |
| Leads, narrow search without paging | 264 | 2,000 |
| Leads, first page, sales executive | 26 | 2,000 |
| Customers, search | 117 | 2,000 |
| Customers, industry and status | 52 | 2,000 |
| Deals, stage | 85 | 2,000 |
| Deals, search | 212 | 2,000 |
| AI: price recommendations, 20 products | 313 | 2,000 |
| AI: segment recommendations | 1,496 | 2,000 |
| AI: campaign prediction | 1,027 | 2,000 |
| AI: offer recommendations | 193 | 2,000 |
| AI: all lead scores | **3,795**, over target | 2,000 |
| AI: forecast | **4,589**, over target | 2,000 |
| AI: all deal probabilities | **9,247**, over target | 2,000 |

## Findings

7 confirmed and 5 potential bottlenecks were found across all reports. "Confirmed" means that the code or a test shows the unbounded or growing cost. It does not mean that it was measured in production.

### PERF-01: Email is sent on the request thread with no SMTP timeout, so a request can block forever

**CRITICAL** · Confirmed bottleneck · Confidence: High · Effort: Low (timeouts), Medium (outbox-first) · Phase 1 · SRS FR-5.1, §7.4, §16

- **Where:** [application.properties:74](../../../backend-v1/src/main/resources/application.properties#L74), [MailService.java:188](../../../backend-v1/src/main/java/com/company/crm/common/mail/MailService.java#L188), [EmailVerificationTokenService.java:109](../../../backend-v1/src/main/java/com/company/crm/auth/service/EmailVerificationTokenService.java#L109), [AuthService.java:298](../../../backend-v1/src/main/java/com/company/crm/auth/service/AuthService.java#L298), [CommunicationService.java:171](../../../backend-v1/src/main/java/com/company/crm/communication/service/CommunicationService.java#L171), [interceptor.service.js:143](../../../frontend-v1/src/core/services/interceptor.service.js#L143)
- **Current behaviour:** Every email goes through MailService.deliver(), which calls mailSender.send() synchronously. No connection, read or write timeout is configured. The automatic outbox only takes over after send() has failed.
- **Root cause:** JavaMail waits indefinitely by default. The afterCommit and @TransactionalEventListener hooks look asynchronous but still run on the caller's request thread.
- **Business impact:** Sign-up, resend verification, forgot password, adding a user, sending an email, sending a quotation, scheduling a meeting and ticket updates can all end in the 30-second error, although the data was already saved. Users retry and create duplicates.
- **Technical impact:** The browser gives up at 30,000 ms while the server thread, and usually a database connection, stays blocked.
- **Evidence and reproducibility:** Reproduced locally: against a loopback server that accepts the connection but never answers, a send with the app's mail settings was still blocked when the 40 s probe ended. With 5 s timeouts the same send failed after 5.3 s.
- **Recommendation:** 1) Set mail.smtp.connectiontimeout, timeout and writetimeout (for example 5 to 10 s). 2) Write each email to the existing mail outbox inside the business transaction and let a background worker send it, so no request waits for SMTP.
- **Expected benefit:** Removes the unbounded wait. After step 2, response time no longer depends on the mail server.

### PERF-02: Database connections are held while waiting for external services, with a default-sized pool

**HIGH** · Confirmed bottleneck · Confidence: High (mechanism), Medium (frequency) · Effort: Medium · Phase 2 · SRS §7.1, §7.4

- **Where:** [CommunicationService.java:157](../../../backend-v1/src/main/java/com/company/crm/communication/service/CommunicationService.java#L157), [PaymentService.java:64](../../../backend-v1/src/main/java/com/company/crm/payment/service/PaymentService.java#L64), [AiAssistantService.java:118](../../../backend-v1/src/main/java/com/company/crm/ai/service/AiAssistantService.java#L118), [QuotationLinkEmailer.java:35](../../../backend-v1/src/main/java/com/company/crm/quotation/service/QuotationLinkEmailer.java#L35), [MailOutboxService.java:55](../../../backend-v1/src/main/java/com/company/crm/common/mail/MailOutboxService.java#L55)
- **Current behaviour:** SMTP, Twilio, Razorpay and LLM calls run inside open @Transactional methods. There are no spring.datasource.hikari settings, so HikariCP's defaults apply: 10 connections and a 30 s wait for a free one.
- **Root cause:** Transaction boundaries wrap network I/O. REQUIRES_NEW work, such as queueing a failed email, needs a second connection while the first is still held.
- **Business impact:** A slow mail server or AI provider can make unrelated pages (lists, dashboards, login) time out for every tenant.
- **Technical impact:** Ten slow external calls are enough to empty the pool. Everyone else then waits up to 30 s for a connection, which equals the browser limit and so appears as '30,000 ms exceeded'.
- **Evidence and reproducibility:** By code inspection. Pool exhaustion was not load-tested.
- **Recommendation:** Move external calls outside transactions: save, commit, call, then save the outcome. Set an explicit pool size that fits the database plan, a connection-timeout well below 30 s, and leak detection.
- **Expected benefit:** Contains a third-party slowdown to the feature that uses it.

### PERF-03: All scheduled jobs share one thread, so one stuck job stops all of them

**HIGH** · Confirmed bottleneck · Confidence: High · Effort: Low · Phase 1 · SRS FR-2.5, FR-6.4, §7.4

- **Where:** [CampaignJobs.java:25](../../../backend-v1/src/main/java/com/company/crm/campaign/scheduler/CampaignJobs.java#L25), [OutboundRetryJob.java:27](../../../backend-v1/src/main/java/com/company/crm/communication/scheduler/OutboundRetryJob.java#L27), [TicketEscalationJob.java:20](../../../backend-v1/src/main/java/com/company/crm/support/scheduler/TicketEscalationJob.java#L20), [IntegrationCallLog.java:100](../../../backend-v1/src/main/java/com/company/crm/integration/calllog/IntegrationCallLog.java#L100), [CampaignDeliveryService.java:50](../../../backend-v1/src/main/java/com/company/crm/campaign/service/CampaignDeliveryService.java#L50)
- **Current behaviour:** No spring.task.scheduling.pool.size is set, so Spring's default single scheduler thread runs every job. The campaign job sends up to 200 messages one after another in one run.
- **Root cause:** Default scheduler size combined with network I/O inside jobs.
- **Business impact:** SLA escalations, follow-up and meeting reminders, email retries and scheduled reports can silently stop.
- **Technical impact:** With PERF-01, one unanswered SMTP call blocks the only scheduler thread until the process restarts.
- **Evidence and reproducibility:** By code and configuration inspection.
- **Recommendation:** Set a scheduler pool of roughly 4 to 8 threads, give campaign sending its own executor, and alert when a job has not completed on time.
- **Expected benefit:** Isolates failures and lets reminders and escalations run on time.

### PERF-04: Screens load complete, unpaged data sets, and the Opportunities page repeats this every 10 seconds

**HIGH** · Confirmed bottleneck · Confidence: High · Effort: Medium · Phase 2 · SRS §7.1

- **Where:** [Opportunities.jsx:26](../../../frontend-v1/src/pages/opportunities/Opportunities.jsx#L26), [Opportunities.jsx:76](../../../frontend-v1/src/pages/opportunities/Opportunities.jsx#L76), [Opportunities.jsx:88](../../../frontend-v1/src/pages/opportunities/Opportunities.jsx#L88), [Quotations.jsx:79](../../../frontend-v1/src/pages/quotations/Quotations.jsx#L79), [ServiceTickets.jsx:86](../../../frontend-v1/src/pages/service/ServiceTickets.jsx#L86), [AdminDashboard.jsx:42](../../../frontend-v1/src/pages/dashboard/AdminDashboard.jsx#L42)
- **Current behaviour:** Opportunities polls the full deal list plus the summary every 10 s per visible tab, and reloads every customer each time a filter or search letter changes. Quotations, Service Tickets, SLA Dashboard, Activities, Approvals and the Admin dashboard also fetch whole tables just to fill a dropdown or count rows.
- **Root cause:** Paging is optional on the API, and these screens do not request it.
- **Business impact:** Pages get slower as a customer's data grows, and one busy team multiplies the load for everyone.
- **Technical impact:** Database rows, JSON size and browser memory grow linearly with tenant size, multiplied by open tabs and the polling rate.
- **Evidence and reproducibility:** By code inspection. Real payload sizes and timings must be measured with production-like data.
- **Recommendation:** Page every list. Replace full-table dropdowns with a search-as-you-type picker (RecordPicker already works this way, but should also request a single page). Use the summary endpoints for counts. Poll less often, or send 'changed since' requests.
- **Expected benefit:** Response size becomes constant instead of proportional to tenant size.

### PERF-05: Server lists are loaded completely and filtered in Java

**HIGH** · Confirmed bottleneck · Confidence: High · Effort: Medium · Phase 2 · SRS §7.1, FR-4.1, FR-6.2

- **Where:** [QuotationService.java:72](../../../backend-v1/src/main/java/com/company/crm/quotation/service/QuotationService.java#L72), [QuotationService.java:395](../../../backend-v1/src/main/java/com/company/crm/quotation/service/QuotationService.java#L395), [ServiceTicketService.java:94](../../../backend-v1/src/main/java/com/company/crm/support/service/ServiceTicketService.java#L94), [CampaignService.java:62](../../../backend-v1/src/main/java/com/company/crm/campaign/service/CampaignService.java#L62), [ProductService.java:26](../../../backend-v1/src/main/java/com/company/crm/quotation/service/ProductService.java#L26), [ErpSyncService.java:48](../../../backend-v1/src/main/java/com/company/crm/integration/service/ErpSyncService.java#L48)
- **Current behaviour:** Quotations (with line items), tickets for non-agents, campaigns, products and all ERP reads load every row of the tenant and then filter, sort and limit in memory. Quotations have no paged variant.
- **Root cause:** Filtering was written with Java streams instead of database queries.
- **Business impact:** Quotation and ticket screens slow down for the most active customers.
- **Technical impact:** Memory and query time grow with table size. Several concurrent calls on a small instance risk long garbage-collection pauses or running out of memory.
- **Evidence and reproducibility:** By code inspection. Not timed.
- **Recommendation:** Use the Specification and Pageable pattern already used for leads and customers.
- **Expected benefit:** Bounded queries and memory use.

### PERF-06: Launching a campaign inserts one row per customer inside the web request

**HIGH** · Potential bottleneck (needs profiling) · Confidence: Medium · Effort: Medium · Phase 2 · SRS FR-7.1

- **Where:** [CampaignDeliveryService.java:86](../../../backend-v1/src/main/java/com/company/crm/campaign/service/CampaignDeliveryService.java#L86), [CampaignDeliveryService.java:103](../../../backend-v1/src/main/java/com/company/crm/campaign/service/CampaignDeliveryService.java#L103), [CampaignService.java:140](../../../backend-v1/src/main/java/com/company/crm/campaign/service/CampaignService.java#L140)
- **Current behaviour:** launch() loads every customer in the segment and saves recipients one by one in one transaction. IDENTITY ids prevent Hibernate from batching the inserts.
- **Root cause:** Audience creation runs in the request instead of a background job.
- **Business impact:** Launching to a large audience may show a 30 s error although the campaign did launch.
- **Technical impact:** One database round trip per customer. The network latency between the API and the database decides the total time.
- **Evidence and reproducibility:** Not measured. Needs a timed launch with a large segment.
- **Recommendation:** Create recipients with one INSERT ... SELECT, or mark the campaign 'preparing' and build the audience in the background.
- **Expected benefit:** Request time becomes independent of audience size.

### PERF-07: AI requests can exceed the 8-second target because calls are chained

**MEDIUM** · External service latency · Confidence: High (limit), Low (typical latency) · Effort: Medium · Phase 3 · SRS §7.1, FR-AI-4.1

- **Where:** [AiAssistantService.java:124](../../../backend-v1/src/main/java/com/company/crm/ai/service/AiAssistantService.java#L124), [AiAssistantService.java:155](../../../backend-v1/src/main/java/com/company/crm/ai/service/AiAssistantService.java#L155), [application.properties:106](../../../backend-v1/src/main/resources/application.properties#L106)
- **Current behaviour:** The chat assistant makes two consecutive LLM calls, each limited to 8 s, inside a database transaction.
- **Root cause:** The time limit applies per call, not per request.
- **Business impact:** The assistant can take about twice the SRS target.
- **Technical impact:** Worst case is about 16 s plus database time, with a connection held throughout.
- **Evidence and reproducibility:** From the configured limits. Live latency was not measured.
- **Recommendation:** Give the whole request one 8 s budget, build the wording from a template when time is short, and release the connection during the calls.
- **Expected benefit:** Meets the SRS response target.

### PERF-09: Search boxes send a request per keystroke, and old responses can overwrite new ones

**MEDIUM** · Confirmed bottleneck · Confidence: High · Effort: Low · Phase 2 · SRS §7.1

- **Where:** [Leads.jsx:105](../../../frontend-v1/src/pages/leads/Leads.jsx#L105), [Customers.jsx:64](../../../frontend-v1/src/pages/customers/Customers.jsx#L64), [Quotations.jsx:75](../../../frontend-v1/src/pages/quotations/Quotations.jsx#L75), [Opportunities.jsx:91](../../../frontend-v1/src/pages/opportunities/Opportunities.jsx#L91)
- **Current behaviour:** The main lists refetch whenever the search text changes, without debouncing or cancelling the previous request. A useDebouncedValue hook exists but only the agent ticket queue uses it.
- **Root cause:** Data is fetched in useEffect instead of through React Query, which is installed.
- **Business impact:** Extra load, and occasionally results for an earlier search.
- **Technical impact:** Several concurrent scans per search (see PERF-08), and the last response to arrive wins, not the last request.
- **Evidence and reproducibility:** By code inspection.
- **Recommendation:** Use the existing debounce hook and React Query with cancellation on these pages.
- **Expected benefit:** Fewer requests and correct results.

### PERF-11: There is no request timing or health data to locate slow endpoints

**MEDIUM** · Configuration issue · Confidence: High · Effort: Low · Phase 1 · SRS §16, §7.5

- **Where:** [pom.xml:31](../../../backend-v1/pom.xml#L31), [IntegrationCallLog.java:114](../../../backend-v1/src/main/java/com/company/crm/integration/calllog/IntegrationCallLog.java#L114)
- **Current behaviour:** Actuator, Micrometer and slow-query logging are absent. Outbound calls are logged with their duration in integration_calls, but only once they finish, so a hung call never appears.
- **Root cause:** Observability was not part of the build.
- **Business impact:** Timeouts can only be investigated by guesswork.
- **Technical impact:** Server time, database wait and network time cannot be separated.
- **Evidence and reproducibility:** By inspection.
- **Recommendation:** Add Actuator health and metrics (secured), log each request's duration with its request ID, and set log_min_duration_statement.
- **Expected benefit:** Every later fix can be measured.

### PERF-12: Three statistical AI endpoints exceeded the 2-second target in the large-data test

**MEDIUM** · Confirmed bottleneck · Confidence: Medium · Effort: Medium · Phase 2 · SRS §7.1, FR-AI-1.1, FR-AI-2.1, FR-AI-2.2

- **Where:** [AiController.java:141](../../../backend-v1/src/main/java/com/company/crm/ai/controller/AiController.java#L141), [AiController.java:190](../../../backend-v1/src/main/java/com/company/crm/ai/controller/AiController.java#L190), [AiController.java:180](../../../backend-v1/src/main/java/com/company/crm/ai/controller/AiController.java#L180), [ScalePerformanceTest.java:31](../../../backend-v1/src/test/java/com/company/crm/performance/ScalePerformanceTest.java#L31)
- **Current behaviour:** With 50,000 leads and 30,000 deals, one local run took 9,247 ms for all deal probabilities, 4,589 ms for the forecast and 3,795 ms for all lead scores. The other statistical calls took 193 to 1,496 ms.
- **Root cause:** These endpoints score every open record and return the complete list in one response.
- **Business impact:** Large customers will find the AI insight screens slow.
- **Technical impact:** The project's own performance test fails on this. Two simultaneous calls would hold connections and memory for the same time.
- **Evidence and reproducibility:** Measured on a developer laptop with little free memory while other programs ran, so absolute values are pessimistic. Production was not measured.
- **Recommendation:** Page these lists, store calculated scores (lead scores are already refreshed in the background), and calculate the forecast with SQL aggregates.
- **Expected benefit:** Meets the SRS target at scale.

### PERF-10: Background refreshes do unnecessary work

**LOW** · Potential bottleneck (needs profiling) · Confidence: High · Effort: Low · Phase 4 · SRS §7.1

- **Where:** [NotificationBell.jsx:49](../../../frontend-v1/src/components/notification/NotificationBell.jsx#L49), [ChurnRiskRefreshJob.java:24](../../../backend-v1/src/main/java/com/company/crm/ai/scheduler/ChurnRiskRefreshJob.java#L24), [LeadScoreRefreshJob.java:24](../../../backend-v1/src/main/java/com/company/crm/ai/scheduler/LeadScoreRefreshJob.java#L24)
- **Current behaviour:** The notification bell polls every 60 s even in hidden tabs. Churn risk and lead scores for all tenants are recalculated 2 minutes and 1 minute after every start, then every 6 h and 30 min.
- **Root cause:** No visibility check, and full recalculation instead of changed records only.
- **Business impact:** Minor cost and load.
- **Technical impact:** Every restart or wake-up triggers a full recalculation just when the service is coldest.
- **Evidence and reproducibility:** Seen in the test log: a refresh covered 26,131 test customers.
- **Recommendation:** Pause polling in hidden tabs and recalculate only records that changed.
- **Expected benefit:** Less idle load.

See also [PERF-08](06_DATABASE_AUDIT.md), [DB-01](06_DATABASE_AUDIT.md) and [DB-02](06_DATABASE_AUDIT.md) in the database report, and the deployment findings in [report 05](05_VERCEL_RENDER_ANALYSIS.md).
