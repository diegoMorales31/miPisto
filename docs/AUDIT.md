# MiPisto audit

Date: 22 December 2026. Audited commit: `122eed0`. No application code was changed.

## How it was tested

I read the backend, the migrations, the build and most of the frontend. Then I attacked a separate copy of the app: the packaged jar over HTTPS, a throwaway PostgreSQL 18, and a fake Enable Banking server I controlled. The live app, its database and the real bank connection were not touched.

Each finding is marked:

- **Reproduced**: I made it happen on the test copy.
- **Code**: found by reading the code or configuration, not triggered.

The existing tests all pass (134 backend tests plus the frontend ones), so none of the problems below are caught today.

## Summary

The security base is good. I found no way in without the password. The serious problems are **wrong figures, lost data and the app freezing**.

| # | Problem | Area | Severity | Evidence |
|---|---|---|---|---|
| 1 | One unreadable transaction blocks every import | Reliability | High | Reproduced |
| 2 | A bank that stops answering freezes sync, and can freeze the whole app | Architecture | High | Reproduced |
| 3 | Transfers and refunds count as income; dollars are added to euros | Correctness | High | Reproduced |
| 4 | Correcting one category can silently re-sort unrelated transactions, with no undo | Correctness | High | Reproduced |
| 5 | More than 10 days without a sync leaves a silent gap | Data loss | High | Reproduced |
| 6 | There are no database backups | Data loss | High | Code |
| 7 | Simultaneous plan changes lose money and break the balance limit | Correctness | Medium | Reproduced |
| 8 | Changing the password leaves other sessions signed in | Security | Medium | Reproduced |
| 9 | Unlimited password guesses | Security | Medium | Reproduced |
| 10 | A transaction without a direction is stored as income | Correctness | Medium | Reproduced |
| 11 | Some transactions can't be re-categorised (error 500) | Usability | Medium | Reproduced |
| 12 | The Overview shows server errors as "no data" | Usability | Medium | Code |
| 13 | A failed balance update is reported as "up to date" | Usability | Medium | Reproduced |
| 14 | The bank can't be reconnected from the phone | Usability | Medium | Code |
| 15 | Reconnecting leaves the old bank consent open | Privacy | Medium | Reproduced |
| 16 | The app only runs while IntelliJ and the laptop are awake | Operations | Medium | Code |
| 17 | The recovery and setup instructions the app points to don't exist | Docs | Medium | Code |
| 18-26 | Smaller issues | Various | Low | Mixed |

---

## High severity

### 1. One unreadable transaction blocks every import

**Status (22 December): fixed.** Bad transactions are skipped and reported; the rest are stored, account by account.

**What I did:** sent a batch with one valid transaction and one bad one. I tried three kinds of bad: an amount of `1,50`, a 300-character reference, and a description containing a null character.

**Result:** 0 imported each time, with "Try again later". Trying again can't help: the bad row returns on every sync until it leaves the date window. All banks share one batch, so one bank's bad row also blocks the others.

**Where:** `EnableBankingTransactionMapper.java:55` (`new BigDecimal`), and `store(...)` in `TransactionSyncServiceImpl.java`, which saves everything in one database transaction.

**Fix**
- Map each transaction on its own; skip and log the ones that can't be read.
- Clean null characters, and hash references too long for the 255-character column.
- Save per account. If a batch fails, retry it row by row.
- Report "1 transaction could not be read" instead of a general failure.

### 2. A bank that stops answering freezes sync, and can freeze the whole app

**Status (22 December): mostly fixed.** Calls to the bank now have time limits, and bank logins no longer hold a database connection. Still open: a manual sync waits for a running one without telling the user.

**What I did:** made the fake bank accept requests and not answer.

**Result**
- One stuck sync blocks every later manual or scheduled sync. Both of mine were still waiting when I gave up at 25 seconds.
- With 10 "Connect bank" requests waiting, an unrelated page (`/api/plans`) got no answer in 15 seconds.

**Cause**
- The bank client has no timeouts (`EnableBankingClient.java:64`).
- `startConnection` and `completeConnection` (`BankConnectionServiceImpl.java:72` and `:101`) keep a database connection open while they wait for the bank. The pool holds 10. Sync was already fixed for this; the bank login was not.

