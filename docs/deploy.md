# Deploying JobHub

[Project home](../README.md) · [Architecture](architecture.md)

The deployment has three parts. Each can be prepared locally. Start with an isolated database and synthetic accounts.

## Railway and Neon

The hosted profile supports PostgreSQL 17 on Neon. Local SQL Server and the Windows profile remain available. Choose one database setup per environment.

1. In a dedicated empty Neon database, run [postgresql.sql](../apps/api/src/main/resources/postgresql.sql) as the owner once. Create a login with read/write access to the public schema and its sequences. Keep administrator credentials off Railway. Startup validates the existing schema.
2. On Railway, select the repository's `main` branch, **/apps/api** as the root directory, and the Dockerfile builder. Keep the Docker entrypoint. Let Railway assign `PORT`. Use `/api/auth/session` as a cookie-free health check. Allow time for Java to start on a small instance.
3. Set **SPRING_PROFILES_ACTIVE=neon**. This also enables production validation. Use the direct Neon host and the following format for `JOBHUB_DB_URL`, substituting the endpoint and database. The username and password go in separate service variables. TLS verification uses the Java trust store.

   ```text
   jdbc:postgresql://HOST:5432/neondb?sslmode=verify-full&sslfactory=org.postgresql.ssl.DefaultJavaSSLFactory
   ```

4. Set `JOBHUB_DB_USER`, `JOBHUB_DB_PASSWORD`, `JOBHUB_JWT_SECRET`, `JOBHUB_COOKIE_SECURE=true` and the exact `JOBHUB_WEB_ORIGIN` on Railway as described in the Java settings below. For a small service, set `JAVA_TOOL_OPTIONS` to `-Xms64m -Xmx256m -XX:+UseSerialGC -XX:ActiveProcessorCount=2` and `SERVER_TOMCAT_THREADS_MAX` to `24`. Keep usage within the account's free limits.
5. Generate an HTTPS domain for the Railway service. Set its origin on Vercel as `JOBHUB_API_ORIGIN`. Follow the web and acceptance steps below. The first request after idle time can take longer while the backend wakes up.

For a Neon database created before the freelance sources were added, run [neon-add-sources.sql](../apps/api/db/neon-add-sources.sql) as the owner before deploying the new API. Without it, saving a project from a new website fails. Run [neon-add-password-resets.sql](../apps/api/db/neon-add-password-resets.sql) and [neon-add-pending-accounts.sql](../apps/api/db/neon-add-pending-accounts.sql) the same way if the database has no `password_resets` or `pending_accounts` table, and [neon-add-email-confirmed.sql](../apps/api/db/neon-add-email-confirmed.sql) if `users` has no `email_confirmed` column, and [neon-add-admin-page.sql](../apps/api/db/neon-add-admin-page.sql) if there is no `sent_emails` table, and [neon-add-listing-history.sql](../apps/api/db/neon-add-listing-history.sql) if there is no `seen_jobs` table, and [neon-add-source-copies.sql](../apps/api/db/neon-add-source-copies.sql) if there is no `source_copies` table. Without them, the API does not start.

## The API on Cloider

After every push to `main` that passes all checks, GitHub publishes the image `ghcr.io/m7mddgg/jobhub-api`, built with the [Dockerfile](../Dockerfile) at the top of the repository. Create a Cloider app from that image, so Cloider needs no access to the GitHub account. Use the tag of the exact commit. Set the port to 8080 and the health check path to `/api/auth/session`, and add the same variables as on Railway. `SPRING_PROFILES_ACTIVE` is `neon`. Then set the new HTTPS address as `JOBHUB_API_ORIGIN` on Vercel and deploy the web project again.

## Only the website may call the API

The Java service has a public address. Someone who calls it directly could invent a visitor address and get around the limits on sign-in attempts. To prevent this, set the same long random value as `JOBHUB_PROXY_KEY` on both sides:

1. On Vercel, for the web project. Deploy it again. It now sends the value as `X-JobHub-Proxy-Key` with every request.
2. On the Java service, after that. It then answers `403` to every request without the value, except the health check `GET /api/auth/session`.

To change it, remove it from the Java service first, then repeat both steps. Without the variable, the service accepts every caller, which suits local development.

## Account emails

