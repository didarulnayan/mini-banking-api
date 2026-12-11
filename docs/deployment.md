# Deploying Mini Bank

Three parts, each on the kind of host it needs:

| Part | Host | Why |
|---|---|---|
| Web app (`frontend/`) | **Vercel** | Static files plus a proxy for `/api`; Vercel's speciality |
| API (Spring Boot) | A host that runs the repo's `Dockerfile`, e.g. Render, Railway, Fly.io or Koyeb | Vercel runs static files and short functions, not a Java server that stays running |
| Database | Managed PostgreSQL, e.g. Neon, Supabase or Render Postgres | The project is built and tested on PostgreSQL 18; pick 18 if the host offers it |

```
Browser ──► Vercel (https://your-app.vercel.app)
              ├─ /           → React app (static files)
              └─ /api/*      → rewrite ──► API host (https://your-api.example.com) ──► PostgreSQL
```

The browser only ever talks to the Vercel address. Vercel forwards `/api/*` to the API server-side, so the API needs **no CORS settings**, and the strict Content Security Policy (`connect-src 'self'`) still works.

Free plans and their limits change often. Check each host's current terms before you sign up.

## 1. Create the database

1. Create a PostgreSQL database on your chosen host.
2. Note its host, port, database name, user and password. Use the **direct** connection address, not a "pooled" (PgBouncer) one: Flyway migrations and the idempotency advisory locks need a normal session.
3. You don't run any SQL yourself. The API's Flyway migrations create all tables, constraints and triggers the first time it starts.

> **Least privilege (optional, recommended):** locally the app connects as `minibank_app`, not as an owner/superuser. Most managed hosts give you one owner user; that works, but if the host lets you create extra roles, create a dedicated one for the app.

## 2. Deploy the API

Create a new web service from the GitHub repo. The host builds the root `Dockerfile` automatically. Set these environment variables in the host's dashboard. **Never commit them, and never reuse the values from your local `.env`.**

| Variable | Value |
|---|---|
| `DB_URL` | `jdbc:postgresql://<host>:<port>/<database>?sslmode=require` |
| `DB_USERNAME`, `DB_PASSWORD` | From step 1 |
| `JWT_SECRET` | A **new** random key: `openssl rand -base64 48`, or in PowerShell `[Convert]::ToBase64String((1..48 \| % { Get-Random -Max 256 }))` |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | Your admin sign-in; a **new**, strong password |
| `FORWARD_HEADERS_STRATEGY` | `framework`, so the audit log and login rate limiter see real visitor IPs instead of the proxy's |
| `SWAGGER_ENABLED` | `true` to show the API docs at `/swagger-ui.html` (useful for a portfolio), `false` to hide them |
| `PORT` | Usually set by the host itself; leave it alone unless the host asks |

Health check path: `/actuator/health` (returns `{"status":"UP"}`).

When it is running, check it:

```powershell
Invoke-RestMethod https://<your-api-host>/actuator/health
```

> **Only enable `FORWARD_HEADERS_STRATEGY=framework` behind a proxy that overwrites `X-Forwarded-For`** (all the hosts above do). Without such a proxy, anyone could send a fake header and appear to come from any IP.

## 3. Deploy the web app on Vercel

1. Edit [`frontend/vercel.json`](../frontend/vercel.json): replace `https://YOUR-API-HOST.example.com` with your API's address (keep `/api/:path*` on the end). Commit and push.
2. In Vercel: **Add New → Project**, import the GitHub repo (allow access to the private repo when asked).
3. Set **Root Directory** to `frontend`. Vercel then reads `vercel.json` (framework Vite, `npm run build`, output `dist`).
4. Deploy. No environment variables are needed: the app calls `/api/...` on its own address.

Then open the Vercel address and check:

- The sign-in page loads, and refreshing on `/accounts` doesn't give a 404.
- Registering and signing in work (this proves the `/api` rewrite reaches the API).
- In the browser's developer tools, the response headers include `Content-Security-Policy`.

## 4. Optional: demo data

The seed script creates demo customers through the API, so it works against any deployment:

```powershell
.\scripts\seed-demo.ps1 -BaseUrl https://your-app.vercel.app/api/v1
```

Its password is written in the script. That's fine for demo accounts, but remember it is public if you ever make the repo public.

## What to expect

- **Slow first request:** free API hosts often sleep after a period without traffic. Waking a Spring Boot app takes roughly 30–60 seconds, so the first sign-in of the day may be slow or time out once.
- **Rate limits reset on restart:** failed-sign-in counters are in memory, per instance. That's enough for one instance; several instances would need a shared store such as Redis.
- **Not a real bank:** keep the notice on the sign-in page. Don't let anyone store real personal or financial data in it.

## Checklist

- [ ] Database created; direct (not pooled) connection address noted
- [ ] API deployed with a **new** `JWT_SECRET` and admin password, `FORWARD_HEADERS_STRATEGY=framework`
- [ ] `/actuator/health` returns `UP`
- [ ] `frontend/vercel.json` points at the API address, committed
- [ ] Vercel project root directory is `frontend`
- [ ] Sign-in works on the Vercel address; deep links survive a refresh
