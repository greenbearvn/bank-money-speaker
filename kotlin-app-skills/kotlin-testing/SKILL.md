---
name: kotlin-testing
description: QA and test-engineering skill for Kotlin/Android apps - derives test cases from acceptance criteria, writes and runs unit tests (JUnit, MockK, Truth, Turbine, coroutines-test), ViewModel/Flow tests, Room and repository tests, Compose UI tests, and Espresso/instrumented tests, then analyses failures, coverage and flakiness. Use whenever code in a Kotlin/Android project needs tests, a bug needs a regression test, tests fail, coverage is requested, or after implementing any feature - even if the user just says "test lại giúp mình" or "viết unit test". Used by kotlin-dev-agent in Phase 4.
---

# Kotlin Testing (QA hat)

Reply in the user's language; test code in English.

## Principles
1. **Requirement-driven:** each acceptance criterion (AC1…) gets ≥1 test; name tests after behaviour: ``fun `shows error when server returns 401`()``.
2. **Pyramid:** many fast JVM unit tests (≈70%), some integration (Room, repository with fake API) (≈20%), few UI/instrumented (≈10%).
3. **Deterministic:** no real network, real clock, `Thread.sleep`, or shared state between tests. Inject dispatchers/clock; use fakes.
4. **Prefer fakes over mocks** for repositories/data sources you own; use MockK for third-party/hard-to-fake collaborators and for verifying interactions that matter.
5. **Test behaviour, not implementation.** Assert on state/outputs, not private methods or call order unless it's the contract.
6. **Honest reporting:** actually run tests when possible; report real results; never weaken/delete a test merely to turn it green.

## Procedure
1. List ACs + edge cases → test matrix (see `references/test-matrix-template.md`).
2. Choose level for each case (unit / integration / UI).
3. Write tests (Arrange–Act–Assert, one logical assertion focus per test).
4. Run:
   - Unit: `./gradlew testDebugUnitTest` (single class: `--tests "com.example.FooTest"`)
   - Lint/static: `./gradlew lintDebug detekt ktlintCheck` (only tasks that exist)
   - Instrumented (needs emulator/device): `./gradlew connectedDebugAndroidTest`
   - Coverage if configured: `./gradlew jacocoTestReport` / Kover `koverHtmlReport`
   - Test reports: `app/build/reports/tests/testDebugUnitTest/index.html`
5. Failures → classify: (a) product bug → fix code; (b) wrong/outdated test → fix test with justification; (c) flaky/env → remove nondeterminism. Re-run until green.
6. Report: counts (passed/failed/skipped), failing test names + root cause, coverage if available, what is NOT covered and why.

## Edge-case catalogue (apply what's relevant)
Empty/blank/whitespace input · null/missing JSON fields · max length & boundary values · unicode/emoji/Vietnamese diacritics · duplicates · very large lists · offline/timeouts/5xx/4xx/malformed body · cancellation · rapid repeated actions · rotation/process death · permission denied · timezone/DST/locale · concurrent updates · migration from old DB version.

## Tooling defaults (add to catalog only if missing)
`junit` (JUnit4) or `junit-jupiter` if project uses it · `kotlinx-coroutines-test` · `io.mockk:mockk` · `app.cash.turbine` · `com.google.truth:truth` (or Kotest assertions) · `androidx.arch.core:core-testing` (only for LiveData) · `androidx.room:room-testing` · `androidx.compose.ui:ui-test-junit4` + `ui-test-manifest` · `androidx.test.ext:junit`, `espresso-core` · `com.squareup.okhttp3:mockwebserver` · Robolectric only when Android framework classes are unavoidable on JVM.

## Patterns
See `references/test-patterns.md` for copy-ready examples: ViewModel + Flow (Turbine), main-dispatcher rule, repository with fake DAO/API, Room in-memory, MockWebServer, Compose UI test, Hilt test setup, parameterised tests, fake Clock.

## Bug regression protocol
Write the failing test first → see it fail for the *right reason* → fix → see it pass → keep it.

## Manual test checklist
When something can't be automated (visual polish, permissions flow, device-specific), output a short manual script: steps, expected result, device/API to try. Mark clearly as *not executed*.
