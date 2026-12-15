# Coding conventions: Android shared layer (Kotlin)

**Read the [Shared conventions](shared.md) file first.** This file holds only the rules specific to the Android shared layer, and it assumes the shared rules (SH-n). The facade crate is Rust, so it also follows the [Rust core](rust-core.md) file. The Kotlin style at the end of this file covers all Android code, both apps included.

- **Covers:** the `jf-ffi-kotlin` facade crate that UniFFI turns into Kotlin, the generated bindings, and the `:shared` module in `android/shared/` with the ViewModels, the ExoPlayer wrapper, capability probing and the Keystore token store.
- **Structure:** `docs/components/android-shared-layer.md`; until the repo exists, the [Android shared layer architecture doc](../components/android-shared-layer.md).
- **Not here:** API calls, caching and playback decisions (the core does them), and drawing (the apps do it).
- **Rule ids:** AS-n. Kotlin follows the [Kotlin coding conventions](https://kotlinlang.org/docs/coding-conventions.html) and the [Android Kotlin style guide](https://developer.android.com/kotlin/style-guide) unless a rule below says otherwise.

## The UniFFI facade (`jf-ffi-kotlin`)

**AS-1 (MUST) Export with proc macros:** `#[uniffi::export]`, `uniffi::Record`, `uniffi::Enum`, `uniffi::Error`. No UDL interface files.

**AS-2 (MUST) Make the facade convert types and forward calls to `jf-core`, and nothing else.** Any decision about Jellyfin data belongs in the core (SH-1). *Why:* a decision in a facade would have to be written again in the other one.

**AS-3 (MUST) Export coarse calls,** one per screen load or page, each returning a whole record (SH-14). No getters called per list item or per field.

**AS-4 (MUST) Make exports that touch disk or network `async`;** Kotlin sees them as `suspend` functions. No blocking exports that do I/O.

**AS-5 (MUST) Expose streams as pulled subscriptions with `async fn next()`.** Never use callback interfaces for streams. *Why:* a deliberate departure, listed on the Shared conventions file: no Rust thread ever calls into the JVM, and cancelling works like any other call.

```rust
#[derive(uniffi::Object)]
pub struct PlaybackEvents { /* ... */ }

#[uniffi::export]
impl PlaybackEvents {
    pub async fn next(&self) -> Option<PlaybackEvent> { /* ... */ }
}
```

```kotlin
// Kotlin pulls; cancelling the scope cancels the pending next()
viewModelScope.launch {
    while (true) {
        val event = events.next() ?: break
        onPlaybackEvent(event)
    }
}
```

**AS-6 (MUST) Use foreign traits only where the platform must act:** `PlayerBackend` and `SecretStore`. Never for something the core can do itself.

**AS-7 (MUST) Report errors through one `CoreError` enum,** which Kotlin sees as a sealed `CoreException`. No `String` errors, and no panic may cross the boundary.

**AS-8 (MUST) Let the Gradle build generate the Kotlin bindings from the facade.** Never commit generated files, and never edit them by hand.

## Screen logic and services (`:shared`)

**AS-9 (MUST) Give each screen one `ViewModel` exposing a `StateFlow` of one immutable `XxxUiState`,** a sealed interface with `Loading`, `Content` and `Failed`. No LiveData, no RxJava, and no set of flows a screen has to combine. *Why:* one state value is easy to render, diff and test.

```kotlin
public sealed interface HomeUiState {
    public data object Loading : HomeUiState
    public data class Content(val rows: ImmutableList<HomeRowUi>) : HomeUiState
    public data class Failed(val error: ErrorKindUi) : HomeUiState
}
```

**AS-10 (MUST) Take UI events as plain method calls on the ViewModel,** such as `onItemClicked(id)`. No event buses, and no `SharedFlow` used as a message channel.

**AS-11 (MUST) Make ViewModels depend on UniFFI's generated `XxxInterface` types,** never construct the core themselves. *Why:* tests pass fakes through the same interfaces (AS-21).

**AS-12 (MUST) Wire objects by hand.** Each app builds one graph in its `Application` (`TvGraph`, `PhoneGraph`, using the shared `AppGraph`) that hands out the `Client`, the player and the image loader. No Hilt, Dagger or Koin. *Why:* a deliberate departure, listed on the Shared conventions file: a framework adds generated code, build time and start-up work for a graph of about a dozen objects.

**AS-13 (MUST) Pass coroutine dispatchers in through the graph.** No `GlobalScope` and no hard-coded `Dispatchers.IO`; Kotlin does no API or database work, because the core does it on its own runtime.

**AS-14 (MUST) Keep one ExoPlayer instance,** owned by the player wrapper and reused across items. Never create a player per screen.

**AS-15 (MUST) Probe device capabilities once, cache them, and pass them to the core.** Never query `MediaCodecList` on every play.

**AS-16 (MUST) Keep the access token only in the Keystore-backed `SecretStore`.** Never in `SharedPreferences`, files or logs (SH-9).

## Performance

**AS-17 (MUST) Map domain records to UI models off the main thread,** date and runtime strings included, so that binding a view is assignment only (TV-12).

**AS-18 (MUST) Make UI models data classes with no lambdas and no `View` references.** *Why:* `ListAdapter` diffing and every `StateFlow` emission compare them with `equals`.

**AS-19 (MUST) Keep reflection-based libraries off the start-up path:** no Gson, no Moshi reflection, no Koin.

**AS-20 (MUST) Ship with `minifyEnabled` and R8 full mode,** with baseline profiles generated by the benchmark modules for both apps.

## Testing

**AS-21 (MUST) Test ViewModels with JUnit 4, `kotlinx-coroutines-test`, Turbine and a fake core** that implements the generated interfaces.

**AS-22 (MUST) Keep a JVM smoke test that loads a host build of `libjf` and calls each exported function once.**

**AS-23 (MUST) Test the player wrapper with Media3's `TestExoPlayerBuilder` and fake clock.**

**AS-24 (MUST) Test capability probing with Robolectric and shadowed `MediaCodecList` entries** for a low-end TV and a phone.

## Logging

**AS-25 (MUST) Log through the `Log` wrapper over `android.util.Log`,** never `android.util.Log` directly. R8 strips its `debug` and `verbose` calls from release builds. Levels follow SH-13.

**AS-26 (MUST) Install the core's tracing subscriber in the facade,** writing to Logcat under one tag (RC-21).

**AS-27 (SHOULD) Wrap mapping, binding and player set-up in `androidx.tracing` sections,** such as `trace("Home.map") { }`, so Perfetto shows them next to the Rust spans.

## Kotlin style for all Android code (all MUST)

| Tool or rule | Setting |
| --- | --- |
| Formatting | ktlint with the `ktlint_official` style, run through Spotless; `.editorconfig` at `android/` |
| Static analysis | detekt with its formatting rules off (ktlint owns formatting); Android Lint with warnings as errors in CI |
| Public API | `explicitApi()` in `:shared`, so everything public is public on purpose |
| Null safety | No `!!` (detekt `UnsafeCallOnNullableType`); nullability decided at the FFI boundary |
| Immutability | `val` by default; UI models use `kotlinx.collections.immutable` lists |
| Naming | `HomeViewModel`, `HomeUiState`, `HomeRowUi`; test names as sentences in backticks |
| Packages | By feature: `<root>.core`, `<root>.player`, `<root>.capabilities`, `<root>.presentation.<feature>`, `<root>.images`, `<root>.secrets`, `<root>.logging` |
| Build files | Kotlin DSL, version catalog, convention plugins in `build-logic`; no `allprojects { }` blocks |

```kotlin
// Bad: crashes on null
val title = item.name!!

// Good: the boundary already decided; handle the case the type allows
val title = item.name ?: return HomeUiState.Failed(ErrorKindUi.MissingData)
```

## Done checklist

- The facade only converts and forwards, with coarse `async` calls and pulled subscriptions (AS-2 to AS-5).
- No generated file is committed or edited (AS-8).
- Each new screen has one ViewModel with one sealed UI state, and a Turbine test with a fake core (AS-9, AS-21).
- No DI framework, `GlobalScope` or hard-coded dispatcher was added (AS-12, AS-13).
- UI models are built off the main thread and are plain data classes (AS-17, AS-18).
- Spotless, detekt, Android Lint and the unit tests pass.
- The shared done checklist holds.
