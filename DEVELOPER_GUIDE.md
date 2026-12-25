# Aurum Developer Guide

This guide is for people who want to run, change or extend Aurum. For an overview, start with the [README](README.md).

## Contents

1. [Architecture](#1-architecture)
2. [Local setup](#2-local-setup)
3. [Configuration](#3-configuration)
4. [App API](#4-app-api)
5. [Panel API](#5-panel-api)
6. [Accounts and rules](#6-accounts-and-rules)
7. [Android app](#7-android-app)
8. [Web panel](#8-web-panel)
9. [Adding a feature](#9-adding-a-feature)
10. [Deployment](#10-deployment)

## 1. Architecture

The server is the source of truth. The Android app uses stateless `/endpoint` routes. The web panel uses `/api` routes with a session cookie.

A request passes through `routes/web.php`, then middleware, a controller and a service. Keep business rules in `app/Services`, and keep controllers thin.

## 2. Local setup

Follow the Quick start in the README. For panel work, run these in two terminals:

```bash
cd server && php artisan serve     # http://localhost:8000
cd web && npm run dev              # http://localhost:5173, proxies /api
```

The Android app needs an HTTPS server, because Android blocks plain HTTP by default. Use a test server or an HTTPS tunnel.

## 3. Configuration

Server settings live in `server/.env`.

| Variable | Purpose |
|---|---|
| `APP_KEY` | Set by `php artisan key:generate` |
| `APP_URL` | Public address of the server |
| `DB_*` | MySQL connection |
| `OWNER_USERNAME`, `OWNER_PASSWORD` | First owner account, password of 8+ characters |
| `TRUST_PROXY` | Set to `true` only behind a proxy you control |
| `FILE_STORAGE_PATH` | Where uploaded APKs and avatars are stored |
| `CLEARANCE_LOG_DIR` | Where clearance logs are written |

The app reads its server address from `aurum.baseUrl` in `android/gradle.properties`.

## 4. App API

Send JSON with `Content-Type: application/json`.

### `POST /endpoint/init`

```json
{ "app_version": "1.0" }
```

Returns app and server details, the latest version and the update link.

| Status | Meaning |
|---|---|
| 200 | Ready |
| 400 | Missing or invalid version |
| 426 | Update required |
| 503 | Server under maintenance or offline |

### `POST /endpoint/login`

Send either a key or a username and password, plus the device ID.

```json
{ "username": "demo", "password": "your-password", "device_id": "abc123" }
```

```json
{ "key": "YOUR-LICENSE-KEY", "device_id": "abc123" }
```

A successful response has `ok` and a `user` object: `username`, `seller`, `registered_at`, `expires_at`, `days`, `days_remaining` and `devices`.

| Error code | Meaning |
|---|---|
| `invalid_credentials` | Wrong key or password |
| `role_not_allowed` | Account is not a member |
| `banned` | Account is banned |
| `not_activated` | No days assigned |
| `expired` | Subscription ended |
| `device_limit` | No free device slot |

After 8 wrong sign-ins, an IP address is blocked for a time (15-minute window).

### `POST /endpoint/clearance`

```json
{ "device_id": "abc123", "username": "demo", "device_time": "2026-01-01T10:00:00Z" }
```

Checks that the account is still valid on this device and writes a daily log. The included app does not call it yet.

### Other routes

- `GET /endpoint/ping`: handled by `public/endpoint/ping.php` through Apache rewrite rules. It is not a Laravel route, so `php artisan serve` does not provide it.
- `GET /update/download`: the uploaded APK. This link is public.

## 5. Panel API

| Path | Access |
|---|---|
| `POST /api/login`, `POST /api/logout` | Anyone |
| `/api/me`, `/api/dashboard`, `/api/profile` | Signed in |
| `GET /api/server-control` | Signed in |
| `POST /api/server-control` | Owner, admin |
| `/api/users` | Owner, admin, reseller |
| `/api/app-management` | Owner |
| `/api/update-management` | Owner |

`routes/web.php` has the exact methods and paths.

## 6. Accounts and rules

- A new member's subscription starts at the first app login.
- A new device is bound at login until the device limit is reached.
- Resellers pay 1 credit per day per device.
- Deleting a user gives no refund.
- Version numbers are compared part by part, so `1.2` equals `1.2.0`.

The database schema is in `server/database/migrations`.

## 7. Android app

Source is in `android/app/src/main/kotlin/online/primetriple4/work/`.

| File | Contains |
|---|---|
| `MainActivity.kt` | Entry point and splash |
| `AurumLogin.kt` | Login screen and sign-in calls |
| `AurumHome.kt` | Home screen, start your features here |
| `AurumNet.kt` | Server address, requests and downloads |
| `AurumUpdate.kt` | In-app update |
| `AurumCreds.kt` | Encrypted saved login |
| `AurumTheme.kt`, `AurumUi.kt`, `AurumSheet.kt` | Theme and shared components |
| `NoInternetActivity.kt` | Offline screen |

To rebrand, change `applicationId`, `namespace`, the package folders, the FileProvider authority in the manifest, the app name and the icons.

## 8. Web panel

Pages are in `web/src/views`, routes in `web/src/router`, menu entries in `web/src/nav.ts` and API types in `web/src/api/types.ts`.

## 9. Adding a feature

1. Add a migration in `server/database/migrations`.
2. Write the rules in a new file in `server/app/Services`.
3. Add a controller method and a route with the right role.
4. Add a type, a view, a route and a menu entry in `web/src`.
5. If the app needs it, call it from `AurumNet.kt`.

## 10. Deployment

1. Build the panel with `npm run build`.
2. Upload `server/` and run `composer install --no-dev`.
3. Point the web root at `server/public`.
4. Make `storage/` and `bootstrap/cache/` writable.
5. Run `php artisan migrate --seed --force`.
6. Set PHP upload limits high enough for your APK (the app limit is 100 MB).

The included rewrite rules are for Apache. For Nginx, add your own rules for the front controller and `/endpoint/ping`.

## License

Apache 2.0. See [LICENSE](LICENSE) and [NOTICE](NOTICE).
