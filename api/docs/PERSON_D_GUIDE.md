# Person D guide (Lyana): report

This guide covers what Person D does now that the project is moving to the API. It goes with [API.md](API.md), which is the contract. If the two disagree, API.md is right. If you're new to APIs, read [BEFORE_VS_AFTER_API.md](BEFORE_VS_AFTER_API.md) first.

## Your tasks

You don't write app or server code. You set up the Postman collection, verify one scheduled job, and write the report.

1. Build the Postman collection from API.md: one request per endpoint, with the base URL and token as variables
2. Verify `POST /v1/jobs/expire-announcements`
3. Report sections: cloud services justification, architecture diagram, service design (the API docs), API screenshots, and the limitations (cold start, GitHub cron delays, EmailJS quota)
4. Together: staff testing and screenshots with Shaza

**Start early.** The Postman collection, the cloud justification, the architecture diagram and the limitations don't depend on Aiman or Shaza finishing. Only the final screenshots need the finished app.

## Before you start

1. Install **Postman** (desktop app).
2. Read [API.md](API.md) end to end.
3. Get the **donor** and **staff** test accounts and the Firebase Web API key from the group chat.
4. Remember the cold start: the first call after ~15 minutes idle can take 30–60 s. Set Postman's request timeout to at least 60 s (Settings > General), or call `GET /health` first.

Never put the Firebase Web API key, passwords or the job secret into a file you commit.

---

## Task 1: Postman collection

Create a collection **DarahKita API v1** with folders `Auth`, `Donor`, `Staff`, `Jobs`.

**Variables.** Keep these in a Postman **environment** (Environments > New, name it `DarahKita live`), not in the collection, so secrets don't end up in the exported file:

| Variable | Value |
|---|---|
| `baseUrl` | `https://darahkita-api.onrender.com/v1` |
| `firebaseKey` | Firebase Web API key (from the group chat) |
| `donorEmail`, `donorPassword` | donor test account |
| `staffEmail`, `staffPassword` | staff test account |
| `donorToken`, `staffToken` | filled in automatically, see below |

**Get the token automatically** (folder `Auth`): `POST https://identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key={{firebaseKey}}` with body
```json
{ "email": "{{donorEmail}}", "password": "{{donorPassword}}", "returnSecureToken": true }
```
In the **Scripts > Post-response** tab:
```js
pm.environment.set("donorToken", pm.response.json().idToken);
```
Make a second copy for staff that saves `staffToken`. Tokens expire after about an hour, so just re-run these.

On the `Donor` folder, set **Authorization > Bearer Token** to `{{donorToken}}`, and on `Staff` to `{{staffToken}}`. Every request inside inherits it.

**One request per endpoint** (bodies are in API.md):

| # | Folder | Request |
|---|---|---|
| 1 | (root) | `GET https://darahkita-api.onrender.com/health` (no `/v1`) |
| 2 | Donor | `GET {{baseUrl}}/me/eligibility` |
| 3 | Donor | `POST {{baseUrl}}/eligibility/check` |
| 4 | Donor | `POST {{baseUrl}}/bookings` |
| 5 | Donor | `POST {{baseUrl}}/bookings/{{bookingId}}/check-in` |
| 6 | Staff | `PATCH {{baseUrl}}/staff/bookings/{{bookingId}}/status` |
| 7 | Staff | `PUT {{baseUrl}}/staff/stock` |
| 8 | Jobs | `POST {{baseUrl}}/jobs/send-reminders` (header `x-job-secret`) |
| 9 | Jobs | `POST {{baseUrl}}/jobs/expire-announcements` (header `x-job-secret`) |

Tip: in request 4's Post-response script, save the new booking id so requests 5 and 6 can use it: `pm.environment.set("bookingId", pm.response.json().bookingId)`.

The job requests need the job secret, which only the Render owner has. If you don't have it, still include requests 8–9 in the collection for the API docs, and verify the job with the GitHub button instead (task 2).

Export the collection (Export > Collection v2.1) for the report or the repo. Before sharing it, open the file and check it has **no tokens, keys, passwords or secrets** inside. Don't export the environment.

## Task 2: Verify the announcement expiry job (endpoint 9)

1. In the Firebase console, add a test document to `event` with `eventDate` set to **yesterday** in `dd/MM/yyyy`, e.g. `19/12/2026`.
2. Go to GitHub **Actions > Scheduled jobs > Run workflow**.
3. Open the run. The "Expire past announcements" step should show `"deleted": 1` (or more).
4. Check that the test event is gone from Firestore.
5. Screenshot the run and the console for the report.

API.md explains the rule: an event is deleted from 00:00 Malaysia time the day after its date, and dates that can't be read are never deleted.

## Task 3: Report sections

**Cloud services justification.** Why each service was chosen:
- **Render** (free plan): hosts the Node.js API; free, deploys from GitHub
- **Firebase** (Firestore, Auth, FCM): already used by the app; the database, logins and push notifications
- **GitHub Actions**: free scheduler for the daily jobs, and runs the unit tests on every push
- **EmailJS**: sends the reminder email without running a mail server

[BEFORE_VS_AFTER_API.md](BEFORE_VS_AFTER_API.md) explains why the API exists at all (security, one place for the rules, jobs that phones can't do reliably).

**Architecture diagram.** Show:
- Android app → DarahKita API (Render) → Firestore
- Android app → Firebase Auth (login, token)
- GitHub Actions (09:17, 15:17, 21:17 MYT daily) → API → EmailJS → donor inbox
- API → FCM → app (stock alert)

You can draw it in draw.io, or write it in [Mermaid](https://mermaid.live), which also renders on GitHub.

**Service design (the API docs).** Base it on API.md: the endpoint table, the authentication (Bearer token, roles), the error format, and one request/response example per endpoint. The Postman collection makes good evidence here.

**API screenshots.** Postman responses for each endpoint, the GitHub Actions runs (Scheduled jobs and API unit tests), and the Render dashboard.

**Limitations:**
- **Cold start:** the free Render plan sleeps after ~15 minutes idle, so the first call can take 30–60 s
- **GitHub cron delays:** scheduled runs can start late when GitHub is busy, so run times aren't exact; three runs a day cover a late or skipped one
- **EmailJS quota:** the free plan limits how many emails can be sent per month

## Task 4: Testing and screenshots (with Shaza)

You and Shaza cover the **staff side**. Test each staff flow in the app (queue status buttons, stock toggle), fill in the shared testing table and take updated screenshots for the report.

## Definition of done

- [ ] The Postman collection has one request per endpoint, uses `baseUrl` and token variables, and has no secrets inside
- [ ] The announcement expiry job is verified, with screenshots
- [ ] The report has the cloud justification, architecture diagram, service design, API screenshots and limitations
- [ ] Staff testing results and screenshots are filled in
