# Build performance

## Incremental Kotlin builds

**Symptom (until 2026-12-07):** a one-line edit to any `commonMain` file made
`:composeApp:compileKotlinDesktop` recompile the whole module: ~210 s, the same as a clean
build, with all ~340 compiler warnings printed again.

**Cause:** with K2, a KMP compilation gets `-Xfragments` (commonMain, desktopMain, ...).
Kotlin's IC runner then throws `RequireRebuildForCorrectnessInKMPException` whenever the dirty
set touches a non-leaf fragment, which is every commonMain file. The Kotlin build report shows
`REBUILD_REASON: Incremental compilation might be incorrect (KT-62686)`. The Gradle task
itself was incremental (no build-cache, generated-source or compiler-option problem).

**Fix:** `kotlin.internal.incremental.enableUnsafeOptimizationsForMultiplatform=true` in
`gradle.properties` turns that check off and uses the normal IC logic. A commonMain
function-body edit now compiles in ~6–7 s on the 2019 Mac (was ~210 s).

**Trade-off:** during an incremental build, common code may see declarations that exist only
in a platform source set (KT-62686), so a common file wrongly using a desktop-only symbol can
compile until the next clean build. Clean builds, CI, and the Android/iOS compilations still
catch it. If a build passes locally and fails clean with "unresolved reference" in commonMain,
this is why.

**Keep it:** don't remove the property or move it to a single machine's
`~/.gradle/gradle.properties`. On a Kotlin upgrade, check that the property still exists
(KGP `PropertiesProvider.enableUnsafeOptimizationsForMultiplatform`). It is internal and may be
renamed or dropped once KT-62686 is fixed.

**Regression check:** `scripts/check-incremental-build.sh` builds, appends a comment to one
commonMain file, rebuilds with a Kotlin build report and fails on any `REBUILD_REASON` or an
edit build slower than 60 s. Run it after a Kotlin, Compose or KMP source-set change. With
the fix it passes in ~3 s, and with
`-Pkotlin.internal.incremental.enableUnsafeOptimizationsForMultiplatform=false` it fails
(210 s, KT-62686), so it does catch a regression.

**Diagnosing a slow edit build:** add
`-Pkotlin.build.report.output=file -Pkotlin.build.report.file.output_dir=<dir>` and read
`Build attributes` (`REBUILD_REASON`) and the `Compile iteration` list in the report.
`--info` alone shows only that IC was used, not why it fell back.
