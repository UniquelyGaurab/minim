# Notes for AI coding tools (Google AI Studio, Gemini and others)

## Don't change `fermata/` unless you are explicitly asked to

`fermata/` is Minim Fermata, a separate project (UniquelyGaurab/minim-fermata) kept in this repo
as a git subtree. It stores every listener's history, likes and playlists, and writes and reads
their backups. A wrong change there can lose people's data, and old backups must keep restoring.

- Do not edit, move, reformat, upgrade or delete anything in `fermata/` unless the request says
  to change Fermata. That includes its Gradle files, dependencies, tests and the backup test files
  in `fermata/core/src/test/resources/golden/`.
- Never change the backup format, restore or merge code, the database schema or migrations, or
  the event format as a side effect of another task.
- If a feature seems to need a Fermata change, say so and stop; don't make it.
- Don't change how Fermata is included: `includeBuild("fermata")` in `settings.gradle.kts` and the
  `com.github.UniquelyGaurab.minim-fermata:*` dependency in `app/build.gradle.kts`. Don't add a
  `.gitmodules` file or turn `fermata/` into a submodule.

Pull requests that change `fermata/` fail the Safety check until the owner adds the `fermata`
label, and the AI Studio sync drops AI Studio's changes to it.

## Also leave alone unless asked

- The Gradle wrapper, root plugin versions (`build.gradle.kts`), `settings.gradle.kts` and
  `gradle.properties` (see CONTRIBUTING.md, "The build toolchain is guarded").
- `.github/` (workflows, CODEOWNERS), signing, `applicationId`, `versionCode` and `versionName`.
- `minSdk` stays 28 (Android 9).
