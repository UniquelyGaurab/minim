# Building and releasing Minim

Minim is built and tested on GitHub's machines with GitHub Actions. Nothing needs a local build server.

## Test builds

1. Changes go to the `dev` branch.
2. Every push to `dev` runs [Test build](.github/workflows/test-build.yml): Minim Fermata's tests, Minim's tests and lint (errors fail the run, warnings don't), then a debug APK signed with Minim's key.
3. The APK goes to the rolling **[test-build](https://github.com/UniquelyGaurab/minim/releases/tag/test-build)** pre-release as `Minim-test.apk`, replaced on every run. Its notes give the commit and versionCode. It's also kept as a workflow artifact for 14 days.
4. Install it over Minim on your phone. It's signed with the same key as the releases, so your library stays.

The test-build pre-release is never offered as an update inside Minim: the update checker reads `/releases/latest`, which skips pre-releases, `test-build` isn't a version number, and pre-releases are refused anyway. `TestBuildChannelTest` and a check at the end of every run make sure of it.

## Releases

1. Once a test build is approved, `dev` is merged into `main`, with the version's entry in `CHANGELOG.md` (`## 7.1.0 (date)`).
2. Pushing the tag (`v7.1.0`) runs [Release](.github/workflows/release.yml): the same tests and signed build, then a GitHub release marked latest, named "Minim 7.1.0", with `Minim-v7.1.0.apk` attached and the notes taken from the changelog entry. It can also be run by hand from the Actions tab with an existing tag.
3. Phones on older versions see the update prompt through `/releases/latest`. There's no other update file to change.

The tag must match `versionName` in `app/build.gradle.kts`, and a release that already exists is never replaced.

## Pull requests and AI Studio

Google AI Studio works in its own private repo, [minim-studio](https://github.com/UniquelyGaurab/minim-studio), and never pushes here.

1. AI Studio pushes to minim-studio's `main`.
2. [Bring in AI Studio changes](.github/workflows/studio-sync.yml) (every 3 hours on its own, or Actions tab → Run workflow) copies it to the `studio` branch here and opens or updates the "AI Studio changes" pull request into `dev`. It never pushes to `main` or `dev`, and keeps Minim's own `.github` folder.
3. The pull request gets the tests, lint and a build check (no signing key, no test-build page) and the [Safety check](.github/workflows/pr-guard.yml), which fails if it touches Fermata (unless it has the `fermata` label), keys, signing, the app ID, the build/release workflows or the version.
4. Merging it into `dev` makes a normal test build.

`main` and `dev` can't be force-pushed or deleted.

**The build toolchain is guarded.** The sync always keeps dev's copies of `gradlew` (executable), `gradlew.bat`, `gradle/wrapper/`, the root `build.gradle.kts` (plugin versions), `settings.gradle.kts`, `gradle.properties` and Fermata (`fermata/`, and no `.gitmodules`), and lists any it held back in the pull request. The Safety check fails if a pull request changes them or makes `gradlew` non-executable. A Gradle or AGP upgrade is a deliberate choice: make it on `dev` (with Fermata moved to the same AGP, since Gradle refuses two AGP versions in one build), or add the `toolchain` label to the pull request.

## Toolchain

Since 7.1.0: Gradle 9.3.1, Android Gradle Plugin 9.1.1 with its built-in Kotlin (2.2.10, no `kotlin-android` plugin), JDK 17. Fermata uses the same Gradle, AGP and Kotlin. `gradle.properties` sets `android.r8.strictFullModeForKeepRules=false`, so R8 keep rules mean what they did on AGP 8. On AGP 9, `test` runs only the debug unit tests (AGP 8 also ran release), so Fermata's count is 30 lower with the same tests.

**Fermata is a git subtree in `fermata/`**, so every clone and AI Studio's import have it, and there's no submodule or JitPack fallback. Changes to it are guarded: [CODEOWNERS](.github/CODEOWNERS) asks for the owner's review, the Safety check fails on any pull request that changes `fermata/` without the `fermata` label (and names backup, restore/merge, database and event-format files on their own), the AI Studio sync drops AI Studio's Fermata changes, and every build runs the backup compatibility tests against the old backup files in `fermata/core/src/test/resources/golden`. [AGENTS.md](AGENTS.md) tells AI Studio to leave `fermata/` alone. Syncing with minim-fermata: [RELEASING.md](RELEASING.md).

AI Studio signs its own local builds with an auto-made `debug.keystore` in the project root (gitignored). The build file uses it only when there's no `keystore.properties`, so GitHub Actions always signs with Minim's key and the fingerprint check still fails on any other certificate.

## Version codes

Test builds use the `versionCode` in `app/build.gradle.kts` as it is. Each release raises it by one, so a test build never outranks the next release and always installs over the current one.

## Signing

The key is stored as encrypted repository secrets (`MINIM_KEYSTORE_BASE64`, `MINIM_KEYSTORE_PASSWORD`, `MINIM_KEY_ALIAS`, `MINIM_KEY_PASSWORD`). It's written to the runner's temp folder only for the build and deleted afterwards. Each run checks that the APK's certificate matches the releases (SHA-256 `38a79e9e…9c83`). Never commit a keystore, a password, a Firebase file or a backup.
