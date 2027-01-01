# SRS compliance

Reference: [SmartCRM_AI_SRS.pdf](../../SmartCRM_AI_SRS.pdf) v1.0. 200 requirements were evaluated.

| Status | Count |
|---|---|
| PASS | 134 |
| PARTIAL | 31 |
| FAIL | 7 |
| NOT VERIFIED | 24 |
| NOT APPLICABLE | 4 |
| **Total** | **200** |

## How to read this

- **PASS** means the feature was found in the code (screen, API, validation, permission and storage as applicable). Where a test exists, it is part of the evidence. PASS does not mean the screen was operated live.
- **PARTIAL** means it exists, with a gap named in the note.
- **NOT VERIFIED** needs a live service, a device, production data or people.
- Sections 6.1 to 6.11 and 13 use the SRS's own IDs. IDs such as `NFR-7.1a` or `ROLE-3` were assigned here to SRS statements without a number; the digits give the section.
- The SRS marks many targets, roles and validation limits as assumptions to be confirmed by the client.

## Failed requirements

| ID | Requirement | Reason |
|---|---|---|
| FR-AI-9.3 | Flag incorrect or incomplete data | Not found (FUN-06) |
| FR-AI-9.4 | Guided merge | Not found (FUN-05) |
| DB-9.1b | MongoDB for semi-structured data | Not used (ARC-02); low practical impact |
| API-10.1a | Versioned REST API | /api without a version (ARC-01) |
| INT-6 | Cloud storage | Local disk only (DAT-01) |
| DEP-21c | CI/CD builds, tests and deploys | DEP-02 |
| TST-22c | End-to-end workflow tests | TST-01 |

## All requirements

### 6.1 Customer management

| ID | Requirement | Status | Main evidence | Note |
|---|---|---|---|---|
| FR-1.1 | Create, view, edit and archive customers | PASS | [CustomerController.java](../../../backend-v1/src/main/java/com/company/crm/customer/controller/CustomerController.java) | - |
| FR-1.2 | Several contact persons per customer | PASS | [CustomerController.java](../../../backend-v1/src/main/java/com/company/crm/customer/controller/CustomerController.java) | - |
| FR-1.3 | Chronological purchase history | PASS | [CustomerController.java](../../../backend-v1/src/main/java/com/company/crm/customer/controller/CustomerController.java) | Covered by CustomerPurchaseHistoryIntegrationTest |
| FR-1.4 | Chronological communication history | PASS | [CommunicationController.java](../../../backend-v1/src/main/java/com/company/crm/communication/controller/CommunicationController.java) | History from before lead conversion is missing: see FR-2.6 |
| FR-1.5 | Upload, view, download and delete documents | PARTIAL | [LocalDocumentStorage.java](../../../backend-v1/src/main/java/com/company/crm/common/storage/LocalDocumentStorage.java) | Works, but files are on local disk and can be lost (DAT-01) |
| FR-1.6 | Industry from a configurable list | PASS | [IndustryController.java](../../../backend-v1/src/main/java/com/company/crm/industry/controller/IndustryController.java) | - |
| FR-1.7 | Customer 360 view on one screen | PASS | [CustomerDetail.jsx](../../../frontend-v1/src/pages/customers/CustomerDetail.jsx) | - |

### 6.2 Lead management

| ID | Requirement | Status | Main evidence | Note |
|---|---|---|---|---|
| FR-2.1 | Create leads with the minimum fields | PASS | [LeadController.java](../../../backend-v1/src/main/java/com/company/crm/lead/controller/LeadController.java) | Default stage is New Lead |
| FR-2.2 | Track lead source | PASS | [LeadController.java](../../../backend-v1/src/main/java/com/company/crm/lead/controller/LeadController.java) | - |
| FR-2.3 | Manual and automatic assignment to a person or team | PASS | [LeadAssignmentRuleController.java](../../../backend-v1/src/main/java/com/company/crm/lead/controller/LeadAssignmentRuleController.java) | Role check gap: FUN-12 |
| FR-2.4 | Move leads through the defined stages | PASS | [LeadController.java](../../../backend-v1/src/main/java/com/company/crm/lead/controller/LeadController.java) | - |
| FR-2.5 | Follow-up reminders, due and overdue | PASS | [LeadService.java](../../../backend-v1/src/main/java/com/company/crm/lead/service/LeadService.java) | Delivery depends on the shared scheduler (PERF-03) |
| FR-2.6 | Convert to customer and opportunity, preserving history | PARTIAL | [LeadService.java](../../../backend-v1/src/main/java/com/company/crm/lead/service/LeadService.java) | History, value and plan check are not carried over (FUN-07) |
| FR-2.7 | Filter and search by status, source, owner, industry | PASS | [LeadSpecifications.java](../../../backend-v1/src/main/java/com/company/crm/lead/repository/LeadSpecifications.java) | - |

### 6.3 Sales pipeline

| ID | Requirement | Status | Main evidence | Note |
|---|---|---|---|---|
| FR-3.1 | Create opportunities linked to a customer | PASS | [OpportunityController.java](../../../backend-v1/src/main/java/com/company/crm/sales/controller/OpportunityController.java) | - |
| FR-3.2 | Configurable sales stages | PASS | [PipelineStageController.java](../../../backend-v1/src/main/java/com/company/crm/sales/controller/PipelineStageController.java) | - |
| FR-3.3 | Kanban view with value per stage | PASS | [Opportunities.jsx](../../../frontend-v1/src/pages/opportunities/Opportunities.jsx) | Slow with large data (PERF-04) |
| FR-3.4 | Loss reason required | PASS | [OpportunityService.java](../../../backend-v1/src/main/java/com/company/crm/sales/service/OpportunityService.java) | - |
| FR-3.5 | Team and individual performance views | PASS | [OpportunityController.java](../../../backend-v1/src/main/java/com/company/crm/sales/controller/OpportunityController.java) | - |

