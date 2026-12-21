# Local engine labels (#284)

`RunRecognition` reads `engine`, `engine_version` and `local_engine` from each
run's own metadata, including history. `tesseract` and `paddleocr` have explicit
labels; missing/unknown names are displayed as unknown. A version alone never
identifies an engine. Older Tesseract records without `engine` remain unknown;
the current profile must not fill that gap or invent a version.

Queued/running records show only requested engine metadata and an explicit
not-yet-executed notice. A failed/unavailable run uses an attempted-engine label,
not a success claim. Google model, primary model/error and successful fallback
remain separate; Google runs receive no Local execution label.

The connection panel and Local choice describe the current profile only. These
labels do not change availability/admission, submit OCR, save reviews or rewrite
historical metadata. #283 recognizes profiles; #285 owns Paddle admission.
All existing owner/session/lifecycle gates remain in effect.

JVM mapping/policy regressions and `LocalEnginePanelTest` cover missing/unknown,
requested engines, profile changes, history restoration, selection no-submit
and Google fallback. The controlled Compose cases also run in Android CI.

For actual Android HTTP/auth/SQLite history/UI/recreation, start the test-only
`backend/tests/android_engine_history_server.py --runtime <fresh-path> --port 18695`
in the locked backend environment (include backend/tests on PYTHONPATH). Run
`NativeLocalEngineHistoryTest` with `invoiceExportBaseUrl=http://10.0.2.2:18695`.
The fixture explicitly seeds synthetic engine/version strings; its provider is
unconfigured, Google disabled and OCR never executes. Counters prove browsing
does not add document writes, revisions, events or exports. This is not engine
quality, model-version authenticity or real-device acceptance.
