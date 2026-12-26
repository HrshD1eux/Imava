# F-Droid App Inclusion & Reproducible Build Checklist

A battle-tested pre-submission checklist and step-by-step workflow for submitting Android apps to **F-Droid** (`fdroid/fdroiddata`), distilled from real CI failures, scanner checks, APK inspections, and maintainer reviews.

---

## Quick Golden Rules (Read First)

1. **Wait for repository age (>= 3 months):** F-Droid rejects brand-new repos unless the public commit history satisfies their inclusion age policy.
2. **Set up Reproducible Builds BEFORE first merge:** If you do not configure `Binaries` + `AllowedAPKSigningKeys` during initial inclusion, F-Droid permanently signs your app with F-Droid's own key and users can **never** cross-update between GitHub Releases and F-Droid without uninstalling.
3. **Never touch `fdroiddata` YAML via browser text editors on Windows:** Pasting into GitLab Web UI injects `CRLF` (`\r\n`) and drops the trailing newline (`\n`), breaking `fdroid rewritemeta`, `fdroid lint`, and `fdroid build`. Always generate the `.yml` in binary mode with LF endings (`\n`) and trailing `\n`.
4. **Never submit credit cards for GitLab fork CI:** GitLab blocks unverified forks with `0 jobs / Verify your identity to run this pipeline`. Per F-Droid's MR template, do not pay or enter a credit card — ask a maintainer on the MR to trigger upstream CI.
5. **Do not push new tags casually while your MR is in `review-requested`:** Every new release while waiting requires updating `metadata/<appId>.yml` and asking a maintainer to re-run CI.

---

## Phase 1: Pre-Submission App & Repo Checklist

Verify **every box** in your app repo **before** creating your F-Droid target release tag:

### A. Licensing & Pure-FOSS Dependencies
- [ ] Root `LICENSE` matches a valid SPDX identifier (e.g., `GPL-3.0-or-later`).
- [ ] Zero Google Play Services (`com.google.android.gms`), Firebase, ML Kit, proprietary analytics, crash reporters, or closed binary blobs.
- [ ] `gradle/wrapper/gradle-wrapper.properties` uses the **official** Gradle distribution URL with SHA-256 checksum (never third-party mirrors like Tencent/Aliyun):
  ```properties
  distributionUrl=https\://services.gradle.org/distributions/gradle-8.9-bin.zip
  distributionSha256Sum=<official-sha256>
  ```
- [ ] `settings.gradle.kts` keeps repositories minimal (`google()`, `mavenCentral()`). If any FOSS library only exists on JitPack (e.g., `cz.adaptech.tesseract4android`), scope it strictly:
  ```kotlin
  maven {
      url = uri("https://jitpack.io")
      content {
          includeGroup("com.example.group")
      }
  }
  ```

### B. Disable Google Encrypted Metadata (`dependenciesInfo`)
- [ ] Disabled in `app/build.gradle.kts` inside `android { ... }`:
  ```kotlin
  dependenciesInfo {
      includeInApk = false
      includeInBundle = false
  }
  ```
  *Why:* Without this, AGP embeds encrypted `DependencyInfoBlock` (`0x504B4453` / `SDPK`) bytes inside release APKs, which fails F-Droid's scanner immediately.

### C. Distribution Product Flavors (`github` vs `fdroid`)
F-Droid forbids `REQUEST_INSTALL_PACKAGES` and self-updating APK downloaders for normal apps. Split flavors so GitHub users keep in-app updates while F-Droid builds stay compliant:
- [ ] `productFlavors` configured in `app/build.gradle.kts`:
  ```kotlin
  flavorDimensions += "distribution"
  productFlavors {
      create("github") {
          dimension = "distribution"
          isDefault = true
          buildConfigField("boolean", "ENABLE_IN_APP_UPDATER", "true")
      }
      create("fdroid") {
          dimension = "distribution"
          buildConfigField("boolean", "ENABLE_IN_APP_UPDATER", "false")
      }
  }
  ```
