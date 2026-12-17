# API24 font restoration and owner observation — G03

Run the existing six font methods on a clean, owned API24 AVD with separate SQLite/backends. Save exact raw font_scale/accelerometer_rotation/user_rotation before mutation, confirm effective in-app font1.3 in native artifact metadata, stop the media driver gracefully and verify its receipt before collecting artifacts. A fresh installed app may not have a cache directory yet; establish only that owned app cache before native starts. Do not reuse stale native requests or accept foreign callbacks.

API24 may persist effective default font1.0 after deleting an originally absent override while configuration is transitioning from1.3. Restoration therefore has two distinct conditions: effective configuration restored and exact raw setting restored. Quiesce the owned app, restore effective default1.0 and observe ActivityManager `mConfiguration: {1.0 ...}`; only after that commit remove the raw override once and verify raw null and effective1.0 together. Keep original rotation raw values. A mismatch is a failed cleanup attempt; preserve it and any explicit repair receipt. Do not silently retry deletion, normalize null to1.0 in expected values or rerun native assertions to hide restoration failure.

Host owner inspection uses read-only raw exec with process-table validation; an ADB failure/invalid table still fails closed. R179 ownership/finalizer and native deadlines/assertions remain unchanged. For this follow-up, RED3 new controls then GREEN21 total, native6 PASS/driver0/cleanup verified, first restoration wrapper FAIL plus independently verified repair are all separate evidence. Current37-ID PASS mapping does not mean one overall-green wrapper or independent acceptance. Raw verification EG179-01 remains pending. Refs #176.

<details>
<summary>Previous runbook and historical execution</summary>

# R179-01 media lifecycle update

Use the host media driver only against the dedicated API24 emulator with a unique output directory. Supply `--stop-file <owned-path>`, create that file on host shutdown, wait for driver exit and inspect `media-cleanup.json`. Exit0 plus `verified=true` and actual owned file/row absence are required. Native success alone is insufficient. Do not TerminateProcess the driver as normal cleanup, ignore a failed finalizer, flush MediaStore or remove broad Downloads paths.

The journal is written before mkdir/push mutation. Every run has a UUID directory; cleanup is constrained to exact recorded paths and row IDs with a path predicate. Do not reuse another run's output directory or silently accept an old `.cleanup` callback. Preserve stale requests, establish ownership from the original journal and URI, and only then remove proven owned test controls. Unknown ownership is an error. Run `python -m pytest backend/tests/test_android_api24_media.py -q` with the repository Python/PYTHONPATH;18 controls cover failure and isolation paths.

Keep media preparation separate from transport fault phases where possible. An ADB255 error is a failed harness observation, never evidence that cleanup succeeded. Preserve the original error, cleanup diagnostics, result logs and exact source SHA. On the current correction packet, targeted picker6 passed with verified cleanup; the full native105 assertion pass has a failed wrapper, and fresh font execution is blocked. See the current matrix/report rather than treating the historical sections below as fresh PASS.

Raw evidence remains local, pending owner restricted Drive sharing and reviewer verification. Do not publish logs, screenshots, ZIPs, cookies, databases, private keys or synthetic credential literals. Refs #176.

<details>
<summary>Original runbook and execution history</summary>

# Android API24 picker, review and export compatibility

Late-main update: PR162 merged while CI ran. Latest synchronized main is `3295f9cbe82ba6a498d98a45afaeb75c178a80d0` (frontend upload UI only, four paths); a second merge preserves all history. Android/backend/pipeline/contracts/scripts/data/workflow trees match clean execution `d2c1240abd97b3ac158b603a2d91c8c45a00f5b2` exactly. Runtime results remain attributed to the earlier execution, verified applicable here; they are not a new native run at latest main. Five source/inventory criteria are VERIFIED_FRESH;32 runtime criteria are VERIFIED_HISTORICAL_APPLICABLE to this late checkpoint. All37 per-criterion verdicts remain PASS, pending independent review.

