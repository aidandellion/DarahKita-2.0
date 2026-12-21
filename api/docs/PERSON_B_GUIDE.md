# Person B guide (Aiman): donor side of the app

This guide covers what Person B does now that the project is moving to the API. It goes with [API.md](API.md), which is the contract. If the two disagree, API.md is right. If you're new to APIs, read [BEFORE_VS_AFTER_API.md](BEFORE_VS_AFTER_API.md) first.

## Your tasks

You move the **donor screens** of the app from writing to Firestore directly to calling the API (donor endpoints 2–5). The staff screens (endpoints 6–7) are Shaza's (C), see [PERSON_C_GUIDE.md](PERSON_C_GUIDE.md).

1. Use Retrofit, `ApiClient` and `AuthInterceptor`, following Aida's api-eligibility example
2. Next eligible date → `GET /v1/me/eligibility` (endpoint 2)
3. Eligibility check → `POST /v1/eligibility/check` (endpoint 3). Already done by Aida, nothing to do.
4. Confirm booking → `POST /v1/bookings` (endpoint 4)
5. GPS check-in → `POST /v1/bookings/{id}/check-in` (endpoint 5)
6. Delete the old local rules and direct Firestore writes that moved to the API (donor side)
7. Remove the app's own reminder alarm (`ReminderReceiver`) so donors don't get two emails
8. Together: donor testing and screenshots with Aida

## Before you start

1. Pull `main`. Create a branch for each task, such as `feature/api-booking`. Don't commit straight to `main`.
2. Read [API.md](API.md), especially "Getting started", "Data rules" and endpoints 2–5.
3. Get the **donor** test account and the Firebase Web API key from the group chat. Call `GET /v1/me/eligibility` once from PowerShell or Postman.
4. Read the finished example (task 1):
   - `api/ApiClient.java`: the shared Retrofit client (60 s timeout for cold starts). Already set up.
   - `api/AuthInterceptor.java`: adds the Firebase token to every call automatically. Already set up.
   - `api/DarahKitaApi.java`: one method per endpoint. You add yours here.
   - `activities/donor/EligibilityScreeningActivity.java`: makes the call, shows a loading state and handles the result

For each endpoint, use the same pattern: **request/response classes → method in `DarahKitaApi` → call it from the screen → handle the errors**.

Shaza also adds methods to `DarahKitaApi.java`. To avoid merge conflicts, pull `main` before you start each task and keep PRs small.

Never commit `google-services.json`, `local.properties`, `.env` or any key.

**Tip for every screen:** Retrofit puts error responses in `response.errorBody()`, not `response.body()`. Make one small `ApiError { String error; String message; List<String> reasons; }` class, parse error bodies into it with Gson, and reuse it everywhere. Shaza can reuse it too.

---

## Task 2: Next eligible date (endpoint 2)

**Current code:**
- `activities/donor/BookingHubActivity.java`: `checkEligibilityAndProceed()` (line ~302) and `evaluateRecoveryWindow()` (line ~338) work out the 56-day rule on the phone.
- `activities/donor/DonationHistoryActivity.java`: `updateNextEligibleDate()` (line ~79) adds 56 days on the phone.

**Existing bug:** `BookingHubActivity` looks for `Completed` records in the **`booking`** collection. Completed records are moved to **`donation`** (see API.md "Data rules"), so it never finds them, and the 56-day check never blocks anyone. Switching to the API fixes this.

**Change it to:** `GET me/eligibility` → `{ "nextEligibleDate": "2027-01-15" | null, "eligibleNow": true }`

