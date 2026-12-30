# Dhanora Android

Capture, verify and review supplier bills in English or Marathi. The app ID is `com.vedant.dhanora`. The [Dhanora web repository](https://github.com/VedantKawade3/Dhanora) owns the shared sandbox backend and simulated payments.

## Review the Android app

**Caffeine++ · Incursion 2027 · RP-1** · [Python API and web dashboard](https://github.com/VedantKawade3/Dhanora)

| Mode | What to try | What it demonstrates |
| --- | --- | --- |
| Local demo | Add bill → Demo samples, then submit 01 through 06 in order | A stored synthetic week, local receipts, review and Marathi navigation. The app replays packaged outcomes for recognized files. |
| Connected shop | Enter the shop HTTPS origin and your own sandbox credential, then upload a document | Shared OCR, verification, order balances, reserve checks, review decisions and receipts. |
| Connected simulation | Run the week or all scenarios and save the report | A separate test ledger. The seven labelled documents have order matches, approval compliance and unsafe approvals. An optional manual count is self-reported. |

In a connected bill, **Agent checks** shows the recorded read, retries, model outcome when applicable and quoted evidence. A matching AI suggestion still requires review. An order's allocated balance includes reservations. A projected cash shortfall shows how much can safely be paid at the time of the check. Reopening a bill may show a prior decision snapshot. The server rechecks eligibility on approval.

### Test on a disposable device

For the device test, use a clean English Android emulator or a dedicated test profile with no saved drafts. The ledger test checks repeated submissions and changed-account protection with isolated preferences. The interface test opens Add bill, selects the packaged grocery image, submits it in local mode and verifies the sandbox receipt, paid status and ₹18,500 amount. The interface test writes a synthetic bill to local app storage.

```sh
sh gradlew :app:connectedDebugAndroidTest
```

The ledger and receipt tests both passed on an Android 11 emulator (API 30) with the installed debug APK. They use stored sample outcomes. See [live invoice vision](#live-vision-integration-test) for the connected model tests.

Before distributing, check app launch, camera permission, document selection, Marathi labels, rotation, offline recovery and export on the target hardware. Do not install an APK signed with a different key over an existing installation containing local-only data.

## Build

Use JDK 25, the checked-in Gradle 9.6.0 wrapper, Android Gradle Plugin 9.5.3, Kotlin Compose plugin 2.2.10, Android SDK 37.0 and Build Tools 36.0.0. The minimum Android version is API 24. Install the SDK components with Android Studio's SDK Manager and point Android Studio or `ANDROID_HOME` to that SDK.

```sh
sh gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. Install it with `adb install -r app/build/outputs/apk/debug/app-debug.apk` or run the debug app from Android Studio.

## Verify against the web backend

The shared backend is Python 3.12 FastAPI. Use JDK 25, Android SDK 37, OpenSSL, curl and Node 24 for the browser build and test launcher. Set JAVA_HOME. With the two repositories in sibling folders, run these commands from the Android root.

```sh
cd ../Dhanora
python3.12 -m venv .venv
. .venv/bin/activate
python -m pip install -r requirements.txt
npm ci
npm run build
cd ../DhanoraAndroid
node scripts/verify-connected.mjs ../Dhanora
```

Set `JAVA_HOME` to the JDK. The runner starts the Python API and static web build on loopback HTTPS with a disposable shop database, token and certificate. It runs the Android JVM suite, including a Robolectric activity launch, sample receipt, offline replay and use of the Android network client against the web API. The standalone unit-test command skips the connected case when the disposable server is absent. The connected runner requires a POSIX shell and uses the repository Gradle wrapper by default.

## Local demo

Open **Add bill** and select the samples in numeric order. For each selected file, tap **Submit bill**. You can also use the Android file picker with the documents under [samples](fixtures/dhanora/shared/samples/). The demo stores its own results locally and works offline. The grocery image and PDF represent the same bill. A different document can be kept as a draft until you choose to submit it in connected mode.

The baseline is two paid, two held and two blocked bills, with ₹32,500 paid and ₹17,500 remaining. After recording the baseline, open the Shinde Packaging hold, reject it, and check the audit entry. Switch to Marathi and reopen the same bill to compare its status, ID and amount.

## Multiple shops and web administration

Use the backend version with `/api/v1/shops` before installing the updated app. Open **Settings → Connection** with that HTTPS address. Use a private portfolio owner token to run several shops, or a token issued for just your shop from the website's **/admin → Shops → Shop access**. Keep administrator credentials on the web.

In connected mode tap **Switch shop** below the header or in the account menu. **Add shop** starts an empty ledger with your chosen demo suppliers, orders and weekly limit. Switching clears the conversation and selection. The last shop, draft and retry keys are scoped to the endpoint, credential and shop. The bearer token itself stays in memory. A pre-upgrade draft without an identified shop is not automatically attached to any new session.

**Refresh** reloads the active shop's message, payment pause, limit and suppliers. Administration also applies at the server when a bill is submitted or reviewed. A paused shop can still reject a held bill. Replacing or revoking a shop token ends that connection on the next authenticated request. The offline demo remains a separate Patil Kirana replay and does not receive server controls.

## Connected sandbox

In **Connection**, enter the web server's HTTPS origin or full `/api/v1` URL, plus a privately provisioned sandbox bearer token. The server must be reachable from the device and allow bearer authentication at that URL. The token is held in memory for the current app session, so reopen a session after a process restart. Local demo and connected drafts are stored separately, and a failed upload keeps its original request key. Use **Refresh** after returning to a connected session to see changes made in the web workspace.

Start the Python backend with a new local DHANORA_DB path and DATABASE_URL unset, use the same shop on both devices and compare the server-generated bill IDs, audit events and budget. Use a provider test or the built-in simulator. This app does not send real money.


## Ask Dhanora

Use the updated web backend with HTTPS and a synthetic sandbox session. On Overview or Budget tap **Ask Dhanora**. In offline demo mode this opens connection settings. Enter the backend origin and sandbox token, connect and return to Overview. The connected app shares the web ledger, document inference, risk checks, cash-flow projections and supplier-specific correction memory. The phone needs no model credentials.

Ask “Which bills need review?”, follow up with “Why?” and open a related bill. Try “Can I afford ₹5,000?” or “किती शिल्लक आहे?”. The read-only assistant can compare branches, summarize recent months, forecast cash and review current bills. Review or reject a payment in the bill itself. The conversation is held in memory and clears when the session changes. Offline sample bills remain separate.

The HTTPS test runner exercises the Compose assistant, the shared assistant endpoint, investigation routing, correction recall, and duplicate protection. Only use synthetic test data.

## Run both repositories locally

After the setup above, run this from the Android repository. Install pytest in the Python environment and set CHROMIUM_PATH to your Chromium or Chrome executable. The Android SDK needs platform 37.0 and build tools 36.0.0.

```sh
bash scripts/verify-round2.sh
```

The command runs the web build, SQLite suite, browser checks, benchmark, Android debug and test builds, lint and two separate HTTPS sessions. One session verifies invoice image handling with a fixed response. The other exercises the regular owner workflows. Each starts with a fresh sandbox. A failure stops the run. Results stay local. This works independently of GitHub Actions.

- Set TEST_DATABASE_URL to a **disposable loopback** PostgreSQL admin connection to also run the PostgreSQL gate. The test account must be able to create and drop databases.
- Add `--portable` only when the Robolectric native library is unavailable. This uses legacy graphics and omits the native logo pixel test. Normal CI keeps native graphics. If you have verified uninstrumented Android framework jars cached locally, point ROBOLECTRIC_FRAMEWORK_DIR to their directory.
- Add `--live-vision` to also check both clients against a running local model. A missing model fails that run. The fixed-response check never counts as a model run.
- For just the Android image protocol, run `node scripts/verify-connected.mjs ../Dhanora --protocol`. It accepts `--portable` too.
- The device tests above remain separate. The combined command never installs an app or changes device data. When GitHub-hosted runners are available, open **Actions → Verify Android → Run workflow** and select the device option to also run the receipt and ledger checks on a new API 35 emulator. This extra step is off by default.

## Live vision integration test

The installed app uses the vision model on the connected Python server. The offline sample viewer has no model. Use a trusted HTTPS API in **Connection** on a physical phone. The model key stays on the server.

For a repeatable local check, install both repositories as siblings. Set `JAVA_HOME` to JDK 25 and configure the Android SDK. From the **web** checkout with its Python environment active, run the following.

```sh
npm run build
python scripts/vision/local.py setup
python scripts/vision/local.py verify --android ../DhanoraAndroid
```

The [live vision guide](https://github.com/VedantKawade3/Dhanora#ai-and-safety-boundaries) covers model options and prerequisites. The default launcher verifies Qwen3-VL-2B-Instruct and its projector. Use `--model smolvlm` on both Python commands for SmolVLM-500M. The Android test drives the Compose upload and results screens in Robolectric over loopback HTTPS. Use `--portable` on the verify command for legacy JVM graphics when necessary.

To include the native app, start an unlocked disposable English emulator with no saved drafts. Append `--emulator emulator-5554` using its serial from `adb devices`. This installs the debug and instrumentation APKs and connects to a fresh shop over a temporary reverse port. Only the instrumentation process trusts the generated certificate. The release app and system certificates are unchanged. The device must have no personal data. The runner leaves the debug APKs installed.

The runner waits for the package manager, mounted private storage and an unlocked Android user before installation. Android can report boot completion while these services are restarting. It compares each installed APK with the local build using SHA-256. It reuses an exact match, installs a missing or changed build and verifies the installed bytes before instrumentation. Run `node --test scripts/vision-emulator.test.mjs` to exercise the readiness and digest checks without installing anything. A successful device run records the API level, architecture and both APK digests in `emulator-device.json`.

For a diagnostic on slow emulators, explicitly append `--emulator-headless` alongside `--emulator emulator-5554`. The installed APK imports both documents through its content provider, submits them through the real ViewModel over HTTPS, checks the saved evidence and tests the approval guard. This mode omits the activity and device screenshots. It records `installed-viewmodel` in the device report. The default device test records `installed-compose` and never falls back automatically. Both options retain the separate Chromium and JVM Compose runs when invoked through the Python launcher.

The Compose test hands a PDF and a PNG to the app’s document importer via content URIs, taps **Submit bill**, checks the suggested order and quote on screen, and reloads each bill over HTTPS. PO-101 needs approval. For the unrecognized PO-739 the test tries to approve it directly through the API and requires HTTP 422 with `po_mismatch`. Neither case can spend or reserve funds. Camera capture and the operating system file picker are outside this check.

The Python verification command also opens the Android shop in a fresh phone-sized Chromium session. It checks the same invoice IDs, evidence, response times and available actions without another upload. The `reopenedInBrowser` section of the report records which Android bills passed this comparison.

A complete run saves `verified.json`, per-client evidence and browser screenshots under `.data/vision/<timestamp>` in the web checkout. Robolectric with native graphics also saves `android-*.png` from the Compose dialog. Portable mode skips those captures. The standard emulator run adds `emulator-*.png` from the installed APK. The verification fails on a skipped test, unexpected payment, mismatched reference or absent generation. A separate, manually started llama.cpp endpoint can be tested with `node scripts/verify-connected.mjs ../Dhanora --live-vision` from the Android root. Only the pinned launcher checks model hashes and server counters.

The installed ViewModel test passed on an Android 9 emulator (API 28) with both pinned models. The installed Compose test passed on an Android 11 emulator (API 30) with Qwen3-VL-2B-Instruct and SmolVLM-500M-Instruct. Both bills stayed on hold in each shop. The installed APK digests matched the build outputs. A separate Compose test used Robolectric native graphics on API 35. The recorded runs include decisions, server counters and the invoices reopened in the browser.

## Operations and simulation

In connected mode, open Operations from Home. Scroll the section strip horizontally to see the tools available for your role. The server applies the same permissions and checks as the web UI. Activity, Inbox, Alerts, Cash plan, Payment log, Suppliers, Orders, Recurring, Inventory, Policies, Team, Branches and Support depend on your account. A supplier account opens a restricted upload portal. Use a shop-scoped token or a Team username, password and authenticator code. Recovery requires the original authenticator for the next login.

Select Simulation to run a single scenario, one week or all 12 cases. Tap each decision to read the evidence and agent findings. Save the JSON report or export the payment log with the Android document picker. The simulation uses a disposable server ledger.

The upload screen accepts one PDF, JPEG or PNG up to 4 MB. For a delayed submission, Queue for review retries one app-private draft while the app is open and connected to the same shop. A successful inbox upload requires review. Check the payment log before retrying a direct submission. Use View highlighted evidence to open an annotated copy where supported. A local viewer is required. Dictation requires Android 12 or later, on-device speech support, microphone permission and the installed language. Text input remains available.

Connect to the matching Python API over HTTPS. It can run on your own machine behind a trusted HTTPS proxy with the vision model on loopback, or alongside the static UI on Vercel for non-commercial testing. The phone uses HTTPS and does not need database passwords, mail keys or model secrets. Installing a debug APK from a different signing key can fail. Back up any local-only demo work before changing installations. Use a separately signed release build for distribution.
