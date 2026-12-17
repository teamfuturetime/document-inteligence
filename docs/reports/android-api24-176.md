# G03 font130 follow-up — Issue176 / PR179

Owner Tuấn (tuanqtb123-creator), Codex assisted; reviewer Trí (congtri2103). Refs #176.

Update-branch head5beb43ddc46162187204483f18a3cb79e396d2b3 includes main9e39eedf374d858fd4b76cab625d90f3c32158c6. Its18 incoming paths are web/docs plus.gitignore additions.vite/ and.taste-skill/; Android/backend/pipeline/contracts/data/model/runner/media blobs unchanged. Existing commits and original73,469,933-byte ZIP/hash remain preserved. Reviewer review6377174146 confirms R179-01 VERIFIED_FIXED; ownership/claim/cleanup/finish are not reworked.

G03-specific commit8d69708 changes only host read-only owner observation: raw `adb exec-out ps` instead of the API24 shell service that returned255/truncated output during prior instrumentation; process-table header is validated fail-closed. No retry/deadline/behavioral assertion change. OS cause of shell255 remains unproven; this is a transport/harness correction, not a claimed Android production defect. Three new host controls fail on old source and all21 pass after correction (includes previous18). Stale callbacks from failed reused app cache are rejected correctly; this run uses fresh dedicated AVD/DB/cache rather than ignoring ownership guards.

Fresh clean execution `8d697089fab15221261c56d53bca7032b25b4c84`: API24 Google APIs x86_64 revision27/WHPX, font130%, **6/6 native assertions PASS**, media driver exit0/cleanup verified. In-app metadata font1.2999999523162842 is verified in portrait/landscape with screenshots/hierarchies. Actual DocumentsUI fallback picker JPEG/cancel/replace/clear/recreation, controlled-input real-backend/Tesseract review smoke and actual DocumentsUI cancel/save retain explicit attribution. Saved JSON438 bytes match passive server capture exactly, SHA `4b955ffd01c2c752e458e5dd955a1d10b0c3c342fb62d6a241358ea669ca0e06`, document/run/revision/confirmed status and integer0 verified. No full105 rerun or new78 JVM/705 backend claim.

**Retained restoration failure:** native/driver passed, but first wrapper FAILED because Android persisted effective default1.0 into raw font_scale after deletion of original null. Initial FONT130-RESULT.json remains unchanged/settings_exact=false. After force-stopping the owned app, a read of ActivityManager configuration proved default1.0 already committed; one explicit raw-override deletion then restored null, with exact rotation values1/null. Raw values checked before/after effective-configuration observation and independently afterward. EXACT-RESTORATION-REPAIR.json records this repair; there was no native rerun or relaxed validation. This is behavioral PASS + verified cleanup + verified repair, **not a single overall-green wrapper**. Initial fresh-app cache-missing preflight failure occurred before native/font mutation and is retained separately.

Matrix now37/37 per-criterion PASS: G03/G04 have fresh supplemental evidence, unaffected criteria retain prior source-applicable evidence. This does not resolve EG179-01 or replace independent review/Leader acceptance. EG179-01 remains PENDING_REVIEWER_VERIFICATION; Drive ACL and reviewer ZIP/artifact verification are not asserted. Old packet/ZIP is unchanged; separate supplemental raw packet `runtime/pr179-g03-font130-20261217/`. Exact final PRhead/CI is recorded in publication receipt to avoid a self-referential source hash. No production Android/source/API/model/security changes or human-QA/TalkBack/physical-device/OCR-quality/release claims.

See [matrix](../testing/android-api24-176-matrix.md) and [runbook](../testing/android-api24-176.md).

<details>
<summary>Previous correction report and failures, unchanged attribution</summary>

# R179-01 correction and restricted evidence handoff

Owner Tuấn (tuanqtb123-creator), Codex assisted. Reviewer Trí (congtri2103). Refs #176.

## Current status

R179-01 is addressed in host tooling and regression controls, pending independent re-review. EG179-01 remains PENDING_REVIEWER_ACCESS until the owner shares the prepared ZIP through restricted Drive and the reviewer receives it. No raw artifact is published or committed. Review is not re-requested before raw handoff completes. Issue176 remains OPEN / PARTIAL; no merge-ready claim.

