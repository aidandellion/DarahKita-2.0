# Person C guide (Shaza): staff side of the app, jobs and security

This guide covers what Person C does now that the project is moving to the API. It goes with [API.md](API.md), which is the contract. If the two disagree, API.md is right. If you're new to APIs, read [BEFORE_VS_AFTER_API.md](BEFORE_VS_AFTER_API.md) first.

## Your tasks

You move the **staff screens** of the app to the API (staff endpoints 6–7), finish the **reminder email** on the server, and lock down the **Firestore security rules**. The donor screens (endpoints 2–5) are Aiman's (B), see [PERSON_B_GUIDE.md](PERSON_B_GUIDE.md).

1. Staff status buttons → `PATCH /v1/staff/bookings/{id}/status` (endpoint 6)
2. Staff stock toggle → `PUT /v1/staff/stock` (endpoint 7)
3. Delete the old local rules and direct Firestore writes that moved to the API (staff side)
4. Optional: subscribe the app to the `centre_<centreID>` topic so stock push alerts reach users
5. Verify staff endpoints 6 and 7 (Aida already tested them once)
6. Set up EmailJS server-side: enable non-browser API calls and add the four env vars on Render
7. Verify `POST /v1/jobs/send-reminders` sends real emails
8. Tighten the Firestore security rules so the app can no longer write `booking` or `donation` directly
9. Together: staff testing and screenshots with Lyana

## Before you start

1. Pull `main`. Create a branch for each task, such as `feature/api-staff-status`. Don't commit straight to `main`.
2. Read [API.md](API.md), especially "Getting started", "Data rules" and endpoints 6–8.
3. Get the **staff** test account and the Firebase Web API key from the group chat. Get a token and call `PUT /v1/staff/stock` once from PowerShell or Postman so you know how it behaves.
4. Read Aida's finished example and copy its pattern:
   - `api/ApiClient.java`: the shared Retrofit client (60 s timeout for cold starts). Already set up.
   - `api/AuthInterceptor.java`: adds the Firebase token to every call automatically. Already set up.
   - `api/DarahKitaApi.java`: one method per endpoint. You add yours here.
   - `activities/donor/EligibilityScreeningActivity.java`: makes the call, shows a loading state and handles the result

For each endpoint: **request/response classes → method in `DarahKitaApi` → call it from the screen → handle the errors**.

Aiman also adds methods to `DarahKitaApi.java`. To avoid merge conflicts, pull `main` before you start each task and keep PRs small. If Aiman has already made an `ApiError` class for reading error bodies, reuse it.

Never commit `google-services.json`, `local.properties`, `.env` or any key.

---

## Task 1: Staff status buttons (endpoint 6)

**Current code:** `activities/staff/QueueAdapter.java`
- Line ~112: `doc.getReference().update("status", "Eligible")` (marks Eligible)
- Lines ~136–158: copies the booking into `donation` with a batch, then deletes the booking (Completed / Ineligible / Absent)

**Change it to:** `PATCH staff/bookings/{id}/status` with body `{ "status": "..." }`. The server does the copy-and-delete itself.

1. In `api/`, add `StatusRequest { String status; }` and `StatusResponse { String bookingId; String donationId; String status; String nextEligibleDate; }`.
2. Add to `DarahKitaApi.java`:
   ```java
   @PATCH("staff/bookings/{id}/status")
   Call<StatusResponse> updateStatus(@Path("id") String bookingId, @Body StatusRequest body);
   ```
3. In `QueueAdapter`, call `ApiClient.get().updateStatus(doc.getId(), new StatusRequest("Completed"))`. Show a loading state, because the first call can take up to 60 s on a cold start.
4. Handle the errors:

   | Code | Show the staff member |
   |---|---|
   | 403 `FORBIDDEN` | This booking belongs to another centre |
   | 404 `BOOKING_NOT_FOUND` | Booking no longer exists (someone else may have closed it) |
   | 409 `BAD_TRANSITION` | That status change isn't allowed from the current status |
   | 400 `BAD_STATUS` | Bug in the app (wrong status string) |

5. Keep the **reads** as they are. The queue's Firestore listener (`QueueActivity` line ~127) refreshes the list by itself after the server changes the data.

## Task 2: Staff stock toggle (endpoint 7)

**Current code:** `activities/staff/StockActivity.java`, line ~213, `db.collection("bloodStock")...set(data)`

**Change it to:** `PUT staff/stock` with `{ "bloodType": "O-", "insufficient": true }`. The server writes the same doc id (`{centreID}_OMinus`), so the dashboard reads keep working.

- Add `StockRequest` / `StockResponse` classes and a `@PUT("staff/stock")` method.
- `pushed: false` in the response is not an error. It only means the push notification failed, and the stock was still saved.
- 400 `BAD_REQUEST` means a wrong blood type string. 403 `NO_CENTRE` means the staff account has no `centreID` in `users`.

