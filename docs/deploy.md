# Deploying JobHub

[Project home](../README.md) · [Architecture](architecture.md)

The deployment has three parts. Each can be prepared locally. Provisioning a database, creating a service, linking a Git repository or making a deployment requires the owner's approval. Start with an isolated preview and synthetic accounts.

## Database

- **New installation** — provision a dedicated, empty SQL Server database. Select it explicitly and run [bootstrap.sql](../apps/api/db/bootstrap.sql) as a schema administrator. The script refuses system databases and databases with user tables. It creates no users, sample records or credentials.
- **Existing Windows installation** — back up the installation. Use [upgrade-jobhub.sql](../apps/api/db/upgrade-jobhub.sql) only for a pre-existing `jobhub_db` with the three original tables. Review existing column types and unique keys first. Do not run both scripts on a new installation.
- Use a separate runtime login with the minimum data access needed for the six application tables. Require encrypted connections with a valid server certificate. Restrict database network access to the Java host. Use the dbo default schema. Keep backups and exported rows outside Git.

## 1. Java service

Select a host for a long-running Java 17 process with outbound HTTPS access to Remotive and private connectivity to SQL Server. Build from `apps/api` using the [Dockerfile](../apps/api/Dockerfile), or run the Maven package command in the README and start the executable JAR. Set the variables below on that service only. No environment file is loaded automatically.

| Name | Value |
| --- | --- |
| `SPRING_PROFILES_ACTIVE` | `prod` |
| `JOBHUB_DB_URL` | `jdbc:sqlserver://HOST:1433;databaseName=jobhub_db;encrypt=true;trustServerCertificate=false` with your host and database name |
| `JOBHUB_DB_USER` and `JOBHUB_DB_PASSWORD` | Runtime credentials from the provider's secret store |
| `JOBHUB_JWT_SECRET` | A stable Base64-encoded value with at least 32 random bytes from a secret manager |
| `JOBHUB_COOKIE_SECURE` | `true` |
| `JOBHUB_WEB_ORIGIN` | The exact HTTPS origin of the web preview, with no trailing slash or path |
| `PORT` | Assigned by the host. Defaults to 8080 |

The production profile validates the schema and rejects missing configuration. Keep the local Windows profile off the host. Use distinct keys and data stores for preview and production. A generated local key changes on restart.

## 2. Vercel web project

1. Confirm the selected Vercel account, project scope, plan, repository access and preview visibility. Grant read access to just the new repository if using the Git integration. Imports can trigger a deployment immediately. Use a preview-only deployment for the first check.
2. Set Root Directory to **apps/web**. Choose **Angular** and Node **24.x** matching the supported range in package.json. Use the lockfile with `npm ci --no-audit --no-fund` and the build command `npm run build`. Output is **dist/jobhub-frontend/browser**.
3. Set **JOBHUB_API_ORIGIN** for the preview to the real public HTTPS origin of the separate Java service, with no `/api` suffix. Do not expose database credentials, session values or JWT secrets to the web project. [vercel.ts](../apps/web/vercel.ts) refuses a missing or placeholder origin and maps `/api/:path*` to the corresponding API path on the Java service.
4. Use a stable preview hostname for `JOBHUB_WEB_ORIGIN`. If the provider assigns it after the first build, update the API origin allowlist with that exact web address and restart the API before testing. Do not use a wildcard. Update it again if the hostname changes.
5. Preserve cookies, both custom headers and the `/api` prefix. Keep caching off for API responses. The app uses Strict, HttpOnly cookies. An unrelated cross-site API origin in the browser can break login.

See [Vercel programmatic configuration](https://vercel.com/docs/project-configuration/vercel-ts) and [external rewrites](https://vercel.com/docs/routing/rewrites).

## 3. Preview acceptance

- Reload each application route including `/saved-jobs` and `/applications`. Check that `/api/auth/csrf` returns a token and a secure cookie, not the HTML shell.
- Create two synthetic users. Sign in, reload, update one profile and upload a test PDF. The other user should have an independent profile, CV, history and saved list.
- Have a trusted administrator grant a verified test account the ADMIN role. Publish a local listing, save it, apply once, change the status and close it. Verify the title and decision persist in the applicant's history.
- Save and remove a Remotive listing. Check attribution and the external application link. Confirm the feed's current terms before opening a commercial service.
- Sign out and verify private requests fail. Inspect response headers for private caching and confirm logs contain no tokens or PDFs.

Review provider limits and charges before enabling paid infrastructure, public production traffic or automatic deployments. To roll back, restore the previously validated web and API versions together. Review database migrations independently.