Old head `7b1ae076a39595e10521fba402e5d623e4eb58f3`, old main `3295f9cbe82ba6a498d98a45afaeb75c178a80d0`. Latest synchronized main `d192bb7d29933afa9ce1a78589745bc5bc9ba0bf`; concurrent remote merge93382c9 is preserved, as are all17 previous task commits. Incoming changes are frontend-only. Android production/native assertions, backend production, pipeline, contracts and data retain original blobs. Final head/CI are recorded by PR publication/readback, not a self-referential hash in this file.

## Correction

The old driver only removed media when native sent `.cleanup`, so scanner failure after push and duration expiry leaked fixtures. The new driver journals a unique run directory and exact fixture ownership before mutation. It refuses pre-existing files or media paths, checks exact media IDs plus `_data` in deletion, independently finalizes on failure/expiry/interruption/process exit, verifies file/row/directory absence, and preserves original exceptions separately from cleanup diagnostics. Unknown ADB output fails closed. A stop-file permits graceful shutdown; a Windows hard kill cannot execute Python finalizers. No broad Downloads/MediaStore deletion, permission expansion, Android production change, assertion relaxation, deadline change or write replay was introduced.

Correction commits: d7f7148, c213995, ac9b3a5, e9b96d0,3100444. Two reviewer negative controls fail on the original source (RED2/2) and pass after correction. The final focused host suite has18 PASS, including original exception preservation, partial push, scanner failure, timeout, interruption, repeated cleanup, row-ID reuse, unrelated data preservation, pre-existing media path refusal and failed/ambiguous cleanup rejection. These18 are included in the backend total; do not add them again.

## Execution attribution and retained failures

- Clean Android build/debug/unsigned release/lint/JVM78/instrumentation compilation passed at c213995; Android source/build inputs are unchanged afterward. Full backend runs702 at c213995 and703 at ac9b3a5 passed; final-source backend/pipeline705/705 PASS (18 media controls included), with Ruff check/format, contracts, data and repository checks PASS. Exact-head CI is recorded in the PR handoff.
- First full correction native attempt:73 completed PASS, then host ADB255 abort. Exactly32 unfinished methods passed in continuation:105 unique completed, not one green full run. No altered oracle/deadline/retry.
- Confirmation at ac9b3a5: native105/105 PASS but wrapper FAIL because media finalizer could not verify an ADB shell response. This is not overall execution PASS. Original failure receipt retained.
- Targeted actual API24 system picker at e9b96d0:6/6 PASS, driver exit0, cleanup verified. Covers PNG/JPEG/preview/cancel/replace/clear/rotation/recreation with actual DocumentsUI fallback, real backend and native Tesseract. Later raw-exec path verification change has18 host controls and read-only device transport checks; it is not another native6 execution.
- Separate controlled host cache input + actual API24 force-stop probe: cleanup verified and unrelated sentinel file/media row preserved. This is not an additional native JUnit or actual picker test. Three preceding setup failures from Windows binary stdin truncation are retained.
- Font attempts in the correction packet fail after ADB255 or stale native requests. The stale callback was refused by ownership guard, preserved, and only removed after journal/URI attribution. Latest font attempt verifies final cleanup but fails native assertions after owner-process inspection returned255. No hidden retry or false font PASS. Historical font6/6 remains historical; fresh G03 completion is BLOCKED.
- Final device inspection verifies all journaled owned files/rows/directories absent and exact raw font/rotation restoration. Earlier cleanup failures remain failures even after subsequent inspection/repair.

Current37-ID matrix:36 PASS /1 BLOCKED(G03), preserving every original ID and requirement. R179-01 regression controls, environmental font execution, reviewer evidence access and independent approval are separate gates. Original750 artifacts and original manifest SHA `c1a9e7df39b87cdaf1dc0d835027b784e45c41fe5784f8f64eee7dbb5a5a77f7` remain unchanged, including hostADB25576+29 identities, font restoration mismatch/repair and actual picker/export bytes. Correction artifacts live separately under `runtime/pr179-r179-01-correction-20261216/`.

Private bundle contains original and correction manifests, raw status logs/XML/screenshots, saved/server JSON, failed attempts and cleanup receipts. Some artifacts contain synthetic fixture credentials, workstation paths and public attribution; restricted sharing only. No API24 physical-device/TalkBack/human-QA/OCR-quality/production-release certification. No claim that this completes #175/#100 or Leader acceptance.