### 6.4 Quotations

| ID | Requirement | Status | Main evidence | Note |
|---|---|---|---|---|
| FR-4.1 | Create quotations with line items and discounts | PARTIAL | [QuotationController.java](../../../backend-v1/src/main/java/com/company/crm/quotation/controller/QuotationController.java) | Approved quotations stay editable (FUN-02); numbering race (FUN-09) |
| FR-4.2 | Product and service price list | PASS | [ProductController.java](../../../backend-v1/src/main/java/com/company/crm/quotation/controller/ProductController.java) | - |
| FR-4.3 | Discounts above the threshold go to an approver | PARTIAL | [QuotationController.java](../../../backend-v1/src/main/java/com/company/crm/quotation/controller/QuotationController.java) | Can be bypassed (FUN-01, FUN-08) |
| FR-4.4 | Formatted PDF proposal | PASS | [QuotationController.java](../../../backend-v1/src/main/java/com/company/crm/quotation/controller/QuotationController.java) | Covered by QuotationBrandingIntegrationTest |
| FR-4.5 | Track the customer's response | PARTIAL | [PublicQuotationController.java](../../../backend-v1/src/main/java/com/company/crm/quotation/controller/PublicQuotationController.java) | Status changes are not guarded (FUN-01, FUN-02) |
| FR-4.6 | AI-assisted quotation draft | PASS | [AiQuotationDraftService.java](../../../backend-v1/src/main/java/com/company/crm/ai/service/AiQuotationDraftService.java) | - |
| FR-4.7 | AI price recommendation | PASS | [PriceRecommendationService.java](../../../backend-v1/src/main/java/com/company/crm/ai/service/PriceRecommendationService.java) | - |
| FR-4.8 | Estimated margin before sending | PASS | [QuotationController.java](../../../backend-v1/src/main/java/com/company/crm/quotation/controller/QuotationController.java) | Covered by QuotationMarginIntegrationTest |

### 6.5 Communication

| ID | Requirement | Status | Main evidence | Note |
|---|---|---|---|---|
| FR-5.1 | Send and receive email, logged on the record | PARTIAL | [CommunicationController.java](../../../backend-v1/src/main/java/com/company/crm/communication/controller/CommunicationController.java) | Implemented, but sending can hang (PERF-01) |
| FR-5.2 | Send and receive WhatsApp | NOT VERIFIED | [TwilioWebhookController.java](../../../backend-v1/src/main/java/com/company/crm/communication/controller/TwilioWebhookController.java) | Code and signature tests exist; needs a live Twilio account |
| FR-5.3 | SMS alerts for configurable events | NOT VERIFIED | [CustomerNotifier.java](../../../backend-v1/src/main/java/com/company/crm/notification/service/CustomerNotifier.java) | Code exists; no SMS was sent |
| FR-5.4 | Manual and automatic call records | PASS | [CommunicationController.java](../../../backend-v1/src/main/java/com/company/crm/communication/controller/CommunicationController.java) | Covered by AutomaticCallLogIntegrationTest |
| FR-5.5 | Schedule meetings with reminders and calendar | PASS | [MeetingController.java](../../../backend-v1/src/main/java/com/company/crm/meeting/controller/MeetingController.java) | - |
| FR-5.6 | All communication in one customer timeline | PASS | [CommunicationController.java](../../../backend-v1/src/main/java/com/company/crm/communication/controller/CommunicationController.java) | The separate inbox can hide messages (FUN-10) |

### 6.6 Service and support

| ID | Requirement | Status | Main evidence | Note |
|---|---|---|---|---|
| FR-6.1 | Log complaints with priority, by customer or staff | PASS | [PublicSupportController.java](../../../backend-v1/src/main/java/com/company/crm/support/controller/PublicSupportController.java) | - |
| FR-6.2 | Unique tickets with status tracking | PASS | [ServiceTicketController.java](../../../backend-v1/src/main/java/com/company/crm/support/controller/ServiceTicketController.java) | - |
| FR-6.3 | Manual and automatic technician assignment | PARTIAL | [TicketAssignmentRuleController.java](../../../backend-v1/src/main/java/com/company/crm/support/controller/TicketAssignmentRuleController.java) | Any role can be assigned as technician (FUN-14) |
| FR-6.4 | SLA timers and escalation | PASS | [TicketEscalationJob.java](../../../backend-v1/src/main/java/com/company/crm/support/scheduler/TicketEscalationJob.java) | Depends on the shared scheduler (PERF-03) |
| FR-6.5 | Customer feedback on closure | PASS | [PublicSupportController.java](../../../backend-v1/src/main/java/com/company/crm/support/controller/PublicSupportController.java) | - |

### 6.7 Marketing

