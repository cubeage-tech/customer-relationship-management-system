# Database audit

The review covers the migrations, entities and queries. A temporary local database built from all 61 migrations was used. The production database was not accessed.

## What works well

- The schema is versioned with Flyway, and Hibernate only validates it.
- Main lists have indexes that start with the tenant, and leads, customers and deals support paging.
- Searches on 50,000 leads finished in under 300 ms locally.
- Related records are loaded in batches of 100, which limits repeated queries.
- Personal fields are encrypted, with a hash for lookups.

## Other observations

- Pool size, connection wait and statement timeout are not configured: [PERF-02](04_PERFORMANCE_AUDIT.md).
- Several lists are filtered in Java instead of SQL: [PERF-05](04_PERFORMANCE_AUDIT.md).
- All 44 entities use identity keys, which prevents batched inserts: [PERF-06](04_PERFORMANCE_AUDIT.md).
- Deleting a deal removes its commission record: [FUN-03](03_FUNCTIONAL_AUDIT.md).
- MongoDB from the SRS is not used: [ARC-02](08_ARCHITECTURE_CODE_QUALITY.md). Nothing found here makes it necessary.
- One index test fails: [DB-02](06_DATABASE_AUDIT.md).

## Findings

### DAT-01: Uploaded files are stored on the server's local disk

**HIGH** · Confidence: High (design), Medium (current loss) · Effort: Medium · Phase 1 · SRS FR-1.5, §7.3, §19, §7.2