Issue [#176](https://github.com/teamfuturetime/document-inteligence/issues/176),
parent [#94](https://github.com/teamfuturetime/document-inteligence/issues/94).
Owner: tuanqtb123-creator, supported by Codex. Independent reviewer: congtri2103.

## Baseline and scope

Frozen main: `c67a15540ad6805aaba19fdebca3f18468540247`.
Clean synchronized execution: `d2c1240abd97b3ac158b603a2d91c8c45a00f5b2`.
Previous `8ed424c15cd90bdcad88d254b5a2ceffbfb3bc38` is the historical baseline.
Branch: `test/176-android-api24-ui-export`. This follow-up tests the declared
minSdk24 on an actual API24 emulator; API36 results from #122 are references,
not API24 execution. No production behavior, auth/API/schema, models, gold,
minSdk or network security policy changes are authorized by this packet.

The previous baseline matched #121 execution
`6f9ffb3d0649d64d325d3e3e4c6ac6c7cc57ad96`. Current main additionally contains
the PR178 API24 FIFO cancellation fix; it must not be described as production
identical to that earlier checkpoint. Issue176 production source is identical
to synchronized main c67a155. Source reconciliation also records tests, runner,
fixtures, backend, pipeline, contracts, configs and data.
R106-01, R107-01, #112/#114 and picker synchronization correction `f5a627e`
remain dependencies; merge status alone is insufficient source proof.

## Execution gates

1. Verify the authenticated owner, issue assignment and isolated branch.
2. Inventory host/JDK/SDK/ADB/emulator/hypervisor and model/input hashes.
3. Create a dedicated AVD using an official API24 image supported by this host.
   Never delete existing AVDs or disable host security to force acceleration.
4. Verify actual `ro.build.version.sdk=24`, ABI, fingerprint, provider versions,
   display/font/rotation settings and boot completion. An AVD name is not proof.
5. Install unchanged minSdk24 APKs and verify launch before acceptance tests.
6. Use task-owned loopback services, databases, ports and synthetic accounts.
   Keep cookie/CSRF/Origin and debug/release network policies intact.

An unavailable image, failed boot or unsupported harness is BLOCKED, not PASS
or evidence that the product itself is defective. Keep original failed attempts.
Do not substitute API36 or JVM results for missing API24 native execution.

## Evidence and test boundaries

Retain the original 37 IDs and meanings from #122. Every result records source
and execution SHA, actual runtime API/ABI/provider, test identity, command,
exit code and relative artifact references with byte sizes and SHA-256.
Valid per-case results: PASS, FAIL, BLOCKED, NOT_RUN, NOT_APPLICABLE. Explain
every NOT_APPLICABLE from platform behavior and the original requirement.

`PickVisualMedia(ImageOnly)` can resolve to a system Photo Picker or a document
provider fallback. Identify the actual resolved intent/activity and runtime
package; do not call API24 DocumentsUI a modern Photo Picker. Preserve PNG/JPEG
content validation and URI permission checks without broad storage permissions.
Actual system UI selection/save/cancel is separate from injected URI results,
controlled providers and lifecycle/scheduler controls.

Existing API36 picker tests assume a media-provider package and some use
MediaStore.IS_PENDING without an API guard. Audit these assumptions before reuse;
API24 harness changes must retain behavioral assertions and timeouts. The process-death runner now supports explicit API24 opt-in after PR178; defaultAPI36 and device ownership guards remain unchanged. This UI task does not substitute for deep recovery acceptance.

The review flow must preserve machine/review separation, explicit null versus
empty/unreviewed/zero, actual HTTP409/manual comparison and explicit writes.
System export must compare exact saved bytes with persisted server JSON and
verify document/run/revision/status, history counts and retention after logout.
Controlled stale/duplicate/result-before-RESUMED cases supplement, rather than
replace, actual DocumentsUI save/cancel.

## Cleanup and handoff

Restore font/rotation settings and remove only task-created synthetic media and
downloads after collecting evidence. Stop only task-owned services/AVD. Keep
raw logs, XML, screenshots, APKs, databases and credentials outside Git under
`runtime/issue176-api24-ui-export/`; do not publish raw artifacts. Managed files
contain only safe summaries, test tooling and provenance. Restricted sharing
requires an authorized channel; independent review and Leader acceptance remain
separate from implementation/test completion. No real-device, human QA,
screen-reader, OCR quality or production-release acceptance is implied.

## Reproduce the API24 test harness

Use a dedicated emulator and verify its runtime SDK before installing APKs. The
observed working image is `system-images;android-24;google_apis;x86_64`, revision27;
the original AOSP default revision8 attempt had a zygote64/libc crash. Keep that
distinction when evaluating a different image or host. This does not certify all
API24 images, vendor builds or physical devices.

Build using the pinned JDK21/Gradle8.13/SDK36/BuildTools35 toolchain from the
Android README. Run the existing loopback session fixture on18096 and the native
Tesseract fixture on18098, each with a new disposable runtime/database. The fixture
initializes synthetic users and must not be restarted against an already initialized
database. Verify readiness before instrumentation. Never reuse production state.

Before running API24 picker tests, start the host media driver in another terminal:

```powershell
python scripts/android_api24_media.py --adb '<SDK>/platform-tools/adb.exe' `
  --serial emulator-5594 --output '<private-new-directory>' --duration 1800
```

The serial is an example, not a device selector to copy blindly. The output
directory must not exist. The driver rejects non-emulator/API24 targets, reads only
pending synthetic fixture filenames from the debug app cache, validates image
signatures/size and seeds the owned emulator through ADB/MediaScanner. Picker tests
still navigate actual DocumentsUI; they do not inject a URI or ActivityResult.
The driver checks foreground DocumentsUI and records actual system touch/keyboard
events. Legacy keyboard focus/open is explicit, not a retried failed assertion.
Returned raw bytes, SHA-256 and independently decoded preview pixels remain the
test oracles. Cleanup requires one owned media row before deletion and none after,
then acknowledges removal to the native test.

Use the actual Recent drawer row when selecting MediaStore fixtures; export and
picker can retain a previous provider location. For CREATE_DOCUMENT, API24 Recent
is read-only and SAVE is disabled: navigate the real drawer to Downloads first.
Do not enable storage permissions or replace these actions with callback injection.

For the legacy save chooser, request the full interactive-window hierarchy and
resource IDs in the test accessibility service, then restore its original flags.
Target Downloads within the `drawer_roots` subtree, never the similarly named
Recent shortcut. Read settled geometry using the existing accessibility idle
barrier. On the verified image, touch focuses the root and `DPAD_CENTER` opens it;
record both actual system inputs. The original filename, enabled SAVE, persisted
identity, byte equality and event-count assertions remain mandatory. Diagnostic
window/layer/node/action receipts are test-only and stay in private runtime output.

After PR178 integration, NativeKnownDocumentRecoveryTest and NativePreUploadOfflineTest support explicit API24 host controls. Do not keep their obsolete API36-only exclusions. The unchanged UI NativeOfflineRecoveryTest still uses API36-specific cmd-connectivity behavior and remains outside the API24 cohort, explicitly NOT_RUN rather than passed.

Start the existing loopback fixtures on18096/18098 with isolated databases and pinned nativeTesseract, plus scripts/android_api24_media.py on the explicitly verified owned API24 serial. That media driver seeds only synthetic app-cache inputs and uses actual DocumentsUI/system input; it does not inject URI results or grant broad storage access. Then use android/tools/run_api24_recovery.py with explicit --adb, --serial, --avd, --classes and --expected-tests. It validates API24/emulator/UID and controls only that UID→10.0.2.2:18098; default API36 behavior is unchanged. Never flush shared rules or enable permissiveSELinux.

For the synchronized105-method cohort, derive the explicit class list from all native *Test.kt files containing @Test except NativeOfflineRecoveryTest; verify the expected count against the exact source before running. Do not hardcode105 if source changes. The recorded command/class list is in private NATIVE-FULL-PLAN.json and NATIVE-FULL-RESULT.json at executiond2c1240. The wrapper's600second bound is unchanged. Preserve a failed/interrupted run and record which methods actually completed; any justified continuation must identify its exact remaining method set and never be reported as a single full green run.

On the synchronized source the initial full attempt completed76PASS then stopped on host ADB255; a separate29-method continuation passed. No code/deadline/assertion changes or automatic write retries were introduced. Review the first failure/cleanup receipt as well as continuation, and do not silently discard it. Source production/native identity must be verified before attributing results through documentation-only commits.

For font130%, record original system values, set and read back `font_scale=1.3`,
then run `PostIntegrationPickerTest`, `PostIntegrationUiSmokeTest` and
`NativeDocumentsUiTest` as an explicitly overlapping subset. Restore an originally
unset value by deleting the task-set override, not by silently replacing it with1.0.

Retain the native cached input/document/export receipts and compare saved JSON
with a passive capture of the actual server response body. A response capture
must forward the unchanged app and payload, not synthesize successful HTTP/OCR.
Keep hashes/byte counts, event deltas and document/run/revision/status identity.
The native tests verify cancellation, explicit null, integer zero, owner rebind
and saved-file retention separately from the host's byte comparison.

## Synchronized checkpoint and evidence discipline

Old frozen main8ed424c; synchronized mainc67a15540ad6805aaba19fdebca3f18468540247; clean executiond2c1240abd97b3ac158b603a2d91c8c45a00f5b2. Main includes PR178/#177 and R178-01. Keep original12commits and historical1934-artifact manifest. Fresh source/model/runtime metadata, raw native status output, JVM/backendXML, server/saved byte comparisons and final artifact hashes live in runtime/pr179-main-sync-20261216. See the report/matrix for per-criterion states; final branch head, workflowattempt andsynthetic merge provenance come from publicationreadback, not the previous head'sCI.

Quiesce the owned app before restoring an originally unset font override. Android may normalize it to1.0 while settling; retain that mismatch and independently verify the final raw/effective values without rerunning behavioral assertions. Preserve every failed-attempt log. A37-row technical PASS mapping does not imply independent approval, a single green fullsuite, Leader acceptance or final issueclosure. Do not upload raw publicly or reuse another task's Drive permissions.

</details>

</details>
