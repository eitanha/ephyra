---
name: release
description: Releases Ephyra. Use to release a new version, beta or final, to build or install a nightly, or when either one's build fails.
---

`docs/structure.md` says what stable and nightly are. For a nightly, go to [its section](#the-nightly). The steps below release a stable version.

A release is a tag on `main`. The tag makes CI build both Android apps, sign them with the release key and attach them to a **draft**, which stays private until it is checked and published.

## 1. Settle it with the user

Read what is new: `git fetch --tags --force`, since the `nightly` tag moves every day, then the commits to `origin/main` from the last release, which is `git describe --tags --abbrev=0 --match 'v*' origin/main`. The release has what is on `main`, so name open pull requests and unmerged work that the user may expect in it.

Then ask everything at once, with your recommendation:

- **The version.** After `0.1.0-beta.1` comes `0.1.0-beta.2`, or `0.1.0` when the beta is over. A version with `-` becomes a pre-release.
- **Whether to measure the performance budgets first.** `docs/structure.md` wants them measured on the TV before each release.
- **Whether you may merge the version's pull request** once its CI passes.

What the user already said counts as answered.

## 2. Raise the version

On a branch from `origin/main`:

- `versionName` and `versionCode` in `android/app-tv/build.gradle.kts` and `android/app-mobile/build.gradle.kts`. `versionCode` is one higher than in the last release, for betas too: Android refuses to update to a lower one.
- `version` in `Cargo.toml`, then `cargo update --workspace`, which brings `Cargo.lock` along.

Open the pull request. Done when it is merged and CI is green on it.

## 3. Tag it

Tag the merge commit with `v` and the exact `versionName`, and push only that tag:

```bash
git tag -a v0.1.0-beta.2 <commit> -m "Ephyra 0.1.0-beta.2" && git push origin v0.1.0-beta.2
```

The workflow `release.yml` then takes about 15 minutes. Done when it has made the draft.

**When it fails:**

- **For a reason outside the code,** such as a download: run the failed job again.
- **In the code:** merge the fix, then delete the draft and the tag, and tag the new commit. This is only for a version that was never published. A published one keeps its tag and its files, and the fix gets the next version.
- **Because a secret is missing or wrong:** the user sets `RELEASE_KEYSTORE` (the key's file in base64) and `RELEASE_KEYSTORE_PASSWORD` again, from their backup. It has to be the same key. With another one, everyone has to uninstall the app and sign in again.

## 4. Check the draft

Download both APKs with `gh release download` into an empty folder. For each app:

- **The key:** `apksigner verify --print-certs` shows the SHA-256 digest `5ee968268d49cc3d92993c94f5d35b2deca93fe8909a4e508dbed5f37d0fa836`.
- **The version and processors:** `aapt2 dump badging` shows the new `versionName` and `versionCode`, and both `arm64-v8a` and `armeabi-v7a`.
- **It works after R8:** on an emulator, sign in to the [mock server](../../../docs/mock-server.md), see Home with its pictures, and play something. `adb logcat -b crash` stays empty.
- **It updates:** do that sign-in with the last release, then install the new one over it with `adb install -r`. The user is still signed in.

Done when every point has passed for both apps. When one fails, the draft stays a draft, and the user hears what is wrong.

## 5. Publish it

Replace the generated notes with ones for the people who use the app:

- What is new and what was fixed since the last release, in their words. Leave out what they cannot notice, such as refactors and CI.
- Which file is for what: `ephyra-tv-…` for Android TV, `ephyra-mobile-…` for phones and tablets, both from Android 12.
- What to know before updating, and what was not tested or measured.

Then publish, and read it back:

```bash
gh release edit v0.1.0-beta.2 --notes-file <file> --draft=false
gh release view v0.1.0-beta.2
```

Done when it is no draft, is a pre-release only if its version has `-`, and has both APKs. Give the user the link, and say what was not tested.

## The nightly

CI replaces the pre-release `nightly` once a day, when `main` has changed and its CI has passed. To have one sooner:

- **On GitHub:** `gh workflow run nightly.yml`. It takes 15 to 20 minutes.
- **On this computer:** `release/release.sh nightly`, from a clean commit, also of a branch. It takes about a minute and prints where both APKs are.

Install it with `adb -s <device> install --user 0 -r <apk>`, next to the stable app. Its key has the SHA-256 digest `a6e144693c2146196061b1729ba139b6418b7a37a92dbac52e4e43875c82ebf5`.

When CI lacks the key, the user gives it the one on their computer:

```bash
base64 -i ~/ephyra-nightly.jks | gh secret set NIGHTLY_KEYSTORE
security find-generic-password -a ephyra -s "Ephyra nightly key" -w | tr -d '\n' | gh secret set NIGHTLY_KEYSTORE_PASSWORD
```

`release.sh stable` builds the stable apps in the same way, to install by hand. It does not release them on GitHub.
