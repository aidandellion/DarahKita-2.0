# Person A guide (Aida): API, hosting and integration

This guide covers what Person A still has to do. It goes with [API.md](API.md), which is the contract. If the two disagree, API.md is right.

## Done

- The API (`api/`), endpoints 1–9, unit tests and CI
- Hosting on Render (`darahkita-api`) and the scheduler (`.github/workflows/scheduler.yml`)
- The contract ([API.md](API.md)) and the team guides
- The eligibility screen as the example for the team (`EligibilityScreeningActivity.java`)
- The ERD and the Firestore data audit (`ERD.md`, kept on Aida's PC and not pushed), including `booking.reminderSent`
- Login seeder removed (PR #10), audit field names fixed (PR #11), scheduler cold-start fix (PR #15)
- Staff screens restyled, and the live queue, queue name filter and stock toggle labels fixed (PR #17)
- Login error messages, show/hide password icon, light theme on login, register and donor profile pages, Edit Profile restyle, logout confirmation (PR #18)
- Donor testing with Aiman, reminder email confirmed, Firestore rules published by Shaza

## Your tasks

You own the API and Render, so most of what is left is **unblocking the others, reviewing their PRs in the right order, and keeping the docs true**.

1. ~~Give Shaza what she needs on Render~~ (done)
2. ~~Agree on one check-in radius with Aiman~~ (done)
3. Delete the fake `dummy_` bookings in Firestore (the seeder code is gone)
4. ~~Review and merge the PRs~~ (done, rules follow-up merged in PR #16)
5. ~~Audit bugs~~ (done, stock cleanup removed in PR #16)
6. ~~Give Lyana the material for the report~~ (done)
7. Together: donor testing with Aiman (testing done; authentication and profile management screenshots still to update)
8. Before submission: final checks

## Task 1: Render access for Shaza (her tasks 6–7)

Done. Shaza has Render access.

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

Decided: keep 100 m. No change on the server or in API.md. Aiman removed the phone-side 200 m check in PR #12. The rest of this section is the original note.

The server allows **100 m** (`CHECKIN_RADIUS_M`, `api/src/config.js:8`), but the app still checks **200 m** on the phone (`BookingHubActivity.java:45`). Decide with Aiman before he moves check-in to the API:

- **Keep 100 m:** nothing to change on the server. Aiman removes the phone-side check.
- **Use 200 m:** in Render, add `CHECKIN_RADIUS_M = 200` under **Environment** (no code change), then update the line "default 100 m" in API.md endpoint 5.

## Task 3: Remove the seeder before testing

Code: done in PR #10. `DummyDataSeeder.java` and its calls in `LoginActivity` are deleted.

Data: **still to do.** In the Firebase console, open Firestore → `booking` and delete the documents whose `userID` starts with `dummy_`. Check `donation` too, because a fake booking that staff closed was moved there.

## Task 4: Review and merge PRs, in this order

The order matters. **The Firestore rules must go in last**, because they block the app from writing `booking`. Check-in still writes `booking` directly (`BookingHubActivity.java:303`), so merging the rules earlier breaks check-in.

| Order | PR / branch | Owner | State today |
|---|---|---|---|
| 1 | #9 `feature/api-booking` (booking via `POST /v1/bookings`) | Aiman | Merged |
| 2 | #12 `feature/api-checkin` (check-in via `POST /v1/bookings/{id}/check-in`) | Aiman | Merged |
| 3 | #14 `feature/remove-reminder-alarm` | Aiman | Merged |
| 4 | Staff cleanup: remove the last direct writes (see task 5) | Shaza | Merged in #16 |
| 5 | #13 `feature/firestore-rules` | Shaza | Merged, then the two `users` fixes below were merged in #16 |

For each PR, check:
- It is up to date with `main`, and CI is green
- No direct Firestore write is left for what it moved (search for `collection("booking")` and `.update(`)
- Error codes from API.md are shown to the user, and there is a loading state for cold starts
- Test it once in the app before merging

For `feature/firestore-rules`: ask Shaza to update it from `main` and open the PR after step 4. After merging, she publishes the rules in the Firebase console, and everyone re-tests every screen.

**Fixed in PR #16.** Shaza has published the new rules in the Firebase console. The original problems in `users` were (`firestore.rules` had `match /users/{document=**}` with `allow read: if true` and `allow write: if signedIn()`):
- **Read is open to everyone, even logged out,** which exposes every donor's IC number, phone and address. The comment says it is needed for the "forgot password" email check in `LoginActivity.java:174`. That check can be dropped, since Firebase's own `sendPasswordResetEmail` works without it. Then use `allow read: if signedIn()`, or better: own document, or staff.
- **Any logged-in user can write any user's document,** so a donor could set their own `role` to `staff` and use the staff endpoints. Use `allow write: if request.auth.uid == userId` on `match /users/{userId}`, and block changes to `role` and `centreID` from the app.

## Task 5: Other bugs from the ERD audit

These are listed in `ERD.md` under "Known issues". Bug 2 (completed donations in the wrong collection) was fixed by PR #8.

| Bug | File | Fix | Suggested owner |
|---|---|---|---|
| ~~Staff search shows "N/A" for booking dates~~ (fixed, PR #11) | `SearchActivity.java:200` | Read `bookingDate`, not `date` | Shaza (staff screen) |
| One-time stock cleanup runs on every open, and it is the last direct `bloodStock` write | `StockActivity.java:73` | Delete the call and the `cleanupBadBloodStockDocs()` method | Shaza (part of her task 3) |
| ~~Profile reads old `name`, `ic`, `phone` fields first~~ (fixed, PR #11) | `ProfileActivity.java:96-103`, `DonorDashboardActivity.java:103` | Read `fullName`, `icNumber`, `phoneNumber` only | Aiman (donor screens) |

Tell them in the group chat. If they're busy, these are one-line fixes you can do yourself.

## Task 6: Material for Lyana's report

Done. Material sent to Lyana.

Send Lyana:
- **ERD:** `ERD.md`, sent directly because it isn't in the repo. Paste the diagram into mermaid.live and export a PNG.
- **Architecture:** Android app → Firebase Auth (login, ID token) → API on Render (Node/Express) → Firestore (Admin SDK). The scheduler is GitHub Actions calling the job endpoints daily at 09:17 MYT. Email goes through EmailJS, and push alerts through Firebase Cloud Messaging.
- **Why the cloud pieces:** Render's free plan for the API, Firebase for auth and the database, and GitHub Actions instead of a server cron.
- **Limitations:** cold start of 30–60 s on Render's free plan, EmailJS's free limit of about 200 emails a month, and that the API still trusts the `centreID` typed by hand into staff profiles.

## Task 7: Donor testing with Aiman

**Testing done (26 Dec 2026).** Still to do: update the authentication and profile management screenshots, because those pages were restyled in PR #18. This is the same work as Aiman's Task 8, so one session finishes both. His tasks 1–7 are done.

Screenshots to update (use a test account, so no real IC number, phone or address ends up in the report):
- [ ] Login, including the "Incorrect email or password." message
- [ ] Register, with the password eye icon
- [ ] Forgot Password popup
- [ ] My Profile and Edit Profile
- [ ] Logout popup and the "Successfully logged out" message

The test steps, for reference. Use two donor accounts:
- **Account A:** new, no donations, with an email you own (a Gmail alias like `yourname+donor1@gmail.com` works)
- **Account B:** your current account, still in the 56-day cooldown

Do the steps in this order, because each one sets up the next. Take a screenshot at each step.

| # | Account | Test | Expected result |
|---|---|---|---|
| 1 | A | First eligibility check after the API has been idle for 15+ minutes | Loading shows for up to a minute, no crash |
| 2 | A | Answer one question wrongly | Not eligible, with the reason |
| 3 | B | Check eligibility | Too soon, with the next eligible date |
| 4 | A | Answer everything correctly, then book for **today** | Booking succeeds and the confirmation email arrives |
| 5 | A | Try to book again | Told there is already an active booking |
| 6 | A | Check in away from the centre | Refused (`NOT_AT_CENTRE`), showing the distance |
| 7 | A | Check in within 100 m of the centre | Check-in succeeds |
| 8 | Staff | Mark A **Eligible**, then **Complete** | A leaves the queue (also gives staff screenshots) |
| 9 | A | Open Donation History | Shows the donation, and the next date is 56 days after the booking |

Harder ones:
- **Step 7:** if you can't go to the centre, use a test centre in Firestore with your own coordinates. The staff account must belong to that centre for step 8.
- **Slot full (`SLOT_FULL`):** needs 5 active bookings in the same slot, each from a different account. If that isn't practical, check whether the API unit tests cover it and cite those in the report.

## Task 8: Before submission

- ~~Update API.md: "Verified live" and "Who uses what"~~ (done, reminder email confirmed)
- ~~Run the scheduler workflow once by hand and check that both jobs succeed~~ (done 23 Dec 2026, and the daily runs since then succeeded)
- ~~Check that no secrets are in the repo: `google-services.json`, `local.properties`, `.env`, service account keys~~ (checked 26 Dec 2026, none found; check again if new config files are added)
- Before the demo, open `https://darahkita-api.onrender.com/health` a few minutes early to wake the API (Render free plan)

## Checklist

- [x] ERD done, including `booking.reminderSent`
- [x] Shaza has the EmailJS variables on Render (by invite or by you)
- [x] The check-in radius is agreed, and Render or API.md is updated to match
- [x] The login seeder is removed
- [ ] The fake `dummy_` bookings are deleted from Firestore
- [x] API and rules PRs merged
- [x] The two `users` holes in `firestore.rules` are fixed (PR #16)
- [x] The latest rules are published in the Firebase console (confirmed with Shaza)
- [x] Audit field-name bugs fixed (PR #11)
- [x] `StockActivity` cleanup removed (PR #16)
- [x] Lyana has the ERD, the architecture and the limitations
- [x] Donor testing with Aiman is done
- [ ] Authentication and profile management screenshots are updated
- [x] API.md "Who uses what" and "Progress" are up to date
- [x] API.md "Verified live" updated: the reminder email works