**Fix**
- Add a connect timeout (5 s) and a read timeout (30 s).
- Call the bank first, then open a short database transaction to save, as sync does.
- Make a manual sync wait a limited time for a running one, then say "a sync is already running".

### 3. Transfers and refunds count as income; dollars are added to euros

**Status (22 December): fixed.** Categories have a type, and `MonthlyTotals` is the one calculation behind the Overview, Transactions and the budget. Purchase refunds no rule recognises go to Other instead of Income (V11).

**What I did:** imported a 500 € transfer from my own account, a 20 € Zara refund and a 100 USD hotel.

**Result**
- The transfer and the refund were both added to "Money in". The transfer was correctly categorised as Transfers, which should not count.
- The refund did not reduce Shopping.
- The hotel was added to spending as 100 €.
- The budget assistant uses the same inflated income for its suggestion.

**Where:** `TransactionServiceImpl.java:95-103` and `BudgetServiceImpl.java:82`. The same rule is written twice.

**Fix**
- Give each category a type: spending, income or ignored (migration V10).
- Income is then money in from income categories. A refund in a spending category reduces that category.
- Total each currency separately, as balances already do.
- Put the calculation in one shared class used by the Overview and the budget.

### 4. Correcting one category can silently re-sort unrelated transactions

**Status (22 December): fixed.** The app learns the shop name, never generic words, and changes only transactions of that shop. There is an Undo button and a "My rules" list on the Account page. Undo is kept in memory, so it is lost on a restart.

**What I did:** moved a single transaction, `COMPRA 4433`, to Food.

**Result:** the app learned the rule "COMPRA = Food". Mercadona, Lidl and Decathlon purchases all moved to Food, because learned rules beat built-in ones. It applies to all history, so past months change too. There is no screen to see or delete rules, and no undo.

**Where:** `CategorizationServiceImpl.java:59` and `TransactionServiceImpl.java:122`. It happens when the bank sends no merchant name.

**Fix**
- Don't learn from generic words alone (COMPRA, RECIBO, TRANSFERENCIA, BIZUM, PAGO...). Change only that transaction.
- Let a more specific built-in rule beat a shorter learned one.
- Tell the user how many others changed, with an Undo button.
- Add a "My rules" list with delete.

### 5. More than 10 days without a sync leaves a silent gap

**Status (22 December): fixed.** Each account goes on from its last successful sync, up to 90 days back. A longer pause is reported. If the scheduled sync is the first to notice it, the warning is only in the server log.

**What I did:** opened the app when the missing payment was 15 days old.

**Result:** the app asked the bank only for the last 10 days and reported no problem. The scheduled sync has the same window (`SyncReason.java:16-18`). Only the Sync button or a reconnect, which read 90 days, fills the gap, and nothing tells the user to press it.

**Fix:** store the last successful sync date per account. Read from that date minus a few days of overlap, with a minimum of 10 days and a maximum of 90. If the gap is longer than 90 days, say so.

### 6. There are no database backups

All data lives in one Docker volume, and the project has no backup script or instructions. The bank can return recent transactions, but not manual categories, learned rules, plans or the budget. `docker compose down -v` or a disk failure would erase them.

**Status (22 December): partly fixed.** `scripts/backup.sh` and `scripts/restore.sh` exist, and a restore was tested on a throwaway database with identical data. It runs daily at 13:00 through a macOS LaunchAgent. Still missing: a copy outside this laptop.

**Fix:** a daily `pg_dump` to an encrypted location outside Docker, keeping several copies, plus a written restore procedure that has been tried once.

---

## Medium severity

### 7. Simultaneous plan changes lose money and break the balance limit

**Status (22 December): fixed.** Plan changes wait for each other, and an outdated form is refused.

- 20 simultaneous "+10 €" requests all answered "success", but the plan ended with **30 €, not 200 €**.
- With a balance of 1.000 €, 10 simultaneous requests set apart **2.830 €**.

This needs two changes at almost the same moment, such as two devices, so it is unlikely with one user. When it happens, it is silent.

**Fix:** lock while checking and saving (`PlanServiceImpl.java:80` and `:108`). One shared lock covers all plans, because the limit applies to their total. Add a version column so an old edit form can't overwrite newer data.

### 8. Changing the password leaves other sessions signed in