| ID | Requirement | Status | Main evidence | Note |
|---|---|---|---|---|
| FR-7.1 | Create, schedule and launch campaigns | PASS | [CampaignController.java](../../../backend-v1/src/main/java/com/company/crm/campaign/controller/CampaignController.java) | Large launches need profiling (PERF-06) |
| FR-7.2 | Customer segmentation | PASS | [SegmentController.java](../../../backend-v1/src/main/java/com/company/crm/campaign/controller/SegmentController.java) | - |
| FR-7.3 | Track promotion use and redemption | PASS | [PromotionController.java](../../../backend-v1/src/main/java/com/company/crm/campaign/controller/PromotionController.java) | - |
| FR-7.4 | Campaign metrics | PASS | [CampaignTrackingController.java](../../../backend-v1/src/main/java/com/company/crm/campaign/controller/CampaignTrackingController.java) | - |
| FR-7.5 | AI segment recommendation | PASS | [CampaignController.java](../../../backend-v1/src/main/java/com/company/crm/campaign/controller/CampaignController.java) | - |
| FR-7.6 | AI campaign prediction | PASS | [CampaignController.java](../../../backend-v1/src/main/java/com/company/crm/campaign/controller/CampaignController.java) | - |
| FR-7.7 | AI personalised offers | PASS | [CustomerController.java](../../../backend-v1/src/main/java/com/company/crm/customer/controller/CustomerController.java) | - |

### 6.8 Sales team

| ID | Requirement | Status | Main evidence | Note |
|---|---|---|---|---|
| FR-8.1 | Targets per person or team | PASS | [SalesForceController.java](../../../backend-v1/src/main/java/com/company/crm/salesforce/controller/SalesForceController.java) | - |
| FR-8.2 | Attainment against target | PASS | [SalesForceController.java](../../../backend-v1/src/main/java/com/company/crm/salesforce/controller/SalesForceController.java) | - |
| FR-8.3 | Sales activity log | PASS | [SalesForceController.java](../../../backend-v1/src/main/java/com/company/crm/salesforce/controller/SalesForceController.java) | - |
| FR-8.4 | Attendance with check-in and check-out | PASS | [SalesForceController.java](../../../backend-v1/src/main/java/com/company/crm/salesforce/controller/SalesForceController.java) | - |
| FR-8.5 | Commission from configurable rules | PARTIAL | [SalesForceController.java](../../../backend-v1/src/main/java/com/company/crm/salesforce/controller/SalesForceController.java) | Calculation works, but records can be deleted with the deal (FUN-03) |

### 6.9 Dashboard and reports

| ID | Requirement | Status | Main evidence | Note |
|---|---|---|---|---|
| FR-9.1 | Configurable dashboard with headline metrics | PASS | [DashboardController.java](../../../backend-v1/src/main/java/com/company/crm/analytics/controller/DashboardController.java) | - |
| FR-9.2 | Sales report | PASS | [AnalyticsController.java](../../../backend-v1/src/main/java/com/company/crm/analytics/controller/AnalyticsController.java) | - |
| FR-9.3 | Customer report | PASS | [AnalyticsController.java](../../../backend-v1/src/main/java/com/company/crm/analytics/controller/AnalyticsController.java) | - |
| FR-9.4 | Revenue report | PASS | [AnalyticsController.java](../../../backend-v1/src/main/java/com/company/crm/analytics/controller/AnalyticsController.java) | - |
| FR-9.5 | Team performance report | PASS | [AnalyticsController.java](../../../backend-v1/src/main/java/com/company/crm/analytics/controller/AnalyticsController.java) | - |
| FR-9.6 | Filters by date, industry, team and user | PASS | [AnalyticsController.java](../../../backend-v1/src/main/java/com/company/crm/analytics/controller/AnalyticsController.java) | - |
| FR-9.7 | Report export | PASS | [AnalyticsController.java](../../../backend-v1/src/main/java/com/company/crm/analytics/controller/AnalyticsController.java) | Covered by ReportExportAndScheduleIntegrationTest |

### 6.10 AI features

