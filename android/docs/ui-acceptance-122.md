# Reproduce Issue122 UI acceptance

Refs [baseline](../../docs/testing/android-ui-122-baseline.md) and
[37-case mapping](../../docs/testing/android-ui-122-matrix.md).
Production is frozen main cca2a658; record the actual test-branch commit and dirty state separately.
Use existing JBR21/SDK36/build-tools35/Gradle8.13 and a dedicated API36 x86_64 AVD.
Do not reuse a user database, AVD or account. Do not install/upgrade models/dependencies to pass.

## Native prerequisites

Start `backend/tests/android_session_server.py` twice with an existing locked backend interpreter
and process-local `PYTHONPATH=<checkout>/backend/src;<checkout>/pipeline/src`:

- Session-only fixture: new runtime, loopback port18096. Health200; provider-unconfigured readiness503 is intentional.
- Native OCR fixture: different new runtime, loopback port18098, `--tesseract` and `--tessdata` pointing to verified pinned local assets. Require health/readiness200.

The app uses emulator host10.0.2.2 and Originhttp://localhost:5173. Synthetic alpha/beta accounts
come from this test-only fixture. No production auth/API change. Check model SHA against lock,
device API/ABI/hardware and actual MediaProvider/DocumentsUI packages before instrumentation.

## Commands from android/

```powershell
.\gradlew.bat --offline --no-daemon --console=plain :app:assembleDebug :app:assembleRelease :app:lintDebug :app:lintRelease :app:testDebugUnitTest :app:assembleDebugAndroidTest
$env:ANDROID_SERIAL = '<owned-emulator-serial>'
.\gradlew.bat --offline --no-daemon --console=plain :app:connectedDebugAndroidTest '-Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true'
```

The full suite contains existing integrated tests plus Issue122 supplements. Focused selection
uses `-Pandroid.testInstrumentationRunnerArguments.class=<class-or-class#method>`.
Never sum focused runs with the full suite. Never call Android CI compilation native execution.

PostIntegrationPickerTest seeds only task-created synthetic MediaStore rows. JPEG is encoded from
the existing synthetic PNG asset on-device; capture its actual SHA/size instead of assuming the
Pillow-prepared JPEG is identical. The test observes the real MediaProvider window, selects via
accessibility actions and checks returned grant bytes/MIME/hash plus independently decoded pixels.
Cancel/replace/clear/rotation/recreation are actual UI cases. Permission/input-error providers are
separate controlled tests inherited from main. No broad-storage permission is added.

PostIntegrationReviewValuesTest is native OCR/API supplement for saved null/empty/unreviewed/
omission/integer0; existing native UI tests prove delete/save/reload and required-invalid confirmation.
PostIntegrationCasEvidenceTest adds history snapshots around rotation, real stale-save409,
keep-local/read-only refresh and explicit save. Existing native owner/lifecycle tests remain unchanged.
PostIntegrationUiSmokeTest adds rendered portrait/landscape/review and real DocumentsUI captures;
NativeDocumentsUiTest separately proves actual Save bytes/SHA/revision/0/logout retention.

## Evidence and font smoke

UiAcceptanceArtifacts captures app windows only after a committed render frame via PixelCopy;
system windows use UiAutomation. Each stage writes PNG, UTF-8 hierarchy XML and typed JSON under
the target app cache `issue122/`. This is automated evidence, not human QA or TalkBack conformance.
Retain the installed APKs until task-owned artifacts have been copied out:

```powershell
adb -s '<owned-emulator-serial>' exec-out run-as vn.edu.docintel.android tar -C cache -cf - issue122
```

Capture stdout as binary using subprocess/file APIs, not PowerShell5 text redirection. Preserve
each attempt in its own host directory. Clear only this task's copied app cache before a new attempt;
do not treat leftover stage files from previous runs as fresh evidence.

Record font_scale/accelerometer_rotation/user_rotation before any change. On this dedicated AVD,
set font_scale1.3, run PostIntegrationPickerTest, PostIntegrationUiSmokeTest and NativeDocumentsUiTest
without changing deadlines/assertions, capture API-reported font scale and screenshots, then restore
the exact settings in finally. Verify task network rules, MediaStore cleanup and process ownership.

## Packet integrity and handoff

Keep the original prepared37-row packet immutable and write fresh results separately. Each row
keeps its original ID and declares PASS/FAIL/PENDING/NOT_RUN, actual/controlled evidence role and
existing artifact path/SHA. Run `scripts/check_ui_acceptance_packet.py <packet.json>` with the
same interpreter. It is read-only: COMPLETE_REFERENCES verifies membership/digest bytes only,
not native correctness, source execution authenticity or reviewer approval. Invalid inputs exit2;
incomplete/failed packets exit1. Fourteen synthetic controls test these boundaries.

For Python repository checks always point PYTHONPATH to this checkout: an interpreter's editable
install can otherwise resolve `docintel.config.ROOT` to an old checkout. Log ROOT as well as SHA.
Run Ruff/format/contracts/data/repository checks per AGENTS.md; fixture evaluation is a contract
test, not OCR accuracy. Keep failed attempts and setup mistakes with their correction and attribution.

Only task-owned processes/files are cleaned up; do not stop a shared ADB server. Compare #121's
SHA/delta before #100 aggregation. Request congtri2103 review; do not self-approve, merge or close122.
