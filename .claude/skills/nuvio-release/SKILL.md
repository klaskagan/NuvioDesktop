---
name: nuvio-release
description: Routine for building NuvioDesktop for use outside the review launch, only when the user asks for it. Covers installing a release build on this Mac ("install it", "put the new build on my Mac"), a Windows test MSI for the VM ("build it for Windows", "test on Windows"), notarized macOS DMGs, the desktop version bump, and why the GitHub "Build Desktop Release" workflow is not used on this fork. Never start it on your own after a change: the review launch (nuvio-review-launch) is the default way to show work.
---

# Releasing Nuvio Desktop

Each section matches a section of the Notion page **Nuvio Runbook**
(https://app.notion.com/p/42b8c0df653b817e8ab2dd1404278cec), the user's own copy of these
steps. When a command changes, change it in both places.

Everything here runs only on the user's request in chat: replacing the installed app,
force-pushing the test branch and packaging DMGs are not part of finishing a task
(AGENTS.md: no `.app` or DMG unless asked, never replace the installed app unasked).
The work being built should be merged first (nuvio-land), unless the user names a branch.

## Which one

| The user asks for | Section |
|---|---|
| The new build on this Mac, "install it", "update my Nuvio" | 1. Install on this Mac |
| Try it on Windows, the VM, an MSI | 2. Windows test build |
| DMGs to share, notarized builds | 3. macOS DMGs |
| A new version number | 4. Version bump |
| A public GitHub release | 5. GitHub releases |
| A Linux build | the `home-server` skill (builds and tests on macbook-server) |

## 1. Install on this Mac

Builds the release `Nuvio.app` from the checkout and replaces `/Applications/Nuvio.app`.
Ad-hoc signed, not notarized: for this Mac only. This Mac is Intel (x86_64). About 1 to 5 min.

1. In the main checkout on `nuvio-redesign` (or the branch the user named), clean status.
2. Build and sign:
   ```bash
   scripts/gradle-locked.sh :composeApp:signLocalReleaseMacosApp -Pcompose.desktop.packaging.checkJdkVendor=false
   ```
3. Say that Nuvio will quit, then quit it:
   ```bash
   osascript -e 'tell application id "com.nuvio.media.desktop" to quit'
   ```
4. Swap the app. No backup is kept (the user's rule, 12 Dec 2026):
   ```bash
   rm -rf /Applications/Nuvio.app && ditto composeApp/build/compose/binaries/main-release/app/Nuvio.app /Applications/Nuvio.app && open /Applications/Nuvio.app
   ```
5. Confirm it runs (`pgrep -f /Applications/Nuvio.app`) and report the commit it was built from.

If it does not open: `codesign --verify --deep /Applications/Nuvio.app`, then run steps 2 and 4
again. Never keep or create copies of old builds, DMGs or "Nuvio 2.app". Delete only the exact
paths you built.

## 2. Windows test build

An unsigned Windows x64 MSI built on GitHub (`.github/workflows/windows-test-build.yml`) from
the branch pushed to the throwaway branch `windows-test-build`. Nothing is published, and the
MSI artifact expires after 1 day. Pushing is outward-facing: do it only when the user asked
for a Windows build in this conversation.

1. Push (force is right here: the branch only triggers the build):
   ```bash
   git push --force origin nuvio-redesign:windows-test-build
   ```
   Another branch: `git push --force origin <branch>:windows-test-build`.
2. Watch the run in the background (about 15 to 25 min):
   ```bash
   ~/.local/bin/gh run list -R klaskagan/NuvioDesktop -w windows-test-build.yml -L 1
   ```
   then `~/.local/bin/gh run watch <id> -R klaskagan/NuvioDesktop --exit-status` with
   `run_in_background`.
3. Download:
   ```bash
   ~/.local/bin/gh run download --repo klaskagan/NuvioDesktop -n nuvio-windows-test-msi -D ~/Downloads/Nuvio-Windows
   ```
4. Installing and testing in the VM "Windows 11 Nuvio" (VMware Fusion) is the user's step
   unless they ask you to drive it: see the memory note on the Windows VM for how computer use
   works there. Test with a test profile: the VM's real account syncs.

Failures: a missing `NUVIO_DESKTOP_LOCAL_PROPERTIES_BASE64` secret (ask the user before
setting a secret), errors under `native/windows` (Windows-only code macOS never compiles: a
real bug, fix it in a worktree), `could not read Password` (`gh auth setup-git`).

## 3. macOS DMGs

Only when the user asks for DMGs. `scripts/build-macos-release-dmgs.sh` builds the arm64
and x86_64 DMGs. `--notarize` (the default) needs the Apple signing identity and notary
credentials, so check `--help` and ask which the user wants. `--package-only` signs without
notarizing. Output goes under `composeApp/build/`: give the user the paths, keep no other copies.

## 4. Version bump

The desktop version lives in `composeApp/Configuration/DesktopVersion.properties`
(`VERSION_NAME`, `VERSION_CODE`). Change it only when the user asks, with
`./scripts/set-version.sh --desktop <version> --desktop-code <code>` (`--show` prints the
current values, `--dry-run` previews). The GitHub release workflow requires the bump to be the
last app change before a release. Local installs and Windows test builds do not need a bump.

## 5. GitHub releases

`.github/workflows/desktop-release.yml` ("Build Desktop Release": build-only, dry-run, draft,
publish) is upstream's public release pipeline. It is not set up on this fork: the only run
(3 Dec 2026) stopped at "Missing required desktop release values" (no Sentry secrets, no Apple
signing secrets). Do not dispatch it. If the user wants public releases, say what it needs
(repository secrets for Sentry and Apple signing and notarization, a version bump as the last
change) and let them decide.

## After any of these

- New or changed reusable command: update its Runbook section and this skill together.
- Report what was built (commit, branch), where it is, and anything not verified.
