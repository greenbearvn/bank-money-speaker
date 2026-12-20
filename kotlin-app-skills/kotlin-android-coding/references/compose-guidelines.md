# Compose guidelines

## Stateful route + stateless screen
```kotlin
@Composable
fun LoginRoute(onLoggedIn: () -> Unit, viewModel: LoginViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        viewModel.effects.collect { effect ->
            when (effect) {
                LoginUiEffect.NavigateHome -> onLoggedIn()
                is LoginUiEffect.ShowMessage -> snackbar.showSnackbar(effect.message.asString(context))
            }
        }
    }
    LoginScreen(state, viewModel::onEvent, snackbar)
}

@Composable
fun LoginScreen(state: LoginUiState, onEvent: (LoginUiEvent) -> Unit, snackbar: SnackbarHostState) { /* pure UI */ }

@Preview(showBackground = true) @Composable private fun LoginPreview() { AppTheme { LoginScreen(LoginUiState(), {}, SnackbarHostState()) } }
```

## Rules
- Collect with `collectAsStateWithLifecycle()` (lifecycle-runtime-compose), not `collectAsState()`.
- Screens take **state + callbacks**, never a ViewModel (testability, previews).
- Hoist state; use `rememberSaveable` for UI-only state that must survive rotation.
- `Modifier` is the first optional parameter and is applied to the root element.
- Lists: `LazyColumn(items(list, key = { it.id }))`; no nested scrolling of same direction.
- Side effects only in `LaunchedEffect` / `DisposableEffect` / `rememberCoroutineScope` callbacks.
- Use `MaterialTheme.colorScheme/typography/shapes`; no hardcoded colours/sp in screens. Support dark mode and font scale.
- Strings via `stringResource`; plurals via `pluralStringResource`.
- Accessibility: `contentDescription` for icons/images (null if decorative), `semantics { }`, min touch 48dp, `Modifier.testTag` for tests.
- Keyboard: `imePadding()`, `KeyboardOptions` (type + imeAction), `KeyboardActions`.
- Edge-to-edge: handle `WindowInsets` (`Scaffold` content padding).
- Navigation: type-safe routes (`@Serializable` objects/classes); pass IDs not objects.