| ID | Requirement | Status | Main evidence | Note |
|---|---|---|---|---|
| FR-AI-1.1 | Lead score from 0 to 100 | PASS | [LeadScoringService.java](../../../backend-v1/src/main/java/com/company/crm/ai/service/LeadScoringService.java) | Rule-based statistics, not machine learning |
| FR-AI-1.2 | Probability label | PASS | [LeadScoringService.java](../../../backend-v1/src/main/java/com/company/crm/ai/service/LeadScoringService.java) | - |
| FR-AI-1.3 | Sort and filter by score | PASS | [Leads.jsx](../../../frontend-v1/src/pages/leads/Leads.jsx) | - |
| FR-AI-2.1 | Revenue forecast | PASS | [ForecastService.java](../../../backend-v1/src/main/java/com/company/crm/ai/service/ForecastService.java) | Slow at scale (PERF-12) |
| FR-AI-2.2 | Close probability per deal | PASS | [DealProbabilityService.java](../../../backend-v1/src/main/java/com/company/crm/ai/service/DealProbabilityService.java) | Slow at scale (PERF-12) |
| FR-AI-2.3 | Forecast compared with target | PASS | [ForecastService.java](../../../backend-v1/src/main/java/com/company/crm/ai/service/ForecastService.java) | - |
| FR-AI-3.1 | Product recommendations | PASS | [ProductRecommendationService.java](../../../backend-v1/src/main/java/com/company/crm/ai/service/ProductRecommendationService.java) | - |
| FR-AI-3.2 | Best contact time | PASS | [ContactTimeService.java](../../../backend-v1/src/main/java/com/company/crm/ai/service/ContactTimeService.java) | - |
| FR-AI-3.3 | Sales approach and talking points | PASS | [AiController.java](../../../backend-v1/src/main/java/com/company/crm/ai/controller/AiController.java) | Covered by SalesAssistantIntegrationTest |
| FR-AI-4.1 | Natural-language chat | NOT VERIFIED | [AiAssistantService.java](../../../backend-v1/src/main/java/com/company/crm/ai/service/AiAssistantService.java) | Answer quality needs a live AI provider |
| FR-AI-4.2 | Structured results with summary | PASS | [AiAssistantService.java](../../../backend-v1/src/main/java/com/company/crm/ai/service/AiAssistantService.java) | - |
| FR-AI-4.3 | Suggested next action | PASS | [AiAssistantService.java](../../../backend-v1/src/main/java/com/company/crm/ai/service/AiAssistantService.java) | - |
| FR-AI-4.4 | Chat limited to authorised data | PASS | [AiAssistantService.java](../../../backend-v1/src/main/java/com/company/crm/ai/service/AiAssistantService.java) | - |
| FR-AI-5.1 | Draft from a short instruction | NOT VERIFIED | [AiWritingService.java](../../../backend-v1/src/main/java/com/company/crm/ai/service/AiWritingService.java) | Needs a live AI provider |
| FR-AI-5.2 | Review before sending | PASS | [AiDraftService.java](../../../backend-v1/src/main/java/com/company/crm/ai/service/AiDraftService.java) | - |
| FR-AI-5.3 | Email, follow-up, campaign and proposal content | PASS | [AiWritingService.java](../../../backend-v1/src/main/java/com/company/crm/ai/service/AiWritingService.java) | Types are supported; text quality not assessed |
| FR-AI-6.1 | Sentiment classification | NOT VERIFIED | [SentimentService.java](../../../backend-v1/src/main/java/com/company/crm/ai/service/SentimentService.java) | Accuracy needs a live provider and labelled data |
| FR-AI-6.2 | Churn-risk flag to owner and manager | PASS | [ChurnRiskService.java](../../../backend-v1/src/main/java/com/company/crm/ai/service/ChurnRiskService.java) | - |
| FR-AI-6.3 | Sentiment trend | PASS | [SentimentTrendService.java](../../../backend-v1/src/main/java/com/company/crm/ai/service/SentimentTrendService.java) | - |
| FR-AI-7.1 | Meeting recording with consent | PASS | [MeetingRecordingController.java](../../../backend-v1/src/main/java/com/company/crm/meeting/controller/MeetingRecordingController.java) | - |
| FR-AI-7.2 | AI meeting summary | NOT VERIFIED | [MeetingSummaryService.java](../../../backend-v1/src/main/java/com/company/crm/ai/service/MeetingSummaryService.java) | Needs a live AI provider |
| FR-AI-7.3 | Action items become tasks | PASS | [TaskController.java](../../../backend-v1/src/main/java/com/company/crm/task/controller/TaskController.java) | - |
| FR-AI-8.1 | Analyse activity and conversion | PASS | [SalesPerformanceService.java](../../../backend-v1/src/main/java/com/company/crm/ai/service/SalesPerformanceService.java) | - |
| FR-AI-8.2 | Personal coaching suggestions | PASS | [SalesCoachService.java](../../../backend-v1/src/main/java/com/company/crm/ai/service/SalesCoachService.java) | - |
| FR-AI-8.3 | Visible to salesperson and manager | PASS | [CoachingController.java](../../../backend-v1/src/main/java/com/company/crm/ai/controller/CoachingController.java) | - |
| FR-AI-9.1 | Detect duplicate customers | PASS | [DuplicateDetectionService.java](../../../backend-v1/src/main/java/com/company/crm/ai/service/DuplicateDetectionService.java) | - |
| FR-AI-9.2 | Detect duplicate contacts | PARTIAL | [DuplicateCheckService.java](../../../backend-v1/src/main/java/com/company/crm/customer/service/DuplicateCheckService.java) | Only by email, and only on entry |
| FR-AI-9.3 | Flag incorrect or incomplete data | FAIL | [AiController.java](../../../backend-v1/src/main/java/com/company/crm/ai/controller/AiController.java) | Not found (FUN-06) |
| FR-AI-9.4 | Guided merge | FAIL | [AiController.java](../../../backend-v1/src/main/java/com/company/crm/ai/controller/AiController.java) | Not found (FUN-05) |

### 6.11 Mobile app

| ID | Requirement | Status | Main evidence | Note |
|---|---|---|---|---|
| FR-M.1 | Log customer visits | PASS | [visit_form.dart](../../../mobile-v1/lib/ui/visit_form.dart) | - |
| FR-M.2 | View and update leads and opportunities | PASS | [pipeline_screens.dart](../../../mobile-v1/lib/ui/pipeline_screens.dart) | - |
| FR-M.3 | Submit meeting reports | PASS | [meetings_screen.dart](../../../mobile-v1/lib/ui/meetings_screen.dart) | - |
| FR-M.4 | Push notifications | NOT VERIFIED | [push_service.dart](../../../mobile-v1/lib/push/push_service.dart) | Needs a device and a configured Firebase project |
| FR-M.5 | Attendance check-in and check-out | PASS | [today_screen.dart](../../../mobile-v1/lib/ui/today_screen.dart) | - |
| FR-M.6 | Offline use with synchronisation | PASS | [outbox.dart](../../../mobile-v1/lib/sync/outbox.dart) | Covered by sync_test.dart |

### 7 Non-functional requirements

