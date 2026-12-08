# Study Session Tracker

A study platform: a Spring Boot API with a React web app. Users sign up (email and password, Google or GitHub), log study sessions by subject, keep a daily checklist with reminders, and see their progress on a dashboard. Accounts have roles (user, admin, super admin), and every piece of study data belongs to exactly one user.

## Features

- **Accounts:** sign-up with email verification, sign-in by username or email, Google and GitHub sign-in, password reset by emailed link, a list of signed-in devices with "sign out everywhere".
- **Roles:** `USER`, `ADMIN`, `SUPER_ADMIN`, each including the one before. Admins list and suspend users and read the audit log; the super admin also assigns the admin role and deletes accounts.
- **Study data:** subjects (create, rename, delete) and study sessions (create, list with paging, update, delete).
- **Checklist:** habits that untick themselves at the user's own midnight on chosen weekdays, and one-off tasks that stay done; streaks; drag to reorder.
- **Reminders:** a task that passes its due time unticked triggers one reminder per channel per day, outside the user's quiet hours. Email and in-app work now; SMS and WhatsApp are built as channels but switched off.
- **Dashboard:** minutes today and this week, study streak, a 14-day chart, a 12-week activity map, time per subject.
- **Web app:** responsive, light and dark themes, onboarding (developer or non-developer).

## Tech stack

| Part | Technology |
|---|---|
| API | Java 21, Spring Boot 4.1 (MVC, Security, Data JPA, Validation, Mail, OAuth2 client) |
| Database | MySQL 8, schema managed by Flyway |
| Auth | JJWT 0.12 access tokens, rotating refresh tokens, Argon2id password hashes |
| Web app | React 19, TypeScript, Vite, Tailwind CSS, TanStack Query, React Router |
| Tests | JUnit, Mockito, MockMvc, in-memory H2 |
| API docs | springdoc-openapi (Swagger UI) |

## Getting started

**You need:** JDK 21, MySQL 8 running locally, Node.js 20 or newer.

1. **Create the database** (once):

   ```sql
   CREATE DATABASE study_session_tracker;
   CREATE USER 'ssta_app'@'localhost' IDENTIFIED BY 'choose-a-password';
   GRANT ALL ON study_session_tracker.* TO 'ssta_app'@'localhost';
   ```

   Tables are created and upgraded by Flyway when the API starts. A database from before Flyway was added is recognised and upgraded in place.

2. **Configure:** copy `.env.example` to `.env` and set `DB_USERNAME`, `DB_PASSWORD` and `JWT_SECRET` (at least 32 characters). Set `SUPER_ADMIN_EMAIL` to your own email address. Everything else is optional and explained in that file. Values in the OS environment override `.env`.

3. **Start the API** (port 8080):

   ```powershell
   .\mvnw.cmd spring-boot:run
   ```

4. **Start the web app** (port 5173) in a second terminal:

   ```powershell
   cd frontend
   npm install
   npm run dev
   ```

   If PowerShell answers "running scripts is disabled on this system", use `npm.cmd` in place of `npm` (for example `npm.cmd run dev`).

5. Open <http://localhost:5173>.

### Becoming super admin

Sign up (or add an email in Settings) with the address in `SUPER_ADMIN_EMAIL` and confirm it. The role is granted the moment the email is confirmed, and checked again at every start. While no mail server is configured, the confirmation link is printed in the API's log: look for `[mail not configured]`.

### Accounts from before this version

Older accounts have a username and password but no email. They sign in as before, their password hash is upgraded to Argon2id on that sign-in, and the app asks them to add an email address.

## Security design

