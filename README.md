# ConnectHub – Real-Time Chat Application

ConnectHub is a portfolio project for real-time direct and group messaging, built with Angular, Spring Boot, WebSocket/STOMP, MySQL, Spring Security, and JWT. It includes profiles, unread counts, read receipts, attachments, reactions, and optional browser push notifications.

## Development environment

| Tool | Recommended version | Current environment |
|---|---|---|
| Java | 21 LTS | 22.0.2 installed |
| Maven | 3.9.x | Not found on `PATH` |
| Node.js | 26.x | 26.15.0 installed; supported by Angular 22 |
| Angular / Angular CLI | 22.x | ConnectHub uses CLI 22.3.1 and Angular 22.3.3; global CLI is 18.2.4 |
| MySQL | 8.4 LTS | Existing MySQL80 service is running; ConnectHub can use its own Docker database |
| Spring Boot | 4.2.0 | Backend API and security configured |

Use a project-local Angular CLI that matches the Angular major version. Spring Boot 4.2 supports Java 17 through 27 and Maven 3.6.3 or newer; Java 21 and Maven 3.9 are the recommended project baseline. MySQL 8.4 is the LTS release line.

## Proposed structure

```text
connecthub/
├── frontend/                 # Angular client
│   └── src/app/
│       ├── core/              # Authentication, guards, interceptors, app-wide services
│       ├── features/
│       │   ├── auth/
│       │   ├── chat/
│       │   └── contacts/
│       └── shared/            # Reusable UI and shared types
├── backend/                  # Spring Boot Maven service
│   └── src/main/java/.../
│       ├── config/
│       ├── security/
│       ├── auth/
│       ├── user/
│       ├── conversation/
│       ├── message/
│       └── websocket/
├── database/                  # Optional schema and seed scripts
└── README.md
```

The frontend and backend have separate build systems. Backend packages are grouped around application features so authentication, conversations, messages, and WebSocket configuration can evolve independently.

## Milestones

1. **Foundation (complete):** establish the project layout and scaffold minimal Angular and Spring Boot applications.
2. **Persistence and accounts (implementation complete):** connect MySQL; add registration, login, password hashing, and JWT authentication.
3. **Conversation APIs (implementation complete):** add user search, direct conversations, and message history over REST.
4. **Real-time messaging (implementation complete):** configure JWT-authenticated WebSocket/STOMP delivery, broker/client heartbeats, conversation membership checks, and online presence.
5. **Angular chat experience (implementation complete):** provide people search, conversation list, paged message history, emoji picker, file attachments, mentions, reply previews, forwarding, live reactions, hidden-tab notifications, and contained chat scrolling.
6. **Portfolio finish:** handle reconnects and errors, document setup, and prepare deployment configuration.

## Deployment

Deploy the Angular frontend to Vercel and the Spring Boot API as a Docker container on a Java-capable host. This project uses Spring STOMP/WebSocket and Java; deploy the API separately from the static Vercel frontend. The frontend build reads the public backend origin from `CONNECTHUB_API_URL` and uses it for both `/api` calls and the secure `/ws` WebSocket URL.

### 1. Provision production services

- Create a managed MySQL 8.4 database reachable from the API host. Keep the database private where the provider supports private networking.
- Deploy `backend/Dockerfile` from the `backend/` build context. The service listens on the host-provided `PORT` (or 8080 locally) and reports health at `/api/health`.
- Attach persistent storage and set `UPLOAD_DIR` to its mount path if chat attachments must survive API redeploys. The default container filesystem is ephemeral on many hosts.

Set these API environment variables in the hosting provider:

| Variable | Value |
|---|---|
| `DB_URL` | JDBC URL for the managed MySQL database, including the provider's TLS options |
| `DB_USERNAME` / `DB_PASSWORD` | Dedicated production database credentials |
| `JWT_SECRET_BASE64` | Base64 encoding of at least 32 cryptographically random bytes; keep stable between restarts |
| `APP_CORS_ALLOWED_ORIGIN` | Exact Vercel production origin, such as `https://connecthub-yourname.vercel.app` |
| `UPLOAD_DIR` | Persistent volume path for uploaded files |
| `PUSH_VAPID_PUBLIC_KEY` / `PUSH_VAPID_PRIVATE_KEY` | Matching VAPID key pair if browser push notifications are enabled |
| `PUSH_VAPID_SUBJECT` | A valid contact URI, typically `mailto:you@example.com` |

The API uses Hibernate schema update for this portfolio deployment. Back up the database before upgrades and move to versioned migrations before production data becomes important. Presence is held in one API process, so multiple API instances require shared presence and event infrastructure.

### 2. Deploy the Angular app to Vercel

Import the repository into Vercel and set the project Root Directory to `frontend`. Vercel reads `frontend/vercel.json`; the build output is `dist/connecthub/browser`.

Set `CONNECTHUB_API_URL` in Vercel's Production environment to the API's public HTTPS origin, for example `https://connecthub-api.example.com`. The `build:vercel` script writes the API and `wss://.../ws` addresses into the generated static runtime config. This value is public and must not contain credentials or secrets. Redeploy after changing it.