| ID | Requirement | Status | Main evidence | Note |
|---|---|---|---|---|
| NFR-7.1a | Dashboard loads within 3 s | NOT VERIFIED | [DashboardController.java](../../../backend-v1/src/main/java/com/company/crm/analytics/controller/DashboardController.java) | No live measurement was possible |
| NFR-7.1b | Search and filter within 2 s | PASS | [ScalePerformanceTest.java](../../../backend-v1/src/test/java/com/company/crm/performance/ScalePerformanceTest.java) | 26 to 264 ms locally with 50,000 leads; network time not included |
| NFR-7.1c | Statistical AI within 2 s | PARTIAL | [ScalePerformanceTest.java](../../../backend-v1/src/test/java/com/company/crm/performance/ScalePerformanceTest.java) | 4 of 7 calls met the target, 3 exceeded it (PERF-12) |
| NFR-7.1d | Generative AI within 8 s | PARTIAL | [application.properties](../../../backend-v1/src/main/resources/application.properties) | Two chained 8 s calls are possible (PERF-07) |
| NFR-7.2a | TLS 1.2 or higher | NOT VERIFIED | [interceptor.service.js](../../../frontend-v1/src/core/services/interceptor.service.js) | Provided by the hosts; not tested |
| NFR-7.2b | Encryption of sensitive data at rest | PARTIAL | [LocalDocumentStorage.java](../../../backend-v1/src/main/java/com/company/crm/common/storage/LocalDocumentStorage.java) | Personal fields are encrypted, files are not (DAT-01) |
| NFR-7.2c | Role-based access control | PASS | [RoleExpressions.java](../../../backend-v1/src/main/java/com/company/crm/common/security/RoleExpressions.java) | EndpointAuthorizationCoverageTest |
| NFR-7.2d | Audit trail | PASS | [AuditController.java](../../../backend-v1/src/main/java/com/company/crm/common/audit/AuditController.java) | - |
| NFR-7.3a | Horizontal scaling | PARTIAL | [LocalDocumentStorage.java](../../../backend-v1/src/main/java/com/company/crm/common/storage/LocalDocumentStorage.java) | Local files (DAT-01); scheduled jobs have no shared lock |
| NFR-7.3b | Add tenants without downtime | PASS | [AuthController.java](../../../backend-v1/src/main/java/com/company/crm/auth/controller/AuthController.java) | Self-service sign-up |
| NFR-7.4a | Retry and queue for outbound integrations | PARTIAL | [MailOutboxService.java](../../../backend-v1/src/main/java/com/company/crm/common/mail/MailOutboxService.java) | Exists, but starts only after a failure, never after a hang (PERF-01) |
| NFR-7.4b | Mobile offline queue | PASS | [outbox.dart](../../../mobile-v1/lib/sync/outbox.dart) | - |
| NFR-7.5 | 99.5% monthly uptime | NOT VERIFIED | [application.properties](../../../backend-v1/src/main/resources/application.properties) | No monitoring data available |
| NFR-7.6a | Modular code | PASS | [LeadController.java](../../../backend-v1/src/main/java/com/company/crm/lead/controller/LeadController.java) | Package per module |
| NFR-7.6b | Stages, SLA and commission configurable | PASS | [TenantSettingsController.java](../../../backend-v1/src/main/java/com/company/crm/tenant/controller/TenantSettingsController.java) | - |
| NFR-7.7 | WCAG 2.1 AA | NOT VERIFIED | [AppRoutes.jsx](../../../frontend-v1/src/routes/AppRoutes.jsx) | No accessibility test was run |
| NFR-7.8 | Latest two versions of four browsers | NOT VERIFIED | [AppRoutes.jsx](../../../frontend-v1/src/routes/AppRoutes.jsx) | No browser matrix was run |
| NFR-7.9 | Responsive web app | NOT VERIFIED | [AppRoutes.jsx](../../../frontend-v1/src/routes/AppRoutes.jsx) | Responsive classes exist; not checked on devices |

### 8-10 Architecture, database, API

| ID | Requirement | Status | Main evidence | Note |
|---|---|---|---|---|
| ARCH-8 | Specified technology stack | PARTIAL | [pom.xml](../../../backend-v1/pom.xml) | Different backend, frontend and AI provider (ARC-02) |
| DB-9.1a | PostgreSQL as system of record | PASS | [application.properties](../../../backend-v1/src/main/resources/application.properties) | - |
| DB-9.1b | MongoDB for semi-structured data | FAIL | [pom.xml](../../../backend-v1/pom.xml) | Not used (ARC-02); low practical impact |
| DB-9.1c | Tenant data isolation | PASS | [ScopeSpecifications.java](../../../backend-v1/src/main/java/com/company/crm/common/scope/ScopeSpecifications.java) | Covered by isolation tests |
| DB-9.1d | Scheduled backups with retention | NOT VERIFIED | [docker-compose.yml](../../../backend-v1/docker-compose.yml) | Not in the repository (DAT-03) |
| API-10.1a | Versioned REST API | FAIL | [AiController.java](../../../backend-v1/src/main/java/com/company/crm/ai/controller/AiController.java) | /api without a version (ARC-01) |
| API-10.1b | Token authentication | PASS | [JwtAuthFilter.java](../../../backend-v1/src/main/java/com/company/crm/common/security/JwtAuthFilter.java) | - |
| API-10.1c | Role check on every endpoint | PASS | [EndpointAuthorizationCoverageTest.java](../../../backend-v1/src/test/java/com/company/crm/security/EndpointAuthorizationCoverageTest.java) | - |
| API-10.1d | Standard errors with request ID | PASS | [GlobalExceptionHandler.java](../../../backend-v1/src/main/java/com/company/crm/common/exception/GlobalExceptionHandler.java) | - |
| API-10.1e | Asynchronous handling for long AI calls | PARTIAL | [AiController.java](../../../backend-v1/src/main/java/com/company/crm/ai/controller/AiController.java) | AI calls are synchronous with a time limit |
| API-10.2 | API groups for all modules | PASS | [DataModelAndApiGroupsIntegrationTest.java](../../../backend-v1/src/test/java/com/company/crm/DataModelAndApiGroupsIntegrationTest.java) | - |

