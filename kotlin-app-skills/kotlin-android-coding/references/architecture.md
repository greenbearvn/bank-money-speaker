# Architecture templates (MVVM + UDF)

## UI state / events / effects
```kotlin
data class LoginUiState(
    val email: String = "",
    val password: String = "",
    val isLoading: Boolean = false,
    val emailError: Int? = null,      // @StringRes
    val passwordError: Int? = null,
) {
    val canSubmit get() = email.isNotBlank() && password.isNotBlank() && !isLoading
}

sealed interface LoginUiEvent {
    data class EmailChanged(val value: String) : LoginUiEvent
    data class PasswordChanged(val value: String) : LoginUiEvent
    data object Submit : LoginUiEvent
}

sealed interface LoginUiEffect {            // one-off: navigation, snackbar
    data object NavigateHome : LoginUiEffect
    data class ShowMessage(val message: UiText) : LoginUiEffect
}
```

## ViewModel
```kotlin
@HiltViewModel
class LoginViewModel @Inject constructor(
    private val login: LoginUseCase,
    @DefaultDispatcher private val dispatcher: CoroutineDispatcher,
) : ViewModel() {

    private val _state = MutableStateFlow(LoginUiState())
    val state: StateFlow<LoginUiState> = _state.asStateFlow()

    private val _effects = Channel<LoginUiEffect>(Channel.BUFFERED)
    val effects = _effects.receiveAsFlow()

    fun onEvent(event: LoginUiEvent) = when (event) {
        is LoginUiEvent.EmailChanged -> _state.update { it.copy(email = event.value, emailError = null) }
        is LoginUiEvent.PasswordChanged -> _state.update { it.copy(password = event.value, passwordError = null) }
        LoginUiEvent.Submit -> submit()
    }

    private fun submit() {
        val s = _state.value
        if (!s.canSubmit) return                       // prevents double submit
        _state.update { it.copy(isLoading = true) }
        viewModelScope.launch {
            when (val result = login(s.email, s.password)) {
                is AuthResult.Success -> _effects.send(LoginUiEffect.NavigateHome)
                is AuthResult.InvalidCredentials -> _effects.send(LoginUiEffect.ShowMessage(UiText.Res(R.string.error_wrong_credentials)))
                is AuthResult.NetworkError -> _effects.send(LoginUiEffect.ShowMessage(UiText.Res(R.string.error_network)))
            }
            _state.update { it.copy(isLoading = false) }
        }
    }
}
```

## Repository pattern (offline-first when data is cached)
```kotlin
interface NoteRepository {
    fun observeNotes(): Flow<List<Note>>
    suspend fun add(note: Note)
    suspend fun refresh(): Result<Unit>
}

class NoteRepositoryImpl @Inject constructor(
    private val dao: NoteDao,
    private val api: NoteApi,
    @IoDispatcher private val io: CoroutineDispatcher,
) : NoteRepository {
    override fun observeNotes() = dao.observeAll().map { list -> list.map(NoteEntity::toDomain) }
    override suspend fun add(note: Note) = withContext(io) { dao.upsert(note.toEntity()) }
    override suspend fun refresh(): Result<Unit> = withContext(io) {
        runCatching { api.getNotes().map(NoteDto::toEntity).also { dao.replaceAll(it) } }
            .onFailure { if (it is CancellationException) throw it }
            .map { }
    }
}
```
Single source of truth = database; network updates the DB; UI observes DB.

## Dispatcher injection
```kotlin
@Qualifier annotation class IoDispatcher
@Qualifier annotation class DefaultDispatcher
@Module @InstallIn(SingletonComponent::class)
object DispatchersModule {
    @Provides @IoDispatcher fun io(): CoroutineDispatcher = Dispatchers.IO
    @Provides @DefaultDispatcher fun default(): CoroutineDispatcher = Dispatchers.Default
}
```

## Mapping at boundaries
`NoteDto` (network) → `NoteEntity` (Room) → `Note` (domain) → `NoteUi` (presentation, formatted strings). Mapper functions are plain extension functions with unit tests.

## Result modelling
Prefer a sealed result for expected outcomes; keep exceptions for bugs:
```kotlin
sealed interface AuthResult {
    data class Success(val user: User) : AuthResult
    data object InvalidCredentials : AuthResult
    data object NetworkError : AuthResult
}
```
