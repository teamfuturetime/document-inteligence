# PaddleOCR operational profile — #283

`BackendProbe` accepts the backend's exact `paddleocr` provider name in both
`GET /api/v1/readiness` and `GET /api/v1/capabilities`. The shared
`BackendProviderMode` decoder also preserves `unconfigured`, `fixture`, and
`tesseract`; unknown names, wrong types, duplicate/missing fields and oversized
responses remain invalid.

The probe preserves the reported readiness, OCR readiness, auth mode, schemas,
limits and Google metadata. A Paddle profile is not evidence that its model is
ready: a 503 remains unavailable. Session verification and owner leases remain
required for authenticated reads. Existing persisted v1/v2 documents can be read
without enabling a new inference path.

Recognizing the profile alone does not grant inference admission. The shared
[Local policy in #285](local-paddle-admission.md) requires fresh readiness,
implemented features, schema and verified session/lease; UI/provenance integration
also depends on #284. The decoder does not relabel Paddle as Tesseract, select a
provider, download models or start OCR because it recognized the name.

## Controlled regression checks

- JVM: exact enum decoding, unknown-name rejection, existing Local/Google-only
  policies, and separation of profile decoding from capability admission.
- `PaddleBackendProbeTest`: actual Android `JsonReader` with controlled transport;
  both response contracts, reported metadata, 503, malformed fields and budgets.
- `NativePaddleProfileTest`: real HTTP, cookie/CSRF session and owner-scoped SQLite
  with controlled Paddle metadata; ready/unavailable cases, v1/v2 readback, stale
  owner lease, foreign-document 404 and unchanged document/event/export counters.
- Existing `NativeInvoiceLibraryTest`: actual session/library/review UI and
  activity recreation against the ready fixture, without document writes.

The test-only server reuses the synthetic invoice/library fixture. Its underlying
provider remains **unconfigured** and Google remains disabled. Only readiness and
capabilities responses are controlled; they carry
`X-Controlled-Fixture: paddle283-no-paddle-no-ocr`. Fixture pytest checks validate
those responses against backend models and reject any attempt to probe Paddle.

From the repository root, with the locked backend environment and `PYTHONPATH`
including `backend/src`, `pipeline/src` and `backend/tests`, start two disposable
servers in separate terminals (runtime paths must not exist):

```sh
python backend/tests/android_paddle_profile_server.py --runtime /tmp/paddle283-ready --port 18194
python backend/tests/android_paddle_profile_server.py --runtime /tmp/paddle283-unavailable --port 18195 --not-ready
```

Build/run with the toolchain in the [Android README](../README.md). Pass these
instrumentation runner arguments to the scoped native classes:

```text
paddleProfileBaseUrl=http://10.0.2.2:18194
paddleUnavailableBaseUrl=http://10.0.2.2:18195
invoiceProofBaseUrl=http://10.0.2.2:18194
```

Run the fixture tests with
`pytest backend/tests/test_android_paddle_profile_fixture.py -q`.
Stop only the servers/emulator you started and remove disposable runtimes when
finished. These checks establish protocol compatibility and controlled UI reads;
they do not establish real Paddle/Google OCR quality, API24, release or physical
device acceptance.
