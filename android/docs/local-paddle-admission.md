# Local Paddle upload and reprocess — #285

`BackendStatus.providersFor(type).local` is the shared Local capability policy for
new uploads and reprocessing persisted input. It requires readiness, OCR readiness,
session auth, an exact advertised `type@1.0.0` schema, and all three features
`ocr`, `extraction`, `persistence` set to `implemented`.

| Profile | Local invoice v1 | Local application v1 | Google invoice v2 |
| --- | --- | --- | --- |
| `tesseract` | If advertised and ready | If advertised and ready | Separate Google capabilities |
| `paddleocr` | If advertised and ready | Rejected by current backend route | Separate Google capabilities |
| `unconfigured` | Unavailable | Unavailable | Separate Google capabilities |
| `fixture` / unknown | Unavailable | Unavailable | Unavailable |

Paddle is invoice-only in the current `DocumentService.route` contract, even if an
inconsistent capability response advertises an application schema. Unknown names
also remain invalid in the operational JSON decoder. A recognized engine name
never establishes a verified user session or grants a write permission.

Both Local engines require implemented features for upload as well as reprocess.
Older positive test doubles with empty feature maps now explicitly advertise the
same implemented features as the backend; empty/missing/planned/fixture/unavailable
features have negative regressions. No default capability is treated as trusted.

## Input and recovery boundaries

- New upload additionally requires a positive encoded size within `max_upload_bytes`
  and an advertised MIME type. `AndroidUploadGateway` rechecks fresh capabilities
  and verifies the original owner lease before reading/sending the image.
- Reprocess uses the stored input, so a smaller new-upload limit or an empty
  upload-media list does not block it. Prepare and submit each recheck admission;
  the existing review dirty/busy/conflict/export locks, explicit confirmation and
  `expected_run_id` CAS remain in force.
- Once an upload has a document/run ACK, polling is GET-only. Reprocess unknown ACK
  and conflict recovery also read/compare the persisted latest run. Read recovery
  does not require OCR readiness or new-upload budgets and never replays POST.
- Provider selection stays bound to the operation. Google still requires its own
  advertised v2/model/error metadata and consent for that image/run. Losing Local
  readiness does not turn a Local operation into Google, or the reverse.

## Dependency and verification

#283 supplies the strict `paddleocr` decoder. Integration and Ready-for-review
handoff require #284's profile-aware Local labels and per-run engine provenance on
main; a protocol test against controlled Paddle metadata does not establish those
UI labels. Keep the #285 PR Draft while that dependency is outstanding.

`PaddleAdmissionTest` covers profile/schema/features/input/session matrices. The
existing session-switch, consent, unknown-ACK and conflict regressions remain
applicable. `NativePaddleAdmissionTest` adds actual Android ContentResolver,
HTTP/session/CAS/SQLite checks and separate upload-POST/ACK/document-GET counters.
The existing native Reprocess suite can run against the same fixture to exercise
review/export/lifecycle/409/unknown-ACK guards under a Paddle profile.

The fixture `backend/tests/android_paddle_admission_server.py` requires explicit
simulation opt-in and a fresh disposable runtime:

```sh
python backend/tests/android_paddle_admission_server.py --runtime /tmp/paddle285-native --port 18196 --controlled-paddle
```

Use the locked environment and Python paths from the [profile fixture guide](paddle-profile.md).
Pass `libraryProofBaseUrl=http://10.0.2.2:18196` to scoped instrumentation classes.
The fixture runs real auth/CSRF/owner checks, upload transactions and run CAS, but
reuses controlled admission/completion with workers disabled. It does not construct
a Paddle runtime or load assets; requested `local_engine=paddleocr` is not a claim
of completed Paddle inference. Google is disabled and all data is synthetic.

Use `pytest backend/tests/test_android_paddle_admission_fixture.py -q` for fixture
regressions. Build/lint/JVM and emulator commands/toolchain remain in the Android
README. Save commands/source SHA/counters and restore emulator settings when done.
These protocol checks do not establish OCR quality, API24, release or physical
device acceptance; issue #291 tracks the cross-profile compatibility follow-up.
