# MiPisto

Personal monthly spending tracker: imports bank transactions, sorts them into categories
(Food, Groceries, Subscriptions, Services, Entertainment, …) and shows where the money goes.

## Summary

MiPisto connects to my bank through Enable Banking (a licensed PSD2 provider), imports the
transactions automatically and turns them into a clear monthly picture:

- **Overview**: spending this month by category, balance and charts.
- **Transactions**: every movement, auto-categorized by keyword rules; fixing a category teaches
  the app a rule for that shop, with Undo. Your rules are listed on the **Account** page.
- **My budget**: monthly income, fixed expenses and per-category limits.
- **My plans**: savings goals with money set apart and a due date, plus what is still free to spend.
- **Bank**: connect, reconnect or disconnect banks; sync on demand, when the app opens, and in the
  background at 07:00 and 19:00.
- Installable on a phone's home screen (web app manifest).

### Status and access

This is a **personal project, for my own use only**, and it is still **in testing**. For the moment
I'm the only user: the app is not published on the internet, and I reach it from my own devices
over my private [Tailscale](https://tailscale.com) network.

## Stack

| Layer | Technology |
|---|---|
| Backend | Java 25, Spring Boot 4 (Web MVC, Data JPA, Security, Validation, RestClient) |
| Database | PostgreSQL 18 (Docker Compose), Flyway migrations; H2 in-memory for tests |
| Frontend | React 19, TypeScript, Vite, Tailwind CSS, shadcn/ui, TanStack Query, Chart.js |
| Bank data | Enable Banking API (PSD2 open banking), JWT-signed requests |
| Build | Maven wrapper with the frontend built into the same jar (Node downloaded locally) |
| Testing | JUnit / Spring Boot tests, Vitest |
| Access | Tailscale (private network between my devices) |

### Why this stack

- **One deployable**: Spring Boot serves both the API and the React app from a single jar and a
  single address, so there is only one thing to run.
- **Nothing to install globally**: `./mvnw` brings Maven and Node; Docker starts PostgreSQL by
  itself (Spring Boot Docker Compose support).
- **Safe with real bank data**: Spring Security sign-in with BCrypt-hashed passwords, the server
  and the database listen on localhost only, and the bank password is never seen (PSD2 consent
  flow through a licensed provider).
- **First start**: creating the account asks for a setup code, printed in the app's log.
- **Reliable data**: PostgreSQL with versioned Flyway migrations keeps the schema reproducible;
  tests run on in-memory H2, and the bank import and plan changes also on real PostgreSQL when Docker is running.
- **Fast, modern UI**: Vite for instant reloads, TanStack Query for caching and background
  refetching, shadcn/ui + Tailwind for consistent components, Chart.js for the reports.
- **Private remote access without exposing anything**: Tailscale gives encrypted access from my
  phone and laptop with no open ports, port forwarding or public domain.
- **Clear code structure**: layered Spring architecture (entity / repository / service /
  controller), easy to extend with new features or transaction sources

## Backup and restore

- **Back up:** `scripts/backup.sh` saves the database to `~/.myxpends/backups`, readable only by you, and keeps the
  newest 30. It can run while the app is open; the database container must be running.
- **Daily:** on this Mac, `~/Library/LaunchAgents/com.mipisto.backup.plist` runs it at 13:00, or when the Mac wakes up.
  Docker must be running; if a backup fails, a window on the Mac says so. Results are in `~/.myxpends/backup.log`. To stop it:
  `launchctl bootout gui/$(id -u)/com.mipisto.backup`.
- **Restore:** stop the app, then run `scripts/restore.sh <backup file>`. It asks for confirmation, backs up the current
  data first, and replaces everything or nothing.
- These backups are on the same disk as the database. Copy them somewhere else too, to survive losing the laptop.
