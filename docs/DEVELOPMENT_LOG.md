# myXpends development log

Covers the work from 10 to 13 December 2026: the features that were added, the errors found along the way, and how each was corrected.

The starting point was the first commit (`17d9a68`). It already had transaction import through Enable Banking, rule-based categorisation, server-rendered Thymeleaf pages, PostgreSQL with Flyway, and a demo transaction source.

## Commits

| Commit | Date | What |
|---|---|---|
| `17d9a68` | 10 Dec | Initial commit: myXpends personal spending tracker |
| `990c1a7` | 10 Dec | Sign-in: first-run account setup, login, password change |
| `65f40a6` | 10 Dec | JSON API for the React frontend |
| `dd9d287` | 10 Dec | React frontend (Vite, shadcn/ui, Tailwind CSS, Chart.js) |
| `23321c7` | 10 Dec | React app served from Spring Boot; Thymeleaf pages retired |
| `2b995e5` | 10 Dec | PostgreSQL published on localhost only |
| `58504ca` | 10 Dec | Restyle after the UI_IDEAS mockups; floating phone tab bar |
| `e9370c5` | 11 Dec | "My plans": savings goals |
| `2a02889` | 11 Dec | Minimal palette, compact spending report, chart colour fixes |
| `39d2d3b` | 11 Dec | Free-to-spend after plans; set-apart money limited to the balance |
| `1c4a830` | 13 Dec | Sync failures reported; expired bank access detected; double balance fixed |

The repository lives at `github.com/diegoMorales31/myXpends` (private).

---

## Features

### Bank connection (Enable Banking)
- **Production application registered** in the Enable Banking Control Panel, in restricted mode: only accounts linked by the owner can be read. Its key lives outside the project, in `~/.myxpends/<app-id>.pem` (readable only by the owner).
- `config/application.yml` (git-ignored) points to the production app. The sandbox app is kept as commented lines for testing with the Mock ASPSP.
- **Account balance:** fetched from `GET /accounts/{uid}/balances` on each sync, the daily 07:00 sync and right after connecting a bank. It's stored per account, so loading a page never calls the bank; banks allow only about 4 unattended calls per account per day.
  - **Balance type:** available balance is preferred (CLAV, ITAV), then booked (CLBD, ITBD).
  - **Totals:** per currency, never converted.

### Security and sign-in
- **Server reachable only from this computer:** `server.address: 127.0.0.1`.
- **Sign-in with Spring Security:**
  - **Account setup:** the first visit leads to "Create your account", and `/setup` closes once the account exists.
  - **Passwords:** BCrypt hashes, at least 12 characters, at most 72 bytes.
  - **"Keep me signed in":** lasts 30 days, stored in `persistent_logins`, and dropped when the password changes.
  - **CSRF:** protection stays on, with the token also sent in an `XSRF-TOKEN` cookie for the React app.
  - **Sessions:** the session ID changes on sign-in.
  - **API when signed out:** `/api` answers 401 instead of redirecting.
- **Password change** on the Account page. The README explains how to reset a forgotten password.
- **PostgreSQL** is published on `127.0.0.1:5432` only (see Errors, "Database open to the network").