### 11-12 UI and navigation

| ID | Requirement | Status | Main evidence | Note |
|---|---|---|---|---|
| UI-11.1a | Persistent main navigation | PASS | [AppRoutes.jsx](../../../frontend-v1/src/routes/AppRoutes.jsx) | - |
| UI-11.1b | Customer 360 as one page | PASS | [CustomerDetail.jsx](../../../frontend-v1/src/pages/customers/CustomerDetail.jsx) | - |
| UI-11.1c | Kanban with drag and drop | PASS | [Leads.jsx](../../../frontend-v1/src/pages/leads/Leads.jsx) | - |
| UI-11.1d | AI content marked and reviewed | PASS | [AiDraftService.java](../../../backend-v1/src/main/java/com/company/crm/ai/service/AiDraftService.java) | - |
| UI-11.1e | Consistent design system | NOT VERIFIED | [AppRoutes.jsx](../../../frontend-v1/src/routes/AppRoutes.jsx) | No visual review was made |
| UI-11.1f | Inline validation | PASS | [Signup.jsx](../../../frontend-v1/src/pages/auth/Signup.jsx) | - |
| UI-11.2a | Summary cards and charts | PASS | [ExecutiveDashboard.jsx](../../../frontend-v1/src/pages/dashboard/ExecutiveDashboard.jsx) | - |
| UI-11.2b | Date filter and drill-down | PASS | [Reports.jsx](../../../frontend-v1/src/pages/reports/Reports.jsx) | - |
| NAV-12.1 | Lead-to-customer flow | PARTIAL | [LeadService.java](../../../backend-v1/src/main/java/com/company/crm/lead/service/LeadService.java) | FUN-07 |
| NAV-12.2 | Quotation flow | PARTIAL | [QuotationService.java](../../../backend-v1/src/main/java/com/company/crm/quotation/service/QuotationService.java) | FUN-01, FUN-02 |
| NAV-12.3 | Service ticket flow | PASS | [ServiceTicketController.java](../../../backend-v1/src/main/java/com/company/crm/support/controller/ServiceTicketController.java) | - |
| NAV-12.4 | Menu and sub-screens | PASS | [AppRoutes.jsx](../../../frontend-v1/src/routes/AppRoutes.jsx) | - |

### 13 Business rules

| ID | Requirement | Status | Main evidence | Note |
|---|---|---|---|---|
| BR-1 | Lead stages in order, overrides logged | PASS | [LeadService.java](../../../backend-v1/src/main/java/com/company/crm/lead/service/LeadService.java) | - |
| BR-2 | Converted lead creates customer and opportunity | PASS | [LeadService.java](../../../backend-v1/src/main/java/com/company/crm/lead/service/LeadService.java) | - |
| BR-3 | Discounts above the threshold need approval | PARTIAL | [QuotationService.java](../../../backend-v1/src/main/java/com/company/crm/quotation/service/QuotationService.java) | FUN-01, FUN-08 |
| BR-4 | SLA per ticket priority | PASS | [ServiceTicketController.java](../../../backend-v1/src/main/java/com/company/crm/support/controller/ServiceTicketController.java) | - |
| BR-5 | Commission from won deals | PASS | [SalesForceController.java](../../../backend-v1/src/main/java/com/company/crm/salesforce/controller/SalesForceController.java) | - |
| BR-6 | AI content reviewed before sending | PASS | [AiDraftService.java](../../../backend-v1/src/main/java/com/company/crm/ai/service/AiDraftService.java) | - |
| BR-7 | Data scoped to the tenant | PASS | [ScopeSpecifications.java](../../../backend-v1/src/main/java/com/company/crm/common/scope/ScopeSpecifications.java) | - |
| BR-8 | No permanent deletion of customers with history | PASS | [CustomerController.java](../../../backend-v1/src/main/java/com/company/crm/customer/controller/CustomerController.java) | Deals with commission are not protected (FUN-03) |

### 14 Roles

| ID | Requirement | Status | Main evidence | Note |
|---|---|---|---|---|
| ROLE-1 | Tenant administrator: full access | PARTIAL | [UserController.java](../../../backend-v1/src/main/java/com/company/crm/user/controller/UserController.java) | Cannot manage existing users (FUN-04) |
| ROLE-2 | Sales manager: team scope | PARTIAL | [DataScopeResolver.java](../../../backend-v1/src/main/java/com/company/crm/common/scope/DataScopeResolver.java) | Sees everything without a team (FUN-11) |
| ROLE-3 | Sales executive: own records | PARTIAL | [LeadService.java](../../../backend-v1/src/main/java/com/company/crm/lead/service/LeadService.java) | Can assign to others (FUN-12) |
| ROLE-4 | Marketing executive | PASS | [CampaignController.java](../../../backend-v1/src/main/java/com/company/crm/campaign/controller/CampaignController.java) | - |
| ROLE-5 | Service agent: assigned customers | PARTIAL | [DataScopeResolver.java](../../../backend-v1/src/main/java/com/company/crm/common/scope/DataScopeResolver.java) | Customer access is company-wide |
| ROLE-6 | Finance approver | PASS | [QuotationController.java](../../../backend-v1/src/main/java/com/company/crm/quotation/controller/QuotationController.java) | - |
| ROLE-7 | Executive or owner: read-only | PASS | [RoleExpressions.java](../../../backend-v1/src/main/java/com/company/crm/common/security/RoleExpressions.java) | - |

