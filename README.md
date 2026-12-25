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

## How to run it

You need **Java 25 or newer** and **Docker** (running). Maven and Node are downloaded by the project itself.

### Try it with demo data

With no bank and no configuration:

```bash
git clone https://github.com/diegoMorales31/miPisto.git
cd miPisto
./mvnw spring-boot:run -Dspring-boot.run.profiles=demo
```

1. The first start takes longer: it downloads the tools, builds the frontend and starts PostgreSQL in Docker.
2. Open <http://localhost:8080>. It asks you to create the account.
3. Enter the **setup code** printed in the log (`enter this setup code: XXXX-XXXX`) and choose a password of at least
   12 characters.

> Don't use the demo profile on a computer that already has your real data. Docker names the database after the
> project folder, so another copy in a folder with the same name opens the same one, and the fake transactions would be
> mixed with yours.

### Run it with your bank

The bank sends you back to an `https` address, so this needs a certificate and a settings file.

1. **Create the certificate** for `localhost`, outside the project. It asks for a password; you need it in step 3.

   ```bash
   mkdir -p -m 700 ~/.myxpends
   keytool -genkeypair -alias localhost -keyalg RSA -keysize 2048 -validity 825 \
     -storetype PKCS12 -keystore ~/.myxpends/localhost.p12 \
     -dname "CN=localhost" -ext "SAN=dns:localhost,ip:127.0.0.1"
   ```

2. **Register an application** in the [Enable Banking](https://enablebanking.com) Control Panel, with the redirect URL
   `https://localhost:8443/bank/callback`. Save its private key (`.pem`) in `~/.myxpends`.
3. **Fill in the settings.** This file is ignored by git:

   ```bash
   cp config/application.example.yml config/application.yml
   chmod 600 config/application.yml ~/.myxpends/*.p12 ~/.myxpends/*.pem
   ```

4. **Start it** from the project folder, or run `MiPistoApplication` from the IDE:

   ```bash
   ./mvnw spring-boot:run
   ```

5. Open <https://localhost:8443>. The browser warns about the certificate because you made it yourself; accept it.
   Create the account with the setup code, then connect your bank on the **Bank** page.

Stop the app with `Ctrl+C`. The database keeps running in Docker, and its data stays in the `myxpends-data` volume.
`docker compose down` stops it; **`docker compose down -v` deletes all the data**.

### Open it on the phone

With [Tailscale](https://tailscale.com) on the computer and the phone:

```bash
tailscale serve --bg https+insecure://localhost:8443
```

Open the `https://….ts.net` address it prints and add it to the home screen. The computer must be awake with the app
running. Connect or reconnect a bank from the computer: the bank returns to `localhost`, which on the phone is the phone.

### Forgot the password

Stop the app and remove the account. Transactions, budget and plans stay:

```bash
docker compose exec postgres psql -U myxpends -d myxpends -c "DELETE FROM persistent_logins; DELETE FROM app_user;"
```

Start the app again and create a new account with the new setup code from the log.

## Development

| Task | Command |
|---|---|
| All tests | `./mvnw test` (with Docker running, also the PostgreSQL ones) |
| Backend tests only | `./mvnw test -DskipFrontend` |
| Frontend tests only | `cd frontend && npm test` |
| Frontend with instant reload | `cd frontend && npm ci && npm run dev`, then <http://localhost:5173> |
| Build the jar | `./mvnw package` |

- Stop the app before running Maven: both use the `target/` folder.
- `npm` needs Node installed. The dev server expects the app at `https://localhost:8443`; for another address, set
  `MIPISTO_BACKEND`, for example `MIPISTO_BACKEND=http://localhost:8080 npm run dev`.
- The jar doesn't start the database. Run `docker compose up -d` and say where it is:

  ```bash
  SPRING_DATASOURCE_URL=jdbc:postgresql://127.0.0.1:5432/myxpends \
  SPRING_DATASOURCE_USERNAME=myxpends SPRING_DATASOURCE_PASSWORD=myxpends \
  java -jar target/mipisto-0.0.1-SNAPSHOT.jar
  ```

- What was built and why: [development log](docs/DEVELOPMENT_LOG.md). Known problems: [audit](docs/AUDIT.md).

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
