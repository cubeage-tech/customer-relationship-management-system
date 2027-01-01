# Risk assessment

## Main risks

Likelihood is a judgement from the code, not a statistic.

| Risk | Likelihood | Impact | Findings |
|---|---|---|---|
| Someone uses the committed credentials | High if they are still valid | Very high: customer data | [SEC-01](07_SECURITY_AUDIT.md) |
| Forged administrator access through built-in values | Unknown until production is checked | Very high | [SEC-02](07_SECURITY_AUDIT.md) |
| Users see timeouts and repeat actions | High | High: duplicates and lost trust | [PERF-01](04_PERFORMANCE_AUDIT.md), [PERF-02](04_PERFORMANCE_AUDIT.md), [DEP-01](05_VERCEL_RENDER_ANALYSIS.md) |
| Reminders and SLA escalations stop unnoticed | Medium | High | [PERF-03](04_PERFORMANCE_AUDIT.md) |
| Uploaded files are lost on deploy | Unknown until the disk is checked | High | [DAT-01](06_DATABASE_AUDIT.md) |
| Former employees keep access | High | High | [FUN-04](03_FUNCTIONAL_AUDIT.md), [SEC-03](07_SECURITY_AUDIT.md) |
| Unapproved discounts or changed quotations | Medium | High: revenue | [FUN-01](03_FUNCTIONAL_AUDIT.md), [FUN-02](03_FUNCTIONAL_AUDIT.md), [FUN-08](03_FUNCTIONAL_AUDIT.md) |
| Commission history is deleted | Medium | High: payroll | [FUN-03](03_FUNCTIONAL_AUDIT.md) |
| Faulty code is released | High | Medium | [DEP-02](05_VERCEL_RENDER_ANALYSIS.md), [TST-01](08_ARCHITECTURE_CODE_QUALITY.md) |
| Data cannot be restored after a failure | Unknown | Very high | [DAT-03](06_DATABASE_AUDIT.md) |

## Open questions

These could change the priorities, and only someone with access can answer them.

| Question | Who can answer | Why it matters |
|---|---|---|
| Which Render plan is used, and is there a persistent disk? | Hosting owner | Decides [DEP-01](05_VERCEL_RENDER_ANALYSIS.md) and [DAT-01](06_DATABASE_AUDIT.md) |
| Are the committed credentials still valid? | Owners of the database, mail and payment accounts | Decides the urgency of [SEC-01](07_SECURITY_AUDIT.md) |
| Does production set its own signing secret and administrator password? | Hosting owner | [SEC-02](07_SECURITY_AUDIT.md) becomes critical if not |
| Which requests time out, and when? | Support or users | Identifies the cause with the table in [report 04](04_PERFORMANCE_AUDIT.md) |
| Are backups running, and was a restore tested? | Database owner | Decides [DAT-03](06_DATABASE_AUDIT.md) |
| Does the client accept the different technology stack? | Client | Closes [ARC-02](08_ARCHITECTURE_CODE_QUALITY.md) |