- **Where:** [application.properties:154](../../../backend-v1/src/main/resources/application.properties#L154), [LocalDocumentStorage.java:17](../../../backend-v1/src/main/java/com/company/crm/common/storage/LocalDocumentStorage.java#L17)
- **Current behaviour:** Customer documents, attachments, meeting recordings and logos are written to ./data/documents, unencrypted. It is the only storage implementation.
- **Root cause:** Cloud storage was not implemented.
- **Business impact:** On a host without a persistent disk, every file is lost at each deploy or restart.
- **Technical impact:** Database rows stay and the download then fails. Local files also prevent running more than one server.
- **Evidence and reproducibility:** Whether production has a persistent disk is NOT VERIFIED.
- **Recommendation:** Implement the existing DocumentStorage interface for S3-compatible storage with encryption, and migrate files. Until then attach a persistent disk.
- **Expected benefit:** Durable files and horizontal scaling.

### PERF-08: Text searches cannot use an index

**MEDIUM** · Potential bottleneck (needs profiling) · Confidence: High (no index), Medium (impact) · Effort: Low · Phase 3 · SRS §7.1, FR-2.7

- **Where:** [ScopeSpecifications.java:71](../../../backend-v1/src/main/java/com/company/crm/common/scope/ScopeSpecifications.java#L71), [LeadSpecifications.java:43](../../../backend-v1/src/main/java/com/company/crm/lead/repository/LeadSpecifications.java#L43), [DuplicateCheckService.java:39](../../../backend-v1/src/main/java/com/company/crm/customer/service/DuplicateCheckService.java#L39)
- **Current behaviour:** Searches use lower(column) LIKE '%text%', and the duplicate check runs regexp_replace on every row. No trigram or expression index exists in migrations V1 to V61.
- **Root cause:** A leading wildcard cannot use an ordinary index.
- **Business impact:** Search slows down as the database grows.
- **Technical impact:** Each search scans all rows of the tenant, and paging adds a second count query.
- **Evidence and reproducibility:** See the ScalePerformanceTest result in 09_TESTING_VERIFICATION.md for local timings.
- **Recommendation:** Measure with production volumes first. If needed, add pg_trgm GIN indexes, plus a stored normalised name for duplicate checks.
- **Expected benefit:** Faster search on large tenants.

### DAT-02: ERP synchronisation can stall on records with equal timestamps

**MEDIUM** · Confidence: High · Effort: Medium · Phase 3 · SRS §19

- **Where:** [ErpSyncService.java:37](../../../backend-v1/src/main/java/com/company/crm/integration/service/ErpSyncService.java#L37), [ErpSyncService.java:49](../../../backend-v1/src/main/java/com/company/crm/integration/service/ErpSyncService.java#L49)
- **Current behaviour:** The ERP receives at most 500 rows changed since a time. If more than 500 rows share one timestamp, as after a bulk update, every call returns the same 500.
- **Root cause:** The cursor contains only the time, not the record ID.
- **Business impact:** Some customers or orders may never reach the ERP.
- **Technical impact:** Paging cannot move past the group.
- **Evidence and reproducibility:** By inspection.
- **Recommendation:** Use a cursor of timestamp plus ID, in the database query.
- **Expected benefit:** Complete synchronisation.

### DAT-03: No backup or restore procedure is documented

**MEDIUM** · Confidence: Medium · Effort: Low · Phase 2 · SRS §9.1, §21

- **Where:** [docker-compose.yml:3](../../../backend-v1/docker-compose.yml#L3)
- **Current behaviour:** The repository has no backup schedule, retention rule or restore test. Provider backups may exist but could not be checked.
- **Root cause:** Not documented.
- **Business impact:** Recovery after data loss is uncertain.
- **Technical impact:** DATA_ENCRYPTION_KEY must be backed up too: without it, personal data cannot be read.
- **Evidence and reproducibility:** NOT VERIFIED in the provider dashboard.
- **Recommendation:** Document schedule and retention, back up the encryption key separately, and test a restore.
- **Expected benefit:** Known recovery path.

### DB-01: 86 of 160 foreign keys have no index that starts with the key column

**MEDIUM** · Potential bottleneck (needs profiling) · Confidence: High (missing), Medium (user impact) · Effort: Low · Phase 3 · SRS §7.1, §20.4

- **Where:** [V8__add_opportunities.sql:10](../../../backend-v1/src/main/resources/db/migration/V8__add_opportunities.sql#L10), [V9__add_quotations.sql:44](../../../backend-v1/src/main/resources/db/migration/V9__add_quotations.sql#L44), [V21__add_communication_logs.sql:39](../../../backend-v1/src/main/resources/db/migration/V21__add_communication_logs.sql#L39), [V31__add_meetings.sql:35](../../../backend-v1/src/main/resources/db/migration/V31__add_meetings.sql#L35)
- **Current behaviour:** PostgreSQL does not index foreign keys automatically. Examples: opportunities.lead_id, quotations.opportunity_id, sales_activities.customer_id, leads.converted_customer_id. Several others are covered only by an index that begins with tenant_id, which the foreign-key check cannot use efficiently.
- **Root cause:** Indexes were designed for screen queries, not for deletes.
- **Business impact:** Deleting leads, deals, users or a company's data gets slow as tables grow.
- **Technical impact:** Each deleted parent row can cause a scan of every child table. In the test database, deleting 50,000 leads was still running after 95 s.
- **Evidence and reproducibility:** Counted from the catalogue of a database built with migrations V1 to V61. Production indexes were not inspected.
- **Recommendation:** Add indexes for the keys whose parents are deleted in normal use: references to leads, opportunities, customers and meetings first. Not all 86 are needed.
- **Expected benefit:** Fast deletes and data-erasure requests.

### DB-02: The queue of unassigned tickets does not use the index built for it

**LOW** · Potential bottleneck (needs profiling) · Confidence: High (test result), Low (production impact) · Effort: Low · Phase 3 · SRS §7.1, FR-6.2

- **Where:** [V18__add_dashboard_and_queue_indexes.sql:23](../../../backend-v1/src/main/resources/db/migration/V18__add_dashboard_and_queue_indexes.sql#L23), [DashboardIndexUsageTest.java:84](../../../backend-v1/src/test/java/com/company/crm/dashboard/DashboardIndexUsageTest.java#L84)
- **Current behaviour:** For open tickets without a technician, PostgreSQL chooses idx_service_tickets_technician, which is not limited to one company, instead of the combined tenant, technician and status index.
- **Root cause:** The planner estimated the general index as cheaper with the test data.
- **Business impact:** None noticeable at present.
- **Technical impact:** The query may read unassigned tickets of all companies and discard the others. The project's own test for this fails.
- **Evidence and reproducibility:** The test failed twice: in the full run and when run alone.
- **Recommendation:** Compare the plans on production-like data, then either drop the redundant index or correct the test's expectation.
- **Expected benefit:** A predictable plan and a passing test suite.