Set `APP_CORS_ALLOWED_ORIGIN` on the API to the exact Vercel origin with no trailing slash. If you use a custom domain, include that exact origin too, comma-separated. Preview deployments use different origins; allow only the preview origin you intend to test, or use a stable preview domain. The REST API and WebSocket handshake both enforce this allowlist.

### 3. Verify the deployment

1. Open `https://<api-host>/api/health`; expect `{"status":"ok","message":"ConnectHub API is running"}`.
2. Open the Vercel URL, register two users in separate browser sessions, and test a direct message and group message.
3. Check the browser Network panel for a connected `wss://<api-host>/ws` session and successful API requests.
4. Test attachment persistence across an API restart if uploads are enabled. Test push notifications on the deployed HTTPS origin after granting browser permission.

## Initial setup notes

- The existing `suriya-angular-portfolio/` is a separate project and will remain untouched.
- Maven and the MySQL client are not currently available as commands in this environment.
- The Angular CLI installed globally is older than ConnectHub's Angular 22 CLI. Use the project scripts from `frontend/` so the matching local CLI runs.
- From `frontend/`, run `npm install` and `npm start`.
- ConnectHub uses a separate MySQL 8.4 container on host port `3307`, so it does not need the password for the existing MySQL80 service. The local `.env` file holds generated credentials and is ignored by Git. Start the database from this directory with `docker compose up -d database`; stop it with `docker compose down` (the database volume is retained).
- Spring Boot imports `.env` when launched from the ConnectHub root, backend folder, or workspace root. You can still override `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD` in the process environment to use another database.
- Angular development proxies `/api` to `http://localhost:8080`, keeping browser requests same-origin. For a separately hosted frontend, backend CORS allows `http://localhost:4200` and `http://127.0.0.1:4200`; set `APP_CORS_ALLOWED_ORIGIN` to a comma-separated allowlist for other origins.
- Set `JWT_SECRET_BASE64` to a securely generated Base64 value containing at least 32 random bytes before starting the backend. In PowerShell, generate one for the current terminal with:

  ```powershell
  $jwtBytes = New-Object byte[] 32
  [System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($jwtBytes)
  $env:JWT_SECRET_BASE64 = [Convert]::ToBase64String($jwtBytes)
  ```

- From `backend/`, run `mvn spring-boot:run` after installing Maven 3.9.x. The API exposes `POST /api/auth/register`, `POST /api/auth/login`, `GET /api/auth/me`, and public `GET /api/health`.
- Authenticated conversation endpoints: `GET /api/users/search?query=...`, `POST /api/conversations/direct` with `{ "userId": 2 }`, and `GET /api/conversations`.
- Message endpoints: `GET /api/conversations/{id}/messages?page=0&size=20` and `POST /api/conversations/{id}/messages` with `{ "content": "Hello" }`. History pages are newest-first by page, with messages chronological within each page; page sizes are limited to 50. The Angular chat sends live messages through STOMP and uses REST for history.
- STOMP uses the `/ws` WebSocket endpoint with 10-second incoming/outgoing client heartbeats and a scheduled 10-second server heartbeat. Send a JWT as the STOMP `CONNECT` native header `Authorization: Bearer <access-token>`. Publish message payloads (`content`, `attachmentIds`, `replyToMessageId`, `mentionUserIds`, and optional `forwardedFromMessageId`) to `/app/conversations/{id}/send`; toggle reactions at `/app/conversations/{id}/messages/{messageId}/reactions`. Subscribe to `/topic/conversations/{id}` for messages and reaction updates. The server checks conversation membership for all operations. Subscribe to `/user/queue/presence` for online/offline updates. The frontend development proxy forwards `/ws` with WebSocket support.
- Chat supports emoji insertion, direct-conversation mentions, reply previews, and up to five attachments per message (PNG/JPEG/GIF/WebP, PDF, or plain text; 5 MB per file). Files are stored outside source control under `backend/uploads` when launched from `backend/`; configure `UPLOAD_DIR` to choose another path. Downloads require authentication and conversation membership.
- Click the notification control in the chat sidebar and allow browser notifications. On HTTPS deployments, the service worker can display Web Push while the page is backgrounded or closed, provided the API has valid VAPID keys and the browser push service can reach the device.
- Presence currently tracks WebSocket sessions in backend process memory. It is suitable for the single-instance local development setup; a multi-instance deployment will need shared presence state and cross-instance event delivery.
- Passwords are BCrypt-hashed before storage. Access tokens expire after 15 minutes. The Angular client stores the token in `sessionStorage` until it expires or the user signs out, so a page refresh in the same browser tab keeps the session.
- Hibernate updates the development schema automatically. Use versioned database migrations before a production deployment.

## References

- [Angular version compatibility](https://angular.dev/reference/versions)
- [Spring Boot system requirements](https://docs.spring.io/spring-boot/system-requirements.html)
- [MySQL release model](https://dev.mysql.com/doc/refman/8.4/en/mysql-releases.html)
