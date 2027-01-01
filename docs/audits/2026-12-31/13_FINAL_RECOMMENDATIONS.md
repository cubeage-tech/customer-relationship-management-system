# Final recommendations

## Recommendation

Do not release to paying customers until Phase 1 of the [roadmap](11_OPTIMIZATION_ROADMAP.md) is complete. The product does not need a rewrite or new infrastructure. Most serious problems are local and have a clear fix.

## Today

1. Rotate the three committed credentials ([SEC-01](07_SECURITY_AUDIT.md)).
2. Check the production variables, Render plan, disk and backups with the list in [report 05](05_VERCEL_RENDER_ANALYSIS.md).

## Next release

1. Mail timeouts, then background sending ([PERF-01](04_PERFORMANCE_AUDIT.md))
2. Quotation status rules and protected commission records ([FUN-01](03_FUNCTIONAL_AUDIT.md), [FUN-03](03_FUNCTIONAL_AUDIT.md))
3. User deactivation ([FUN-04](03_FUNCTIONAL_AUDIT.md))
4. Durable file storage ([DAT-01](06_DATABASE_AUDIT.md))
5. Request timing and health checks ([PERF-11](04_PERFORMANCE_AUDIT.md))

## After that

- Make tests and linting mandatory before merging ([DEP-02](05_VERCEL_RENDER_ANALYSIS.md)). This protects every later fix.
- Page the large lists and stop polling complete tables ([PERF-04](04_PERFORMANCE_AUDIT.md), [PERF-05](04_PERFORMANCE_AUDIT.md)).
- Build the two missing mandatory features: guided merge and data-quality flags ([FUN-05](03_FUNCTIONAL_AUDIT.md), [FUN-06](03_FUNCTIONAL_AUDIT.md)).

## What not to do

- Do not raise the 30 s limit. It hides the problem.
- Do not add Redis, a message broker or MongoDB now. No measurement supports the cost.
- Do not add all 86 missing indexes at once. Start with those listed in [DB-01](06_DATABASE_AUDIT.md).

## Before go-live

1. Repeat the failed backend tests on a build machine with enough memory.
2. Test the main flows in a browser for each role.
3. Run a controlled load test in a staging environment.
4. Restore a backup into a separate database.
5. Recreate `rules.md` and `memory.md`, or confirm that they are no longer required.
