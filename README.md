<div align="center">

<img src="logo.png" alt="Aurum logo" width="110">

# Aurum

**Self-hosted accounts, licensing and updates for Android apps**

![Kotlin](https://img.shields.io/badge/Kotlin-2.4.20-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack_Compose-1.11-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white)
![Android](https://img.shields.io/badge/Android-8.0+-3DDC84?style=for-the-badge&logo=android&logoColor=white)
[![License](https://img.shields.io/badge/License-Apache_2.0-D22128?style=for-the-badge&logo=apache&logoColor=white)](LICENSE)

<br>

![Laravel](https://img.shields.io/badge/Laravel-12-FF2D20?style=for-the-badge&logo=laravel&logoColor=white)
![PHP](https://img.shields.io/badge/PHP-8.2+-777BB4?style=for-the-badge&logo=php&logoColor=white)
![Vue](https://img.shields.io/badge/Vue-3-4FC08D?style=for-the-badge&logo=vuedotjs&logoColor=white)
![TypeScript](https://img.shields.io/badge/TypeScript-5-3178C6?style=for-the-badge&logo=typescript&logoColor=white)
![Tailwind CSS](https://img.shields.io/badge/Tailwind-3-06B6D4?style=for-the-badge&logo=tailwindcss&logoColor=white)

**Developed by Zenthroic and PrimeTriple4**

[What is this?](#what-is-this) • [Features](#features) • [Quick start](#quick-start) • [How to use](#how-to-use) • [API](#app-api) • [Structure](#project-structure)

</div>

---

## What is this?

Aurum is a starter kit for Android apps that need user accounts. It has three parts:

- **Android app:** Splash, login, forced updates and a placeholder home screen for your own features.
- **Web panel:** Manage users, resellers, server status, app name and updates.
- **Server:** A Laravel API that both of them talk to.

```mermaid
flowchart LR
    A[Android app] -->|/endpoint| S[Laravel server]
    W[Web panel] -->|/api| S
    S --> D[(MySQL)]
```

## Why use it?

- **One project, three parts.** App, panel and server are already connected.
- **Self-hosted.** Accounts and data stay on your own server.
- **Room for your idea.** Sign-in, subscriptions and updates are in place, so you can start on your own screens.

## Who can do what?

| Action | Owner | Admin | Reseller | Member |
|:---|:---:|:---:|:---:|:---:|
| Use the web panel | ✅ | ✅ | ✅ | ❌ |
| Use the Android app | ❌ | ❌ | ❌ | ✅ |
| Create users | Admin, reseller, member | Reseller, member | Member | ❌ |
| Add reseller credits | ✅ | ✅ | ❌ | ❌ |
| Change server status | ✅ | ✅ | ❌ | ❌ |
| App name and updates | ✅ | ❌ | ❌ | ❌ |

## Features

### Android app

- Built with Kotlin and Jetpack Compose, with light and dark themes
- Login with a license key, or username and password
- Saved login encrypted with AES-GCM, using the Android Keystore
- In-app updates: download the new APK and prompt the user to install it
- Server maintenance, offline and no-internet screens

### Accounts and licensing

- Four roles: owner, admin, reseller, member
- Subscriptions in days, starting at first login
- Device limit per account, with device reset
- Reseller credits (1 credit per day per device)
- Ban, unban and renew

### Web panel

- Role-based dashboard and user management
- Server and app status with custom messages
- App name setting
- Update management by link or APK upload

> [!NOTE]
> The included app does not call `/endpoint/clearance`. It is there for you to build on.

## Quick start

You need PHP 8.2+, Composer, MySQL, Node.js 20+, JDK 17 and the Android SDK (API 36).

### 1. Web panel

```bash
cd web
npm ci
npm run build      # outputs to ../server/public
```

### 2. Server

```bash
cd server
composer install
cp .env.example .env      # set database and owner details
php artisan key:generate
php artisan migrate --seed
php artisan serve
```

Never commit your `.env` file, database credentials or application secrets.

In production, point the web root at `server/public` and use HTTPS.

For panel development, run `npm run dev` in `web/` alongside `php artisan serve`.

### 3. Android app

Set your server address in `android/gradle.properties`:

```properties
aurum.baseUrl=https://your-domain.com
```

Build the Android app:

```bash
cd android
./gradlew assembleDebug
```

The APK is written to:

```text
android/app/build/outputs/apk/debug/
```

## How to use

1. Sign in to the panel with `OWNER_USERNAME` and `OWNER_PASSWORD` from `.env`.
2. Open **Add User** and create a member with a number of days and a device limit.
3. Sign in to the Android app with that member's key or password. Only members can use the app.
4. To ship an update, open **Update Management**, enter a higher version and add a link or APK.
5. Use **Server & App Control** to switch to maintenance or offline.

## App API

| Method | Path | Purpose |
|:---:|:---|:---|
| `POST` | `/endpoint/init` | Version check, server status and app settings |
| `POST` | `/endpoint/login` | Sign in and bind the device |
| `POST` | `/endpoint/clearance` | Re-check an account and device |
| `GET` | `/endpoint/ping` | Connectivity check |
| `GET` | `/update/download` | Uploaded APK |

## Security

- Passwords are hashed with bcrypt.
- Failed sign-ins are rate limited.
- The app encrypts the saved login with a key held in the Android Keystore.
- Use HTTPS in production, and keep `APP_DEBUG=false`.
- Never expose `.env` credentials, signing keys or database dumps.
- Keep server dependencies updated.

Aurum provides application-level security mechanisms, but deployment security also depends on server configuration and administrator practices.

## Troubleshooting

| Problem | What to check |
|:---|:---|
| Panel page is missing | Run `npm run build` in `web/` |
| App cannot connect | `aurum.baseUrl` must be an HTTPS address with no trailing slash |
| `/endpoint/ping` returns 404 | It relies on Apache rewrite rules, see the developer guide |
| "Update required" at startup | The app `versionName` is lower than the version set in the panel |
| "Device limit reached" | Reset the account's devices in the panel |

## Documentation

- [Developer Guide](DEVELOPER_GUIDE.md): Architecture, API, database and how to add features
- [License](LICENSE): Apache License 2.0
- [NOTICE](NOTICE): Copyright attribution and third-party acknowledgements

## Project structure

```text
Aurum/
├── android/                  Kotlin app
│   └── app/src/main/         Screens, networking, resources
├── web/                      Vue panel
│   └── src/                  Views, components, stores, router
└── server/                   Laravel API
    ├── app/Services/         Business logic, one file per feature
    ├── app/Http/             Controllers and middleware
    ├── database/migrations/  Schema
    └── routes/web.php        All routes
```

## Contributing

Issues and pull requests are welcome. Never commit `.env`, database dumps or signing keys.

## License

Licensed under the [Apache License 2.0](LICENSE).

See [NOTICE](NOTICE) for copyright attribution and third-party software acknowledgements. Third-party dependencies remain subject to their respective licenses.

## Developers

Developed by **Zenthroic** and **PrimeTriple4**.

Copyright © 2026 Zenthroic and PrimeTriple4.
