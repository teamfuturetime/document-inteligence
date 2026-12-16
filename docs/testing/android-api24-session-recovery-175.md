# API24 transport/recovery packet — #175

Use a fresh clean main/task checkout, pinned JDK/Gradle/SDK/build tools, synthetic fixtures and
explicit disposable AVD identity. Never use an arbitrary connected device or existing user runtime.

## Preparation

1. Pin SHA/clean status and archive source/tool/image/input/model digests. Check minSdk24 and
   image ABI/host compatibility from the actual SDK catalog; an ARM64API24 image exists but boot must be measured.
2. Boot the named AOSPAPI24ranchu emulator, verify `ro.build.version.sdk=24`, ABI and boot completion.
   Keep Enforcing SELinux. Record settings/OUTPUT firewall and adbd identity before tests.
3. Build debug/unsigned-release, lintDebug/lintRelease, JVM and instrumentation APKs. Install only
   these task APKs. Backend fixture `backend/tests/android_session_server.py` binds loopback;
   use new runtime directories,18096unconfigured session/queued +18098realTesseract with pinned models.
4. Check the current source/test/runner delta before reusing a previous packet. #121API36 PASS is not API24 execution.

## Run

From repository root, with task-specific paths filled in:

```sh
python android/tools/run_api24_recovery.py \
  --adb /path/to/sdk/platform-tools/adb --serial emulator-5586 \
  --avd docintel175api24 --expected-tests 48 --evidence /private/task/api24-final

python android/tools/verify_process_death.py \
  --adb /path/to/sdk/platform-tools/adb --serial emulator-5586 \
  --avd docintel175api24 --expected-api 24 \
  --runtime /private/task/native-runtime --evidence /private/task/process-death-api24.json
```

The network host runner permits actualAPI24/ranchu/explicit named emulator only. It temporarily
uses root adbd on that disposable AOSP image and owns only the appUID→10.0.2.2:18098 REJECTrule.
It acknowledges nonce/stage through private cache files, verifies installed rule and exact rollback,
then restores adbd identity. Do not replace this with instrumentation `su` or SELinux permissive mode.
Wrong API/AVD/device, malformed requests, count mismatch/zero tests, skipped cases and failed
restoration fail closed. Raw orchestration controls must not be presented as production functionality.

API36 uses the same selected18classes with direct `am instrument -w -r -e class ...` and no
`expected_api` override; defaultguard36 and original connectivity controls remain. Use a separate AVD/DB.
Process-death driver also defaults36; API24 always requires `--expected-api 24`.

## Required observations

Keep ten IDs B01/S01/S02/S03/U01/U02/U03/N01/O01/P01 and their roles from #121. Native results
must include cookie/CSRF/expiry/revoke/owner, rawPNG+JPEG/hash/retry, deadline/cancel/cleanup,
lost202/explicitretry, actualprePOST/knownGETonly denial and staleAACK/401. P01 requires real host
force-stop/newPID, RAM clear, unchanged selected-doc fingerprint/globalcounts and no-replay;
its2second window is not an unlimited guarantee.

JPEG comes from controlled test-provider encoding of the bundled syntheticPNG, not system-picker
acceptance. Keep actual/cooperatively controlled/provider/HTTP/JVM roles. Do not combine overlapping
subsets or two OS runs into unique totals. Full UI/fallback/DocumentsUI matrix belongs to #176.

## Handoff

Save original AndroidJUnitRunner status logs, parsed unique-method summaries, original JVM/backendXML,
command/source/API receipts, host-network events, P01s, model metadata/input bytes and cleanup.
Verify actualAPI equals expectedAPI in canonical receipts; retain superseded/failed attempts with clear labels.
Produce a path/size/SHA256manifest and verify ZIPCRC/all entries. No raw DB/APK/model/userdata in Git
or public upload. Reviewer Tuấn must receive and inspect raw; request/CI/hash publication is not receipt or approval.

Keep issue open until independent review/integration. CI/build and the scoped transport packet do not
certify wholeAndroidUI, API25, realdevices, TalkBack, humanQA, OCRquality or productionrelease.
