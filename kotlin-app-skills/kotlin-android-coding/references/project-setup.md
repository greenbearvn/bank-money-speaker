# Creating a new Android Kotlin project (when none exists)

1. Ask nothing unless required; assume: package `com.example.<appname>` (use the user's if given), minSdk 24 (or 26), targetSdk/compileSdk = latest stable, Compose + Material 3, Hilt, Room/DataStore only if needed.
2. Generate files:
```
settings.gradle.kts
build.gradle.kts                  (plugins with apply false)
gradle.properties                 (org.gradle.jvmargs, android.useAndroidX=true, kotlin.code.style=official)
gradle/libs.versions.toml         (versions, libraries, plugins, bundles)
gradle/wrapper/*                  (use `gradle wrapper` if Gradle is available; otherwise tell user to generate)
app/build.gradle.kts
app/src/main/AndroidManifest.xml
app/src/main/java/<pkg>/{App.kt, MainActivity.kt, ui/theme/*, navigation/*}
app/src/main/res/values/{strings.xml, themes.xml}  (+ values-vi/strings.xml when localised)
app/proguard-rules.pro
app/src/test/…  app/src/androidTest/…
.gitignore  README.md
```
3. `app/build.gradle.kts` essentials: `namespace`, `compileSdk`, `defaultConfig`, `buildTypes { release { isMinifyEnabled = true } }`, `compileOptions`/`kotlin { jvmToolchain(17) }`, `buildFeatures { compose = true }`, `testOptions { unitTests.isReturnDefaultValues = true }`, `packaging` excludes.
4. Version catalog: group versions (kotlin, agp, compose-bom, lifecycle, navigation, hilt, room, coroutines, retrofit, okhttp, coil, junit, mockk, turbine, truth). **Use the Compose BOM** so Compose libs share a version.
5. Add `detekt` + `ktlint`/`spotless` only if the user wants strict style or the repo already has it.
6. Verify: `./gradlew assembleDebug testDebugUnitTest`. If tools unavailable (no SDK/JDK/network), say so and give the user the commands.
7. README: what the app does, how to build/run/test, architecture overview.

Do not guess exact latest versions from memory as facts — if offline, pick versions you are confident exist together, flag them as "please update to latest stable", and make them trivial to change (single catalog).
