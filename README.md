![JobHub — From shortlist to decision](docs/jobhub.svg)

<p align="center"><a href="#run-locally">Quick start</a> · <a href="docs/architecture.md">Architecture &amp; API</a> · <a href="docs/deploy.md">Deployment</a> · <a href="docs/ar.md">العربية</a></p>

# JobHub

Search new freelance projects and contracts from several websites in one Angular workspace and save the ones you like. JobHub reads the official feeds of [Freelancer.com](https://www.freelancer.com/), [Jobicy](https://jobicy.com/), [We Work Remotely](https://weworkremotely.com/) and [Remotive](https://remotive.com/), plus the AI training roles that [aitrainer.work](https://aitrainer.work/) collects from micro1, Mercor, Turing and similar platforms.

| Explore | Shortlist | Follow up |
| --- | --- | --- |
| Guests can browse and filter every source. A website that is down does not hide the others. | Save any project to a private list. Its details stay there after it leaves the feed. | Every card links to the original website, where you apply. The same search opens on Upwork and Mostaql, which have no open feed. |

Members can edit a profile and store a private PDF résumé up to 2 MiB. Administrators have a page with the number of members, the state of each job website and account deletion. The API still includes the original internal listings and applications, but the web app no longer shows them.

## Project map

```text
apps/
  web/       Angular 22 · TypeScript · Vitest · Vercel routing
  api/       Java 17 · Spring Boot 4.2 · Maven Wrapper · Dockerfile
    db/      SQL Server scripts for fresh and existing installations
    src/main/resources/   PostgreSQL schema and Spring profiles
docs/        Architecture, deployment and Arabic guide
.github/     Manual checks for both applications
```

## Run locally

Use JDK 17, Node.js 24.18.0 and SQL Server. The tests also run without a SQL Server instance.

1. Select a dedicated empty SQL Server database. Run [bootstrap.sql](apps/api/db/bootstrap.sql) once. For an existing Windows JobHub installation, use [the upgrade instructions](docs/deploy.md#database) instead.
2. Provide `JOBHUB_DB_URL`, `JOBHUB_DB_USER` and `JOBHUB_DB_PASSWORD` through your local environment. [Example names](apps/api/.env.example) are documentation only. A fresh local signing key is generated on restart unless you supply one.
3. Start the API and web app in separate terminals.

```sh
cd apps/api
sh mvnw spring-boot:run
```

```sh
cd apps/web
npm ci
npm start
```

On Windows use `.\mvnw.cmd` in place of `sh mvnw`. For a local Windows SQL Server using integrated authentication, add the Microsoft JDBC authentication library folder to your process PATH and run `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=windows"`. That local profile targets `jobhub_db` on localhost and allows schema updates.

Open [localhost:4200/jobs](http://localhost:4200/jobs). Register a new account to use bookmarks and applications. Only an authorized database administrator should grant the ADMIN role to a verified account.

## Verify a change

| Directory | Command | Coverage |
| --- | --- | --- |
| `apps/api` | `sh mvnw package` | Spring HTTP tests, H2, isolation, status updates and JAR packaging |
| `apps/web` | `node check-routes.mjs` | API proxy configuration and every Angular page route |
| `apps/web` | `npm test -- --watch=false` | Components, guards, services, session handling |
| `apps/web` | `npm run build` | Optimized browser bundle |

The [manual checks workflow](.github/workflows/checks.yml) has read-only repository access and no deployment step. The live feed check is optional and requires network access. Use `sh mvnw -Djobhub.live=true test` to include it.

## Going online

Use [Railway and Neon](docs/deploy.md#railway-and-neon) for a PostgreSQL-backed Java service or keep SQL Server. The Vercel project is rooted at `apps/web`. The web build uses a same-origin `/api` proxy so browser sessions work across reloads. No credentials are bundled.

Please keep tokens, environment files, account exports and uploaded résumés out of issues and pull requests. See [security notes](SECURITY.md).
