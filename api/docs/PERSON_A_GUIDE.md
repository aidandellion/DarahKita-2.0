# Person A guide (Aida): API, hosting and integration

This guide covers what Person A still has to do. It goes with [API.md](API.md), which is the contract. If the two disagree, API.md is right.

## Done

- The API (`api/`), endpoints 1–9, unit tests and CI
- Hosting on Render (`darahkita-api`) and the scheduler (`.github/workflows/scheduler.yml`)
- The contract ([API.md](API.md)) and the team guides
- The eligibility screen as the example for the team (`EligibilityScreeningActivity.java`)
- The ERD and the Firestore data audit ([ERD.md](ERD.md)), including `booking.reminderSent`

## Your tasks

You own the API and Render, so most of what is left is **unblocking the others, reviewing their PRs in the right order, and keeping the docs true**.

1. Give Shaza what she needs on Render (EmailJS variables)
2. Agree on one check-in radius with Aiman
3. Remove the test-data seeder before team testing starts
4. Review and merge the PRs, in order
5. Fix or hand off the other bugs from the ERD audit
6. Give Lyana the material for the report
7. Together: donor testing and screenshots with Aiman
8. Before submission: final checks

## Task 1: Render access for Shaza (her tasks 6–7)

Only you can change environment variables on `darahkita-api`. Pick one:

- **Invite her:** Render → workspace **Settings → Members → Invite**. If your plan doesn't allow members, use the other option.
- **Paste the values yourself:** she sends you the four values in a private message, and you set them in **darahkita-api → Environment**:
  - `EMAILJS_REMINDER_SERVICE_ID`
  - `EMAILJS_REMINDER_TEMPLATE_ID`
  - `EMAILJS_PUBLIC_KEY`
  - `EMAILJS_PRIVATE_KEY`

  Then click **Save, rebuild, and deploy** and wait for **Live**.

If she uses her own EmailJS account, her template must use `{{email}}` as the To address and `{{name}}`, `{{centre}}`, `{{date}}`, `{{time}}` in the body (`api/src/email.js:29`). If she reads Render's **Logs** for task 7 and has no access, send her the error text.

## Task 2: One check-in radius

The server allows **100 m** (`CHECKIN_RADIUS_M`, `api/src/config.js:8`), but the app still checks **200 m** on the phone (`BookingHubActivity.java:45`). Decide with Aiman before he moves check-in to the API:

- **Keep 100 m:** nothing to change on the server. Aiman removes the phone-side check.
- **Use 200 m:** in Render, add `CHECKIN_RADIUS_M = 200` under **Environment** (no code change), then update the line "default 100 m" in API.md endpoint 5.

## Task 3: Remove the seeder before testing

`LoginActivity.java:112-113` runs `DummyDataSeeder` every time a **staff** account logs in. Each login adds 5 fake bookings to centre `C001`'s queue for today. This will mess up staff testing and screenshots.

- Delete those two lines in a small PR (`fix/remove-login-seeder`).
- Delete the fake bookings already in Firestore: in the console, `booking` documents with `userID` starting with `dummy_`.
- Keep `DummyDataSeeder.java` only if someone still wants to call it by hand. Otherwise delete it too.

## Task 4: Review and merge PRs, in this order

The order matters. **The Firestore rules must go in last**, because they block the app from writing `booking`. Check-in still writes `booking` directly (`BookingHubActivity.java:303`), so merging the rules earlier breaks check-in.

| Order | PR / branch | Owner | State today |
|---|---|---|---|
| 1 | #9 `feature/api-booking` (booking via `POST /v1/bookings`) | Aiman | Open |
| 2 | Check-in via `POST /v1/bookings/{id}/check-in` | Aiman | Not started |
| 3 | Remove the reminder alarm (after Shaza confirms the email works) | Aiman | Not started |
| 4 | Staff cleanup: remove the last direct writes (see task 5) | Shaza | Not started |
| 5 | `feature/firestore-rules` | Shaza | Branch only, no PR, 8 commits behind `main` |

For each PR, check:
- It is up to date with `main`, and CI is green
- No direct Firestore write is left for what it moved (search for `collection("booking")` and `.update(`)
- Error codes from API.md are shown to the user, and there is a loading state for cold starts
- Test it once in the app before merging

