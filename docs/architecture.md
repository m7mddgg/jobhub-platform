# Request flow

[Project home](../README.md) · [Deployment](deploy.md) · [العربية](ar.md)

```mermaid
flowchart LR
    Visitor["Browser"] -->|HTTPS| Web["Angular on Vercel"]
    Web -->|"/api/*"| API["Spring Boot"]
    API -->|JDBC over TLS| DB[("SQL Server")]
    API -->|Account emails| Mail["Google Apps Script, Gmail"]
    API -->|Questions for the assistant| Model["AI provider"]
    API -->|Read feeds| Remote["Freelancer.com, Jobicy, We Work Remotely, Remotive, aitrainer.work"]
    Visitor -.->|External application| Remote
```

The Angular app calls the local server during development. A production build uses the relative path `/api`. [Vercel configuration](../apps/web/vercel.json) forwards that namespace to a separately hosted Java service. Only known Angular routes fall back to the application shell.

## API map

All routes start with `/api`. The server resolves ownership from the signed-in session. A browser never chooses the owner of a saved job or application.

| Route | Methods | Purpose |
| --- | --- | --- |
| `/auth/csrf`, `/auth/session` | GET | Obtain the write token or restore the session |
| `/auth/register`, `/auth/confirm-email` | POST | Email a confirmation link, then create the user from the link and the password |
| `/auth/login`, `/auth/logout` | POST | Start a session or revoke it |
| `/auth/social/{google or linkedin}`, `…/callback` | GET | Send the visitor to the provider, then sign them in. Only `?new=true`, from the sign-up page, may make an account |
| `/auth/forgot-password`, `/auth/reset-password` | POST | Email a reset link, then set a new password with it |
| `/users/me`, `/users/me/cv` | GET, PUT | Current profile and a private PDF up to 2 MiB |
| `/jobs/external` | GET | Public feed combined from all sources |
| `/jobs/external/{source}/{id}` | GET | One listing with its full text |
| `/jobs/external/{source}/{id}/reports` | POST | Report a listing as closed, wrong or a scam |
| `/saved-searches`, `/saved-searches/{id}`, `/saved-searches/{id}/seen` | GET, POST, DELETE, PUT | Current account's searches, at most 10 |
| `/assistant` | POST | Answer a visitor's question with a text and matching listings |
| `/jobs` | GET, POST | Signed-in listing search and administrator creation |
| `/jobs/{id}` | PUT, PATCH, DELETE | Edit or close a listing as an administrator |
| `/saved-jobs` | GET | Current account's saved items |
| `/saved-jobs/{source}/{jobId}` | PUT, DELETE | Save or remove a listing from any source |
| `/applications` | POST | Submit a local job ID once per user |
| `/applications/me`, `/applications/me/page` | GET | Private application history |
| `/applications/job/{jobId}` | GET | Review a job's applicants as an administrator |
| `/applications/{id}` | PATCH | Change an application decision as an administrator |
| `/admin/overview` | GET | Member, email and job source numbers for an administrator |
| `/admin/reports`, `/admin/reports/{source}/{id}` | GET, PUT, DELETE | Reported listings: hide one from the site or ignore its reports |
| `/admin/members`, `/admin/members/{id}` | GET, DELETE | Search accounts by name or email, or delete one with all its data. Deleting needs a sign-in from the last 10 minutes |
| `/admin/actions` | GET | The last 10 changes by administrators |

## Job assistant

The browser keeps the conversation and sends it with each question, so the server stores no messages. [AssistantService](../apps/api/src/main/java/com/jobs/jobhub/assistant/AssistantService.java) gives the model its rules and one tool, `search_jobs`, which looks through the current feed. The model names a listing by its number, and the server turns the number into a card. A link therefore always comes from the feed, and a number that no search returned disappears.

`ChatModel` works with any provider that has an OpenAI-compatible address and tries the models in `JOBHUB_AI_MODEL` in order. Limits: 20 questions in ten minutes and 60 a day per address, `JOBHUB_AI_DAILY` a day for everyone (counted in `assistant_days`), and 8 answers at a time. Without `JOBHUB_AI_KEY` the route answers 503.

## Job sources

Each website is one class that implements [JobSource](../apps/api/src/main/java/com/jobs/jobhub/source/JobSource.java). `RemoteJobService` reads them at the same time, keeps each answer in memory and in the `source_copies` table, and merges the results. When an answer gets old, visitors still get it at once while the website is read in the background. Only a website without a copy from the last day makes them wait. To add a website, write another class, add its name to `SavedJob.Source` and to the `job_source` check in the database, then add its label to `SOURCES` in the web app.

| Source | Format | Reused for | Kept |
| --- | --- | --- | --- |
| Freelancer.com | Public RSS, 20 newest projects | 15 minutes | Everything seen in the last 24 hours, except adult content |
| Jobicy | Public API | 2 hours | Contracts |
| We Work Remotely | Public RSS | 2 hours | Contracts |
| Remotive | Public API | 6 hours | Contracts and freelance roles |
| aitrainer.work | Public API, CC BY 4.0 | 12 hours | AI training roles, 40 per platform that are open to Egypt and 10 that are not |

A listing disappears when its website stops returning it, or 60 days after it was posted. The websites take turns in the list, with Freelancer.com last in each round, and an open page asks for the list again every 15 minutes.

Every card names its source and links to the original page. An aitrainer.work card opens the platform itself from the Apply button and keeps a link to its aitrainer.work page, which their terms require. Only add a website that offers an official feed or API and allows this use.

### What a listing says about itself

