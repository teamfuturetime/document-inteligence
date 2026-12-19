# Web Word export #135 — browser evidence

PR [#236](https://github.com/teamfuturetime/document-inteligence/pull/236), base
`530bdf40b56adb67d2cc07a5c562f62ec5513059`. Backend DOCX from PR234 is unchanged.
Dependency integrated CI50521004308 succeeded 7/7; #134 remains OPEN for its own
acceptance. Owner authorized #135 implementation without treating missing
dependency review/acceptance as complete.

## Native browser downloads

`npm --prefix frontend run test:e2e -- invoice.spec.ts application.spec.ts`
passed **4/4**: PNG/JPEG/PDF invoices and application through actual
Tesseract/backend/SQLite and Chromium download events. Scripted corrections use
permitted development samples; they are workflow checks, not OCR accuracy.
`npm --prefix frontend run test:gemini` passed **2/2**: invoice v2 through the
actual backend/SQLite/DOCX renderer with **synthetic Google transport**, plus a
mobile provider-control test. No Google network request/live inference is claimed.

The committed helper [docx-download.ts](../../frontend/e2e/docx-download.ts)
checks status, MIME, canonical filename, no-store/nosniff/request ID and exact
persisted run/revision query. Pinned python-docx reads the actual downloaded ZIP.
All 5/7/21 header fields and all eight fields of each v2 item are compared to
persisted JSON, preserving order and encoding E. Only renderer-added soft-break
runs are removed; continuation fragments are joined without trimming. All nine
metadata entries are checked: eight identity/provenance values match JSON;
`exported_at` must be a valid timestamp between JSON export and download completion.
Separate requests legitimately have different export timestamps.

V2 fixture includes three items, duplicate `000DUP` codes, Vietnamese/XML-like
text, quantity `0001.25000000`, zero quantities/discounts and explicit reviewed
null. A cleared input becomes null under existing backend normalization, not a
frontend-invented empty value. Shared binary tests compare exact arbitrary bytes;
frontend performs no value conversion. No backend data/normalization change.

Native runs tested the helper changes committed as `5979a9f`; feature code is
from `babf4a5`/`65b4181`/`40e8b4e`, with responsive styling committed as `be6a305`.
Tests ran before those pending changes were committed without alteration. Final
Product CI on the PR verifies the committed head/base independently; its final
run/result is recorded on the PR, not inferred from these local hashes.

## Keyboard, focus and themes

`npm --prefix frontend run test:e2e -- keyboard-review.spec.ts` passed **4/4**:
1280px/light and 390px/dark, each with focus retained or intentionally moved.
Tab/End/ArrowUp/Enter/Space select Word, retry errors, download bytes and return
focus appropriately. The selector/action lock during download; no automatic JSON
fallback follows a Word/Excel error. Transport here is an **explicit HTTP double**,
not native DOCX content evidence. Four control screenshots were actually inspected
by the agent: readable wrapping, visible focus and no horizontal control overflow.
These screenshots are UI inspection, not independent human QA or Word rendering.

Actual DOCX all-page LibreOffice layout verification belongs to the unchanged
[backend report](docx-export-134-2026-12-20.md); #135 does not claim a new Word or
LibreOffice rendering run.

## Local validation and limits

Frontend contracts/typecheck/lint/format/build PASS; **270 tests / 21 files PASS**.
Shared API matrix29, review export36, controls4 and low-level download18 tests
include Word and JSON/XLSX regressions. Backend contracts29, repository/data
checks pass; required full backend/native/evaluation/browser/Windows validation
runs in Product CI for the final PR HEAD/base. No repeated backend suite is
claimed locally for frontend-only changes.

Initial direct Playwright invocation omitted config/baseURL and failed before
navigation. Corrected npm-script invocation passed; that failed setup is not
native evidence. Full unit validation found an old negative test still treating
lowercase docx as unsupported; `04b5f12` retains uppercase/unknown rejection and
the final suite passes. No failed run is represented as passing.

Runtime files remain ignored in `runtime/verification/docx-web-135/`: native
DOCX/JSON/readback summaries, keyboard screenshots and traces. The following
hashes identify five local downloads; timestamps and ZIP metadata may differ on
another request. Chromium **156.0.8078.4**, Playwright **1.64.1**, Node **24.16.0**, python-docx **1.2.0**, Python **3.14.5** were used.

<!-- Sample inventory from local native readback summaries follows. -->

| Local sample | Document / run / revision | Header fields / items | DOCX SHA-256 |
| --- | --- | --- | --- |
| application-native-applica-0e23b-reload-and-persisted-export | `fd90c4c93d6546798bb91420f8fc9073` / `bef41f1c8b874aa5a9e09e08f01448b7` / 3 | 7 / 0 | `b81ec7086304d24b6e08d6b11717a885c10595d40f6f97fd47460512c5c348b0` |
| invoice-native-invoice-jpe-e1a44-t-confirm-and-JSON-download | `6ab5ab5c8a4546a99c4503c61dfd804d` / `fe632910f6b74d9cbdd6db275ffe1807` / 3 | 5 / 0 | `6faf37347c5fd803374e1b03a4876522eb1bcd8db5e5651b6441569a2c779949` |
| invoice-native-invoice-pdf-b6c22-t-confirm-and-JSON-download | `68dc7f305187462ebf7a322890e051e3` / `e43c828ed33d490fb1501abe9ce00da0` / 3 | 5 / 0 | `4fd4ebd951b5618a7664df77fbc32c443366301ef28129a158374e69c987ff44` |
| invoice-native-invoice-png-171aa-t-confirm-and-JSON-download | `0ea801704a11473e9f308d57343d3177` / `cc7dc0317aad462fa86ab7438525cb0b` / 3 | 5 / 0 | `83e3b232ddf8fa4502c0719214663308bfaae97523ad68aa35857e463f0fd636` |
| gemini.mock.ts-Google-mock-35910--persisted-rows-and-v2-JSON | `ee4e3af438bb4145affe7aca4eb1f8da` / `c46e50ca1dea42f496b86976635a9d62` / 2 | 21 / 3 | `9aa5180dc923fb018927200dceb7f21ad3edc34d76946288eeeef574ad1c9ac4` |
