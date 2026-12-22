# Paddle-profile client acceptance #291 — preparation only

**Checkpoint 22/12/2026:** main `7a496a3e` contains #283/#284/#285. #289 is still
[PR315](https://github.com/teamfuturetime/document-inteligence/pull/315), OPEN and
REVIEW_REQUIRED at `ac78ad1b`, not integrated. **BLOCKED_DEPENDENCY: no #291 native
execution on either API.** This plan is reviewable preparation, not an acceptance
report, and PR Ready does not mean the execution gates are satisfied.

MVP-04/MVP-05/MVP-06, DATA-01; parent #94, Discussion #102,
[ADR0012](../decisions/0012-parallel-android-client.md). Do not substitute the
unmerged315 branch or earlier #175/#227/#283/#285/#289 results for integrated main.
One issue/PR continues through preparation, execution and review; keep #291 open.

## Source and environment gate before execution

1. Verify #283/#284/#285/#289 are merged into fetched origin/main, not merely CLOSED
   issues or branches with passing CI. Record each merge commit and ancestry.
   Update this task by regular merge, retain history, pin clean source plus app,
   test, fixture, contracts/data/workflow tree identities. No self-merge of dependencies.
2. Read the integrated diagnostics interface/runbook after315 merges. Reconcile the
   case inventory below, fill gaps in this same task and review source delta before
   running. Do not compile tests against unmerged diagnostics source.
3. Record JDK/Gradle/SDK/build-tools/emulator/image versions and hashes. Build debug,
   test APK and lint/JVM once on the frozen source. minSdk24 remains unchanged;
   compiling with SDK36 does not prove API24 execution. No release/APK signing work.
4. Create a fresh owned AVD per API and verify actual `ro.build.version.sdk`, ABI,
   build fingerprint, boot completion and AVD name before any install/mutation.
   Never pick the first device in `adb devices`; every command needs the explicit
   serial. An AVD directory/name alone is not a bootable image or execution proof.
5. Record seven raw settings (font_scale, accelerometer_rotation, user_rotation,
   show_ime_with_hard_keyboard, window_animation_scale, transition_animation_scale,
   animator_duration_scale), effective configuration, owned PIDs/ports and fresh
   fixture runtimes. Preserve null distinctly from a stored default. Do not reuse
   #175/#176 AVDs, SQLite, cookies, cache, ports or old task callbacks.

### Read-only host preflight at this checkpoint

| Item | Observation | #291 meaning |
|---|---|---|
| Host | macOS13.5, ARM64 | Host attribution only |
| JDK / emulator | JDK21.0.1 / emulator36.1.9 | Existing tools; no change/download |
| Verified compile/image | SDK36 revision2; AOSP36 ARM64 image revision2 | API36 candidate, not boot/execution for291 |
| API24 inventory | Legacy android175 API24 image and AVD directories are empty; no usable API24 image verified in inspected SDK/cache roots | BLOCKED_ENVIRONMENT in addition to dependency |
| Runtime/device activity | No emulator, fixture or APK started for291 | API24=0, API36=0 methods executed |

Raw commands/paths/properties and dependency read-back are outside Git in
`output/issue291/preflight.json`. This is a bounded local inventory, not a claim that
API24 cannot run on ARM64 or cannot be available on another verified host. Do not
install images/models or weaken host/device security to turn a blocker into PASS.

## Case-to-evidence matrix

Each row must have **separate API24 and API36** results. Current status for all rows:
BLOCKED_DEPENDENCY; API24 also lacks a verified runtime. Existing test names below
are candidates to reconcile against the eventual frozen source, not coverage claims.

| ID | Observation required | Existing source to reuse / gap | Evidence and no-replay boundary |
|---|---|---|---|
| P291-01 | Exact Paddle readiness/capabilities, session/cookie/CSRF and persisted owner reads | `PaddleBackendProbeTest`, `NativePaddleProfileTest` | Only existing operational/session/document GETs; foreign owner404, old lease rejected; no domain writes |
| P291-02 | Missing package/model and not-ready remain unavailable; unknown profile rejected | Not-ready profile fixture + `PaddleBackendProbeTest`; **gap:** distinct test annotations for simulated package/model-unavailable outcomes | Client sees valid503/unavailable or rejects unknown enum; no fallback/POST/model initialization; simulated causes are not actual missing-install experiments |
| P291-03 | Explicit Local invoice upload/reprocess permits exactly its intended write | `NativePaddleAdmissionTest`, `NativeReprocessProofTest` on controlled admission fixture | Separate upload POST/ACK, reprocess POST/run CAS and detail GET counts; baseline after explicit setup |
| P291-04 | Application unsupported, missing schema/features/MIME/limit/profile blocks before POST | `NativePaddleAdmissionTest`, `PaddleAdmissionTest` matrices | Real client prePOST rejection and zero upload/reprocess POST; do not count backend rejection as client-side block |
| P291-05 | Cancel, late completion, owner/backend change never replay stale work | `NativeReprocessLifecycleTest`, owner test in `NativePaddleAdmissionTest`; **gap:** held operation while replacing actual backend | New endpoint never gets old request/cookie/body; cancel does not restore state or auto POST; isolate two backends |
| P291-06 | Valid409 and unknown ACK require GET/compare/adopt, not another POST | `NativeReprocessConflictTest`, `NativeReprocessUnknownAckTest`, lifecycle/guards cases | Exactly one original POST, manual recovery GET; review/draft/export locks preserved, no deadline/assertion reduction |
| P291-07 | Actual historic engine/version stays attached to each run before/after profile switch | `NativeLocalEngineHistoryTest`; **gap:** switch operational profile in the same live context and recheck old history | Tesseract history remains Tesseract, requested Paddle remains unconfirmed until persisted metadata says otherwise; no relabel/no writes |
| P291-08 | Google still requires capability, session and fresh consent | `GoogleConsentPanelTest`, `GoogleReprocessPanelTest`, `NativeGoogleProtocolTest` if required inputs are staged | Controlled transport only, no real Google/network/cost; no-consent/disabled means zero POST; preserve selected provider |
| P291-09 | Diagnostics/Local labels and freshness/redaction agree with current connection | #289 diagnostics classes only after315 merges; `LocalEnginePanelTest` | Exact GETs/counters; clear on logout/config change, old response hidden, no owner/URI/secret/raw error; no doctor/share/export |
| P291-10 | Stored v1 JSON still exports exact server bytes through actual DocumentsUI | `InvoiceExportV1CompatibilityTest` with export fixture; reconcile/add v1 cancel coverage | Confirmed snapshot/run/revision/schema and byte equality; cancel no export GET/receipt; own only the created files |

The matrix intentionally exposes gaps. Do not mark a row PASS because its class
exists, because a JVM double passed or because one method touched that code path.
Record JVM, controlled Compose, real HTTP/SQLite, controlled provider and actual
DocumentsUI as different evidence roles. No full UI, TalkBack, release, OCR quality
or #100/#175/#176/#227 final acceptance claim is introduced here.

## Fixture groups and runner parameters (after gates only)

Reuse existing loopback servers; require fresh runtime paths and separate DBs for
API24/API36. The worker must remain disabled/unconfigured or explicitly controlled;
record `controlled_fixture`, `ocr_executed=false` and `google_executed=false` as
applicable. No Paddle package/model probe is run by this packet.

| Group | Existing server | Native arguments / constraints |
|---|---|---|
| Operational + diagnostics | `android_paddle_profile_server.py`, ready and --not-ready instances | `paddleProfileBaseUrl`, `paddleUnavailableBaseUrl`, `diagnosticsBaseUrl`, `diagnosticsUnavailableBaseUrl`; diagnostics only after integrated289 |
| Upload/reprocess | `android_paddle_admission_server.py --controlled-paddle` | `libraryProofBaseUrl`; fixture opt-in mandatory, isolate counters between scenarios |
| History/provenance | `android_engine_history_server.py` | `invoiceExportBaseUrl`; explicit seeded historical metadata, not evidence of actual Paddle inference or v2 support |
| v1 bytes / DocumentsUI | `android_invoice_export_server.py` | `invoiceExportBaseUrl`; separate runtime from history group |
| Google protocol, if selected | `android_google_server.py --controlled-google` | `googleProofBaseUrl`; preload only hash-verified HD04/09/10 in fresh owned app cache, never model/gold inputs |

See the [profile](../../android/docs/paddle-profile.md),
[admission](../../android/docs/local-paddle-admission.md),
[provenance](../../android/docs/local-engine-provenance.md) and
[export](../../android/docs/review-export-testing.md) runbooks for existing setup.
Do not start these commands before source/runtime gates. For actual execution use
AcceptanceTestRunner and explicit class selection, arguments, serial and output:

```text
adb -s <owned-serial> shell getprop ro.build.version.sdk
adb -s <owned-serial> shell getprop ro.product.cpu.abi
adb -s <owned-serial> emu avd name
adb -s <owned-serial> shell am instrument -w -r \
  -e expected_api <24-or-36> -e class <reconciled-class-list> \
  <required-loopback-runner-arguments> \
  vn.edu.docintel.android.test/vn.edu.docintel.android.acceptance.AcceptanceTestRunner
```

Host verification of actual API/ABI is mandatory even for classes that ignore
`expected_api`; the argument alone is not a device gate. Do not reuse the #175
network/root-adbd/firewall/media driver just to run these protocol cases. No new
root/permission/SELinux/network-security changes are part of291.

## Per-API result and cleanup contract

For each API record source SHA, API/ABI/fingerprint, tool/image hashes, exact
commands, fixture mode/port/runtime, unique class/method/scenario, original
AndroidJUnitRunner stream and PASS/FAIL/BLOCKED/SKIP. A shell exit0, build, compiled
instrumentation, CI job or old packet is not native PASS. Zero tests/skips/count
mismatch fail the claimed run. Keep failed and superseded attempts; do not rerun
silently until green or combine overlapping subsets into invented totals.

Save before/after domain counters and selected document/run/revision/bytes as each
row requires. Keep auth setup writes distinct from assertions. Confirm only owned
created files are removed, all started fixture/emulator PIDs are stopped, seven
raw settings plus effective configuration restored with two read-backs. Failed
cleanup remains a failed wrapper with separate explicit repair evidence, especially
API24 absent font override versus effective1.0; never normalize expected null.

Reviewer receives the case map, original logs/counter/byte receipts, source/env
manifest and limits. Keep raw DB/APK/models/userdata/cookies/secret material outside
Git/public upload. After integrated-source execution, rerun appropriate build/checks
and Product/Android CI on final head; independent review remains required. API24
blocked stays a separate blocked outcome even if API36 succeeds.
