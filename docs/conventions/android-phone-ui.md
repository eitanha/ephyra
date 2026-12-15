# Coding conventions: Android phone UI (Kotlin + Compose)

**Read the [Shared conventions](shared.md) file first.** This file holds only the rules specific to the Android phone UI, and it assumes the shared rules (SH-n). Also follow the Kotlin style on the [Android shared layer](android-shared-layer.md) file, Google's [Compose API guidelines](https://android.googlesource.com/platform/frameworks/support/+/androidx-main/compose/docs/compose-api-guidelines.md) and the community [Compose rules](https://mrmans0n.github.io/compose-rules/) for detekt.

- **Covers:** `android/app-phone/` and `android/benchmark-phone/`.
- **Structure:** `docs/components/android-phone-ui.md`; until the repo exists, the [Android phone UI architecture doc](../components/android-phone-ui.md).
- **Not here:** screen logic. ViewModels and UI state live in the Android shared layer; this app draws them.
- **Rule ids:** PH-n.
- **Goal:** list items skip recomposition whenever their data hasn't changed, and screens scroll smoothly on a mid-range phone.

## Design

**PH-1 (MUST) Give each screen one route composable that collects the ViewModel's state, with stateless screen composables below it.** Never pass a ViewModel or the core further down the tree. *Why:* stateless composables can be previewed, tested with fixed state and skipped.

```kotlin
// Good: only the route knows the ViewModel
@Composable
fun HomeRoute(viewModel: HomeViewModel, onOpenItem: (String) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    HomeScreen(state = state, onItemClick = onOpenItem)
}

@Composable
fun HomeScreen(state: HomeUiState, modifier: Modifier = Modifier, onItemClick: (String) -> Unit) { /* ... */ }

// Bad: the ViewModel travels down to a row
@Composable
fun HomeRow(viewModel: HomeViewModel) { /* ... */ }
```

**PH-2 (MUST) Hoist state to the lowest common parent and pass events up as lambdas.** Don't hold data that belongs in the ViewModel in `remember { mutableStateOf() }`; keep `remember` for UI-only state such as whether a menu is open.

**PH-3 (MUST) Make UI models `@Immutable` with immutable collections.** Never take `List`, `Map` or a mutable class as a composable parameter. *Why:* Compose treats those as unstable and recomposes every time. *Check:* the Compose compiler reports (PH-9).

```kotlin
// Good
@Immutable
data class HomeRowUi(val title: String, val cards: ImmutableList<PosterCardUi>)

// Bad: List is unstable, so every row recomposes
data class HomeRowUi(val title: String, val cards: List<PosterCardUi>)
```

**PH-4 (MUST) Use `LazyVerticalGrid` and `LazyRow` with a stable `key` and a `contentType` on every item.** Never use a lazy list without keys, or a `Column` with `forEach` for long content.

```kotlin
LazyRow {
    items(row.cards, key = { it.id }, contentType = { "poster" }) { card -> PosterCard(card) }
}
```

**PH-5 (MUST) Navigate with Navigation Compose and type-safe routes.** No hand-built back stacks.

**PH-6 (MUST) Use Material 3 with the small app theme in `phone.theme`.** No colors or sizes defined per screen.

**PH-7 (MUST) Get shared-layer objects from `PhoneGraph`, built once in `Application`.** Composables never create the core, the player or the image loader. *Why:* there must be one of each per process.

**PH-8 (MUST) Show video with Media3's `PlayerView` on a `SurfaceView`, hosted in `AndroidView`.** Create it once; never re-create the player view on recomposition.

## Performance

**PH-9 (MUST) Make every list item composable skippable.** *Check:* CI reads the Compose compiler reports and fails on a list item that isn't skippable.

**PH-10 (MUST) Read scroll and animation values in the layout or draw phase,** with lambda modifiers such as `Modifier.offset { }` and `graphicsLayer { }`, never during composition. *Why:* a value read in composition recomposes on every frame.

```kotlin
// Good: read in the layout phase
Modifier.offset { IntOffset(0, -listState.firstVisibleItemScrollOffset) }

// Bad: read in composition, so the screen recomposes on every scroll frame
Modifier.offset(y = (-listState.firstVisibleItemScrollOffset).dp)
```

**PH-11 (SHOULD) Use `derivedStateOf` for values computed from scroll state,** such as whether to show a "back to top" button.

**PH-12 (MUST) Load images with Coil 3 `AsyncImage` and an explicit size from the slot** (SH-10 applies). Size the image memory cache from `ActivityManager.memoryClass` and clear it in `onTrimMemory`, as the TV app does, with a larger budget.

**PH-13 (SHOULD) Profile before changing toolkit.** If a screen still janks on a mid-range phone after profiling, the architecture doc allows swapping it for the TV app's View screen. Record that swap in an ADR.

## Testing

**PH-14 (MUST) Test screens with Compose UI tests on the stateless screen composables,** fed fixed UI state.

**PH-15 (MUST) Keep a Roborazzi screenshot of each screen in light and dark.**

**PH-16 (MUST) Benchmark scrolling and start-up with Macrobenchmark on a mid-range phone before each release** (SH-11 applies).

## Logging

**PH-17 (SHOULD) Turn on composition tracing (`runtime-tracing`) in benchmark builds only,** so Perfetto shows recompositions by name.

## Compose style (all MUST)

| Rule | Setting |
| --- | --- |
| Packages | `<root>.phone.<feature>` per screen, `<root>.phone.theme` for the theme |
| Lint | detekt with the Compose rules plugin; Android Lint's Compose checks as errors |
| Composable names | PascalCase nouns for UI (`PosterCard`), `rememberXxx` for remembered state holders |
| Parameters | Required data first, then `modifier: Modifier = Modifier` as the first optional parameter, then other optionals, then event lambdas |
| Modifiers | Applied once, to the root layout of the composable, never to children |
| Previews | `@Preview` functions are `private` and named like `PosterCardPreview` |
| Side effects | `LaunchedEffect` keyed on what it depends on; no `Unit` key unless it really runs once |

## Done checklist

- Only route composables touch a ViewModel (PH-1).
- Composable parameters are stable, and the compiler reports show every list item as skippable (PH-3, PH-9).
- Lazy lists have keys and content types (PH-4).
- New screens have UI tests and light and dark screenshots (PH-14, PH-15).
- A change to a list screen or start-up has release-build Macrobenchmark numbers in the pull request.
- The shared done checklist holds.
