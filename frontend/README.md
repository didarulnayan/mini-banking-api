# Minibank web app

The customer and admin web app for the Mini Banking API. React 19 + TypeScript, built with Vite.

```powershell
npm install
npm run dev        # http://localhost:5173, forwards /api to the API on :8080
npm test           # Vitest: unit + component tests
npm run typecheck
npm run build      # production files in dist/
```

The API must be running (see the main [README](../README.md)). For demo data run
`..\scripts\seed-demo.ps1`; it creates two customers with accounts and transactions.

## What it does

| Area | Pages |
|---|---|
| Sign-in | Sign in, open a profile (registration) |
| Customer | Overview, accounts, account details (statement, daily limit used, close account), move money (transfer, deposit, withdraw), transactions, transaction details, profile and settings |
| Admin console | Overview (live counts), users (disable / enable), accounts (freeze / unfreeze), all transactions, audit log |

Admins sign in on the same page and land in the admin console; customers can't open admin pages (and the API refuses them anyway).

### Every number is real

Nothing on screen is invented. The dashboard's money in / money out, the 30-day balance chart and the recent-activity feed are all computed in [`src/lib/activity.ts`](src/lib/activity.ts) from the account statements the API returns. Transfers between a customer's own accounts are left out of money in and out, and shown once in the feed.

What the API doesn't offer is shown as unavailable rather than faked. For example, there is no endpoint to change a password, so the profile page says so instead of showing a form that does nothing.

### Money movement

1. **Form**: client-side checks mirror the backend (13-digit account number with Luhn check digit, at most 2 decimals, not more than the balance, not over today's remaining transfer limit).
2. **Review**: a confirmation dialog with the exact details. Nothing is sent until you confirm.
3. **Send**: one `Idempotency-Key` per reviewed payment. If the connection drops, retrying re-sends the same key, so the bank processes it at most once. If the server replays an earlier result, the receipt says so.
4. **Receipt**: built only from the server's response (reference, new balance). A payment is never shown as complete before the backend confirms it.

## Design

**Direction:** a calm, trustworthy banking product. Warm off-white surfaces, a deep forest-green brand colour, a muted emerald accent, and the Inter typeface with tabular figures so amounts line up. Decoration is avoided on purpose: no gradients or glows, small corner radii, hairline borders, and quiet shadows.

| Token | Value | Used for |
|---|---|---|
| `--bg` | `#f6f5f1` | page background |
| `--primary` | `#143a2e` | primary buttons, brand mark |
| `--accent` | `#2f7d5b` | chart line, focus ring, money in |
| `--negative` | `#a3402c` | errors, destructive actions |
| `--sidebar-bg` / `--sidebar-admin-bg` | `#11291f` / `#1d2120` | customer (forest) vs admin (graphite) sidebar, so you always know which side you're on |

All tokens are in [`src/styles/tokens.css`](src/styles/tokens.css).

**Hierarchy:** the dashboard is not a grid of identical cards. The total balance sits directly on the page as the first thing to read. Next come money in and out, separated by a hairline, then the balance chart in a panel, the activity feed in a panel, and accounts as a plain list. The admin overview shows its figures in one strip divided by hairlines.

**Meaning is never colour alone:** amounts carry `+` / `−` signs, statuses have a word in the badge, and the chart has a "show as table" view and arrow-key reading.

**Responsive:** a fixed sidebar on desktop. Below 860px it becomes a compact top bar plus a bottom tab bar within thumb reach. Tables turn into two-line rows on phones, and dialogs become bottom sheets with full-width buttons.

**Accessibility:** labelled fields with errors linked via `aria-describedby`, and native `<dialog>` modals (focus trap and Escape for free). There's a skip link, focus moves to the page on navigation, every row action is a real link or button, focus rings are visible, and `prefers-reduced-motion` is respected.

## Architecture

```
src/
  api/          HTTP layer only: client.ts (fetch, JWT, errors) + one module per backend area
  auth/         AuthContext (session, sign-in/out, expiry) and RequireAuth (route guard)
  hooks/        TanStack Query hooks: the cache of server data
  lib/          Pure functions: formatting, validation, error messages, activity maths (unit tested)
  components/   Reusable UI: dialogs, fields, badges, tables, chart, toasts
  layouts/      AppShell (sidebar / tab bar) and AuthLayout
  pages/        One folder per area: auth, customer, admin
  styles/       tokens.css (design tokens), ui.css (shared building blocks), global.css
```

**Rules that keep it simple:**

- **Components never call `fetch`.** They use hooks in `hooks/queries.ts` (for reading) or `api/*` (for actions). If the API changes, only `api/` changes.
- **Server data lives in TanStack Query**, not in component state. After a payment we *invalidate* the affected queries and every screen showing them refreshes.
- **UI state** (form inputs, open dialogs) stays in the component that owns it. Filters on admin pages live in the URL, so a filtered view can be bookmarked and the back button works.
- **Styles:** shared building blocks (`.btn`, `.field`, `.table`...) are plain CSS classes in `ui.css`; page layout is in a CSS Module next to each page.

### Authentication

- `POST /auth/login` returns a JWT, then `GET /users/me` gives the name and role.
- The token is kept in `sessionStorage`. It survives a refresh but not closing the tab, and is sent as `Authorization: Bearer ...`.
- **Trade-off:** a script injected into the page (XSS) could read it. An httpOnly cookie would prevent that but needs backend changes (cookies plus CSRF protection). The token is short-lived (30 minutes), and the production nginx config sends a strict Content Security Policy that only allows the app's own scripts.
- The app signs out automatically when the token expires, or on any `401` from the API.

### Production

- `Dockerfile` builds the static files with Node, then serves them with nginx.
- [`nginx.conf`](nginx.conf) forwards `/api/` to the Spring Boot container, so the browser talks to one origin and the API needs no CORS settings. It also adds security headers (CSP, no framing, nosniff).
- `docker compose up --build` in the project root runs everything; the web app is at http://localhost:3000.
- On Vercel, [`vercel.json`](vercel.json) does nginx's job: it forwards `/api/*` to the deployed API, sends other paths to `index.html`, and sets the same security headers. See [docs/deployment.md](../docs/deployment.md).

## Known limitations (from the API, not the UI)

- Statements are per account, so the Transactions page shows one account at a time.
- There is no text search on the server. The search box and the in/out filter narrow the page that is loaded.
- The dashboard reads up to 100 statement lines per account for the last 30 days. If there are more, it says the figures are based on the latest 100.
- Profile details and passwords can't be changed (no endpoint yet).
