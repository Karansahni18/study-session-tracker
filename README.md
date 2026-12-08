# Study Session Tracker

A study platform: a Spring Boot API with a React web app. Users sign up (email and password, Google or GitHub), log study sessions by subject, keep a daily checklist with reminders, and see their progress on a dashboard. Accounts have roles (user, admin, super admin), and every piece of study data belongs to exactly one user.

## Features

- **Accounts:** sign-up with email verification, sign-in by username or email, Google and GitHub sign-in, password reset by emailed link, a list of signed-in devices with "sign out everywhere".
- **Two-factor sign-in:** optional authenticator-app codes (Google Authenticator, Authy and the like) with single-use recovery codes.
- **Phone:** confirm a number with a texted code, then get reminders by SMS or WhatsApp and sign in with a phone code. Needs a Twilio account; switched off without one.
- **Your data:** download everything you have stored as one JSON file, or delete your account for good.
- **Roles:** `USER`, `ADMIN`, `SUPER_ADMIN`, each including the one before. Admins list and suspend users and read the audit log; the super admin also assigns the admin role and deletes accounts.
- **Study data:** subjects (create, rename, delete) and study sessions (create, list with paging, update, delete).
- **Checklist:** habits that untick themselves at the user's own midnight on chosen weekdays, and one-off tasks that stay done; streaks; drag to reorder.
- **Reminders:** a task that passes its due time unticked triggers one reminder per channel per day, outside the user's quiet hours. Email and in-app work now; SMS and WhatsApp are built as channels but switched off.
- **AI tutor:** chat about any subject and topic with replies streamed as they are written (Markdown, maths and code rendered), and generated practice sets (multiple choice, written answers marked by the AI against a model answer, or a mix) with an explanation per question. The dashboard lists the topics with the lowest practice scores. Works with any OpenAI-compatible service; the default is Google Gemini's free tier. Each user has a daily allowance.
- **Code Lab** (developer accounts): a built-in code editor with Python, Java, C++, JavaScript, C and Go, plus Python with NumPy for machine-learning problems. Code runs in a Judge0 sandbox, never on the app's own server, and is judged against hidden tests. Ships with 14 starter problems; admins add and edit problems, with their sample and hidden tests, from the admin area. Codeforces problems can be browsed by topic and rating with your solved ones ticked, and the AI tutor can give a hint on the problem you are working on.
- **Study music:** a music button in the top bar plays Spotify's focus playlists (or any Spotify link) in an embedded player, and keeps playing as you move around the app. Users who connect a Spotify Premium account get a full in-site player with their own playlists.
- **Focus timer:** timed focus blocks with breaks (Pomodoro style). The timer keeps running across pages and survives a reload, and each finished block is logged as a study session.
- **Study goals:** optional daily and weekly targets, with progress shown on the dashboard and the timer page.
- **Announcements:** admins publish notices that appear on every user's dashboard until they expire or are removed.
- **Command palette:** Ctrl+K (Cmd+K on a Mac) jumps to any page or starts a focus block.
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

### Switching on the AI tutor

Create a free key at <https://aistudio.google.com/apikey>, put it in `.env` as `AI_API_KEY`, and restart the API. Without a key the tutor page explains that it is not configured. To use another provider (Groq, OpenRouter, a local Ollama), set `AI_BASE_URL` and `AI_MODEL` as shown in `.env.example`. The key stays on the server; the browser never sees it. Free tiers are rate limited, and a provider may use free-tier prompts to improve its models, so check its terms before sending anything private.

### The Code Lab's sandbox

