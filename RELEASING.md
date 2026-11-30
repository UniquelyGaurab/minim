# Releasing Minim

How a change gets from Google AI Studio to a signed release, using only GitHub Actions.

## What builds what

| Workflow | Starts when | Makes |
|---|---|---|
| Bring in AI Studio changes (`studio-sync.yml`) | every 3 hours, or by hand | a pull request `studio` → `dev` with AI Studio's new commits (minus the toolchain files and `fermata/`) |
| Safety check (`pr-guard.yml`) | every pull request into `dev` or `main` | fails on keys, toolchain, signing, workflow, version or unapproved Fermata changes |
| Test build (`test-build.yml`) | pull requests into `dev`/`main`, and every push to `dev` | tests (Fermata, old-backup compatibility, Minim), lint, debug APK. On a push to `dev` it's **signed** and published as `Minim-test.apk` on the `test-build` pre-release. Phones never get it as an update. |
| Release (`release.yml`) | pushing a tag `vX.Y.Z`, or running it by hand with that tag | tests, the signed release APK `Minim-vX.Y.Z.apk`, and the GitHub release marked latest, with notes from CHANGELOG.md. Phones find it through `/releases/latest`. |

Signing uses the repo secrets `MINIM_KEYSTORE_BASE64`, `MINIM_KEYSTORE_PASSWORD`, `MINIM_KEY_ALIAS`
and `MINIM_KEY_PASSWORD`. The signed test builds from `dev` use the same key as the published
releases, so updates install over the app as before.

## Release steps

1. **Build the feature in AI Studio.** It pushes to minim-studio. Within 3 hours (or run *Bring in
   AI Studio changes* in the Actions tab) a pull request into `dev` appears. Wait for *Safety check*
   and *Test build* to pass, read it, and merge.
2. **Test it on your phone.** The merge to `dev` publishes `Minim-test.apk` on the `test-build`
   pre-release. Install it and check the app opens, songs play, search, backups and restore work.
3. **Bump the version on `dev`.** AI Studio pull requests can't change the version (the Safety
   check blocks it), so do it yourself on GitHub, on the `dev` branch:
   - `app/build.gradle.kts`: `versionCode` + 1, `versionName = "X.Y.Z"`.
   - `CHANGELOG.md`: add `## X.Y.Z` at the top with the notes. The release takes its notes from
     this entry, and fails if it's missing.
   Commit straight to `dev`, then wait for the test build to pass.
4. **Merge `dev` into `main`.** Open a pull request `main` ← `dev`. If Fermata changed since the
   last release, read those changes and add the `fermata` label. When the checks pass, merge it.
5. **Release.** Actions → *Release* → *Run workflow*, with tag `vX.Y.Z` (it must match
   `versionName`). If the tag doesn't exist yet, the workflow makes it on `main`'s latest commit.
   (Or from a computer: `git tag vX.Y.Z origin/main && git push origin vX.Y.Z`.)
6. **Check the release.** It runs the tests again, builds and signs `Minim-vX.Y.Z.apk` and
   publishes the release as latest. Phones see the update on their next check.
7. **If Fermata changed,** send it back to minim-fermata (below).

## Fermata: a git subtree in `fermata/`

`fermata/` holds UniquelyGaurab/minim-fermata as plain files, with its history, so every clone and
AI Studio's import have it and `includeBuild("fermata")` builds it with the app. There's no
submodule, no `git submodule update` and no JitPack step.

Changes to Fermata are guarded: CODEOWNERS asks for your review of `fermata/`, the Safety check
fails until a pull request that touches `fermata/` has the `fermata` label, the AI Studio sync drops
AI Studio's changes to `fermata/`, and every build checks that old backups (the `.minim` files from
6.1.1 and older, and the newer base and piece files in
`fermata/core/src/test/resources/golden/`) still restore to exactly the same events.

### From GitHub (no computer)

Actions → *Sync Fermata* → *Run workflow*:

- **pull**: brings minim-fermata's `main` into `fermata/` on a new branch and opens a pull request
  into `main`. Read it, add the `fermata` label, merge, then merge `main` into `dev` too.
- **push**: sends `main`'s Fermata history to minim-fermata's `from-minim` branch, then open a
  pull request there into minim-fermata's `main`. Needs a deploy key with write access on
  minim-fermata, saved in this repo as the secret `FERMATA_DEPLOY_KEY`.

### From a computer

```
git remote add fermata git@github.com:UniquelyGaurab/minim-fermata.git   # once

# Bring minim-fermata's main into fermata/ (on a branch, then a pull request with the fermata label)
git subtree pull --prefix=fermata fermata main

# Send Fermata commits made in Minim back to minim-fermata
git subtree push --prefix=fermata fermata from-minim
```

Keep each Fermata change in its own commit that only touches `fermata/`, so it reads cleanly in
minim-fermata. Don't squash-merge `subtree pull` pull requests; use a merge commit, or the next
`subtree pull` may conflict.
