---
name: kotlin-android-coding
description: Coding standards and implementation playbook for Kotlin Android apps - modern architecture (MVVM/MVI with unidirectional data flow, Clean layers), Jetpack Compose UI, Coroutines/Flow, Hilt or Koin DI, Room, Retrofit/Ktor, DataStore, Navigation, WorkManager, Gradle Kotlin DSL with version catalogs, plus Kotlin Multiplatform notes. Use whenever writing, modifying, reviewing or refactoring Kotlin/Android code, creating a new Android project, fixing crashes/ANRs/lifecycle bugs, or choosing libraries - even when the user only gives a short plain-language request. Used by kotlin-dev-agent in Phase 3.
---

# Kotlin Android Coding

Reply in the user's language; write code/comments/identifiers in English.

## 0. Golden rules
1. **Match the existing project** (architecture, DI, naming, UI toolkit). Only apply the defaults below for greenfield code.
2. **Small vertical slices** that compile. Run `./gradlew assembleDebug` (or the module's compile task) after each slice when a shell exists.
3. **One responsibility per class.** UI renders state & emits events; ViewModel holds state & orchestrates; UseCase = business rule; Repository = data access abstraction; DataSource = Room/Retrofit/etc.
4. **State flows down, events flow up** (UDF). UI state is an immutable `data class` or `sealed interface`.
5. **No hidden global state**, no singletons holding Context/Activity, no static mutable fields.

## 1. Default stack (greenfield)
| Concern | Default |
|---|---|
| Language | Kotlin (latest stable), JVM 17, KSP over KAPT |
| UI | Jetpack Compose + Material 3 |
| Architecture | MVVM + UDF, optional domain layer (UseCases) when logic is non-trivial or reused |
| Async | Coroutines + Flow (`StateFlow` for state, `SharedFlow`/`Channel` for one-off effects) |
| DI | Hilt (Android-only) / Koin (KMP or lightweight) |
| Navigation | Navigation Compose (type-safe routes) |
| Local data | Room, DataStore (Preferences/Proto) |
| Network | Retrofit + OkHttp + kotlinx.serialization (or Moshi); Ktor for KMP |
| Images | Coil |
| Background | WorkManager |
| Build | Gradle Kotlin DSL + `libs.versions.toml` version catalog |
| Quality | ktlint or Spotless, detekt, Android Lint |

Pick **stable** versions; look up current ones if network is available, otherwise reuse the versions already in the project. Never invent version numbers silently — if unsure, tell the user to confirm/update them.

See `references/project-setup.md` for creating a new project, `references/architecture.md` for layer templates, `references/compose-guidelines.md` for UI, `references/coroutines-flow.md` for async rules, `references/common-pitfalls.md` for crash/ANR/lifecycle traps.

## 2. Package layout (feature-first)
```
com.example.app
├── core/            (common: network, database, designsystem, util, di)
├── feature/
│   └── login/
│       ├── ui/          LoginScreen.kt, LoginViewModel.kt, LoginUiState.kt
│       ├── domain/      LoginUseCase.kt, model/
│       └── data/        LoginRepository(Impl).kt, remote/, local/, mapper/
└── MainActivity.kt, App.kt, navigation/
```
Multi-module only when the project already is, or the app is large (then `:app`, `:core:*`, `:feature:*`).

## 3. Kotlin style essentials
- `val` > `var`; immutable collections in public APIs; `data class` for models; `sealed interface` for states/events/results.
- Null-safety: avoid `!!`; use `?.`, `?:`, `requireNotNull`/`checkNotNull` with message when invariants are real.
- Expression bodies for one-liners; extension functions for small helpers; named args when ≥3 params or booleans.
- No Android types in domain layer. Map DTO → domain → UI models at boundaries.
- Error handling: model expected failures (`sealed interface Result`/`Either` or `kotlin.Result`), throw only for programmer errors. Never swallow `CancellationException`.
- Naming: `XxxViewModel`, `XxxUiState`, `XxxUiEvent`, `XxxRepository`/`XxxRepositoryImpl`, `GetXxxUseCase`, `XxxDto`, `XxxEntity`.
- KDoc on public APIs that aren't obvious; comments explain *why*, not *what*.

## 4. Implementation procedure for a feature
1. Define domain models + repository interface (from the acceptance criteria).
2. Implement data layer (DTO/entity, mappers, data sources, repository impl) with fakes-friendly interfaces.
3. Implement UseCase(s) only if there is real logic.
4. Implement ViewModel: `UiState`, `UiEvent`, `UiEffect`; inject dispatchers/repos; expose `StateFlow<UiState>`.
5. Implement Composables: stateful wrapper (`Route`) + stateless `Screen(state, onEvent)` + `@Preview`.
6. Wire DI + navigation.
7. Strings in `strings.xml` (vi + en if the project is localised), colours/typography from theme.
8. Compile → write tests (→ `kotlin-testing`) → run → fix.

## 5. Security & privacy defaults
- Secrets not in source or VCS: use `local.properties`/BuildConfig injected from CI, or backend proxy.
- HTTPS only (`usesCleartextTraffic=false`), certificate pinning only if requirement says so.
- Tokens in encrypted storage; no PII/tokens in logs; `android:allowBackup` consciously set.
- Validate/escape all external input (deep links, intents, WebView). Export components only when needed (`android:exported` explicit).
- Release builds: R8/ProGuard enabled with keep rules for serialization/reflection libs; verify with `assembleRelease`.

## 6. Performance defaults
- Lazy lists with stable `key`; avoid heavy work in composition; `remember`/`derivedStateOf` correctly; mark UI models `@Immutable`/`@Stable` where beneficial.
- Move I/O and parsing off main; paginate large data; cache images via Coil; avoid unnecessary recomposition (hoist lambdas, pass minimal state).
- Consider Baseline Profiles for startup on production apps.

## 7. When working on XML/View-based legacy code
Keep ViewBinding, don't rewrite to Compose unless asked. New screens may use Compose via `ComposeView` if the project already depends on it. Same architecture rules apply (ViewModel + StateFlow, `repeatOnLifecycle`).

## 8. Kotlin Multiplatform notes
Shared module: domain + data (Ktor, SQLDelight/Room KMP, kotlinx-serialization/datetime, Koin). Use `expect/actual` sparingly, prefer interfaces + DI. Tests in `commonTest` with `kotlin.test` + Turbine + kotlinx-coroutines-test.