- **Passwords** are hashed with Argon2id. Older BCrypt hashes still verify and are re-hashed at the next sign-in. New passwords need 10 or more characters and must not be a common password or contain the username.
- **Access token:** a JWT valid for 15 minutes, sent as `Authorization: Bearer`. The web app keeps it in memory only.
- **Refresh token:** a random value in an `httpOnly`, `SameSite=Strict` cookie limited to `/api/auth`; only its SHA-256 hash is stored. Each use replaces it. Presenting a token that was already replaced ends that whole session, because it means the token was copied.
- **Immediate effect:** the user row is re-read on every request, so a suspension, a role change or "sign out everywhere" applies on the next call, not when a token expires.
- **Sign-in protection:** five wrong passwords lock the account for 15 minutes; sign-in, sign-up and password-reset endpoints are rate limited per IP address.
- **Emailed links** (verification, password reset) are single-use, expire, and are stored hashed. The password-reset endpoint gives the same answer whether or not the address has an account.
- **Social sign-in** links to an existing account only through an email address the provider has verified. If that account never confirmed the address itself, its password is discarded first.
- **Authorisation** is checked twice for admin actions: by role on `/api/admin/**` and on the service methods, and by a policy that an account can only be managed by a strictly higher role. Super admin accounts cannot be changed through the API.
- **Audit log:** sign-ins, failures, lockouts, password and email changes, role changes, suspensions and deletions.

## API overview

Interactive documentation: <http://localhost:8080/swagger-ui/index.html>.

| Area | Endpoints |
|---|---|
| Public | `POST /api/auth/register`, `login`, `refresh`, `logout`, `verify-email`, `forgot-password`, `reset-password`; `GET /api/auth/providers`; `GET /api/oauth2/authorization/{google\|github}` |
| Account | `GET`, `PATCH /api/account/me`; `POST /api/account/email`, `password`, `resend-verification`, `logout-all`; `GET`, `PUT /api/account/notifications`; `GET /api/account/sessions`, `DELETE /api/account/sessions/{id}` |
| Subjects | `GET`, `POST /api/subjects`; `PUT`, `DELETE /api/subjects/{id}` |
| Sessions | `GET`, `POST /api/sessions`; `GET`, `PUT`, `DELETE /api/sessions/{id}` |
| Tasks | `GET`, `POST /api/tasks`; `PUT`, `DELETE /api/tasks/{id}`; `POST`, `DELETE /api/tasks/{id}/done`; `PUT /api/tasks/order` |
| Dashboard | `GET /api/stats/summary`; `GET /api/notifications`, `POST /api/notifications/{id}/read`, `read-all` |
| Admin | `GET /api/admin/stats`, `users`, `audit`; `PATCH /api/admin/users/{id}/status`; `POST /api/admin/users/{id}/logout` |
| Super admin | `PATCH /api/admin/users/{id}/role`; `DELETE /api/admin/users/{id}` |

Errors use `{ "status", "message", "timestamp" }`. Validation failures return a map of field name to message.

## Project structure

```text
src/main/java/com/karan/studysessiontracker/
  config/        app settings, async and scheduling, OpenAPI
  controller/    REST endpoints
  dto/           request and response bodies
  entity/        JPA entities
  exception/     error types and the global handler
  repository/    Spring Data repositories
  security/      filter chain, JWT, refresh cookie, rate limiting, role policy, oauth/
  service/       business logic; notification/ holds the reminder channels
src/main/resources/db/migration/   Flyway SQL migrations
frontend/src/
  lib/           API client, auth state, types
  components/    shared UI and the app shell
  pages/         one file per screen
```

## Tests

```powershell
.\mvnw.cmd test
```

Runs on an in-memory H2 database: no MySQL and no environment variables are needed. The suite covers the services, the sign-in flows over HTTP (rotation, reuse detection, lockout, hash upgrade), the role rules for user, admin and super admin, social sign-in account linking, and the task reset and reminder rules with a controlled clock.

Flyway migrations are MySQL-specific, so the tests build their schema from the entities; the migrations themselves are exercised by starting the API against MySQL.

For the web app: `npm run build` in `frontend/` type-checks and builds it.

## Schema changes

Add a new file `src/main/resources/db/migration/V<next>__<description>.sql`. Never edit a migration that has already run. Hibernate only validates the schema (`ddl-auto=validate`).

## Known limitations

- Rate limits and the OAuth sign-in state are held in memory, which is correct for one server only.
- SMS, WhatsApp and phone-number sign-in need a paid provider and are not connected.
- The web app has no automated tests yet.

## Planned

An AI tutor per subject and topic, a built-in code editor with judged problems for developers, Spotify playback, a focus timer, and Docker and deployment setup.