## Task 3: Delete the old staff-side logic

After tasks 1 and 2 work, remove:
- the `update("status", "Eligible")` call and the copy-to-`donation` batch in `QueueAdapter`
- the direct `bloodStock` `set(...)` in `StockActivity`

Leave the "fix old doc ids" cleanup in `StockActivity` (lines ~237–260) and all the **reads** (dashboard, queue, search) as they are.

## Task 4 (optional): Stock push alerts

The API sends a push to topic `centre_{centreID}` when stock is marked insufficient, but **the app doesn't subscribe to any topic yet**, so nobody receives it.

- Add `FirebaseMessaging.getInstance().subscribeToTopic("centre_" + centreID)` for donors.
- Decide with the team which centre a donor subscribes to: the centre of their current booking, a favourite centre, or every centre. It touches donor screens, so tell Aiman.
- `utils/MyFirebaseMessagingService.java` already exists. Check that it shows the notification when the app is open.

## Task 5: Verify staff endpoints 6 and 7

Test them while you build tasks 1–2, both in the app and from PowerShell or Postman with the staff account:
- Pending → Eligible → Completed. Check in the Firebase console that the booking moved to `donation` with `bookingID`, `recordedAt` and `bloodType`.
- Try a booking from another centre (expect 403 `FORBIDDEN`) and a wrong status (expect 400 `BAD_STATUS`).
- Mark a blood type insufficient, then sufficient, and check `bloodStock` in the console.

## Task 6: EmailJS on the server

1. In EmailJS: **Account > Security**, turn on "API calls for non-browser applications". Copy the **private key**.
2. On Render: **Dashboard > darahkita-api > Environment**, set:
   - `EMAILJS_REMINDER_SERVICE_ID`, `EMAILJS_REMINDER_TEMPLATE_ID` (the same ones `utils/EmailHelper.java` uses for `sendReminder`)
   - `EMAILJS_PUBLIC_KEY`, `EMAILJS_PRIVATE_KEY`

   Never put the private key in the app or in the repo.

## Task 7: Verify the reminder email (endpoint 8)

1. With the donor test account, book a slot for **tomorrow**.
2. Go to GitHub **Actions > Scheduled jobs > Run workflow**.
3. Check that:
   - the step output shows `"sent": 1`
   - the email arrives
   - the booking now has `reminderSent: true`
4. **Tell Aiman it works**, so he can remove the app's own reminder alarm (his task 7).

If you see `failed > 0`, the most likely cause is a wrong or missing EmailJS variable. Render's **Logs** tab shows the actual error.

## Task 8: Firestore security rules

Goal: **the app can no longer write `booking` or `donation` directly.** All writes to those go through the API. The API uses the Firebase Admin SDK, which skips the rules, so the API keeps working.

**Wait for the writes to be gone first.** Lock `booking` only after Aiman's booking and check-in work (his tasks 4–5) and your status buttons (task 1) are merged. Lock `donation` after task 1. If you lock them earlier, those screens break. You can draft and test the rules before then.

Rules for these two collections:

| Collection | Read | Write |
|---|---|---|
| `booking` | A donor reads their own (`userID == request.auth.uid`). Staff read all of them. | **None from the app** |
| `donation` | A donor reads their own. Staff read all of them. | **None from the app** |

Leave the other collections (`users`, `centre`, `bloodStock`, `event`) as they are for now, so you don't break screens that still write to them.

Steps:
1. Add `firestore.rules` at the repo root so the rules live in git.
2. To check whether the user is staff inside a rule, use `get(/databases/$(database)/documents/users/$(request.auth.uid)).data.role == 'staff'`. Note that `role` may have extra spaces in some docs: the API trims it, but rules don't. Fix those docs in the console first.
3. Test with the **Rules Playground** in the Firebase console, as a donor and as staff, before you publish.
4. Publish from the console. Then click through every donor and staff screen with both test accounts.

## Task 9: Testing and screenshots (with Lyana)

You and Lyana cover the **staff side**. Test each staff flow in the app (queue status buttons, stock toggle), fill in your own results in the shared testing table, and take updated screenshots for the report.

## Definition of done

- [ ] The staff status buttons and stock toggle call the API, with no direct writes left in `QueueAdapter` / `StockActivity`
- [ ] Error codes are shown to staff, and a loading state covers cold starts
- [ ] Endpoints 6 and 7 are verified (console checks done)
- [ ] EmailJS is set up on Render, the reminder email is verified live, and Aiman has been told
- [ ] `firestore.rules` is committed and published, `booking` and `donation` can't be written from the app, and every screen still works
- [ ] Staff testing results and screenshots are filled in
- [ ] Each task went in as its own PR