See [matrix](../testing/android-api24-176-matrix.md) and [runbook](../testing/android-api24-176.md).

<details>
<summary>Pre-correction report, historical attribution preserved</summary>

# Android API24 compatibility — synchronized Issue176 / PR179

Late-main update: PR162 merged while CI ran. Latest synchronized main is `3295f9cbe82ba6a498d98a45afaeb75c178a80d0` (frontend upload UI only, four paths); a second merge preserves all history. Android/backend/pipeline/contracts/scripts/data/workflow trees match clean execution `d2c1240abd97b3ac158b603a2d91c8c45a00f5b2` exactly. Runtime results remain attributed to the earlier execution, verified applicable here; they are not a new native run at latest main. Five source/inventory criteria are VERIFIED_FRESH;32 runtime criteria are VERIFIED_HISTORICAL_APPLICABLE to this late checkpoint. All37 per-criterion verdicts remain PASS, pending independent review.

Owner Tuấn (tuanqtb123-creator), Codex assisted; reviewer Trí (congtri2103).

## Current technical status

PR178 merged as `c67a15540ad6805aaba19fdebca3f18468540247`; correction R178-01 and production #177 fix verified by ancestry/source. PR179 merge/execution `d2c1240abd97b3ac158b603a2d91c8c45a00f5b2`, parents751aee3+c67a155, preserves all12 original task commits. No conflict or production divergence from main; original PR diff remains12 task paths. Current matrix **37/37 per-criterion PASS, with final checkpoint attribution above**; A04 previous #177 block is cleared by fresh API24 seven unchanged controls. Issue176 stays OPEN pending independent review and Leader acceptance. This report does not certify whole #175/#100 or imply merge approval.

## Fresh evidence at synchronized execution

- API24 Google APIs x86_64 revision27, Windows/WHPX, JBR21.0.10, Gradle8.13, SDK36/BuildTools35, Tesseract5.5.0.20241111 and pinned vie/eng hashes. Source clean during execution; later managed updates are documentation only.
- Clean debug/unsigned-release, lintDebug/lintRelease, JVM78/78 and instrumentation compilation PASS. Backend/pipeline687/687 PASS including14 host controls; Ruff check/format,contracts,data,repository,APK/network/security checks PASS.
- Full native attempt planned105 methods, excluding only unchanged NativeOfflineRecoveryTest API36 cmd-connectivity UI case. **76 methods PASS**, then host `adb shell iptables -S OUTPUT` exited255 before method77 completed. Runner failed overall, force-stopped instrumentation and verified firewall/adbd restoration; original logs/receipt preserved. Exact environmental cause not conclusively established; no product assertion failure before interruption. No retries/deadlines/assertions altered.
- Exactly **29 unfinished methods** then PASS in a separate bounded cohort, yielding105 unique completed PASS across76+29, not a single full-green105 run. Cancellation7/7 includes reader POLLERR before writer release,1500ms, bounded quarantine and late callback/write guards. No overlap between completed methods in these two cohorts. Some known-document network controls were in the first cohort; prePOST/remainder in continuation. New host runner restores exact firewall/adbd on both outcomes.
- Font130%6/6 PASS, overlapping105. Initial restoration wrapper failed after Android normalized unsetfont to1.0; receipt retained. After quiescing the app and deleting only the task override, exact raw null/orientation values verified restored. No native assertion rerun to hide this cleanup failure.
- Actual system PNG47491bytes/SHA e3aedcd764f7466491623de17437031ecc532a67e0fea2f009a30fadd7898969 and JPEG58478bytes/SHA acb8f9d5d96a34e161ffe865e7a9d33322372a5624c76135e1619caacad4cede selected via ACTION_OPEN_DOCUMENT, explicit nativeUI upload, actual backend/Tesseract; server originals independently hashed. Provider encodings are distinct from these actual system selections.
- Review/null/empty/unreviewed/integer0, save/reload, actualHTTP409/manual comparison, owner/lifecycle guards execute in current cohorts. Destination write count1; duplicate/cancel/stale-owner/stale-revision deltas0. No automatic write replay in observed controls.
- Actual ACTION_CREATE_DOCUMENT cancel/save, exact saved bytes versus passively captured serverJSON:438bytes in both normal andfont cohorts. Normal SHA3280b5fc41646e64ee3e0442aa8f6937fed9a6855dc579d6db5a0003cbaccbb1; font SHA34dd2d54f8942b55230923c4101b780552e26477aeb29c015bb54f4b5b306807. Document/run/revision/confirmed status and integer0 checked, exported event delta1; user file survives logout before test-owned removal.

