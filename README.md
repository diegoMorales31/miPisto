# MiPisto

Personal monthly spending tracker: imports bank transactions, sorts them into categories
(Food, Groceries, Subscriptions, Services, Entertainment, …) and shows where the money goes.

## Requirements

- Java 25+ (builds fine with newer JDKs)
- Docker Desktop **running** — PostgreSQL is started automatically from `compose.yaml`

Maven and Node are not needed: use the included wrapper `./mvnw`. The first build downloads its own
Node into `target/node` to build the React frontend (`frontend/`); nothing is installed globally.

## Run

```bash
./mvnw spring-boot:run
# port 8080 busy? 
./mvnw spring-boot:run -Dspring-boot.run.arguments=--server.port=8081
```

The React app is built into the jar, so the whole app (pages and API) is served from one address.

Demo data: start with `./mvnw spring-boot:run -Dspring-boot.run.arguments=--spring.profiles.active=demo`,
open http://localhost:8080 and press **Sync** to import fake transactions (`DemoTransactionSource`).
Demo data is never on by default, so it cannot end up in your real database.

With the bank connection set up (below): open **https://localhost:8443** (accept the browser's warning
about the self-signed certificate once).

PostgreSQL keeps running after the app stops (data is stored in the `myxpends-data` Docker volume).
Stop it with `docker compose stop`; wipe everything with `docker compose down -v`.

## Sign-in

MiPisto holds real bank data, so every page needs a signed-in user, and the server only accepts
connections from this computer (`server.address: 127.0.0.1`).

- **First start:** every page leads to **Create your account**. Pick a username and a password
  (at least 12 characters). The page closes for good once the account exists.
- **Afterwards:** sign in at `/login`. "Keep me signed in" lasts 30 days. Change the password on the
  **Account** page; doing so also signs out remembered browsers.
- The password is stored only as a BCrypt hash in the `app_user` table.
- **Forgot the password?** Stop the app, clear the account and restart; you will get the setup page again:
  ```bash
  docker compose exec postgres psql -U myxpends -d myxpends \
    -c "DELETE FROM persistent_logins; DELETE FROM app_user;"
  ```

## Bank connection (Enable Banking)

Bank data comes from [Enable Banking](https://enablebanking.com), a licensed PSD2 provider; MiPisto
never sees your bank password. One-time setup:

1. In the Enable Banking Control Panel create an application (Sandbox first) with redirect URL
   `https://localhost:8443/bank/callback`; let the browser generate the key and save the `.pem` in
   `~/.myxpends/` (`chmod 600`). The file name is the application ID.
2. Local HTTPS certificate (the redirect URL is https):
   ```bash
   keytool -genkeypair -alias localhost -keyalg RSA -keysize 2048 -storetype PKCS12 \
     -keystore ~/.myxpends/localhost.p12 -validity 825 -dname "CN=localhost" \
     -ext "SAN=dns:localhost,ip:127.0.0.1" -storepass <password> -keypass <password>
   ```
3. `cp config/application.example.yml config/application.yml` and fill it in. That file is git-ignored
   and loaded automatically (from the folder you start the app in).
4. Run the app, open https://localhost:8443/bank, pick your bank, **Connect**, log in at the bank.
   The last 90 days are imported right away. Afterwards the app syncs when you open it (or come back
   to it after 15 minutes), the **Sync** button fetches on demand, and a background sync runs at 07:00
   and 19:00 (`mipisto.sync.cron`).

   Banks allow only about 4 background reads per day (PSD2). Syncs you start send your browser
   details (Enable Banking's PSU headers), so the bank treats you as present and does not count them;
   the scheduled ones do not, which is why there are only two.

Access lasts up to 180 days; the bank page shows the days left and lets you reconnect.
For your real bank, activate the application in **Production** (restricted mode, linking your own
accounts in the Control Panel) and put the production app ID and key in `config/application.yml`.

## Frontend development

The UI lives in `frontend/` (React, TypeScript, Vite, Tailwind CSS, shadcn/ui, Chart.js).
For instant reloads while editing it, run the backend as usual and, in a second terminal:

```bash
cd frontend
npm install        # first time only
npm run dev        # http://localhost:5173, forwards /api and the sign-in pages to https://localhost:8443
```

Connecting a bank only works on https://localhost:8443: Enable Banking always sends the browser back
to the registered redirect URL, never to the dev server.

## Test

```bash
./mvnw test                  # backend (in-memory H2, no Docker needed) + frontend (Vitest)
./mvnw test -DskipFrontend   # backend only, faster
cd frontend && npm test      # frontend only
```

## How categorization works

- Rules map a **keyword** to a category (`category_rule` table). Text is compared in upper case,
  without accents and without tokens containing digits (card numbers, dates, references).
- Keywords match whole words only; **your** rules win over built-in ones, then longer keywords win
  (`UBER EATS` → Food beats `UBER` → Transport).
- No match → `Other` for money spent, `Income` for money received.
- Changing a transaction's category in the app creates/overwrites a rule from its merchant
  (or description) and re-applies the rules to every transaction you have not set by hand.
- `Income` and `Transfers` don't count as spending.

## Structure

| Package | Contents |
|---|---|
| `entity` | JPA entities: `Transaction`, `Category`, `CategoryRule` |
| `repository` | Spring Data repositories |
| `service` / `service.impl` | Business logic interfaces and implementations |
| `controller` | `SpaController` (serves the React app), `AuthController` (sign-in, setup), `BankConnectionController` (bank login callback), `CategoryController` |
| `controller.api` | JSON API used by the frontend: transactions, summary, sync, balance, bank, account |
| `dto` | Objects exchanged with controllers and transaction sources |
| `integration` | `TransactionSource` interface, demo source, `enablebanking/` client, JWT signer, mapper |
| `config` | `EnableBankingProperties`, sync schedule (07:00 and 19:00), security (`SecurityConfig`, `SetupRedirectFilter`) |
| `exception` | Error types and the global handler |

Database schema: Flyway migrations in `src/main/resources/db/migration`.

Frontend (`frontend/src`): `pages/` (Overview, Transactions, Bank, Account), `components/` (layout,
charts, shadcn/ui in `components/ui`), `hooks/queries.ts` (API calls with TanStack Query), `lib/`
(API client, formatting, chart data).
