# Security audit

This is a code and configuration review, not a penetration test. Secrets are described by location only.

## Immediate actions

1. Rotate the credentials in [SEC-01](07_SECURITY_AUDIT.md). Removing them from the file is not enough, because Git history keeps them.
2. Confirm that production does not use the built-in values in [SEC-02](07_SECURITY_AUDIT.md).

## Controls that work

- Passwords are hashed. A password policy, breached-password check and MFA exist.
- Refresh, reset and verification tokens are stored as hashes, and refresh tokens rotate.
- Protected endpoints have role rules, and a test checks for missing ones.
- Records are looked up within the tenant, which prevents access across companies.
- Personal fields are encrypted, and the server refuses to start without the encryption key.
- Webhook signatures and uploaded file contents are checked.
- Personal data is reduced before it goes to AI providers, and customers can be excluded.
- Key actions are audited. Data export and erasure exist.

## Findings

### SEC-01: Database, mail and payment credentials are committed to the repository

**CRITICAL** · Confidence: High (committed), Unknown (still valid) · Effort: Low · Phase 1 · SRS §20.2

- **Where:** [application.properties:10](../../../backend-v1/src/main/resources/application.properties#L10), [application.properties:77](../../../backend-v1/src/main/resources/application.properties#L77), [application.properties:41](../../../backend-v1/src/main/resources/application.properties#L41)
- **Current behaviour:** application.properties, tracked in Git, contains a commented-out Supabase host, user and password, plus literal defaults for the SMTP login and the payment key and secret. Values are not reproduced here and were not tested.
- **Root cause:** Real values were used as defaults or comments.
- **Business impact:** Anyone with repository access, now or in the past, may be able to reach the shared database.
- **Technical impact:** Deleting the lines does not help because Git history keeps them.
- **Evidence and reproducibility:** Visible in the file at the listed lines. Whether they still work is NOT VERIFIED.
- **Recommendation:** Rotate all three now, then remove them from the file, check access logs and add secret scanning.
- **Expected benefit:** Ends the exposure.

### SEC-02: Built-in fallback values for the token-signing secret and the super-admin password

**HIGH** · Confidence: High · Effort: Low · Phase 1 · SRS §20.1

- **Where:** [application.properties:61](../../../backend-v1/src/main/resources/application.properties#L61), [application.properties:123](../../../backend-v1/src/main/resources/application.properties#L123), [DataSeeder.java:77](../../../backend-v1/src/main/java/com/company/crm/common/config/DataSeeder.java#L77)
- **Current behaviour:** If JWT_SECRET or SUPER_ADMIN_PASSWORD is not set, the app starts with values that are written in the repository.
- **Root cause:** Convenience defaults without a production check.
- **Business impact:** If a deployment missed one variable, an outsider could sign in as platform administrator.
- **Technical impact:** A known signing secret lets anyone create a valid token for any user. Admin MFA does not protect against forged tokens.
- **Evidence and reproducibility:** Whether production sets both variables is NOT VERIFIED. Treat as CRITICAL if it does not.
- **Recommendation:** Remove the defaults and refuse to start without them, as DATA_ENCRYPTION_KEY already does. Check the production variables today.
- **Expected benefit:** Removes a full-takeover path.

### SEC-03: Access tokens stay valid for 24 hours after logout or password reset

**HIGH** · Confidence: High · Effort: Low · Phase 2 · SRS §20.1

- **Where:** [application.properties:66](../../../backend-v1/src/main/resources/application.properties#L66), [AuthService.java:327](../../../backend-v1/src/main/java/com/company/crm/auth/service/AuthService.java#L327), [JwtAuthFilter.java:49](../../../backend-v1/src/main/java/com/company/crm/common/security/JwtAuthFilter.java#L49)
- **Current behaviour:** Logout and password reset revoke refresh tokens only. The access token, 24 h by default, is checked for signature, expiry and account status, not for revocation.
- **Root cause:** A long lifetime without a token version.
- **Business impact:** A stolen session survives the victim's password change for up to a day.
- **Technical impact:** The code comments assume a short-lived token, but the default is one day.
- **Evidence and reproducibility:** Reset a password and reuse the earlier token (by inspection).
- **Recommendation:** Lower the default to about 15 minutes, since refresh already works, and add a token version on the user that is raised on reset.
- **Expected benefit:** Resets take effect quickly.

### SEC-04: Public endpoints have no rate limiting, and login lockout can be used against a victim

**MEDIUM** · Confidence: High · Effort: Medium · Phase 2 · SRS §20.1

- **Where:** [AuthService.java:80](../../../backend-v1/src/main/java/com/company/crm/auth/service/AuthService.java#L80), [Security.java:46](../../../backend-v1/src/main/java/com/company/crm/common/security/Security.java#L46), [Security.java:64](../../../backend-v1/src/main/java/com/company/crm/common/security/Security.java#L64)
- **Current behaviour:** Login is throttled per email only. Sign-up, forgot password, resend verification and the public support form have no limit.
- **Root cause:** No IP-based or global limiter.
- **Business impact:** Attackers can lock out a known user, or send large volumes of email from the company's domain.
- **Technical impact:** Each forgot-password call also blocks a thread on SMTP (PERF-01), which makes denial of service cheap.
- **Evidence and reproducibility:** By inspection. No attack traffic was sent.
- **Recommendation:** Limit by IP address and by email on public endpoints, at the edge or in the app.
- **Expected benefit:** Reduces abuse and outages.

### SEC-05: Renewing the session can sign users out by mistake

**MEDIUM** · Confidence: High (failure handling), Medium (multi-tab) · Effort: Medium · Phase 2 · SRS §20.1

- **Where:** [interceptor.service.js:134](../../../frontend-v1/src/core/services/interceptor.service.js#L134), [interceptor.service.js:165](../../../frontend-v1/src/core/services/interceptor.service.js#L165), [RefreshTokenService.java:65](../../../backend-v1/src/main/java/com/company/crm/auth/service/RefreshTokenService.java#L65)
- **Current behaviour:** Any failure of /auth/refresh, including a 15 s timeout or a network drop, is treated as an ended session and clears the login. The refresh is shared within one tab only, so with 'remember me' two tabs can send the same token and trigger reuse protection, ending both sessions.
- **Root cause:** Temporary errors are not separated from a rejected token, and tabs are not coordinated.
- **Business impact:** Users lose their session and unsaved work, especially while the server is waking up.
- **Technical impact:** A cold start (DEP-01) plus an expired token always exceeds the 15 s limit.
- **Evidence and reproducibility:** By code inspection.
- **Recommendation:** Sign out only on an explicit 401 from refresh. Coordinate tabs with the Web Locks API, or allow a few seconds of grace for the previous token.
- **Expected benefit:** Stable sessions.

### SEC-06: Names are inserted unescaped into verification and password-reset emails

**MEDIUM** · Confidence: High · Effort: Low · Phase 1 · SRS §20.2

- **Where:** [MailService.java:281](../../../backend-v1/src/main/java/com/company/crm/common/mail/MailService.java#L281), [MailService.java:260](../../../backend-v1/src/main/java/com/company/crm/common/mail/MailService.java#L260), [AdminSignupRequest.java:19](../../../backend-v1/src/main/java/com/company/crm/auth/dto/request/AdminSignupRequest.java#L19)
- **Current behaviour:** The full name goes straight into the HTML. Sign-up checks only that it is not blank. The follow-up reminder email does escape it.
- **Root cause:** The existing escape() helper is not used in these two templates.
- **Business impact:** An attacker can sign up with someone else's address and have the company send them a message with the attacker's link.
- **Technical impact:** HTML injection in email. Mail clients block scripts, but links and text work.
- **Evidence and reproducibility:** By inspection. No email was sent.
- **Recommendation:** Escape the name in both templates and limit its length and characters.
- **Expected benefit:** Closes a phishing route.

### SEC-07: Known vulnerabilities in frontend dependencies

**MEDIUM** · Confidence: High (presence), Medium (exploitability) · Effort: Low · Phase 2 · SRS §22.1

- **Where:** [package.json:14](../../../frontend-v1/package.json#L14), [package.json:20](../../../frontend-v1/package.json#L20), [package.json:35](../../../frontend-v1/package.json#L35)
- **Current behaviour:** npm audit reports 20 affected packages: 3 critical, 11 high and 6 moderate. All have fixes available.
- **Root cause:** No update routine.
- **Business impact:** Possible exposure through the browser app and developer machines.
- **Technical impact:** The 3 critical ones (vite, cross-spawn, websocket-driver) are build tools or non-browser code, so production exposure is probably limited. axios and react-router ship to the browser and come first.
- **Evidence and reproducibility:** npm audit, run on 2026-12-31.
- **Recommendation:** Update axios, react-router-dom, firebase and vite, then rerun the build and audit. Add an audit step to CI.
- **Expected benefit:** Fewer known weaknesses.

### SEC-08: The web app sets no browser security headers although tokens are stored in web storage

**MEDIUM** · Confidence: High · Effort: Low · Phase 3 · SRS §20.1

- **Where:** [vercel.json:2](../../../frontend-v1/vercel.json#L2), [authStore.js:17](../../../frontend-v1/src/store/authStore.js#L17)
- **Current behaviour:** vercel.json defines no Content-Security-Policy, frame or referrer headers. Access and refresh tokens are stored in localStorage or sessionStorage.
- **Root cause:** Headers were not configured.
- **Business impact:** One script-injection flaw would expose sessions.
- **Technical impact:** No dangerouslySetInnerHTML use was found in the source, which lowers the likelihood.
- **Evidence and reproducibility:** By inspection. Live headers were not checked.
- **Recommendation:** Add a CSP, frame-ancestors, Referrer-Policy and X-Content-Type-Options in vercel.json. Consider an HttpOnly cookie for the refresh token.
- **Expected benefit:** Defence in depth.

### SEC-09: API documentation is public

**LOW** · Confidence: High · Effort: Low · Phase 3 · SRS §20.1

- **Where:** [Security.java:70](../../../backend-v1/src/main/java/com/company/crm/common/security/Security.java#L70)
- **Current behaviour:** Swagger UI and the full API description can be opened without signing in.
- **Root cause:** Permitted for all environments.
- **Business impact:** Makes reconnaissance easier.
- **Technical impact:** All endpoints and payloads are listed.
- **Evidence and reproducibility:** By inspection.
- **Recommendation:** Disable it in production or require an administrator login.
- **Expected benefit:** Less exposure.

### SEC-10: Responses reveal whether an email address is registered

**LOW** · Confidence: Medium · Effort: Low · Phase 4 · SRS §20.1

- **Where:** [AuthService.java:87](../../../backend-v1/src/main/java/com/company/crm/auth/service/AuthService.java#L87), [UserService.java:60](../../../backend-v1/src/main/java/com/company/crm/user/service/UserService.java#L60)
- **Current behaviour:** Login skips the password hash for unknown addresses, so the reply is faster. Adding a user reports that an address exists even in another company.
- **Root cause:** No dummy hash; email addresses are unique across the whole platform.
- **Business impact:** Attackers can check which addresses are customers.
- **Technical impact:** Timing and message differences.
- **Evidence and reproducibility:** By inspection. Timing was not measured.
- **Recommendation:** Run a dummy hash for unknown users and use a neutral message.
- **Expected benefit:** Less information leakage.