### JSON API (`/api`)
- **Transactions:** `GET /transactions?month=`, `PUT /transactions/{id}/category`.
- **Summary:** `GET /summary?month=` returns spent, income, net, spending per category and a 6-month trend.
- **Sync:** `POST /sync` returns the number of new transactions and one problem line per bank that failed.
- **Balance:** `GET /balance`.
- **Bank:** `GET /bank/connections`, `GET /bank/banks`, `POST /bank/connect`.
- **Account:** `GET /me`, `POST /account/password`.
- **Plans:** `GET/POST /plans`, `PUT/DELETE /plans/{id}`, `POST /plans/{id}/money`, `GET /plans/funds`.
- **Errors:** returned as JSON problem details (400, 404, 502 for bank errors, 503 when Enable Banking isn't set up). Page errors render an HTML error page instead.

### React frontend
- **Stack:** Vite, React 19, TypeScript, Tailwind CSS v4, shadcn/ui (Base UI), Chart.js through `react-chartjs-2`, React Router and TanStack Query.
- **Build:** Maven builds the frontend into the jar (`frontend-maven-plugin`, with Node downloaded into `target/node`) and runs its Vitest tests. Spring serves `index.html` for `/`, `/transactions`, `/plans`, `/bank` and `/account`, so the pages and the API share one address.
- **Dev server:** `npm run dev` on port 5173 forwards the API and sign-in pages to 8443.
- **Overview:**
  - greeting, month switcher, and a balance card with dimmed cents
  - money in and out, and net for the month
  - quick actions: Sync, Transactions, Bank
  - **Spending report:** one column per category in its own softened colour, with names under the columns and a legend
  - **Last 6 months:** income in green, spending in red
  - **Transaction history:** with payee avatars
- **Transactions:** search, category filter, total for the filter, and changing a category inline. A change becomes a rule that is applied to similar transactions.
- **Bank:** connected banks with badges (active, expiring soon, access expired), a picker to connect a bank, and the result of the bank login.
- **Account:** password change and sign out.
- **Layout:**
  - desktop: sidebar
  - phones: a **floating pill tab bar** whose capsule slides to the active tab; the slide is switched off with "reduce motion"
  - both: light and dark theme
- **Sign-in, setup and error pages** are styled to match.

### My plans (savings goals)
- **Each plan** has a name, a target, the money already set apart and an optional due date. Data lives in the `saving_plan` table (Flyway `V6`).
- **Plan card:**
  - a progress bar with the percentage at the fill point
  - target, saved, and due date ("in 187 days")
  - a status line: "1.800,00 € left · about 257,15 €/month to make it by 15 Jun 2027", "Overdue by 12 days" or "Goal reached"
- **Add money / take out:** quick amounts and a preview of the new total. Saved money can't go below 0. Taking money out shows a **red** notification with a minus icon.
- **Edit and delete,** with an in-app confirmation before deleting.
- **Order:** plans with a due date come first, soonest first; then plans without one; reached goals go last.
- **Free to spend:** the Overview shows the money set apart in plans and what is left of the balance. It turns red, with a hint, when plans exceed the balance.
- **Limit:** the total set apart can't exceed the bank balance (EUR). The server enforces it when money is added and when a plan is created or edited, with a message stating the limit. The forms show the remaining room. Taking money out is always allowed, and there is no limit while no bank is connected.

### Visual design
1. **First pass, after the UI_IDEAS mockups:** an iridescent gradient hero, pastel colours and pill shapes.
2. **Then a minimal palette** (unslop colour pass):
   - graphite neutrals, hairline borders
   - one lime accent for plan progress, the logo and focus
   - green and red only where they mean something
   - category colours only where they identify a category
3. **Afterwards, on request:**
   - each category got its own softened colour in the Spending report
   - the 6-month chart uses green for income and red for spending
   - the Spending report was made more compact; on desktop it shares a row with the 6-month chart
- **Contrast measured:**
  - text on lime: 11.9:1 (light) and 13.7:1 (dark)
  - secondary text: 4.7:1 and 6.8:1
  - focus ring: 3.4:1 (light)

---

## Errors and corrections

How each problem was found is noted because it shows which checks are worth keeping.

### Bugs in the app

| # | Problem | Cause | Correction | Found by |
|---|---|---|---|---|
| 1 | The app was reachable from other devices on the network, with no login | No `server.address`; Tomcat listened on every interface | `server.address: 127.0.0.1` | Tech-debt audit |
| 2 | **Database open to the network** with the password committed in `compose.yaml` | Docker published `5432` on `0.0.0.0` | Published on `127.0.0.1:5432` only | Security review |
| 3 | Bank login sent you back to port 8443 while using the dev preview | Enable Banking only redirects to the registered URL | Explained; fixed by serving everything from 8443 | User report |
| 4 | Bank error messages containing `{…}` would crash the return from the bank login (500) | Spring read the braces in the redirect URL as template variables | Every query value strictly encoded | Unit test |
| 5 | The "net" figure was missing from the API | Computed method on a record, not serialised | `@JsonProperty("net")` | API test |
| 6 | Signed-out page requests without an HTML `Accept` header got 401 instead of the sign-in page | Default entry point chosen by media type | Explicit sign-in entry point for everything outside `/api` | Security test |
| 7 | The setup redirect didn't recognise `/setup` in tests | Servlet path is empty under MockMvc | Uses the request URI | Security test |
| 8 | With an existing "Other" category, the chart folded a real category into it | Slicing logic | "Other" always takes the remainder and sits last | Unit test |
| 9 | On phones the Overview was laid out 512 px wide, the "By category" card was cut off, and the floating tab bar ended up below the screen | Grid without a column width grew to fit long text | `grid-cols-1` and `min-w-0` | Phone screenshots (see test error 2) |
| 10 | The take-out limit message said "5000 €" instead of "5000.00 €" | Amounts entered without decimals kept that form | Always two decimals | API test |
| 11 | Spending report legend cut off names ("Ho…" on desktop, "Subscriptio…" on phones) | Too many columns for the width | One-column legend, then two columns with smaller text on phones | Screenshots and a measurement |
| 12 | Spending report backgrounds turned white in dark mode and dark in light mode after switching theme, until the tab changed | Chart colours were read before the theme library swapped the page's theme, so always one theme behind | Charts watch the page's theme class and re-read colours after it changes | User report, reproduced by reading canvas pixels |
| 13 | Light-theme focus ring at 2.3:1 contrast (minimum 3:1) | First lime chosen | Darkened to `#7f9530` (3.4:1) | Contrast calculation |
| 14 | After the minimal palette, legend squares used category colours while the columns were grey and lime | Two colour codes for one chart | Legend matches the columns | Screenshot review |
| 15 | Negative "Free to spend" used a hyphen while other amounts used a real minus sign | Different formatting paths | Real minus sign everywhere | Browser test output |
| 16 | **Sync said "You are up to date" while the bank refused every request** | Errors were logged and swallowed | Sync returns problem lines; red message with **Reconnect** | User report, confirmed in the Enable Banking request log (`401 EXPIRED_SESSION`) |
| 17 | The app kept showing "Active · 177 days left" for a session the bank had ended | It trusted the end date it had stored | Session-ended error codes mark the connection `EXPIRED`; Bank page and Overview say so | Same investigation |
| 18 | After an expired connection, the next Sync said "up to date" again | Expired connections were skipped silently | Every sync reports expired connections, without calling the bank | Review of the fix |
| 19 | Reconnecting a bank would have **counted the balance twice** | Accounts of replaced connections kept their stored balance and were added up | Balance counts only accounts of current (active or expired) connections | Code review while fixing 17 |
| 20 | Small tiles looked like ovals | Large radius token applied to small tiles | About 22 px corners | Comparison with mockups |

### Problems outside the code

| Problem | Cause | Resolution |
|---|---|---|
| "Cannot resolve symbol 'BalanceSummaryDto'" in IntelliJ | Files created from the terminal; IDE index stale | Reload from disk, reload Maven project, or invalidate caches |
| `404` on My plans after the feature was built | An older app instance from IntelliJ kept running. The new start created the plans table, then failed because the port was in use | Stop every run in IntelliJ, then start once |
| Production app "Inactive" after linking accounts | Activation took a few minutes after the linking succeeded | Became Active on its own |
| Santander session expired days after connecting, although access was requested until June 2027 | Unknown. Possibly the account linking in the Control Panel replaced the app's consent | Reconnect from the Bank page; the app now detects and reports it |
| `shadcn add --overwrite` reverted the custom pill-shaped buttons | The CLI rewrote `button.tsx` | Restored from git |

### Errors in my own testing (caught and corrected)

1. **First phone screenshots weren't phone width.** Headless Chrome's window has a minimum width. Switched to real device emulation through the DevTools protocol, and every check now asserts the 390 px width.
2. **A layout check passed while the page was too wide.** It compared the page with its own width instead of the phone's. Corrected to compare with 390 px and to check that the tab bar is on screen.
3. **Desktop charts looked broken in screenshots.** The full-page capture resized the page mid-animation. Re-captured with a tall window: the charts were fine.
4. **A text check failed on money amounts.** Spanish formatting puts a non-breaking space before "€". Normalised in the test.
5. **A "light" screenshot was actually dark.** Headless Chrome's system theme is dark. Light is now forced explicitly.
6. **Test balance not inserted.** Shell quoting broke the SQL. Moved to a SQL file.
7. **Wrong bank name expected** in the expired-session test. Corrected.

---

## How things are tested

- **Backend:** 82 JUnit tests: unit tests, MockMvc tests of the API and security, and an in-memory H2 database.
- **Frontend:** 23 Vitest tests: money and date formatting, month handling, chart data, pastel colours, plan maths and amount parsing.
- **`./mvnw test`** runs both. `-DskipFrontend` runs only the backend.
- **Browser checks** run on the packaged app with a throwaway database and headless Chrome emulating an iPhone (390×844). For expired sessions, a fake Enable Banking server is used.
  - **Phone layout and tab bar:** 50 checks, both themes.
  - **My plans walkthrough:** 22 checks.
  - **Plan limit and free to spend:** 21 checks.
  - **Theme switching:** 8 checks.
  - **Expired bank session:** 11 checks.
  These scripts are not in the repository yet; see Open items.

---

## Open items

- **Reconnect Santander** (Bank → Banco Santander → Connect). This is needed after the session expiry on 13 Dec.
- Find out why Santander ended access early, if it happens again. The app now reports it, and the Enable Banking request log shows the reason.
- **Add the browser checks to the repository** (for example Playwright with `npm run test:e2e`), so they guard the layout and flows on every change.
- **Not tested:** a physical phone and Safari on iOS.
- **Design suggestions left as they are** (from the unslop audit): greetings with exclamation marks ("Good evening, diego!", "Welcome back!"), and pill shapes on almost every element.
- **Not handled:** several currencies in plans and totals; account lockout after failed sign-ins (less important since the app only accepts local connections); a savings-goal history (only the total per plan is kept).
