# Landlord repairs

The landlord’s phone app for the India trial. The tenant still files a repair from a link in the phone browser. This app is the landlord’s client: units, repair status, one opening photo, and this month’s rent line.

Android and iOS share one Kotlin Multiplatform module. The lists, the status rules, the rent arithmetic, and the screens are in `shared`. A NestJS API is a separate repository. The app only needs its base URL.

This build is not submitted to the Play Store or the App Store.

## What the landlord can do

- Sign in with a phone and password.
- Add a unit. An occupied unit stores the tenant’s name and phone, the monthly rent in rupees, a due day (the 1st if left blank), and an optional lease end date. The lease end date is only a date.
- Copy the tenant link. The app does not send it.
- Open a repair on any unit, including a vacant one, with one photo and a short description. It starts as Open.
- Move a repair through Open, In progress, and Closed, and add notes. A follow-up photo, including a photo of the finished work, stays on the note. The opening photo stays the opening photo.
- See who changed a status, and when. Times are shown in Asia/Kolkata.
- Record what arrived this calendar month: amount, date, a method typed as words (UPI, bank, cash, or other), and an optional reference such as a UTR. Later amounts add to the same month. A unit stays unpaid while received is below due.
- Open a unit and see its repairs and rent lines together.

Recording rent does not collect a payment. Nothing in the app starts a UPI intent, a gateway, a bank connection, or a payout.

## API base URL

The default Android URL is in `api.properties`:

```
api.base.url=http://10.0.2.2:3000
```

`10.0.2.2` is the computer running the API, as seen from the Android emulator. The iOS simulator default is `http://127.0.0.1:3000` in `iosApp/LandlordRepair/Info.plist`.

The sign-in screen shows the URL and saves a replacement, so a phone on the same network can point at the machine’s LAN address. Cleartext HTTP is allowed so a local Nest server works. A server on the public internet should use `https://`.

## Run Android

Install JDK 17 or newer and Android SDK 37. From this directory:

```
./gradlew :shared:testDebugUnitTest :shared:assembleDebug
```

The debug APK is `shared/build/outputs/apk/debug/shared-debug.apk`.

## Run iOS

On a Mac, open `iosApp/LandlordRepair.xcodeproj` and run the LandlordRepair scheme. The first build compiles the `Shared` framework with Gradle. The project targets an iPhone and the Apple silicon simulator. Set a development team before installing on a device.

## API the app calls

All routes except login send `Authorization: Bearer <token>`. Amounts are integer rupees. Dates are `YYYY-MM-DD`. Instants are ISO-8601. Errors are `{ "message": "..." }`.

`POST /auth/login` with `{ "phone", "password" }` returns `{ "token", "landlord": { "id", "name", "phone" } }`.

`GET /units` returns `{ "units": [ Unit ] }`. `POST /units` and `PATCH /units/{id}` take and return a unit.

A unit is `{ "id", "label", "occupied", "tenancy" }`. A tenancy is `{ "id", "tenantName", "tenantPhone", "monthlyRentRupees", "dueDay", "leaseEndDate", "tenantLink" }`. A vacant unit has `"tenancy": null` and no tenant link. The save body is `{ "label", "occupied", "tenantName", "tenantPhone", "monthlyRentRupees", "dueDay", "leaseEndDate" }`. Vacant saves send occupied false and null tenancy fields.

`GET /units/{id}` returns `{ "unit", "repairs", "rentLines" }`.

`GET /repairs` returns `{ "repairs": [ summary ] }`. The app filters Open and In progress itself.

`POST /repairs` is multipart: `unitId`, `description`, and one file field named `photo`. It returns the repair.

`GET /repairs/{id}` returns the repair. `POST /repairs/{id}/status` with `{ "status" }` returns it. `POST /repairs/{id}/notes` is multipart: `text` and an optional `photo`.

Status values are `open`, `in_progress`, and `closed`. Authors are `tenant` or `landlord`. A repair carries `openingPhotoUrl`, `openedBy`, `openedAt`, `statusHistory` (`status`, `byName`, `byRole`, `at`), and `notes` (`id`, `text`, `photoUrl`, `authorName`, `authorRole`, `at`). Photo URLs may be absolute or start with `/` on the API host.

`GET /rent?month=2026-12` returns `{ "month", "lines" }`. A line is `{ "tenancyId", "unitId", "unitLabel", "tenantName", "month", "amountDueRupees", "occupied", "entries" }`. An entry is `{ "id", "amountRupees", "date", "method", "reference" }`. The app adds the entries itself and treats the line as unpaid while that sum is below the amount due. A line with `"occupied": false` is hidden. Vacant units should not be in this list.

`POST /tenancies/{id}/rent-entries` with `{ "month", "amountRupees", "date", "method", "reference" }` adds to that tenancy’s one line for the calendar month and returns the line. `method` is the text the landlord typed. `reference` may be null.