Submitted code is sent to [Judge0](https://judge0.com), an open-source code sandbox. By default the app uses Judge0's public instances, which need no key, so the Code Lab works out of the box. They are a shared service with no guaranteed capacity: for regular use, run your own Judge0 or use a hosted plan and set `JUDGE0_URL`, `JUDGE0_ML_URL` and `JUDGE0_API_KEY` (see `.env.example`). Each user may start 30 runs per 10 minutes.

The starter problems live in `src/main/resources/codelab/problems.json`, which is generated by `python tools/codelab/generate_problems.py`. Every expected output there is computed by a reference solution in that script. Problems missing from the database are added at start-up.

LeetCode, Deep-ML and TensorTonic have no public API, so the Code Lab links out to them. Codeforces has one, but it offers only problem lists and solve history, so its problems open on codeforces.com.

### Connecting Spotify accounts

The embedded player needs no setup. To let users connect their own accounts:

1. Create an app at <https://developer.spotify.com/dashboard> and tick **Web API** and **Web Playback SDK**.
2. Add the redirect URI `http://127.0.0.1:8080/api/spotify/callback` to it, exactly. Spotify does not accept `localhost`.
3. Put the app's client ID and secret in `.env` as `SPOTIFY_CLIENT_ID` and `SPOTIFY_CLIENT_SECRET`, and restart the API.

Limits set by Spotify, not by this app: the app's owner needs Spotify Premium; while the app is in development mode only accounts you add under its **User Management** (at most five) can connect; and full playback inside another site needs Premium for each listener. Everyone else gets the embedded player.

The refresh token Spotify issues is stored encrypted (AES-256-GCM) and never leaves the server. The browser receives only access tokens that Spotify expires after about an hour.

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
- **Two-factor sign-in:** time-based codes (RFC 6238). The shared secret is stored encrypted, a code cannot be used twice, wrong codes count towards the account lockout, and recovery codes are stored hashed. It applies to password and phone sign-in; Google and GitHub sign-ins rely on the provider's own protection.
- **Phone codes:** six digits, valid for ten minutes, dead after five wrong guesses, and at most three sent to a number per hour. Reminders go to a number only after its owner has confirmed it.
- **Audit log:** sign-ins, failures, lockouts, password and email changes, role changes, suspensions and deletions.

## API overview

Interactive documentation: <http://localhost:8080/swagger-ui/index.html>.

| Area | Endpoints |
|---|---|
| Public | `POST /api/auth/register`, `login`, `refresh`, `logout`, `verify-email`, `forgot-password`, `reset-password`; `GET /api/auth/providers`; `GET /api/oauth2/authorization/{google\|github}` |
| Sign-in extras | `POST /api/auth/2fa`; `POST /api/auth/phone/request`, `phone/verify` |
| Account security | `GET /api/account/2fa`; `POST /api/account/2fa/setup`, `enable`, `disable`; `POST /api/account/phone`, `phone/verify`; `GET /api/account/export`; `POST /api/account/delete` |
| Account | `GET`, `PATCH /api/account/me`; `PUT /api/account/goals`; `POST /api/account/email`, `password`, `resend-verification`, `logout-all`; `GET`, `PUT /api/account/notifications`; `GET /api/account/sessions`, `DELETE /api/account/sessions/{id}` |
| Subjects | `GET`, `POST /api/subjects`; `PUT`, `DELETE /api/subjects/{id}` |
| Sessions | `GET`, `POST /api/sessions`; `GET`, `PUT`, `DELETE /api/sessions/{id}` |
| Tasks | `GET`, `POST /api/tasks`; `PUT`, `DELETE /api/tasks/{id}`; `POST`, `DELETE /api/tasks/{id}/done`; `PUT /api/tasks/order` |
| AI tutor | `GET /api/ai/status`; `GET`, `POST /api/ai/conversations`; `GET`, `DELETE /api/ai/conversations/{id}`; `POST /api/ai/conversations/{id}/messages` (server-sent events); `GET`, `POST /api/ai/practice`; `GET /api/ai/practice/topics`; `GET /api/ai/practice/{id}`; `POST /api/ai/practice/{id}/submit` |
| Code Lab | `GET /api/code/problems`, `progress`; `GET /api/code/problems/{slug}`; `POST /api/code/run`; `POST /api/code/problems/{slug}/run`, `submit`; `GET /api/code/problems/{slug}/submissions`; `GET /api/code/codeforces/problems`; `PUT /api/code/codeforces/handle` |
| Spotify | `GET /api/spotify/status`, `connect`, `token`; `DELETE /api/spotify`; `GET /api/spotify/callback` (public, where Spotify redirects) |
| Dashboard | `GET /api/stats/summary`; `GET /api/notifications`, `POST /api/notifications/{id}/read`, `read-all` |
| Admin | `GET /api/admin/stats`, `users`, `audit`; `PATCH /api/admin/users/{id}/status`; `POST /api/admin/users/{id}/logout` |
| Admin (problems) | `GET`, `POST /api/admin/problems`; `GET`, `PUT`, `DELETE /api/admin/problems/{id}` |
| Announcements | `GET /api/announcements`; `GET`, `POST /api/admin/announcements`; `DELETE /api/admin/announcements/{id}` |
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
  integration/   clients for outside services (ai/, judge/, codeforces/, spotify/)
src/main/resources/db/migration/   Flyway SQL migrations
frontend/src/
  lib/           API client, auth state, types
  components/    shared UI and the app shell
  pages/         one file per screen
```

## Running it as one service

For anything beyond local development, the API can serve the built web app itself, so there is one address and no separate dev server:

```powershell
docker compose up --build
```

Then open <http://localhost:8080>. The `Dockerfile` builds the web app, packages it inside the application jar and runs it as an unprivileged user; `docker-compose.yml` adds a MySQL container with a persistent volume. It reads the same `.env`, plus `DB_ROOT_PASSWORD`.

Before real users rely on it, also set:

- `FRONTEND_URL` to the public address, and `COOKIE_SECURE=true` once it is served over https.
- `APP_ENCRYPTION_KEY` to a fixed value, so stored Spotify tokens and two-factor secrets do not depend on `JWT_SECRET`.
- `SUPER_ADMIN_EMAIL` to a mailbox you control, and the `MAIL_*` values so verification and reset emails are delivered.

`.github/workflows/ci.yml` runs the API tests and builds the web app on every push to `main` and on pull requests.

## Tests

```powershell
.\mvnw.cmd test
```

Runs on an in-memory H2 database: no MySQL and no environment variables are needed. The suite covers the services, the sign-in flows over HTTP (rotation, reuse detection, lockout, hash upgrade), the role rules for user, admin and super admin, social sign-in account linking, the task reset and reminder rules with a controlled clock, the Code Lab's judging rules with a scripted sandbox, and the AI tutor with a scripted model (plus the real HTTP client against a local stub server).

Flyway migrations are MySQL-specific, so the tests build their schema from the entities; the migrations themselves are exercised by starting the API against MySQL.

For the web app: `npm run build` in `frontend/` type-checks and builds it.

## Schema changes

Add a new file `src/main/resources/db/migration/V<next>__<description>.sql`. Never edit a migration that has already run. Hibernate only validates the schema (`ddl-auto=validate`).

## Known limitations

- Rate limits, the OAuth and Spotify sign-in state and cached Spotify access tokens are held in memory, which is correct for one server only.
- SMS, WhatsApp and phone sign-in need a paid Twilio account and stay switched off without one.
- The web app has no automated tests yet.

## Not done

The app is packaged for Docker but not deployed anywhere: hosting, a domain and https are still to be chosen and set up.
