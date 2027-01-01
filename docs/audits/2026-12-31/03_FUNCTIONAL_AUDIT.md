# Functional audit

## Overview

| Module | Assessment |
|---|---|
| Customers | Complete, except for merging and data-quality checks |
| Leads | Complete flow. Conversion drops history and value |
| Pipeline | Complete. Deleting deals is unsafe |
| Quotations | Complete features, but weak status control. This is the module with the most serious logic errors |
| Communication | Complete. The inbox can hide messages, and email can hang |
| Service | Complete, including SLA and feedback |
| Marketing | Complete. Large launches need a timing test |
| Sales team | Complete. Commission history is not protected |
| Dashboard and reports | Complete, with export and scheduling |
| AI features | Present, with data limits and human review. Merge and data-quality flags are missing |
| Administration | Users can be added but not changed or removed |
| Mobile app | All six functions exist. Push was not tested on a device |

## Findings

### FUN-01: Discount approval can be bypassed by recording the customer's approval

**HIGH** · Confidence: High · Effort: Low · Phase 1 · SRS BR-3, FR-4.3, FR-4.5

- **Where:** [QuotationService.java:252](../../../backend-v1/src/main/java/com/company/crm/quotation/service/QuotationService.java#L252), [QuotationService.java:261](../../../backend-v1/src/main/java/com/company/crm/quotation/service/QuotationService.java#L261)
- **Current behaviour:** Staff can set any quotation to Approved, including a draft or one whose discount is pending or rejected. Only send() checks the discount.
- **Root cause:** The status change does not check the current state.
- **Business impact:** A salesperson can finalise an unauthorised discount. The ERP feed then exports it as an approved order.
- **Technical impact:** BR-3 is enforced on one path only.
- **Evidence and reproducibility:** By inspection: create a draft above the threshold and record 'approved'.
- **Recommendation:** Define the allowed status changes in one place and require a sent quotation with a cleared discount before Approved.
- **Expected benefit:** Enforces BR-3 everywhere.

### FUN-02: Approved quotations can be edited or sent again

**HIGH** · Confidence: High · Effort: Medium · Phase 2 · SRS FR-4.1, FR-4.5

- **Where:** [QuotationService.java:114](../../../backend-v1/src/main/java/com/company/crm/quotation/service/QuotationService.java#L114), [QuotationService.java:144](../../../backend-v1/src/main/java/com/company/crm/quotation/service/QuotationService.java#L144), [QuotationService.java:158](../../../backend-v1/src/main/java/com/company/crm/quotation/service/QuotationService.java#L158)
- **Current behaviour:** updateQuotation() accepts changes to prices and lines in any status. send() resets an Approved or Rejected quotation to Pending without clearing the approval date.
- **Root cause:** No locking after the customer's answer.
- **Business impact:** The document a customer accepted can differ from what the system stores.
- **Technical impact:** The approved figure is mutable, so reports and ERP exports can change afterwards.
- **Evidence and reproducibility:** By inspection.
- **Recommendation:** Lock quotations after a response and create a new revision for changes.
- **Expected benefit:** Trustworthy records.

### FUN-03: Deleting an opportunity also deletes its commission record, even if paid

**HIGH** · Confidence: High · Effort: Low · Phase 1 · SRS FR-8.5, BR-8

- **Where:** [OpportunityService.java:244](../../../backend-v1/src/main/java/com/company/crm/sales/service/OpportunityService.java#L244), [V34__add_sales_force_management.sql:80](../../../backend-v1/src/main/resources/db/migration/V34__add_sales_force_management.sql#L80)
- **Current behaviour:** Sales executives may permanently delete their deals. commission_entries is linked with ON DELETE CASCADE.
- **Root cause:** Hard delete combined with a cascading foreign key.
- **Business impact:** Payroll history and won revenue can disappear.
- **Technical impact:** Only the audit entry of the deletion remains.
- **Evidence and reproducibility:** By inspection of code and schema.
- **Recommendation:** Block deletion of won deals and deals with commission, archive instead, and change the constraint to RESTRICT.
- **Expected benefit:** Protects financial history.

### FUN-04: There is no way to edit, deactivate or change the role of a user

**HIGH** · Confidence: High · Effort: Medium · Phase 1 · SRS §14, §20.1, §12.4

- **Where:** [UserController.java:32](../../../backend-v1/src/main/java/com/company/crm/user/controller/UserController.java#L32), [UserController.java:26](../../../backend-v1/src/main/java/com/company/crm/user/controller/UserController.java#L26)
- **Current behaviour:** The user API can only list and create. No code path sets a user to Deactivated, although login and plan limits handle that status.
- **Root cause:** User lifecycle was not built.
- **Business impact:** When an employee leaves, an administrator cannot remove their access or free the seat.
- **Technical impact:** Only direct database changes, or suspending the whole company, stop a user.
- **Evidence and reproducibility:** By inspection of all controllers.
- **Recommendation:** Add edit, role change, deactivate and reactivate, with audit entries, token revocation and record reassignment.
- **Expected benefit:** Safe off-boarding.

### FUN-05: Duplicate customers cannot be merged

**HIGH** · Confidence: High · Effort: High · Phase 3 · SRS FR-AI-9.4

- **Where:** [AiController.java:273](../../../backend-v1/src/main/java/com/company/crm/ai/controller/AiController.java#L273)
- **Current behaviour:** Duplicates are detected and can be dismissed, but no merge function exists in the API or the web app.
- **Root cause:** Not implemented.
- **Business impact:** Duplicate records and split histories remain.
- **Technical impact:** A mandatory requirement is missing.
- **Evidence and reproducibility:** By search of both code bases.
- **Recommendation:** Build a guided merge that moves contacts, deals, quotations, tickets, messages and files to the surviving record in one audited transaction.
- **Expected benefit:** Clean customer data.

### FUN-06: Existing records with incorrect or incomplete data are not flagged

**MEDIUM** · Confidence: High · Effort: Medium · Phase 3 · SRS FR-AI-9.3

- **Where:** [AiController.java:264](../../../backend-v1/src/main/java/com/company/crm/ai/controller/AiController.java#L264)
- **Current behaviour:** Email and phone formats are checked on entry, but nothing reviews stored or imported records.
- **Root cause:** Not implemented.
- **Business impact:** Data problems remain hidden.
- **Technical impact:** A mandatory requirement is missing.
- **Evidence and reproducibility:** By search of both code bases.
- **Recommendation:** Add a data-quality list with missing or invalid fields per record.
- **Expected benefit:** Better data.

### FUN-07: Converting a lead loses its history, value and plan check

**MEDIUM** · Confidence: High · Effort: Medium · Phase 3 · SRS FR-2.6, §12.1, FR-5.6

- **Where:** [LeadService.java:217](../../../backend-v1/src/main/java/com/company/crm/lead/service/LeadService.java#L217), [OpportunityService.java:300](../../../backend-v1/src/main/java/com/company/crm/sales/service/OpportunityService.java#L300), [CommunicationService.java:96](../../../backend-v1/src/main/java/com/company/crm/communication/service/CommunicationService.java#L96)
- **Current behaviour:** Conversion creates a customer and a deal, but earlier messages and meetings stay attached to the lead and do not appear on the customer's timeline. The budget is not copied (deal value 0), and neither the plan's customer limit nor duplicates are checked.
- **Root cause:** Only basic fields are copied.
- **Business impact:** Salespeople lose context at the moment a prospect becomes a customer, and forecasts are understated.
- **Technical impact:** SRS asks for history to be preserved.
- **Evidence and reproducibility:** By inspection.
- **Recommendation:** Include the original lead's history in the customer timeline, copy the budget, and check limits and duplicates.
- **Expected benefit:** Continuous customer history.

### FUN-08: Discount approval has no self-approval or team check

**MEDIUM** · Confidence: High · Effort: Low · Phase 2 · SRS BR-3, §14

- **Where:** [QuotationService.java:274](../../../backend-v1/src/main/java/com/company/crm/quotation/service/QuotationService.java#L274), [QuotationController.java:116](../../../backend-v1/src/main/java/com/company/crm/quotation/controller/QuotationController.java#L116)
- **Current behaviour:** Any user in the approving roles can approve any quotation in the company, including their own.
- **Root cause:** Missing owner and scope checks.
- **Business impact:** The control can be sidestepped by the person it should restrain.
- **Technical impact:** The notifier excludes the requester, but the approval itself does not.
- **Evidence and reproducibility:** By inspection.
- **Recommendation:** Reject approval by the owner or creator and apply the manager's team scope.
- **Expected benefit:** Real separation of duties.

### FUN-09: Two quotations created at the same moment can get the same number, and one fails

**MEDIUM** · Confidence: High · Effort: Low · Phase 2 · SRS FR-4.1

- **Where:** [QuotationService.java:356](../../../backend-v1/src/main/java/com/company/crm/quotation/service/QuotationService.java#L356), [GlobalExceptionHandler.java:109](../../../backend-v1/src/main/java/com/company/crm/common/exception/GlobalExceptionHandler.java#L109)
- **Current behaviour:** The number is the current count plus one. A unique constraint rejects the second, and the user sees a generic error.
- **Root cause:** Count-based numbering without a lock.
- **Business impact:** Occasional failed saves in busy teams.
- **Technical impact:** No handler for DataIntegrityViolationException exists, so the response is HTTP 500.
- **Evidence and reproducibility:** By inspection. The race was not executed.
- **Recommendation:** Use a per-tenant counter row or a retry on conflict.
- **Expected benefit:** No lost quotations.

### FUN-10: The inbox can hide a salesperson's messages

**MEDIUM** · Confidence: High · Effort: Medium · Phase 2 · SRS FR-5.6, §12.4

- **Where:** [CommunicationService.java:120](../../../backend-v1/src/main/java/com/company/crm/communication/service/CommunicationService.java#L120)
- **Current behaviour:** The newest 500 messages of the whole company are loaded and only then filtered by user, channel and direction.
- **Root cause:** The limit is applied before the filter.
- **Business impact:** In busy companies, a salesperson's inbox can be empty although messages exist.
- **Technical impact:** No paging, so older messages cannot be reached.
- **Evidence and reproducibility:** By inspection.
- **Recommendation:** Filter in the query and add paging.
- **Expected benefit:** A complete inbox.

### FUN-11: A sales manager without a team sees the whole company's data

**MEDIUM** · Confidence: High · Effort: Low · Phase 2 · SRS §14, §9 acceptance criteria

- **Where:** [DataScopeResolver.java:73](../../../backend-v1/src/main/java/com/company/crm/common/scope/DataScopeResolver.java#L73)
- **Current behaviour:** If a manager is not assigned to a team, visibility falls back to all records and only a warning is logged.
- **Root cause:** Fail-open default.
- **Business impact:** New managers see more than intended.
- **Technical impact:** Contradicts the 'Full (team)' scope in the role matrix.
- **Evidence and reproducibility:** By inspection.
- **Recommendation:** Fall back to own records and show an 'assign a team' message.
- **Expected benefit:** Least privilege.

### FUN-12: Sales executives can assign records to other people

**MEDIUM** · Confidence: High · Effort: Low · Phase 2 · SRS §14, FR-2.3

- **Where:** [LeadService.java:251](../../../backend-v1/src/main/java/com/company/crm/lead/service/LeadService.java#L251), [OpportunityService.java:312](../../../backend-v1/src/main/java/com/company/crm/sales/service/OpportunityService.java#L312), [QuotationService.java:308](../../../backend-v1/src/main/java/com/company/crm/quotation/service/QuotationService.java#L308)
- **Current behaviour:** ownerId in create and update requests is accepted for any colleague, although reassigning leads is meant to be limited to managers.
- **Root cause:** The field is not checked against the role.
- **Business impact:** Deals, and therefore commission, can be moved between people.
- **Technical impact:** Bypasses the dedicated assignment endpoint and its audit trail.
- **Evidence and reproducibility:** By inspection.
- **Recommendation:** Ignore or reject ownerId unless the user may assign.
- **Expected benefit:** Correct ownership and commission.

### FUN-13: Email addresses are case-sensitive at sign-in

**MEDIUM** · Confidence: High · Effort: Low · Phase 2 · SRS §20.1, §15

- **Where:** [AuthService.java:85](../../../backend-v1/src/main/java/com/company/crm/auth/service/AuthService.java#L85), [UserRepository.java:19](../../../backend-v1/src/main/java/com/company/crm/user/repository/UserRepository.java#L19)
- **Current behaviour:** Addresses are stored and compared exactly as typed.
- **Root cause:** No normalisation.
- **Business impact:** Users who signed up as Asha@... cannot sign in as asha@..., and duplicate accounts are possible.
- **Technical impact:** The unique constraint is case-sensitive too.
- **Evidence and reproducibility:** By inspection.
- **Recommendation:** Store addresses in lower case and add a unique index on lower(email) after checking for collisions.
- **Expected benefit:** Fewer login problems.

### FUN-14: Smaller validation gaps

**LOW** · Confidence: High · Effort: Low · Phase 3 · SRS §15, FR-6.3

- **Where:** [QuotationLineItemReqDto.java:21](../../../backend-v1/src/main/java/com/company/crm/quotation/dto/request/QuotationLineItemReqDto.java#L21), [ServiceTicketService.java:243](../../../backend-v1/src/main/java/com/company/crm/support/service/ServiceTicketService.java#L243), [CustomerService.java:241](../../../backend-v1/src/main/java/com/company/crm/customer/service/CustomerService.java#L241)
- **Current behaviour:** A unit price of 0 is accepted although the SRS asks for a positive value. A ticket can be assigned to any role. Updating a customer without an ownerId silently makes the editor the owner (the web form does send it).
- **Root cause:** Incomplete checks.
- **Business impact:** Occasional incorrect data.
- **Technical impact:** Mostly reachable through the API.
- **Evidence and reproducibility:** By inspection.
- **Recommendation:** Add the three checks, and keep the current owner when ownerId is missing.
- **Expected benefit:** Cleaner data.