Railway blocks SMTP on its free plans, and most email services need a domain you own. JobHub sends the password reset and sign-up emails through a small Google Apps Script instead, from the Gmail account that owns the script. A personal account can send 100 emails a day, so the API stops at 80 sign-ups and 15 resets. Signing in with Google needs no email.

1. Sign in to the Gmail account that should send the emails and open [script.google.com](https://script.google.com/create). Replace the sample code with [account-emails.gs](../apps/mail/account-emails.gs). Set `SITE` to your web address and save.
2. Choose **Deploy > New deployment**, then the type **Web app**. Set **Execute as** to yourself and **Who has access** to **Anyone**. Deploy and allow the script to send email as you. Google shows an "unverified app" notice because the script is your own.
3. Copy the web app address that ends with `/exec`. Set it as `JOBHUB_MAIL_URL` on the Java service. Opened in a private window, it should show `JobHub account emails, version 2` without asking for a sign-in. Treat it like a password: anyone who has it can use up the daily emails.
4. Restart the service. Its log says `Account emails are on`. Without the variable, new accounts work at once without a confirmation, and the password page tells visitors that emails cannot be sent.

After changing the script, use **Deploy > Manage deployments > Edit > New version** to keep the same address.

## Google and LinkedIn sign-in

Both are optional. Each needs an ID and a secret from its own website, set on the Java service. The buttons appear after the website is added to `SIGN_IN_WITH` in [social-login.component.ts](../apps/web/src/app/social/social-login.component.ts) and the web project is deployed again. Replace `WEB` below with your web address.

- **Google** — in [Google Auth Platform](https://console.cloud.google.com/auth/overview) create a project, choose the audience **External** and add the home page `WEB`, the privacy page `WEB/privacy` and your domain under **Branding**. Under **Clients** create a **Web application** with the redirect address `WEB/api/auth/social/google/callback`. Choose **Publish app** under **Audience**, or only test users can sign in. Set `JOBHUB_GOOGLE_ID` and `JOBHUB_GOOGLE_SECRET`.
- **LinkedIn** — in the [developer portal](https://www.linkedin.com/developers/apps) create an app. It needs a LinkedIn company page and a logo. Request **Sign In with LinkedIn using OpenID Connect** under **Products**. Under **Auth** add the redirect address `WEB/api/auth/social/linkedin/callback`. Set `JOBHUB_LINKEDIN_ID` and `JOBHUB_LINKEDIN_SECRET`.

A Neon database without a `social_logins` table needs [neon-add-social-logins.sql](../apps/api/db/neon-add-social-logins.sql) first.

## Search engines

[page.js](../apps/web/api/page.js) is a Vercel function that serves `/sitemap.xml`, `/privacy`, `/freelance-jobs` and `/ai-training-jobs` as plain HTML, in English and Arabic. It reads `JOBHUB_API_ORIGIN`, and Vercel keeps each page for an hour. [logo.js](../apps/web/api/logo.js) serves `/site-logo/<website>`, the logo on each project's card. It reads the website's icon from Google's icon service, Vercel keeps it for 30 days, and a website without an icon gets its first letter, so a new platform needs no change here. Fields and their keywords are in [topics.js](../apps/web/seo/topics.js). To register the site, add it as a **URL prefix** in [Google Search Console](https://search.google.com/search-console), put the verification file in `apps/web/public`, deploy, and submit `sitemap.xml`.

## Database

The following scripts apply only to SQL Server installations.

- **New installation** — provision a dedicated, empty SQL Server database. Select it explicitly and run [bootstrap.sql](../apps/api/db/bootstrap.sql) as a schema administrator. The script refuses system databases and databases with user tables. It creates no users, sample records or credentials.
- **Existing Windows installation** — back up the installation. Use [upgrade-jobhub.sql](../apps/api/db/upgrade-jobhub.sql) only for a pre-existing `jobhub_db` with the three original tables. Review existing column types and unique keys first. Do not run both scripts on a new installation.
- Use a separate runtime login with the minimum data access needed for the ten application tables. Require encrypted connections with a valid server certificate. Restrict database network access to the Java host. Use the dbo default schema. Keep backups and exported rows outside Git.

## 1. Java service

Select a host for a long-running Java 17 process with outbound HTTPS access to the [job sources](architecture.md#job-sources) and private connectivity to SQL Server. Build from `apps/api` using the [Dockerfile](../apps/api/Dockerfile), or run the Maven package command in the README and start the executable JAR. Set the variables below on that service only. No environment file is loaded automatically.

| Name | Value |
| --- | --- |
| `SPRING_PROFILES_ACTIVE` | `prod` |
| `JOBHUB_DB_URL` | `jdbc:sqlserver://HOST:1433;databaseName=jobhub_db;encrypt=true;trustServerCertificate=false` with your host and database name |
| `JOBHUB_DB_USER` and `JOBHUB_DB_PASSWORD` | Runtime credentials from the provider's secret store |
| `JOBHUB_JWT_SECRET` | A stable Base64-encoded value with at least 32 random bytes from a secret manager |
| `JOBHUB_COOKIE_SECURE` | `true` |
| `JOBHUB_WEB_ORIGIN` | The exact HTTPS origin of the web preview, with no trailing slash or path |
| `JOBHUB_PROXY_KEY` | The value from [Only the website may call the API](#only-the-website-may-call-the-api) |
| `JOBHUB_AI_KEY`, `JOBHUB_AI_URL`, `JOBHUB_AI_MODEL` | Optional. The key, chat address and models of an AI provider for the job assistant, such as Groq or OpenRouter. Separate several models with commas. A spare provider uses the same names with `_2` at the end and answers when the first one fails or reaches its limit. Existing databases need [neon-add-assistant.sql](../apps/api/db/neon-add-assistant.sql) first |
| `JOBHUB_AI_EFFORT` | Optional. How long the models think, such as `low`. Leave it out when a model does not support `reasoning_effort` |
| `JOBHUB_AI_DAILY` | Optional. How many questions the assistant answers a day, 300 by default |
| `JOBHUB_MAIL_URL` | Optional. The Apps Script address from [Account emails](#account-emails) |
| `PORT` | Assigned by the host. Defaults to 8080 |

The production profile validates the schema and rejects missing configuration. Keep the local Windows profile off the host. Use distinct keys and data stores for preview and production. A generated local key changes on restart.

## 2. Vercel web project

1. Confirm the selected Vercel account, project scope, plan, repository access and preview visibility. Grant read access to just the new repository if using the Git integration. Imports can trigger a deployment immediately. Use a preview-only deployment for the first check.
2. Set Root Directory to **apps/web**. Choose **Angular** and Node **24.x** matching the supported range in package.json. Use the lockfile with `npm ci --no-audit --no-fund` and the build command `npm run build`. Output is **dist/jobhub-frontend/browser**.
3. Set **JOBHUB_API_ORIGIN** for the preview to the real public HTTPS origin of the separate Java service, with no `/api` suffix. Do not expose database credentials, session values or JWT secrets to the web project. [vercel.json](../apps/web/vercel.json) reads the variable at build time and forwards `/api/*` to the same path on the Java service.
4. Use a stable preview hostname for `JOBHUB_WEB_ORIGIN`. If the provider assigns it after the first build, update the API origin allowlist with that exact web address and restart the API before testing. Do not use a wildcard. Update it again if the hostname changes.
5. Preserve cookies, both custom headers and the `/api` prefix. Keep caching off for API responses. The app uses Strict, HttpOnly cookies. An unrelated cross-site API origin in the browser can break login.

See [Vercel project configuration](https://vercel.com/docs/project-configuration/vercel-json) and [external rewrites](https://vercel.com/docs/routing/rewrites).

## 3. Preview acceptance

- Reload each application route including `/saved-jobs` and `/applications`. Check that `/api/auth/csrf` returns a token and a secure cookie, not the HTML shell.
- Create two synthetic users. Sign in, reload, update one profile and upload a test PDF. The other user should have an independent profile, CV, history and saved list.
- Have a trusted database administrator set `role` to `ADMIN` for one verified test account. Open `/admin`, check the numbers, search for the other test account and delete it. That account's session ends at once. Without the role, `/admin` leads back to the projects.
- Save and remove a listing from each source. Check attribution and the external application link. Confirm every feed's current terms before opening a commercial service.
- Sign out and verify private requests fail. Inspect response headers for private caching and confirm logs contain no tokens or PDFs.

Review provider limits and charges before enabling paid infrastructure, public production traffic or automatic deployments. To roll back, restore the previously validated web and API versions together. Review database migrations independently.
