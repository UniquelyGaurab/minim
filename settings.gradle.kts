pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://jitpack.io") }
    }
}

rootProject.name = "MinimMusic"
include(":app")

// Fermata (Minim's listening log, library, backups and recommendations) lives in `fermata/` as a
// git subtree of UniquelyGaurab/minim-fermata: normal files in this repo, with Fermata's history,
// so every clone and Google AI Studio's import see it. No submodule or JitPack step is needed.
// Gradle swaps the com.github.UniquelyGaurab.minim-fermata:* dependencies in app/ for these modules.
// Syncing with minim-fermata (git subtree pull/push) is in RELEASING.md.
// Don't change fermata/ by accident: see AGENTS.md and the Fermata check in .github/workflows.
check(file("fermata/settings.gradle.kts").exists()) {
    "fermata/ is missing. It is part of this repo (a git subtree), so restore it with: git checkout -- fermata"
}
includeBuild("fermata")