The websites summarize their listings, and the summary is sometimes wrong. [FactReader](../apps/api/src/main/java/com/jobs/jobhub/source/FactReader.java) reads the full text of the aitrainer.work listings with fixed rules, without an AI model: the pay and its unit (an hour of work, an hour of recorded audio, a task or a project), countries, experience, dialect, one-time work and links that only open a general registration. Each `...Note` is a sentence of the listing, which the details window shows as proof. When the text names other countries, the listing leaves the **Open to Egypt** filter.

`seen_jobs` keeps the time when each listing first appeared, so the time filter and saved searches work with the arrival on JobHub. An equal listing (same website, company and title) that appeared more than 24 hours earlier marks a repost, which does not count as new. Equal listings with the same place and pay become one.

A visitor can report a listing once a day, and an address can send 10 reports in an hour. Two reports of a closed listing show a warning on its card. Only an administrator can hide a listing. The database keeps counts, not who reported.

Browser alerts work while JobHub is open in a tab. A tab in the background asks for the list every 30 minutes, and only when alerts are on. Alerts without an open tab would need a server that never sleeps.

The projects page searches and filters in the browser, in [find-jobs.ts](../apps/web/src/app/jobs/find-jobs.ts). It hides projects whose countries leave out Egypt until the visitor turns **Open to Egypt** off. A project without countries counts as open. Search looks for whole words, so "react" does not find "reactor".

## Languages

The app is in English and Egyptian Arabic. [language.ts](../apps/web/src/app/language/language.ts) picks the language from a `?lang=ar` link, the visitor's last choice or the browser, and sets the page direction. The English text is the key of its Arabic version in [arabic.ts](../apps/web/src/app/language/arabic.ts). `npm run check:text` fails when a page has a text without one. Projects stay in the language of their website. Emails and the old `/applications` page are in English.

## Pages for search engines

The Angular app needs JavaScript and a running API, so a Vercel function serves plain pages for each field and AI training platform. They list projects from all sources with links to the original page. There is no page per job and no job markup for Google Jobs: the feeds hold only a summary, Remotive forbids sending its jobs to Google Jobs, and copied job pages count as spam. A page with fewer than three projects asks search engines to skip it.

## Why closed jobs remain in history

A close operation sets `closed_at`. Active listings exclude that row. A private history lookup retrieves titles and companies for the current user's application IDs, including closed jobs. Saved entries have a snapshot so a listing can be recognized and removed even after it becomes unavailable. Applications for remote jobs are handled by the external provider.

## Account boundary

After login the browser sends the HttpOnly JWT cookie for the `/api` path. The API validates the live session, JWT and current role. The client sends the expected session ID in `X-JobHub-Session` to avoid stale tabs writing to another account. For mutations the interceptor reads a CSRF token and sends it in `X-XSRF-TOKEN`. The server revokes the session on logout.

A sign-up waits in `pending_accounts` with a hashed password for up to 24 hours. The user row appears only after someone opens the emailed link and enters the password from the sign-up. The link proves who owns the mailbox and the password proves who signed up, so nobody can hold or share an account under another person's address. The first link opened for an address decides, and its other links stop working. An address that already has an account gets the same answer, and its owner gets a link that sets a new password, so the form does not show who is registered. `TemporaryEmails` refuses addresses from websites that hand out a mailbox for a few minutes. Its list, [temporary-email-domains.txt](../apps/api/src/main/resources/temporary-email-domains.txt), is a copy of the public domain [disposable-email-domains](https://github.com/disposable-email-domains/disposable-email-domains) blocklist.

Google and LinkedIn sign-in uses the authorization code flow on the server. The two icons come from [Devicon](https://github.com/devicons/devicon) (MIT license). A short-lived cookie ties the answer to the browser that started it. `social_logins` stores the provider's account number, so a later change of email keeps the same account. The first sign-in joins an existing account only when the provider confirmed the email address. If nobody ever confirmed that address on JobHub, the old password and sessions stop working, because a stranger may have made the account. Both providers share a name and an email address, and nothing about skills or experience.

A password reset link works once, for 30 minutes. The database keeps only the SHA-256 of its code. The code sits after `#` in the address, so it never appears in server logs. The API answers before it looks for the account, so neither the answer nor its speed shows who is registered. A new password revokes every session and every other link of that account. Emails never contain text from a form, because a stranger can type someone else's address there.

Vercel keeps a copy of a complete project list for a minute, and for up to a day while a new one is on its way. A visitor sees the list at once, also while the API sleeps, and the page reads it again after 20 seconds when the copy is older than five minutes. Only `/api/jobs/external` allows this. It holds nothing about a visitor and sets no cookie. The server also keeps each website's list in memory between updates, so a visit never waits for all websites.

`AttemptLimiter` counts sign-in and sign-up attempts in memory: 10 per address and email in 15 minutes, 50 per email from all addresses, 10 new accounts per address in an hour, 60 readings of the project list per address in a minute and 1,000 in an hour, and 3 emails of each kind per account in an hour. `EmailQuota` counts the emails of the last 24 hours in `sent_emails`, at most 80 sign-ups and 15 resets, so the limit survives a restart. JSON bodies are limited to 256 KB, and the server handles 30 requests at a time, so large or parallel requests cannot use up its memory. [vercel.json](../apps/web/vercel.json) sets a content security policy that only allows scripts from the site itself. It also turns away known attack tools, and anything that is not a browser from `/api/`, before they count as traffic. A program can pretend to be a browser, so this does not replace a request limit in the Vercel firewall. At most 8 password checks run at once, so a flood of sign-ins cannot stop the other pages. The visitor address comes from a header that Vercel sets, and `WebsiteOnlyFilter` refuses callers without the [website's key](deploy.md#only-the-website-may-call-the-api).

The [backend tests](../apps/api/src/test/java/com/jobs/jobhub/) exercise independent accounts over HTTP. The [web tests](../apps/web/src/app/) exercise routing, loading and failure states, editing, saved jobs and status changes.