**Status (22 December): fixed.** Changing the password signs out every other device, including the ones kept signed in. The Account page has "Sign out other devices".

After a password change, a second browser that was already signed in kept full access. Only the "keep me signed in" tokens are removed (`UserAccountServiceImpl.java:81`). If you change the password because someone got in, they stay in.

**Fix:** close all other sessions on a password change, and add "Sign out everywhere" to the Account page.

### 9. Unlimited password guesses

**Status (22 December): fixed.** After 5 wrong passwords there is a wait of 5 seconds, doubling up to 1 minute. It is shared by the whole app, because every device arrives from the same address through Tailscale: someone who keeps guessing can delay a new sign-in, but not a device already signed in.

150 wrong passwords in 9.6 seconds, with no delay and no block. The development log called this less important because the app was local. It is now also reachable through Tailscale. The exposure is limited to your tailnet, and the 12-character minimum helps.

**Fix:** a growing delay after 5 failures, capped at about a minute so nobody can lock you out. Log failed attempts. Apply the same to "current password" on the Account page.

### 10. A transaction without a direction is stored as income

**Status (22 December): fixed.** Without an indicator, only a minus sign is trusted; anything else is skipped and reported.

If the bank omits the debit/credit indicator, a 33 € gym payment is saved as +33 € income (`EnableBankingTransactionMapper.java:54`).

**Fix:** use the amount's sign when there is one. Otherwise, skip the transaction and report it as in finding 1.

### 11. Some transactions can't be re-categorised

**Status (22 December): fixed.** The category is saved and nothing is learned.

If the description has only numbers and there is no merchant, choosing a category fails with a 500 (`CategorizationServiceImpl.java:64`). The change is lost.

**Fix:** save the category and skip the learning step.

### 12. The Overview shows server errors as "no data"

`overview.tsx` never checks for errors. When a request fails:
- the balance card says "Connect your bank" (line 52);
- the history says "No transactions this month" (line 191);
- the charts stay in their loading state (line 160).

**Fix:** show an error message with a Retry button in each card, and add a general error screen to the router.

### 13. A failed balance update is reported as "up to date"

**Status (22 December): mostly fixed.** Balance failures are reported by the sync. Still open: marking an old balance as out of date on the Overview.

When the balance can't be read, the sync still returns no problems, and the old balance stays (`TransactionSyncServiceImpl.java:142`). Plan limits depend on that balance.

**Fix:** return balance failures as problem lines, and mark an old balance as out of date on the Overview.

### 14. The bank can't be reconnected from the phone

The configured return address is on `localhost`. After a bank login on the phone, the bank sends the browser to the phone itself, not to the laptop, so the login can't finish.

**Fix:** register the Tailscale address as a redirect URL in Enable Banking and use it in `config/application.yml`. Until then, tell phone users to reconnect from the laptop.

### 15. Reconnecting leaves the old bank consent open

**Status (22 December): fixed.** The replaced session is closed after the new one is saved. Tested with a fake bank only.

After a reconnect, no close request reached the bank for the old session (`BankConnectionServiceImpl.java:135`). It stays authorised until it expires, up to 180 days. Disconnecting does close it.

**Fix:** close the replaced session after the new one is saved.

### 16. The app only runs while IntelliJ and the laptop are awake

The live app is an IntelliJ run on a MacBook. If the IDE closes or the laptop sleeps, the phone loses access and the 07:00 and 19:00 syncs don't happen. This makes finding 5 more likely.

**Fix:** run the packaged jar as a macOS `launchd` service, or move it to an always-on device. Add a catch-up sync at startup.

### 17. The instructions the app points to don't exist

**Status (25 December): fixed.** The README covers setup, the `keytool` command, a forgotten password, backup and restore.

- The Bank page and `application.example.yml` say "see the README" for setup and the `keytool` command. The README has neither.
- The development log says the README explains how to reset a forgotten password. It doesn't, so a forgotten password means editing the database by hand.

**Fix:** add setup, password reset, backup and restore sections to the README.

---

## Low severity