- [ ] `<uses-permission android:name="android.permission.REQUEST_INSTALL_PACKAGES" />` removed from `app/src/main/AndroidManifest.xml` and placed **only** in `app/src/github/AndroidManifest.xml`.
- [ ] All self-updater UI ("Check for Updates" button, download progress UI, install dialogs), startup checks, periodic `WorkManager` update workers (explicitly cancelled on `fdroid`), and in-app permissions descriptions are gated behind `if (BuildConfig.ENABLE_IN_APP_UPDATER)`.
- [ ] CI workflows (`.github/workflows/*.yml`) and `README.md` updated from ambiguous `testDebugUnitTest` / `compileDebugKotlin` to flavor-qualified tasks (`testGithubDebugUnitTest`, `testFdroidDebugUnitTest`, `assembleGithubRelease`, `assembleFdroidRelease`).

### D. Permissions, Network Calls & Security Audits
Expect F-Droid reviewers to check `INTERNET` and every `check apk` Report warning:
- [ ] **Audit every `INTERNET` call site:** If the app is marketed as offline-first, document every single network feature cleanly.
  - Zero background telemetry, version checks (in `fdroid`), or silent external lookups.
  - Gate any optional external API (e.g., OpenStreetMap Nominatim reverse geocoding, OCR `traineddata` downloads) behind explicit user actions/toggles — avoid firing internet requests automatically when opening offline screens.
- [ ] **Avoid global `android:usesCleartextTraffic="true"`:** Use a scoped `res/xml/network_security_config.xml` (only allowing cleartext if needed for local LAN HTTP / user-configured NAS), or document why cleartext is needed to avoid `Cleartext Traffic Permitted` (`major`) flags in `check apk`.
- [ ] **Special permissions (`MANAGE_EXTERNAL_STORAGE`, etc.):** Keep opt-in only (not required on startup) and explain clearly.
- [ ] **Native `.so` APK size (`abi_size`):** If native libraries make the universal APK huge (e.g., >35–40 MB across 4 ABIs), consider `splits.abi` per-ABI APKs.

### E. Fastlane Metadata & Documentation Honesty
F-Droid reads store info directly from your upstream repo under `fastlane/metadata/android/en-US/`:
- [ ] `title.txt` matches your exact Android launcher name (`app_name`) — F-Droid displays `title.txt`, not `AndroidManifest.xml`.
- [ ] `short_description.txt` (`<= 80` chars, single concise summary).
- [ ] `full_description.txt` (`<= 4000` chars, honest feature overview).
- [ ] `changelogs/<versionCode>.txt` (`<= 500` chars, pure LF).
- [ ] `images/icon.png` present (square launcher icon).
- [ ] `images/phoneScreenshots/*.png` up to date with clean PNGs matching current UI.
- [ ] `README.md`, `FEATURES.md`, and changelogs contain **zero inaccurate or unimplemented claims** (`minSdk`, encryption passes, map/cloud features, permissions).

---

## Phase 2: Reproducible Builds & Dual-Flavor Release Setup

### A. Keystore Safety & Git Hygiene
- [ ] `.gitignore` ignores `*.jks`, `*.keystore`, `keystore.properties`, and `*.apk` so signing files never leak and AGP's `META-INF/version-control-info.textproto` matches F-Droid's clean checkout (`revision` exact match, zero `dirty: true`).
- [ ] Release keystore (`.jks`) + `keystore.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`) backed up offline in at least two secure places (e.g., encrypted USB drive + password manager attachment).
- [ ] Extract your 64-char lowercase SHA-256 signing key fingerprint (`AllowedAPKSigningKeys`):
  ```powershell
  apksigner verify --print-certs your-signed-release.apk
  ```
  Copy `Signer #1 certificate SHA-256 digest` (remove any colons if using `keytool`, keep 64 lowercase hex chars).

