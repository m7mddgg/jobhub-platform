<p align="center"><img src="apps/web/src/assets/jobhub.svg" width="72" alt=""></p>

<h1 align="center">JobHub</h1>

<p align="center">Freelance projects from many websites in one search, with an AI assistant that finds the ones that suit you.<br>In Arabic and English.</p>

<p align="center"><a href="https://jobhub-platform-liart.vercel.app/jobs">Open JobHub</a></p>

## Screenshots

![Projects from every website in one search](docs/images/projects.jpg)

![The AI assistant suggests projects](docs/images/assistant.jpg)

![The details of a project](docs/images/details.jpg)

![Saved projects](docs/images/saved-projects.jpg)

<p align="center">
  <img src="docs/images/phone-english.jpg" width="31%" alt="Projects on a phone in English">
  <img src="docs/images/phone-arabic.jpg" width="31%" alt="Projects on a phone in Arabic">
  <img src="docs/images/phone-assistant.jpg" width="31%" alt="The AI assistant on a phone in Arabic">
</p>

## Tech stack

- **Frontend:** Angular 22, TypeScript, RxJS, HTML, CSS
- **Backend:** Java 17, Spring Boot 4, Spring Security, Spring Data JPA, Maven
- **Database:** PostgreSQL
- **Sign-in:** JWT, Google OAuth 2.0
- **AI assistant:** large language models through an OpenAI-compatible API
- **Emails:** Google Apps Script
- **Testing:** JUnit, Mockito, H2, Vitest
- **Hosting:** Vercel, Docker, Cloider, Neon
- **CI:** GitHub Actions

## Structure

```text
jobhub-platform/
├── apps/
│   ├── web/                  Angular app
│   │   ├── src/app/
│   │   │   ├── jobs/         Projects, filters and details
│   │   │   ├── assistant/    AI assistant
│   │   │   ├── login/        Sign in
│   │   │   ├── register/     Sign up
│   │   │   ├── profile/      Member profile and CV
│   │   │   ├── admin/        Admin page
│   │   │   ├── language/     Arabic and English
│   │   │   └── service/      API calls
│   │   ├── seo/              Pages for search engines
│   │   └── api/              Vercel functions
│   ├── api/                  Spring Boot API
│   │   ├── db/               Database scripts
│   │   └── src/main/java/com/jobs/jobhub/
│   │       ├── controller/   Endpoints
│   │       ├── service/      Business logic
│   │       ├── repository/   Database access
│   │       ├── model/        Entities
│   │       ├── source/       Job websites
│   │       ├── listing/      Project history and reports
│   │       ├── assistant/    AI assistant
│   │       └── Config/       Security settings
│   └── mail/                 Account emails
├── docs/images/              Screenshots
└── .github/workflows/        Automatic checks
```

## Credits

AI training roles from [aitrainer.work](https://aitrainer.work/) (CC BY 4.0). Google and LinkedIn icons from [Devicon](https://github.com/devicons/devicon) (MIT).
