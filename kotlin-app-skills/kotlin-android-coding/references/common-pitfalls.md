# Common Android/Kotlin pitfalls (check before finishing)
| Symptom | Typical cause | Fix |
|---|---|---|
| Crash on rotation / state lost | State in Activity/remember, not ViewModel/rememberSaveable | Hoist to ViewModel; `SavedStateHandle` for process death |
| `NetworkOnMainThreadException` / ANR | Blocking I/O on main | `withContext(io)`; Room suspend DAOs |
| Memory leak | Context/View captured in singleton/coroutine/listener | Use `applicationContext`, lifecycle-aware scopes, unregister listeners |
| Duplicate navigation / double submit | Multiple rapid taps | Disable while loading, `launchSingleTop`, guard in ViewModel |
| Events replayed after rotation (snackbar shows twice) | One-off event in StateFlow | Channel-based effects |
| Compose list jank | Unstable keys, heavy work in composition, unstable params | `key`, `remember`, immutable UI models, `derivedStateOf` |
| `Room` crash after schema change | Missing migration | Provide `Migration`, export schema, migration tests; never `fallbackToDestructiveMigration` in prod without sign-off |
| Release-only crash | R8 stripped classes | Keep rules for serialization/Retrofit models, test release build |
| Permission denial crash | Assumed granted | Check before use; handle denied & permanently denied |
| Time/locale bugs | `Date`, default timezone, `String.format` without Locale | `java.time`, inject `Clock`, pass `Locale` explicitly |
| Flaky tests | Real dispatchers/time/network | Inject test dispatchers, `runTest`, fakes |
| Background work killed | Using services/threads for deferrable work | WorkManager with constraints |
| Backstack surprises | Wrong `popUpTo`/`inclusive` on login/logout | Clear auth graph explicitly |
