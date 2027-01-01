# Project discovery

## Reference documents

| Document | Result |
|---|---|
| `rules.md` | **Missing.** Not in the folder tree or Git history |
| `memory.md` | **Missing.** Not in the folder tree or Git history |
| SRS | Found: [SmartCRM_AI_SRS.pdf](../../SmartCRM_AI_SRS.pdf), v1.0, 28 July 2026, 50 pages, read in full |

No project rules or decisions were invented to replace the missing files. Two consequences:

- The request names a `doc/` folder. Only `docs/` exists, so it was used.
- Copying older reports into the archive was allowed only if `rules.md` permits it. Because that file is missing, nothing was copied. The archive is an index that points to the originals.

## Independence

Older audits and reports were listed by name, date and size only. They were not opened, and no finding here comes from them.

## System

| Part | Technology | Size |
|---|---|---|
| Web app, `frontend-v1` | React 19, Vite 8, Tailwind 4, axios | 59 lazy-loaded routes |
| Backend, `backend-v1` | Spring Boot 3.5.5, Java, Flyway, Spring Security with JWT | 320 endpoint mappings, 44 entities, about 45 packages |
| Database | PostgreSQL | 61 migrations |
| Mobile app, `mobile-v1` | Flutter | about 2,600 lines |
| External services | SMTP and IMAP, Twilio, Razorpay, Firebase, Claude, Grok, ERP feed | |
| Hosting | Vercel for the web app. The backend has a Dockerfile, and Render is assumed from the request because no Render file exists | |
| CI | Three GitHub workflows that open pull requests or merge branches | |

## Method

1. Read the SRS, then the source code, configuration, migrations and workflows for each module, on both backend and frontend.
2. Ran builds, linters, automated tests and dependency checks on copies outside the project.
3. Reproduced the main timeout cause with a small local program.
4. Checked hosting limits against the providers' public documentation.

## Not covered

- Live use of the screens, on any browser or device
- Production dashboards, logs, metrics and database
- Load tests, penetration tests, and real payments, emails, SMS, WhatsApp or AI calls
- Validity of the committed credentials, which was deliberately not tested
