# Definition of Done — check before reporting "done"

## Requirements
- [ ] Every acceptance criterion is implemented
- [ ] Every acceptance criterion is covered by at least one test (or listed as manual-test with reason)
- [ ] Assumptions and out-of-scope items are written down in the report

## Code
- [ ] Project compiles: `./gradlew assembleDebug`
- [ ] No new compiler warnings introduced (or justified)
- [ ] Lint/static analysis clean if configured (`./gradlew lintDebug detekt ktlintCheck`)
- [ ] Follows existing architecture and naming
- [ ] No leftover debug code, `println`, commented-out blocks, unused imports
- [ ] No hardcoded strings, secrets or magic numbers
- [ ] Loading / empty / error states handled
- [ ] Lifecycle & config changes safe (rotation, process death where relevant)
- [ ] Threading correct (IO off main, UI state on main)
- [ ] Permissions requested at the right time, with rationale and denial path

## Tests
- [ ] New tests are deterministic (no sleeps, no real network/time)
- [ ] `./gradlew testDebugUnitTest` executed and result reported honestly
- [ ] Regression test added for each bug fixed
- [ ] Edge cases: empty, null, very long, offline, error, boundary values

## Delivery
- [ ] Report lists changed files, how to run, what was NOT verified
