# Deploying Mini Bank

Free setup used here: **Neon** (PostgreSQL), **Render** (API, from the repo's `Dockerfile`) and **Vercel** (web app).

```
Browser ──► Vercel  https://<project>.vercel.app
              ├─ /        → React app (static files)
              └─ /api/*   → rewrite ──► Render  https://<service>.onrender.com ──► Neon PostgreSQL
```

The browser only talks to the Vercel address. Vercel forwards `/api/*` to Render, so the API needs no CORS settings and the strict Content Security Policy (`connect-src 'self'`) keeps working.

Why these three:
- **Vercel** serves static files and short functions, not a Java server that runs all the time, so the API goes elsewhere.
- **Render's free PostgreSQL is deleted** after 30 days plus a 14-day grace period. **Neon's** free database doesn't expire, so the data lives there.

The free plans as of December 2026 (check the current terms before you sign up):

| | Limits that matter |
|---|---|
| Neon free | 1 GB storage, 100 compute-hours a month; sleeps after 5 minutes idle and wakes in under a second |
| Render free | 512 MB RAM, 0.1 CPU, 750 hours a month; **sleeps after 15 minutes idle and takes about a minute to wake** |
| Vercel Hobby | Personal, non-commercial projects |

## 1. Neon: create the database

1. Sign up at neon.com and create a project. Pick region **AWS Asia Pacific (Singapore)**, next to the Render region, and PostgreSQL **18** (the project is tested on 18).
2. Open **Connect**. Turn **Connection pooling off**: the host name must *not* contain `-pooler`. Flyway migrations should use a direct connection.
3. Note four values from that connection string, which looks like `postgresql://USER:PASSWORD@HOST/DATABASE?sslmode=require`:
   - **DB_URL** = `jdbc:postgresql://HOST/DATABASE?sslmode=require`. The Java driver can't read a user and password inside the URL, so leave them out.
   - **DB_USERNAME** = `USER`
   - **DB_PASSWORD** = `PASSWORD`

You don't run any SQL: the API creates every table, constraint and trigger on its first start.

## 2. Render: deploy the API

The repo contains [`render.yaml`](../render.yaml), a Blueprint that describes the whole service:
- the Docker build, Singapore region, free plan and health check;
- Java memory settings that fit in 512 MB (tested locally under a 512 MB cap: about 255 MB used);
- a `JWT_SECRET` that **Render generates itself**, so no one ever copies it;
- redeploys only after CI passes on `main`.

1. Sign up at render.com and allow it to read the `mini-banking-api` repository (it's private).
2. Choose **New → Blueprint** and pick the repository, branch `main`.
3. Render asks for the values the file leaves blank:

   | Variable | Value |
   |---|---|
   | `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | From step 1 |
   | `ADMIN_EMAIL` | The admin's sign-in email |
   | `ADMIN_PASSWORD` | A **new**, strong password of **at least 12 characters** (not the one in your local `.env`). A shorter one stops the API at startup with `ADMIN_PASSWORD must be at least 12 characters` |

4. Apply. The first build takes several minutes. Then open `https://<service>.onrender.com/actuator/health`; it should show `{"status":"UP"}`.
5. Note the service address. If `minibank-api` was taken, Render adds a suffix.

## 3. Vercel: deploy the web app

1. In [`frontend/vercel.json`](../frontend/vercel.json), replace `https://YOUR-API-HOST.example.com` with the Render address from step 2 (keep `/api/:path*` on the end). Commit and push to `main`.
2. Sign up at vercel.com with GitHub, choose **Add New → Project**, and import `mini-banking-api` (allow access to the private repo).
3. Set **Root Directory** to `frontend`. Vercel reads `vercel.json` for the rest, and no environment variables are needed. Deploy.
4. Check the result:
   - The sign-in page loads, and refreshing on `/accounts` doesn't give a 404.
   - Registering and signing in work (this proves `/api` reaches Render).
   - The response headers include `Content-Security-Policy`.

## 4. Optional: demo data

```powershell
.\scripts\seed-demo.ps1 -BaseUrl https://<project>.vercel.app/api/v1
```

The demo password is written in the script. That's fine for demo accounts, but it becomes public if the repo ever does.

## If the deploy fails

Open the service's **Logs** in Render and look for the first `ERROR` or `Caused by` line.

| Log message | Fix |
|---|---|
| `ADMIN_PASSWORD must be at least 12 characters` | **Environment → Edit**, set a longer `ADMIN_PASSWORD`, then **Save, rebuild, and deploy**. Saving without redeploying changes nothing until the next deploy |
| `password authentication failed` / `Connection refused` | Recheck `DB_URL` (no user or password inside it, no `-pooler` in the host), `DB_USERNAME` and `DB_PASSWORD` from Neon |
| The health check times out with no error | The first start takes about a minute on the free CPU; wait for the deploy to finish before testing |

## Known trade-offs

- **Slow first visit:** after 15 idle minutes Render stops the API. The next request waits about a minute while it starts, and the first sign-in of the day may time out once.
- **Visitor IPs:** `render.yaml` sets `FORWARD_HEADERS_STRATEGY=framework`. Without it, every request would appear to come from the proxy's one address, so the audit log would be useless and the 20-failures-per-IP limit would pause sign-in for everyone at once. The cost: Spring trusts the left-most `X-Forwarded-For` value, so someone calling the Render address directly with a forged header could dodge the per-IP limit. The per-email limit still protects each account, which is acceptable for a demo. A production bank would accept traffic only from its own proxy.
- **Rate-limit counters** are in memory, so they reset when Render restarts or sleeps.
- **Not a real bank:** keep the notice on the sign-in page and never store real personal or financial data.

## Checklist

- [ ] Neon project in Singapore, PostgreSQL 18, direct (not `-pooler`) connection
- [ ] Render Blueprint applied with the Neon values and a new admin password of 12+ characters
- [ ] `https://<service>.onrender.com/actuator/health` shows `UP`
- [ ] `frontend/vercel.json` points at the Render address and is pushed to `main`
- [ ] Vercel project with Root Directory `frontend`, deployed
- [ ] Sign-in works on the Vercel address, and deep links survive a refresh
