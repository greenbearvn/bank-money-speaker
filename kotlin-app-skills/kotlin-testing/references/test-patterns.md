# Test patterns (copy & adapt)

## Main dispatcher rule (JUnit4)
```kotlin
class MainDispatcherRule(
    val testDispatcher: TestDispatcher = UnconfinedTestDispatcher(),
) : TestWatcher() {
    override fun starting(description: Description) = Dispatchers.setMain(testDispatcher)
    override fun finished(description: Description) = Dispatchers.resetMain()
}
```

## ViewModel + StateFlow + effects (Turbine, fake repo)
```kotlin
class LoginViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val repo = FakeAuthRepository()
    private fun vm() = LoginViewModel(LoginUseCase(repo), main.testDispatcher)

    @Test fun `submit disabled when fields blank`() = runTest {
        val vm = vm()
        assertThat(vm.state.value.canSubmit).isFalse()
    }

    @Test fun `navigates home on success`() = runTest {
        repo.result = AuthResult.Success(User("1"))
        val vm = vm()
        vm.onEvent(LoginUiEvent.EmailChanged("a@b.com"))
        vm.onEvent(LoginUiEvent.PasswordChanged("secret"))
        vm.effects.test {
            vm.onEvent(LoginUiEvent.Submit)
            assertThat(awaitItem()).isEqualTo(LoginUiEffect.NavigateHome)
        }
        assertThat(vm.state.value.isLoading).isFalse()
    }

    @Test fun `state emits loading then idle`() = runTest {
        val vm = vm()
        vm.state.test {
            assertThat(awaitItem().isLoading).isFalse()
            // trigger action then
            // assertThat(awaitItem().isLoading).isTrue() ...
            cancelAndIgnoreRemainingEvents()
        }
    }
}

class FakeAuthRepository : AuthRepository {
    var result: AuthResult = AuthResult.NetworkError
    override suspend fun login(email: String, password: String) = result
}
```
Notes: with `runTest`, delays are virtual; use `advanceUntilIdle()` / `advanceTimeBy()`. If VM uses `stateIn(WhileSubscribed)`, collect in `backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }`.

## Fake Clock / time
```kotlin
class MutableClock(var now: Instant) : Clock() { /* or inject a `TimeProvider` interface */ }
```
Prefer a small `interface TimeProvider { fun now(): Instant }` with a fake in tests.

## Repository with MockWebServer
```kotlin
class NoteApiTest {
    private val server = MockWebServer()
    private lateinit var api: NoteApi
    @Before fun setUp() { server.start(); api = Retrofit.Builder().baseUrl(server.url("/"))
        .addConverterFactory(Json.asConverterFactory("application/json".toMediaType())).build().create() }
    @After fun tearDown() = server.shutdown()

    @Test fun `parses notes`() = runTest {
        server.enqueue(MockResponse().setBody("""[{"id":1,"title":"A"}]"""))
        assertThat(api.getNotes()).hasSize(1)
    }
    @Test fun `500 throws HttpException`() = runTest {
        server.enqueue(MockResponse().setResponseCode(500))
        assertFailsWith<HttpException> { api.getNotes() }
    }
}
```

## Room in-memory (instrumented or Robolectric)
```kotlin
@RunWith(AndroidJUnit4::class)
class NoteDaoTest {
    private lateinit var db: AppDatabase
    private lateinit var dao: NoteDao
    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        dao = db.noteDao()
    }
    @After fun tearDown() = db.close()

    @Test fun insertAndObserve() = runTest {
        dao.upsert(NoteEntity(1, "A"))
        dao.observeAll().test { assertThat(awaitItem()).hasSize(1); cancelAndIgnoreRemainingEvents() }
    }
}
```
Migration test: `MigrationTestHelper` with exported schemas (`room.schemaLocation`).

## Compose UI test
```kotlin
class LoginScreenTest {
    @get:Rule val rule = createComposeRule()

    @Test fun showsProgressWhileLoading() {
        rule.setContent { AppTheme { LoginScreen(LoginUiState(isLoading = true), {}, SnackbarHostState()) } }
        rule.onNodeWithTag("loading").assertIsDisplayed()
        rule.onNodeWithText("Sign in").assertIsNotEnabled()
    }

    @Test fun emitsSubmitEvent() {
        val events = mutableListOf<LoginUiEvent>()
        rule.setContent { AppTheme { LoginScreen(LoginUiState(email = "a@b.c", password = "x"), events::add, SnackbarHostState()) } }
        rule.onNodeWithText("Sign in").performClick()
        assertThat(events).containsExactly(LoginUiEvent.Submit)
    }
}
```
Because screens are stateless (state + callbacks), most UI tests need no Hilt/ViewModel.

## Hilt instrumented test (only when needed)
`@HiltAndroidTest` + `HiltAndroidRule` + custom `HiltTestRunner`; replace modules with `@TestInstallIn`.

## Parameterised tests (JUnit4)
```kotlin
@RunWith(Parameterized::class)
class EmailValidatorTest(private val input: String, private val valid: Boolean) {
    companion object { @JvmStatic @Parameterized.Parameters
        fun data() = listOf(arrayOf("a@b.com", true), arrayOf("", false), arrayOf("a@", false), arrayOf("tiếng@việt.vn", false)) }
    @Test fun validates() = assertThat(EmailValidator.isValid(input)).isEqualTo(valid)
}
```

## MockK quick reference
`val m = mockk<Foo>()` · `coEvery { m.load() } returns x` · `coVerify(exactly = 1) { m.load() }` · `relaxed = true` sparingly · `slot<T>()` to capture args.

## Flaky test triage
1. Is anything using real time/threads/network? → inject.
2. Is state shared between tests (singletons, static)? → reset/avoid.
3. UI test racing animation? → disable animations on CI, use `waitUntil`/idling resources, never `sleep`.
