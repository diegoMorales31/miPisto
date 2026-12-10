# myXpends

Personal monthly spending tracker: imports bank transactions, sorts them into categories
(Food, Groceries, Subscriptions, Services, Entertainment, …) and shows where the money goes.

## Requirements

- Java 25+ (builds fine with newer JDKs)
- Docker Desktop **running** — PostgreSQL is started automatically from `compose.yaml`

Maven is not needed: use the included wrapper `./mvnw`.

## Run

```bash
./mvnw spring-boot:run
# port 8080 busy? 
./mvnw spring-boot:run -Dspring-boot.run.arguments=--server.port=8081
```

Without local config: open http://localhost:8080 and press **Sync** — the default `dev` profile imports
demo transactions (`DemoTransactionSource`).

With the bank connection set up (below): open **https://localhost:8443** (accept the browser's warning
about the self-signed certificate once).

PostgreSQL keeps running after the app stops (data is stored in the `myxpends-data` Docker volume).
Stop it with `docker compose stop`; wipe everything with `docker compose down -v`.

## Sign-in

myXpends holds real bank data, so every page needs a signed-in user, and the server only accepts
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

Bank data comes from [Enable Banking](https://enablebanking.com), a licensed PSD2 provider; myXpends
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
   and loaded automatically; it activates the `bank` profile (no demo data).
4. Run the app, open https://localhost:8443/bank, pick your bank, **Connect**, log in at the bank.
   The last 90 days are imported right away; afterwards a daily sync runs at 07:00
   (`myxpends.sync.cron`) and the **Sync** button fetches on demand.

Access lasts up to 180 days; the bank page shows the days left and lets you reconnect.
For your real bank, activate the application in **Production** (restricted mode, linking your own
accounts in the Control Panel) and put the production app ID and key in `config/application.yml`.

## Test

```bash
./mvnw test   # uses in-memory H2, no Docker needed
```

## How categorization works

- Rules map a **keyword** to a category (`category_rule` table). Text is compared in upper case,
  without accents and without tokens containing digits (card numbers, dates, references).
- Keywords match whole words only; **your** rules win over built-in ones, then longer keywords win
  (`UBER EATS` → Food beats `UBER` → Transport).
- No match → `Other` for money spent, `Income` for money received.
- Changing a transaction's category on the page creates/overwrites a rule from its merchant
  (or description) and re-applies the rules to every transaction you have not set by hand.
- `Income` and `Transfers` don't count as spending.

## Structure

| Package | Contents |
|---|---|
| `entity` | JPA entities: `Transaction`, `Category`, `CategoryRule` |
| `repository` | Spring Data repositories |
| `service` / `service.impl` | Business logic interfaces and implementations |
| `controller` | `TransactionController` (transactions page), `BankConnectionController` (`/bank`), `CategoryController` (`/api/categories`) |
| `dto` | Objects exchanged with controllers and transaction sources |
| `integration` | `TransactionSource` interface, demo source, `enablebanking/` client, JWT signer, mapper |
| `config` | `EnableBankingProperties`, daily sync schedule |
| `exception` | Error types and the global handler |

Database schema: Flyway migrations in `src/main/resources/db/migration`.
