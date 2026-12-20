# BA checklists by feature type — skim the relevant one, add missing ACs

## Authentication / account
- Sign-up, sign-in, sign-out, forgot/reset password, email verification
- Password rules shown to user; show/hide password; autofill support
- Token storage (EncryptedSharedPreferences / DataStore + Keystore), refresh & expiry handling, forced logout on 401
- Rate-limit / lockout message; biometric optional; session across process death
- Never log credentials/tokens

## List + detail (feed, products, notes)
- Loading / empty / error+retry / pagination end states
- Pull-to-refresh, pagination (Paging 3), scroll position restore
- Search/filter/sort (debounce, empty result message)
- Item click → detail, deep link, back stack
- Offline cache, stale data indicator

## Forms / input
- Field validation on blur vs submit; error text per field; keyboard type/IME action
- Disable submit while invalid or in-flight (prevent double submit)
- Preserve input across rotation/process death
- Unsaved-changes confirmation on back

## CRUD with local storage (Room)
- Create/edit/delete/undo; confirm destructive actions
- Schema versioning + migration tests; export/backup if relevant
- Sort order & timestamps (timezone, locale)

## Networking
- Timeouts, retries with backoff, cancellation on leave, error mapping (no stack traces in UI)
- Connectivity change handling; offline queue if writes
- API contract: base URL per build type, auth header, JSON nullability/unknown fields

## Permissions (camera, location, notifications, storage)
- Ask in context, show rationale, handle "don't ask again" → settings deep link
- Feature degrades gracefully if denied
- Android 13+ notification permission; scoped storage; foreground-service type

## Notifications / background work
- WorkManager for deferrable work; constraints; unique work names
- Channels, tap actions, deep links, grouping; Doze/battery restrictions

## Payments / sensitive actions
- Idempotency, confirmation step, receipt, failure recovery, audit logging
- Use certified SDK (Play Billing / provider SDK); never custom card handling
- ALWAYS get user confirmation of the plan before coding

## Settings / theming / localisation
- Dark mode, dynamic colour, font scaling to 200%, language switch (vi/en), persisted via DataStore

## Media (image/video/file)
- Image loading with Coil (placeholder, error, caching), memory limits, picker via Photo Picker
- Upload progress/cancel/resume; size & type limits