## Provenance, limits and handoff

Private packet `runtime/pr179-main-sync-20261216/` contains original status logs (not fabricated nativeJUnitXML), JVM/backendXML, screenshots/hierarchies, native105 identities, continuation/rollback receipts, server-byte comparisons, models and37-row mapping. Original1934-entry packet/manifest remains unchanged; historical results retain old8ed424c/b08ac1d attribution in appendix below. Final PRhead/exact-headCI are supplied by PR179 readback, avoiding a self-referential commit hash inside this file.

Owned AVD/backend/media services stopped; Downloads/MediaStore/settings/firewall/adbd/SELinux checked restored, sharedADB/workspace preserved. Raw evidence remains local, pending an authorized restricted handoff channel. Some transition screenshots show overlay/rotation frames; this is automated functional smoke, not settled-frame humanQA, TalkBack, physical-device/API25, OCR-quality or production-release acceptance. The host-aborted first run and font cleanup mismatch remain explicit review limitations. No new production implementation was added by this synchronization.

See [matrix](../testing/android-api24-176-matrix.md) and [runbook](../testing/android-api24-176.md). Refs #176.

<details>
<summary>Historical pre-sync report (old statuses and failures, preserved attribution)</summary>

# Android API24 compatibility execution — Issue176

Owner Tuấn (tuanqtb123-creator), Codex assisted; independent reviewer Trí (congtri2103).
This report records partial compatibility verification, not final acceptance.

# Final status

ISSUE176 = OPEN / PARTIAL_BLOCKED_177
FROZEN_MAIN = 8ed424c15cd90bdcad88d254b5a2ceffbfb3bc38
TEST_EXECUTION_HEAD = b08ac1d681356a18d9ada34b746039fa02c386de
MATRIX = {"PASS": 36, "BLOCKED": 1} /37 original IDs
API24_NATIVE_EXECUTION = PERFORMED (actual SDK24 verified)
ACTUAL_SYSTEM_PROVIDER = com.android.documentsui / ACTION_OPEN_DOCUMENT + CREATE_DOCUMENT
RAW_EVIDENCE_HANDOFF = PENDING_AUTHORIZED_CHANNEL
INDEPENDENT_REVIEW = PENDING
LEADER_ACCEPTANCE = PENDING

No production change, self-approval, merge or issue closure. Complete unaffected tests/tooling are handed off separately from the #177 production regression gate.

# Environment preflight

Windows11 Home10.0.26300 / Intel Core Ultra5 125H / AMD64 / RAM33,820,106,752bytes; WHPX usable. Host inventory/disk at logs/host-inventory.log.
Process-local JBR21.0.10, Gradle8.13, SDK36 / BuildTools35, emulator36.5.11, ADB37.0.0. APK minSdk24 independently inspected.
Official API24 default x86_64 revision8 booted but zygote64 strlcpy crash prevented stable test-process forks; original crash logs retained. Official Google APIs24 x86_64 revision27 boots/runs on WHPX. No host security policy changes or AVD deletion.
API24 actual properties/fingerprint/provider inventory: API24-GOOGLE-RUNTIME.json and logs/api24-google-*.log. No API36 substitution.
Backend Python3.14.5, Tesseract5.5.0.20241111 and pinned vie/eng hashes; synthetic users/PNG/JPEG only, isolated loopback ports18096/18098 and SQLite directories. No production data, cloud or protocol weakening.

# Regression execution

