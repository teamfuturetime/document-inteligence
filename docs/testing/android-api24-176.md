# Android API24 picker, review and export compatibility

Issue [#176](https://github.com/teamfuturetime/document-inteligence/issues/176),
parent [#94](https://github.com/teamfuturetime/document-inteligence/issues/94).
Owner: tuanqtb123-creator, supported by Codex. Independent reviewer: congtri2103.

## Baseline and scope

Frozen main: `8ed424c15cd90bdcad88d254b5a2ceffbfb3bc38`.
Branch: `test/176-android-api24-ui-export`. This follow-up tests the declared
minSdk24 on an actual API24 emulator; API36 results from #122 are references,
not API24 execution. No production behavior, auth/API/schema, models, gold,
minSdk or network security policy changes are authorized by this packet.

The Android production tree is identical to #121 execution
`6f9ffb3d0649d64d325d3e3e4c6ac6c7cc57ad96`. Source reconciliation must also
record tests, runner, fixtures, backend, pipeline, contracts, configs and data.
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
API24 harness changes must retain behavioral assertions and timeouts. The opt-in
process-death runner's explicit API36 gate belongs to #121 and is not silently
relaxed by this UI compatibility task.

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