### 15-16 Validation and errors

| ID | Requirement | Status | Main evidence | Note |
|---|---|---|---|---|
| VAL-1 | Email format and duplicate flag | PASS | [DuplicateCheckService.java](../../../backend-v1/src/main/java/com/company/crm/customer/service/DuplicateCheckService.java) | - |
| VAL-2 | Phone format | PASS | [CustomerController.java](../../../backend-v1/src/main/java/com/company/crm/customer/controller/CustomerController.java) | - |
| VAL-3 | Company name required, duplicates checked | PASS | [DuplicateCheckService.java](../../../backend-v1/src/main/java/com/company/crm/customer/service/DuplicateCheckService.java) | - |
| VAL-4 | Positive quantity and price, discount 0 to 100 | PARTIAL | [QuotationLineItemReqDto.java](../../../backend-v1/src/main/java/com/company/crm/quotation/dto/request/QuotationLineItemReqDto.java) | Price 0 is accepted (FUN-14) |
| VAL-5 | Block sending above the discount threshold | PASS | [QuotationService.java](../../../backend-v1/src/main/java/com/company/crm/quotation/service/QuotationService.java) | On the send path only: see BR-3 |
| VAL-6 | Document type and size limits | PASS | [CustomerDocumentIntegrationTest.java](../../../backend-v1/src/test/java/com/company/crm/customer/CustomerDocumentIntegrationTest.java) | - |
| VAL-7 | Stage order with logged overrides | PASS | [LeadService.java](../../../backend-v1/src/main/java/com/company/crm/lead/service/LeadService.java) | - |
| VAL-8 | Mandatory fields | PASS | [LeadController.java](../../../backend-v1/src/main/java/com/company/crm/lead/controller/LeadController.java) | - |
| ERR-1 | Readable messages | PASS | [GlobalExceptionHandler.java](../../../backend-v1/src/main/java/com/company/crm/common/exception/GlobalExceptionHandler.java) | - |
| ERR-2 | No internal details shown | PARTIAL | [CommunicationController.java](../../../backend-v1/src/main/java/com/company/crm/communication/controller/CommunicationController.java) | Raw mail error text is stored and shown in the communication log |
| ERR-3 | Integration failures handled gracefully | PARTIAL | [MailService.java](../../../backend-v1/src/main/java/com/company/crm/common/mail/MailService.java) | A hang is not handled (PERF-01) |
| ERR-4 | Mobile shows offline status and queue | PASS | [sync_screen.dart](../../../mobile-v1/lib/ui/sync_screen.dart) | - |
| ERR-5 | Alert on critical errors | PASS | [OpsAlertServiceTest.java](../../../backend-v1/src/test/java/com/company/crm/common/ops/OpsAlertServiceTest.java) | - |

### 17-18 Notifications and reports

| ID | Requirement | Status | Main evidence | Note |
|---|---|---|---|---|
| NOT-1 | Configurable events and channels | PASS | [NotificationSettingsController.java](../../../backend-v1/src/main/java/com/company/crm/notification/settings/NotificationSettingsController.java) | - |
| NOT-2 | Consent and opt-out respected | PASS | [NotificationsAndConsentIntegrationTest.java](../../../backend-v1/src/test/java/com/company/crm/notification/NotificationsAndConsentIntegrationTest.java) | - |
| NOT-3 | Delivery status logged | PASS | [NotificationController.java](../../../backend-v1/src/main/java/com/company/crm/notification/controller/NotificationController.java) | - |
| REP-1 | PDF and Excel export | PASS | [AnalyticsController.java](../../../backend-v1/src/main/java/com/company/crm/analytics/controller/AnalyticsController.java) | - |
| REP-2 | Scheduled reports by email | PASS | [ReportScheduleController.java](../../../backend-v1/src/main/java/com/company/crm/analytics/controller/ReportScheduleController.java) | Delivery is subject to PERF-01 |
| REP-3 | Report data limited by role | PASS | [AnalyticsController.java](../../../backend-v1/src/main/java/com/company/crm/analytics/controller/AnalyticsController.java) | - |
| REP-4 | Service and campaign reports | PASS | [AnalyticsController.java](../../../backend-v1/src/main/java/com/company/crm/analytics/controller/AnalyticsController.java) | - |

### 19 Integrations

| ID | Requirement | Status | Main evidence | Note |
|---|---|---|---|---|
| INT-1 | Screens to connect each integration with own credentials | PARTIAL | [IntegrationKeyController.java](../../../backend-v1/src/main/java/com/company/crm/integration/controller/IntegrationKeyController.java) | ERP keys only; other providers are set per server |
| INT-2 | Notify on authentication failure | PASS | [IntegrationHealthController.java](../../../backend-v1/src/main/java/com/company/crm/integration/health/IntegrationHealthController.java) | - |
| INT-3 | Log outbound calls | PASS | [IntegrationCallLog.java](../../../backend-v1/src/main/java/com/company/crm/integration/calllog/IntegrationCallLog.java) | - |
| INT-4 | ERP synchronisation | PARTIAL | [ErpSyncService.java](../../../backend-v1/src/main/java/com/company/crm/integration/service/ErpSyncService.java) | DAT-02, PERF-05 |
| INT-5 | Payment gateway | NOT VERIFIED | [PaymentController.java](../../../backend-v1/src/main/java/com/company/crm/payment/controller/PaymentController.java) | No payment was triggered |
| INT-6 | Cloud storage | FAIL | [LocalDocumentStorage.java](../../../backend-v1/src/main/java/com/company/crm/common/storage/LocalDocumentStorage.java) | Local disk only (DAT-01) |