- `eligibleNow: false` → show the existing "not eligible yet" dialog with `nextEligibleDate`
- `eligibleNow: true` → go on to the screening screen
- In Donation History, show `nextEligibleDate` (or "You're eligible now" when it's `null`). The history list itself can keep reading `donation` directly.

## Task 4: Confirm booking (endpoint 4)

**Current code:** `activities/donor/SelectDateTimeActivity.java`, `confirmAppointment()` (line ~180) writes with `collection("booking").add(booking)`. Nothing checks slot capacity, past dates or double booking.

**Change it to:** `POST bookings`
```json
{ "centreId": "C001", "bookingDate": "2026-12-05", "timeslot": "10:00 AM", "answers": { ... } }
```
- `bookingDate` is `yyyy-MM-dd` (the code already builds `dateStr` in that format)
- `timeslot` is exactly the slot text, e.g. `"09:00 AM"`
- `answers` is the `eligibilityAnswers` map that already arrives in the intent (`EligibilityScreening → SelectLocation → SelectDateTime`)

On **201**, keep what happens after a successful booking: the confirmation email (`EmailHelper.sendBookingConfirmation`), the local notification and the success dialog. The reminder is handled in task 7.

Handle every error with a clear message:

| Code | Show the donor |
|---|---|
| 409 `SLOT_FULL` | This slot is full, please pick another time |
| 409 `ACTIVE_BOOKING_EXISTS` | You already have an upcoming booking |
| 409 `NOT_ELIGIBLE_YET` | You can book from {date} (get the date from endpoint 2) |
| 409 `PAST_DATE` | That date has passed |
| 422 `NOT_ELIGIBLE` | Show the `reasons` list from the response |
| 404 `CENTRE_NOT_FOUND` | Centre not available |
| 400 `BAD_REQUEST` | Bug in the app (check the request format) |

## Task 5: GPS check-in (endpoint 5)

**Current code:** `activities/donor/BookingHubActivity.java`. It measures the distance on the phone with a **200 m** radius (`CHECK_IN_RADIUS_METRES`, line ~37), then writes `checkedIn` and `checkinLocation` in `markAsCheckedIn()` (line ~280).

**Change it to:** `POST bookings/{id}/check-in` with `{ "lat": ..., "lng": ... }`. The booking id is `currentBookingKey`.

- The server uses **100 m** (`CHECKIN_RADIUS_M`). Either remove the phone-side distance check completely and let the server decide (recommended), or agree with the team to change the server value to 200. Having different numbers in two places is what causes confusing bugs.
- 200 → show the existing "Checked In!" dialog
- 403 `NOT_AT_CENTRE` → show the existing "you don't seem to be at the centre" dialog. The response includes `distanceMetres`, so you can show "You are 350 m away".
- 409 `ALREADY_CHECKED_IN`, 409 `BAD_STATUS`, 404 `BOOKING_NOT_FOUND`, 400 `BAD_COORDS` → short messages

To test in the emulator, set a fake location (Extended controls > Location) close to a centre's `latitude`/`longitude` from Firestore, then set one far away.

## Task 6: Delete the old donor-side logic

After tasks 2, 4 and 5 work, remove what the server now does:
- the 56-day calculations (`RECOVERY_DAYS`, `evaluateRecoveryWindow()`, the 56-day maths in `DonationHistoryActivity`)
- the direct `booking` write in `SelectDateTimeActivity`
- the phone-side distance check and the `checkedIn` update in `BookingHubActivity`

These **reads** can stay as they are: `DonorDashboardActivity` (upcoming booking), `MapActivity`, the history list in `DonationHistoryActivity`, and the centre list in `SelectLocationActivity`. Only **writes** and **rule decisions** move to the API.

This matters for Shaza's security rules: once your writes are gone, she can block the app from writing to `booking` directly. Tell her when your PRs are merged.

## Task 7: Remove the app's reminder alarm

`SelectDateTimeActivity.scheduleReminder()` (lines ~215–245) sets an `AlarmManager` alarm that fires `utils/ReminderReceiver.java`. The server now sends the reminder email the day before (endpoint 8), so keeping both means donors get two reminders.

- Wait until **Shaza confirms the server reminder email works** (her task).
- Then remove the `scheduleReminder()` call and method, and `ReminderReceiver` (plus its `<receiver>` entry in `AndroidManifest.xml`).

## Task 8: Testing and screenshots (with Aida)

You and Aida cover the **donor side**. Test each donor flow in the app (eligibility, booking, check-in), fill in your own results in the shared testing table, and take updated screenshots for the report.

## Definition of done

- [ ] Booking Hub and Donation History get the next eligible date from `GET me/eligibility`, and the phone has no 56-day logic left
- [ ] Booking creation uses `POST bookings` and shows every error code properly
- [ ] Check-in uses `POST bookings/{id}/check-in`, and the team agreed on one radius
- [ ] The old donor-side writes and rules are deleted, and Shaza knows they're merged
- [ ] The reminder alarm has been removed (after Shaza's confirmation)
- [ ] Every screen shows a loading state, because the first call after idle can take 60 s
- [ ] Donor testing results and screenshots are filled in
- [ ] Each task went in as its own PR