### B. GitHub Actions Release Workflow
- [ ] `.github/workflows/android.yml` builds **both** signed APKs when release keystore secrets exist:
  1. `App-v${VERSION_NAME}.apk` (`assembleGithubRelease`) — uploaded **first**
  2. `App-v${VERSION_NAME}_fdroid.apk` (`assembleFdroidRelease`) — uploaded **second**
  *(Naming note: `_fdroid.apk` sorts after `.apk` in ASCII (`'.'` = 46 < `'_'` = 95), preventing older GitHub in-app updaters from picking the `fdroid` APK by accident.)*
- [ ] Your in-app `AppUpdateManager` filters out `*fdroid*` asset filenames when selecting the GitHub update APK.
- [ ] CI creates the `v<versionName>` git tag pointing to the exact tested commit without mutating tracked files afterwards.

### C. Local Pre-Release Verification Gate
Run after final edits (adjust flavor/script names per repo):

```powershell
# 1. Verify Fastlane metadata lengths & LF line endings
python -c "
crlf = bytes([13, 10])
for p in ['fastlane/metadata/android/en-US/title.txt', 'fastlane/metadata/android/en-US/short_description.txt', 'fastlane/metadata/android/en-US/full_description.txt']:
    b = open(p, 'rb').read()
    print(p, 'chars=', len(b.decode('utf-8').strip()), 'crlf=', b.count(crlf))
"

# 2. Run localization / What's New checks + flavor unit tests + release builds
./gradlew compileGithubDebugKotlin compileFdroidDebugKotlin testGithubDebugUnitTest testFdroidDebugUnitTest assembleGithubRelease assembleFdroidRelease --console=plain

# 3. Verify built fdroid APK has zero DependencyInfoBlock (SDPK) and zero REQUEST_INSTALL_PACKAGES
python -c "
import zipfile
apk = 'app/build/outputs/apk/fdroid/release/app-fdroid-release.apk'
data = open(apk, 'rb').read()
with zipfile.ZipFile(apk) as z:
    mf = z.read('AndroidManifest.xml')
    print('bytes=', len(data), 'has_SDPK=', (b'SDPK' in data), 'req_u8=', (b'REQUEST_INSTALL_PACKAGES' in mf), 'req_u16=', ('REQUEST_INSTALL_PACKAGES'.encode('utf-16le') in mf))
"
```

- [ ] Push to GitHub `main`, wait for GitHub Actions to finish, and verify **both** `.apk` assets exist on the GitHub Release page (`v<versionName>`).

---

## Phase 3: Create the `fdroiddata` Metadata File

### Strict Schema & Formatting Rules
- Put the file at `metadata/<applicationId>.yml` (exact package ID).
- Use **pure LF (`\n`)** line endings and **include a trailing newline (`\n`)** after the last line.
- Do **NOT** add `Summary:`, `Description:`, `AutoName:` (unless `title.txt` differs/missing), or `# comments`.
- Use categories strictly from `https://gitlab.com/fdroid/fdroiddata/-/raw/master/config/categories.yml`.
- Set `commit:` to the **full 40-character commit SHA** of the release tag (never use a branch or tag name).
- Set **`AutoUpdateMode: Version`** (not `Version v%v`, which fails `schemas/metadata.json` when `UpdateCheckMode: Tags` is used).
- Keep `CurrentVersion` and `CurrentVersionCode` identical to your `Builds` entry (latest version only).
- Follow exact `fdroidserver/metadata.py` key order:

```yaml
Categories:
  - <Category 1>
  - <Category 2>
License: GPL-3.0-or-later
AuthorName: Harsh Pahal (HrshD1eux)
AuthorEmail: HrshD1eux@proton.me
AuthorWebSite: https://github.com/HrshD1eux
WebSite: https://<website>
SourceCode: https://github.com/HrshD1eux/<Repo>
IssueTracker: https://github.com/HrshD1eux/<Repo>/issues
Changelog: https://github.com/HrshD1eux/<Repo>/releases

RepoType: git
Repo: https://github.com/HrshD1eux/<Repo>.git
Binaries: https://github.com/HrshD1eux/<Repo>/releases/download/v%v/<App>-v%v_fdroid.apk

Builds:
  - versionName: <1.x.y>
    versionCode: <N>
    commit: <40-char-full-git-commit-sha>
    subdir: app
    gradle:
      - fdroid

AllowedAPKSigningKeys: <64-char-lowercase-sha256-cert>

AutoUpdateMode: Version
UpdateCheckMode: Tags
CurrentVersion: <1.x.y>
CurrentVersionCode: <N>
```