### 20 Security

| ID | Requirement | Status | Main evidence | Note |
|---|---|---|---|---|
| SEC-20.1a | Password policy and MFA | PASS | [MfaController.java](../../../backend-v1/src/main/java/com/company/crm/auth/mfa/MfaController.java) | - |
| SEC-20.1b | RBAC on API and UI | PASS | [AppRoutes.jsx](../../../frontend-v1/src/routes/AppRoutes.jsx) | - |
| SEC-20.1c | Tenant isolation | PASS | [NfrSecurityReliabilityIntegrationTest.java](../../../backend-v1/src/test/java/com/company/crm/security/NfrSecurityReliabilityIntegrationTest.java) | - |
| SEC-20.2a | Passwords hashed and salted | PASS | [Security.java](../../../backend-v1/src/main/java/com/company/crm/common/security/Security.java) | - |
| SEC-20.3a | Minimal data sent to AI providers | PASS | [AiRedactorTest.java](../../../backend-v1/src/test/java/com/company/crm/ai/AiRedactorTest.java) | - |
| SEC-20.3b | Exclude sensitive customers from AI | PASS | [ApiPrivacyEditionsIntegrationTest.java](../../../backend-v1/src/test/java/com/company/crm/dataprotection/ApiPrivacyEditionsIntegrationTest.java) | - |
| SEC-20.4a | Audit log of key actions | PASS | [AuditController.java](../../../backend-v1/src/main/java/com/company/crm/common/audit/AuditController.java) | - |
| SEC-20.4b | Data export and deletion requests | PASS | [DataRequestController.java](../../../backend-v1/src/main/java/com/company/crm/dataprotection/DataRequestController.java) | - |

### 21 Deployment

| ID | Requirement | Status | Main evidence | Note |
|---|---|---|---|---|
| DEP-21a | Containerised or managed deployment | PARTIAL | [Dockerfile](../../../backend-v1/Dockerfile) | DEP-03, DEP-04 |
| DEP-21b | Separate environments | NOT VERIFIED | [auto-merge.yml](../../../.github/workflows/auto-merge.yml) | Branch names suggest it; not confirmed |
| DEP-21c | CI/CD builds, tests and deploys | FAIL | [auto-merge.yml](../../../.github/workflows/auto-merge.yml) | DEP-02 |
| DEP-21d | Automated, tested backups | NOT VERIFIED | [docker-compose.yml](../../../backend-v1/docker-compose.yml) | DAT-03 |
| DEP-21e | Published in both app stores | NOT VERIFIED | [build.gradle.kts](../../../mobile-v1/android/app/build.gradle.kts) | Debug signing suggests not yet (DEP-05) |

### 22 Testing

| ID | Requirement | Status | Main evidence | Note |
|---|---|---|---|---|
| TST-22a | Unit tests | PARTIAL | [SubscriptionServiceTest.java](../../../backend-v1/src/test/java/com/company/crm/subscription/SubscriptionServiceTest.java) | Backend and mobile only |
| TST-22b | Integration tests | PASS | [SaasFlowIntegrationTest.java](../../../backend-v1/src/test/java/com/company/crm/SaasFlowIntegrationTest.java) | Results in report 09 |
| TST-22c | End-to-end workflow tests | FAIL | [package.json](../../../frontend-v1/package.json) | TST-01 |
| TST-22d | AI accuracy validation | NOT VERIFIED | [AiController.java](../../../backend-v1/src/main/java/com/company/crm/ai/controller/AiController.java) | Needs a labelled data set |
| TST-22e | Performance tests | PARTIAL | [ScalePerformanceTest.java](../../../backend-v1/src/test/java/com/company/crm/performance/ScalePerformanceTest.java) | One local scale test; no load test |
| TST-22f | Security testing | NOT VERIFIED | [Security.java](../../../backend-v1/src/main/java/com/company/crm/common/security/Security.java) | No penetration test evidence |
| TST-22g | Usability testing | NOT VERIFIED | [AppRoutes.jsx](../../../frontend-v1/src/routes/AppRoutes.jsx) | No evidence |
| TST-22h | Mobile testing on devices | NOT VERIFIED | [sync_test.dart](../../../mobile-v1/test/sync_test.dart) | Automated tests only |
| TST-22i | User acceptance testing | NOT VERIFIED | [LeadController.java](../../../backend-v1/src/main/java/com/company/crm/lead/controller/LeadController.java) | No evidence |

### 23 Future enhancements

| ID | Requirement | Status | Main evidence | Note |
|---|---|---|---|---|
| FUT-1 | Autonomous sales agent | NOT APPLICABLE | - | Out of Phase 1 scope |
| FUT-2 | Voice CRM | NOT APPLICABLE | - | Out of Phase 1 scope |
| FUT-3 | Predictive retention | NOT APPLICABLE | - | Out of Phase 1 scope |
| FUT-4 | Industry marketplace | NOT APPLICABLE | - | Out of Phase 1 scope |
