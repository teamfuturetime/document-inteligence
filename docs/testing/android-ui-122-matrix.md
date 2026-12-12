# Issue122 acceptance mapping

See [baseline](android-ui-122-baseline.md) and [machine-readable definitions](android-ui-122-matrix.json).

All 37 preparation IDs are retained. New test methods supplement existing source, not a new competing suite. Results live in the runtime packet; this table is not a PASS claim.

| IDs | Execution and evidence |
| --- | --- |
| A01-A04 | Freeze/source/ancestry/tool/model/input proof and gate |
| B01-B05 | Existing NativeSystemPickerTest PNG-to-OCR plus new actual system JPEG/cancel/replace/clear/rotation cases; raw URI bytes/hash and visible preview |
| B06-B07 | Existing controlled ContentImageReader/SelectionUi/ViewModel cases; never called actual grant revocation |
| B08 | Source and built APK permission/launcher audit |
| C01-C06 | Existing NativeDocumentsUi/NativeReviewProof/ReviewMapping plus explicit persisted empty/unreviewed observations where missing |
| D01-D04 | Existing NativeReviewUi real remote editor/409 and lifecycle/owner oracles, with backend history evidence |
| E01-E04 | Existing NativeDocumentsUi actual cancel/save/receipt/file-retained-after-logout |
| F01-F07 | Existing NativeExportResult real STARTED/backend plus controlled destination/callback tests; actual chooser separately E01 |
| G01-G03 | Portrait/landscape/font1.3 with screenshots/hierarchies and reachable actions |
| G04 | Settings/network/task-owned process and fixture cleanup receipt |

Do not infer native PASS from JVM names, static source identity, CI compilation, or historic feature-branch runs. Do not sum focused/full/portable overlapping counts. Record failures and the actual execution commit/dirty state. PR124 recovery probes and Issue121 remain Tri scope; #100 aggregates after baseline comparison and review.