---

## Phase 4: Step-by-Step GitLab `fdroiddata` Submission Workflow

1. **Check / Open RFP First (Recommended):**
   - Search `https://gitlab.com/fdroid/rfp/-/issues` for your app. Having an RFP issue lets you link `Closes rfp#<id>` in the MR.
2. **Fork & Sync `fdroid/fdroiddata`:**
   - Open `https://gitlab.com/<user>/fdroiddata` and click **Update fork** so `master` is current.
3. **Create a Fresh Branch & Clean LF Commit (via Git CLI — avoid browser editors on Windows):**
   ```powershell
   # Run in a separate temporary folder outside your app repo
   git clone --depth 1 https://gitlab.com/fdroid/fdroiddata.git fdroiddata-mr
   cd fdroiddata-mr
   git remote add fork https://gitlab.com/<user>/fdroiddata.git
   git checkout -b add-<app-slug>

   # Generate metadata/<appId>.yml in binary mode (pure LF + trailing \n)
   python -c '
   content = """<PASTE YAML HERE>""".replace("\r\n", "\n")
   with open("metadata/<appId>.yml", "wb") as f:
       f.write(content.encode("utf-8"))
   '

   git status -sb
   git add metadata/<appId>.yml
   git commit -m "Add <appId> (v<versionName>)"
   git push -u fork add-<app-slug>
   ```
4. **Open ONE Merge Request (`fork:add-<app-slug>` -> `fdroid/fdroiddata:master`):**
   - **Title:** `New app: <Exact App Name matching title.txt>`
   - Fill out **every item** in F-Droid's `TEMPLATE FOR NEW APP INCLUSION` honestly:
     - Abstract + key differentiators vs similar F-Droid apps + link to Fastlane screenshots
     - Check `[x]` only for verified items; explain any nuance upfront (e.g., APK size / optional network features)
     - Include `Closes rfp#<id>` (or remove line if no RFP) and keep `/label New App` at the bottom
   - **Merge options:** Check **Delete source branch when merge request is accepted**.
   - **Contribution:** **Check "Allow commits from members who can merge to the target branch"** (critical so maintainers can rebase or run quick fixes).
   - Check the **Changes** tab: confirm **only** `metadata/<appId>.yml` is modified with clean LF endings.
5. **Handle GitLab Fork CI (`0 jobs / Verify your identity`):**
   - When your fork pipeline fails immediately with `0 jobs`, leave the MR open and post a short comment explaining you hit GitLab's runner verification wall and asking a maintainer to trigger the upstream CI pipeline.
6. **Verify Upstream CI Jobs (`9/9`) & `Reports` Tab:**
   - Check every job passes: `check source code`, `schema validation`, `tools check scripts`, `fdroid rewritemeta`, `fdroid lint`, `git redirect`, `checkupdates`, `fdroid build`, and `check apk`.
   - Open `fdroid build`'s log and verify it shows:
     - `compared built binary to supplied reference binary successfully`
     - `supplied reference binary has allowed signer <your-64-char-sha256>`
   - Proactively explain any `major`/`minor` items shown in the MR **Reports** tab.
7. **Final Queue (`review-requested`):**
   - Once pre-review passes, a maintainer adds `review-requested` (and `reproducible-builds`).
   - To speed up queue review, test 1–2 other open [`review-requested`](https://gitlab.com/fdroid/fdroiddata/-/merge_requests/?sort=created_asc&state=opened&label_name%5B%5D=review-requested) MRs per F-Droid's [Reviewing new apps](https://gitlab.com/fdroid/wiki/-/wikis/Tips-for-fdroiddata-contributors/Reviewing-new-apps) guide.
   - Wait **~2–5 days after merge** for F-Droid's production buildserver to publish the app live.
