# Audit summary: SmartCRM AI

Audit date: 2026-12-31. Branch `dev_ajinkya`, commit `72628ab`, including uncommitted changes to the public website. Read-only: no application file was changed.

## Result

**The product covers most of the SRS, but it is not ready for production until the Phase 1 items are fixed.** Of 200 requirements, 134 pass, 31 are partly met, 7 fail and 24 could not be verified without live systems.

## Why requests time out after 30 seconds

The limit of 30,000 ms is set in the web app itself. It is not a Vercel or Render limit. The strongest confirmed cause is email: the server sends it while the user waits, and no time limit is set for the mail server ([PERF-01](04_PERFORMANCE_AUDIT.md)). In a local test, a mail server that did not answer blocked the send for the whole 40 s of the test. With a 5 s limit, the send failed cleanly after 5.3 s.

This can explain timeouts on sign-up, password reset, add user, quotation, meeting, ticket and email actions. How often it happens in production is not known. Two other causes are plausible for ordinary pages, but need data from production: a sleeping Render instance ([DEP-01](05_VERCEL_RENDER_ANALYSIS.md)) and an exhausted database connection pool ([PERF-02](04_PERFORMANCE_AUDIT.md)). [Report 04](04_PERFORMANCE_AUDIT.md) shows how to tell them apart.

## Fix first

1. **Rotate the database, mail and payment credentials** committed to the repository ([SEC-01](07_SECURITY_AUDIT.md)).
2. **Check that production sets its own `JWT_SECRET` and `SUPER_ADMIN_PASSWORD`**, because built-in values exist ([SEC-02](07_SECURITY_AUDIT.md)).
3. **Set mail timeouts and send email in the background** ([PERF-01](04_PERFORMANCE_AUDIT.md)).
4. **Check the Render plan and whether files survive a deploy** ([DEP-01](05_VERCEL_RENDER_ANALYSIS.md), [DAT-01](06_DATABASE_AUDIT.md)).
5. **Close the discount approval bypass** ([FUN-01](03_FUNCTIONAL_AUDIT.md)) and **protect commission records** ([FUN-03](03_FUNCTIONAL_AUDIT.md)).
6. **Add user deactivation**, so former employees lose access ([FUN-04](03_FUNCTIONAL_AUDIT.md)).

## Counts

| Severity | Count |
|---|---|
| CRITICAL | 2 |
| HIGH | 15 |
| MEDIUM | 26 |
| LOW | 10 |
| INFORMATIONAL | 1 |
| **Total** | **54** |

| Status | Count |
|---|---|
| PASS | 134 |
| PARTIAL | 31 |
| FAIL | 7 |
| NOT VERIFIED | 24 |
| NOT APPLICABLE | 4 |
| **Total** | **200** |

Performance and hosting classification: 7 confirmed bottlenecks, 5 potential bottlenecks that need profiling, 1 infrastructure limitation, 1 external latency issue and 3 configuration issues.

## Tests

Backend: 388 tests in 59 classes: 386 passed, 2 failed, 0 errors, 0 skipped. Details, including frontend and mobile results, are in [report 09](09_TESTING_VERIFICATION.md).

## Completeness

Every SRS module was reviewed in the code, configuration, schema and automated tests, by following its main flows rather than reading every line. The audit of live systems is **not**: there was no access to the Vercel, Render, database or provider dashboards, and the screens were not operated in a browser. The open items are listed in [report 12](12_RISK_ASSESSMENT.md).