| # | Problem | Evidence | Fix |
|---|---|---|---|
| 18 | Invalid input gives a 500 instead of a 400: null characters in names, extreme years in `month` or `dueDate` | Reproduced | Validate text and limit years to a sensible range |
| 19 | Setting the same new category limit twice at once gives a 500 (9 of 20 requests) | Reproduced | Use an insert-or-update statement |
| 20 | Error messages show internals: raw bank responses and Java class names | Reproduced | Log the detail, show a plain message. **Fixed:** the bank's raw replies are neither shown nor logged, only the HTTP status and error code. Still open: if the database refuses a transaction, Hibernate's own log line can quote it |
| 21 | No Content-Security-Policy header, so nothing limits the damage if a script is ever injected | Reproduced | Add a policy that allows only the app's own files. **Fixed.** Checked on every screen |
| 22 | Before the first account exists, anyone who can reach the app can create it. This returns if the database is ever empty | Reproduced | Ask for a one-time code printed in the server log. **Fixed** |
| 23 | Cents are too faint: contrast 2.9:1 (light) and 4.0:1 (dark), where normal-size text needs 4.5:1 | Calculated | Raise the opacity in `money.tsx` |
| 24 | Removing a fixed expense is immediate, with no confirmation or undo. Plans do ask | Code | Add the same confirmation, or an Undo |
| 25 | Tests use H2, not PostgreSQL, and nothing runs them automatically. H2 can't be relied on for findings 1, 7, 18 and 19 | Code | Test against PostgreSQL with Testcontainers; add GitHub Actions. **Partly done:** `BankImportPostgresTest` and `PlanConcurrencyPostgresTest` run the import and simultaneous plan changes on PostgreSQL |
| 26 | Leftovers: `IDEAS.md` is empty and tracked although ignored, `frontend/README.md` is the Vite template, and the development log still says 82 tests | Code | Clean up |

## Found while fixing

- **Fixed:** some transaction descriptions contained the full card number. New imports store only the last 4 digits, and V12 does the same to the stored ones, for good. The backups that contained it were deleted on 25 December, after a restore of a newer one was tested.
- **Fixed:** in the spending report, the percentages stayed the same after changing a category or the month. The grouped column is now called "Rest", so it can't be confused with the Other category, and every category is listed with its amount.
- **Open:** two corrections at the same moment that teach the same new shop can give one of them a 500.

---

## What held up

- Pages and API calls I tried without signing in were refused, and a request without a CSRF token got a 403.
- Cookies are `Secure`, and the session and "keep me signed in" cookies are `HttpOnly`. Clickjacking protection and HSTS are on.
- I found no SQL built from user input and no raw HTML in the frontend code I read.
- No private keys or real passwords in the git history. The config and key files are readable only by you.
- The live app and database listen on localhost only. Tailscale shares the app with your tailnet, not the internet.
- `npm audit` reports 0 known vulnerabilities. Java dependencies were not scanned then. **Scanned on 25 December (OSV):** one hit in 99, CVE-2026-118028 in Tomcat 11.0.27, in a feature the app does not use; Spring Boot 4.2.1 fixes it.
- A made-up or reused bank callback is rejected.

## Plan

Each phase is a separate change, confirmed with you before any code is written. Every reproduced problem gets a test that fails first.

| Phase | Goal | Findings |
|---|---|---|
| 0 | Protect the data before touching anything | 6 |
| 1 | Reliable imports | 1, 2, 5, 10, 13, 15 |
| 2 | Correct figures | 3, 4, 7, 11 |
| 3 | Tighter sign-in | 8, 9, 21, 22 |
| 4 | Usability and phone | 12, 14, 18, 19, 20, 23, 24 |
| 5 | Operations and upkeep | 16, 17, 25, 26 |

PostgreSQL tests (part of 25) should come at the start of phase 1, because the import and concurrency fixes need them.

## Decisions for you

1. **Refunds:** should they reduce the category's spending? I recommend yes.
2. **Bizum received:** income, or ignored like a transfer? I recommend ignored by default, with the option to mark one as income.
3. **Existing data:** fixes 3 and 4 will change past months' figures. Is that acceptable? I recommend yes, after the phase 0 backup.
4. **Where it runs:** a service on the MacBook, or an always-on device? The MacBook is simpler, but the phone loses access while it sleeps.

## Not covered

- A real phone or Safari, screen readers, and the screens in a real browser. Usability findings come from the code.
- The real Enable Banking service. I can't say whether your bank actually sends the malformed data in findings 1 and 10.
- Your real data. I did not check whether it already has gaps or wrongly sorted transactions.