For `feature/firestore-rules`: ask Shaza to update it from `main` and open the PR after step 4. After merging, she publishes the rules in the Firebase console, and everyone re-tests every screen.

Before approving it, ask for these two fixes in `users` (the branch has `match /users/{document=**}` with `allow read: if true` and `allow write: if signedIn()`):
- **Read is open to everyone, even logged out,** which exposes every donor's IC number, phone and address. The comment says it is needed for the "forgot password" email check in `LoginActivity.java:174`. That check can be dropped, since Firebase's own `sendPasswordResetEmail` works without it. Then use `allow read: if signedIn()`, or better: own document, or staff.
- **Any logged-in user can write any user's document,** so a donor could set their own `role` to `staff` and use the staff endpoints. Use `allow write: if request.auth.uid == userId` on `match /users/{userId}`, and block changes to `role` and `centreID` from the app.

## Task 5: Other bugs from the ERD audit

These are listed in [ERD.md](ERD.md) under "Known issues". Bug 2 (completed donations in the wrong collection) was fixed by PR #8.

| Bug | File | Fix | Suggested owner |
|---|---|---|---|
| Staff search shows "N/A" for booking dates | `SearchActivity.java:200` | Read `bookingDate`, not `date` | Shaza (staff screen) |
| One-time stock cleanup runs on every open, and it is the last direct `bloodStock` write | `StockActivity.java:73` | Delete the call and the `cleanupBadBloodStockDocs()` method | Shaza (part of her task 3) |
| Profile reads old `name`, `ic`, `phone` fields first | `ProfileActivity.java:96-103`, `DonorDashboardActivity.java:103` | Read `fullName`, `icNumber`, `phoneNumber` only | Aiman (donor screens) |

Tell them in the group chat. If they're busy, these are one-line fixes you can do yourself.

## Task 6: Material for Lyana's report

Send Lyana:
- **ERD:** [ERD.md](ERD.md). Open it on GitHub, or paste the diagram into mermaid.live and export a PNG.
- **Architecture:** Android app → Firebase Auth (login, ID token) → API on Render (Node/Express) → Firestore (Admin SDK). The scheduler is GitHub Actions calling the job endpoints daily at 09:17 MYT. Email goes through EmailJS, and push alerts through Firebase Cloud Messaging.
- **Why the cloud pieces:** Render's free plan for the API, Firebase for auth and the database, and GitHub Actions instead of a server cron.
- **Limitations:** cold start of 30–60 s on Render's free plan, EmailJS's free limit of about 200 emails a month, and that the API still trusts the `centreID` typed by hand into staff profiles.

## Task 7: Donor testing with Aiman

After tasks 3 and 4 (steps 1–2), test with the donor account and take screenshots:

- Eligibility: pass, fail on a question, and within 56 days of a Completed donation
- Booking: success, slot full (`SLOT_FULL`), and a second active booking (409)
- Check-in: too far (`NOT_AT_CENTRE`, shows the distance) and success
- History and next eligible date after staff mark a booking Completed
- First call after the API has slept (loading indicator shows, no crash)

## Task 8: Before submission

- Update API.md: "Verified live" (add the reminder email once Shaza confirms it) and "Who uses what"
- Run the scheduler workflow once by hand and check that both jobs succeed
- Check that no secrets are in the repo: `google-services.json`, `local.properties`, `.env`, service account keys
- Before the demo, open `https://darahkita-api.onrender.com/health` about a minute early to wake the API

## Checklist

- [x] ERD done, including `booking.reminderSent`
- [ ] Shaza has the EmailJS variables on Render (by invite or by you)
- [ ] The check-in radius is agreed, and Render or API.md is updated to match
- [ ] The login seeder is removed and the fake `dummy_` bookings are deleted
- [ ] PRs merged in order, with `feature/firestore-rules` last and its two `users` holes fixed
- [ ] Audit bugs assigned or fixed
- [ ] Lyana has the ERD, the architecture and the limitations
- [ ] Donor testing results and screenshots are filled in
- [ ] API.md "Verified live" and "Who uses what" are up to date