- Initial clean86e6ebd native attempt1: {'tests': 100, 'failures': 6, 'errors': 0, 'skipped': 0}, 94PASS/6FAIL. Two API36-specific network guards, two DocumentsUI harness failures, two unchanged #177 pipe failures. No discarded attempt.
- Clean c55460b UI subset: {'tests': 36, 'failures': 2, 'errors': 0, 'skipped': 0}, 34PASS/2FAIL (DocumentsUI harness). This overlaps initial suite; do not add counts.
- After correction, the two affected actual DocumentsUI/smoke methods passed2/2 in api24-root-keyboard-controls.log, then both passed again inside the clean font subset. RESULT-APPLICABILITY.json verifies all other34 previous PASS method blobs and their production/fixture dependencies are unchanged; this is not one full36/36 green run.
- Font130 subset: {'tests': 6, 'failures': 0, 'errors': 0, 'skipped': 0}, explicit overlap; final correction results remain separate.
- The font wrapper initially exited1 during restoration after native6/6 passed. Original raw null was temporarily materialized as1.0 by Android; quiescing the owned app and deleting the override restored exact original raw values, independently verified in FONT-RESTORATION-VERIFIED.json and CLEANUP-RECEIPT.json. Initial mismatch receipt retained.
- JVM78 PASS at clean86e6ebd; JVM/main source unchanged afterward. Aggregate debug/unsigned-release/lintDebug/lintRelease/instrumentation build PASS; later build tasks may be UP-TO-DATE, not new unique JVM executions.
- Backend/pipeline full attempt: 672PASS/1FAIL out of673. test_nonrepository_is_blocked failed because task harness basetemp was inside Git; unchanged focused test passed1/1 after moving temp outside Git. No claim of one full673/673 run.
- Contracts29, repository checker, Ruff check/format and APK security PASS; FINAL-CHECKS.json and apk-inspection.json.
- No packet validator implementation changed. Existing controls are included in backend suite, not added to totals.

# Findings

## A176-01 — P2 inherited API24 compatibility gate; deduplicated to Issue177

Source: android/app/src/main/java/vn/edu/docintel/android/upload/InputReadWork.kt cancellation/closeHandles and UploadInput.kt active pipe read. Reproducer: unchanged UploadInputCancellationTest#canceledPipeReadClosesReaderWhileWriterRemainsHeld and #mimeQueryOpenAndPipeStagesAllHonorTimeoutBeforeProviderRelease on Google API24 x86_64.
Expected original oracle: reader cancellation/POLLERR observed before releasing held writer, with original1500ms caller deadline. Actual: started1/canceled0/closed0/inFlight1 while writer held; cleanup drains after writer release. Full original XML records both assertion failures; other5 cancellation controls pass. Descriptor-return-after-cancel positive control remains green.
Impact: API24 regression/compatibility gate not met. No evidence here proves unbounded leak, late POST or auth bypass; bounded quarantine remains2. Same issue already tracked by Trí at #177, author-side PR178 not integrated into frozen main. Do not duplicate issue or modify Trí's fix.
Acceptance: owner fixes/integrates #177 through independent review, then rerun unchanged7 controls and impacted UI/export evidence on newly frozen main. No assertion/deadline relaxation.

## A176-02 — Test harness compatibility / non-product failures

Original API29-only frame commit screenshot API, legacy setuid run-as restriction, active IME versus actual document window, read-only Recent root, provider IDs/animation/accessibility-node visibility, and pytest temporary directory placement required test/tooling adaptation. Every failed attempt stays local. Actual DocumentsUI consistency is gated by final results, not assumed from an earlier isolated pass.

## Environment

Default API24 image revision8 zygote64 crash preserved; official Google revision27 executes tests. No host-security workaround. Three unchanged native recovery probes explicitly require API36 network controls; they are NOT_RUN/out-of-scope175 on API24, not passed or removed to mask #177.

# Verification limits

API24 emulator x86_64 only. No physical device, API36 substitute, screen reader/TalkBack, human QA, OCR-quality/holdout benchmark or production-release certification. Actual DocumentsUI and controlled-provider/lifecycle evidence are separate. No deep transport/recovery acceptance175 is claimed.
Initial full native and integrated UI failures remain reported; focused subsets and historical evidence overlap. Development dirty-test OCR runs retain actual git_dirty=true. Backend672/1 plus corrected focused1 is not one full green673 run. One early development build-success log was overwritten before unique log naming was added; preserved pass receipt exists, failures retained. Later raw runs have unique logs/receipts.
Raw DB/session state, ADB private keys, debug keystore, AVD disks/APKs and credentials are not Git deliverables. Raw evidence is private local; no public upload or restricted sharing channel assumed from older tasks.

See [the original37-ID mapping](../testing/android-api24-176-matrix.md) and [execution runbook](../testing/android-api24-176.md). Private raw XML/logs/screenshots/server-byte comparisons are retained under runtime/issue176-api24-ui-export; no raw evidence is committed. Refs #176.

</details>

</details>

</details>
