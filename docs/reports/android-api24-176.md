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
