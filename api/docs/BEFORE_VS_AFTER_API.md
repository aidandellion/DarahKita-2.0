c;# Before vs after the API

This is a short explainer for anyone new to APIs and cloud hosting. It covers what changed when DarahKita moved from "the app talks to Firestore directly" to "the app talks to our API".

The app does mostly the same things as before. What changed is **where the logic runs** and **who is trusted to touch the database**.

## Before: the app did everything

Each phone talked straight to Firestore. Take marking a donor "Completed" in `QueueAdapter`. The app itself:

1. read the booking
2. copied it into `donation`
3. deleted the original booking

All of that rule-following code lived **inside the app, on each phone**.

## Now: the app asks, the server decides

The app sends one request to the API: "please mark booking abc123 as Completed". The server on Render then:

- checks who you are (the Firebase token)
- checks you're staff at **that** centre
- checks the change is allowed (you can't complete a booking that's already closed)
- does the copy and delete
- replies "done", or with an error like `403 FORBIDDEN`

The app just shows the result.

It's like the difference between letting customers walk into the kitchen and cook for themselves, and having them order from a waiter.

## Why bother

- **Security.** Before, the database had to trust every phone. Someone with a modified app could write anything, like marking themselves Completed or changing stock at any centre. Now the rules are enforced in one place the user can't tamper with. That's also why the Firestore security rules matter: they close the "back door" so the app can't skip the waiter.
- **One source of truth.** The rules (56-day wait, 5 per slot, check-in distance) live in one place. Change them once on the server, and you don't have to ship a new app version to every phone.
- **Things phones can't do well.** The reminder email is the clearest example. Before, each phone set an alarm to send its own reminder. If the phone was off or the app was uninstalled, there was no reminder. Now a scheduler in the cloud (GitHub Actions) wakes up every morning and emails everyone, whatever state their phone is in. Secret keys (like the EmailJS private key) can live on the server too, where nobody can pull them out of the app.

## What it feels like day to day

| Before | Now |
|---|---|
| Write Firestore code in Java (`db.collection(...).update(...)`) | Write a Retrofit call (`ApiClient.get().updateStatus(...)`) |
| Logic lives in the Activity/Adapter | Logic lives on the server; the app gets thinner |
| Errors are mostly "Firestore failed" | Errors are meaningful codes (`SLOT_FULL`, `FORBIDDEN`) you turn into messages |
| Instant response | The first call can take up to 60 s because the free server is asleep, so you need loading states |
| Test by running the app | You can also test with Postman or PowerShell without opening the app |

Most of the app-side work is **deleting** code and replacing it with a much smaller API call. The hard part (the rules) has already moved to the server. The new skills are:

- reading the API contract ([API.md](API.md))
- handling error responses
- setting up cloud things like Render environment variables, GitHub Actions and Firestore security rules

## So what is "cloud computing" here?

It just means that part of the app now runs on someone else's computer (Render), which is always on and shared by every user, instead of on each person's phone.

## See also

- [API.md](API.md): the endpoint contract
- [PERSON_C_GUIDE.md](PERSON_C_GUIDE.md): the task guide for staff, jobs and security
