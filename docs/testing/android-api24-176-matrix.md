# API24 matrix after G03 font130 verification

Main9e39eedf374d858fd4b76cab625d90f3c32158c6; G03 execution `8d697089fab15221261c56d53bca7032b25b4c84`. All37 original IDs/requirements retained. **37 per-criterion PASS**; independent review, EG179-01 raw verification and Leader acceptance remain pending.

| ID | Original requirement | Impact / rerun | Verdict | Evidence / limitation |
|---|---|---|---|---|
| A01 | Exact source, original workspace preservation, clean execution checkout | UNAFFECTED / source proof | PASS | Current source/environment/hash audit; production/native source identity verified. |
| A02 | #105/#110 and #112/#114 corrections on main | UNAFFECTED / source proof | PASS | Current source/environment/hash audit; production/native source identity verified. |
| A03 | Tool/model/input provenance | UNAFFECTED / source proof | PASS | Current source/environment/hash audit; production/native source identity verified. |
| A04 | Complete acceptance source dependency | UNAFFECTED / source proof | PASS | Integrated #177 preserved; unchanged7 cancellation methods PASS in correction native105. R179/EG reviewer gates separately pending. |
| B01 | Actual system picker PNG selection and preview | AFFECTED / rerun attempted | PASS | Fresh API24 picker6/6 at e9b96d0; driver exit0 + verified cleanup; later raw-exec path transport covered by18 host controls. |
| B02 | Actual system picker JPEG selection and preview | AFFECTED / rerun attempted | PASS | Fresh API24 picker6/6 at e9b96d0; driver exit0 + verified cleanup; later raw-exec path transport covered by18 host controls. Fresh font130 subset at8d69708 also executes the unchanged picker controls with current owner-observation transport. |
| B03 | Picker cancel preserves Empty and prior Ready selection | AFFECTED / rerun attempted | PASS | Fresh API24 picker6/6 at e9b96d0; driver exit0 + verified cleanup; later raw-exec path transport covered by18 host controls. Fresh font130 subset at8d69708 also executes the unchanged picker controls with current owner-observation transport. |
| B04 | Replace then clear selected image | AFFECTED / rerun attempted | PASS | Fresh API24 picker6/6 at e9b96d0; driver exit0 + verified cleanup; later raw-exec path transport covered by18 host controls. Fresh font130 subset at8d69708 also executes the unchanged picker controls with current owner-observation transport. |
| B05 | Portrait/landscape and Activity recreation retain preview | AFFECTED / rerun attempted | PASS | Fresh API24 picker6/6 at e9b96d0; driver exit0 + verified cleanup; later raw-exec path transport covered by18 host controls. Fresh font130 subset at8d69708 also executes the unchanged picker controls with current owner-observation transport. |
| B06 | Lost URI permission and invalid/oversize image recovery | UNAFFECTED / source proof | PASS | Historical applicable / unchanged relevant source; correction105 native PASS at ac9, overall cleanup failed (retained). |
| B07 | Held source returns after clear/reselect | UNAFFECTED / source proof | PASS | Historical applicable / unchanged relevant source; correction105 native PASS at ac9, overall cleanup failed (retained). |
| B08 | One picker launcher and no broad-storage permission | UNAFFECTED / source proof | PASS | Current source/environment/hash audit; production/native source identity verified. |
| C01 | Real OCR machine prediction separate from reviewed values | UNAFFECTED / source proof | PASS | Historical applicable / unchanged relevant source; correction105 native PASS at ac9, overall cleanup failed (retained). |
| C02 | Explicit null delete -> save -> reload | UNAFFECTED / source proof | PASS | Historical applicable / unchanged relevant source; correction105 native PASS at ac9, overall cleanup failed (retained). |
| C03 | Unreviewed/restore differs from explicit null | UNAFFECTED / source proof | PASS | Historical applicable / unchanged relevant source; correction105 native PASS at ac9, overall cleanup failed (retained). |
| C04 | Empty string differs from null and unreviewed | UNAFFECTED / source proof | PASS | Historical applicable / unchanged relevant source; correction105 native PASS at ac9, overall cleanup failed (retained). |
| C05 | Numeric zero save/reload/export | UNAFFECTED / source proof | PASS | Historical applicable / unchanged relevant source; correction105 native PASS at ac9, overall cleanup failed (retained). |
| C06 | Required invalid/null field blocks confirm | UNAFFECTED / source proof | PASS | Historical applicable / unchanged relevant source; correction105 native PASS at ac9, overall cleanup failed (retained). |
| D01 | Two editors produce actual HTTP409 | UNAFFECTED / source proof | PASS | Historical applicable / unchanged relevant source; correction105 native PASS at ac9, overall cleanup failed (retained). |
| D02 | Local draft/manual comparison/no auto replay | UNAFFECTED / source proof | PASS | Historical applicable / unchanged relevant source; correction105 native PASS at ac9, overall cleanup failed (retained). |
| D03 | Rotation/recreation retains owner-correct local draft | UNAFFECTED / source proof | PASS | Historical applicable / unchanged relevant source; correction105 native PASS at ac9, overall cleanup failed (retained). |
| D04 | Owner/run/revision/status changes gate confirm/export | UNAFFECTED / source proof | PASS | Historical applicable / unchanged relevant source; correction105 native PASS at ac9, overall cleanup failed (retained). |
| E01 | Actual DocumentsUI cancel and verified-owner rebind | UNAFFECTED / source proof | PASS | Historical applicable / unchanged relevant source; correction105 native PASS at ac9, overall cleanup failed (retained). |
| E02 | Actual DocumentsUI save persisted server JSON | UNAFFECTED / source proof | PASS | Historical applicable / unchanged relevant source; correction105 native PASS at ac9, overall cleanup failed (retained). |
| E03 | One export only and numeric zero/identity | UNAFFECTED / source proof | PASS | Historical applicable / unchanged relevant source; correction105 native PASS at ac9, overall cleanup failed (retained). |
| E04 | Logout retains user-created export file | UNAFFECTED / source proof | PASS | Historical applicable / unchanged relevant source; correction105 native PASS at ac9, overall cleanup failed (retained). |
| F01 | Result-before-RESUMED is held pending | UNAFFECTED / source proof | PASS | Historical applicable / unchanged relevant source; correction105 native PASS at ac9, overall cleanup failed (retained). |
| F02 | STARTED with early session verification remains gated | UNAFFECTED / source proof | PASS | Historical applicable / unchanged relevant source; correction105 native PASS at ac9, overall cleanup failed (retained). |
| F03 | Fresh read checks owner/document/run/input/revision/status | UNAFFECTED / source proof | PASS | Historical applicable / unchanged relevant source; correction105 native PASS at ac9, overall cleanup failed (retained). |
| F04 | Stale owner or revision never writes | UNAFFECTED / source proof | PASS | Historical applicable / unchanged relevant source; correction105 native PASS at ac9, overall cleanup failed (retained). |
| F05 | Cancel and duplicate callback do not replay | UNAFFECTED / source proof | PASS | Historical applicable / unchanged relevant source; correction105 native PASS at ac9, overall cleanup failed (retained). |
| F06 | Read-only refresh does not export or replay writes | UNAFFECTED / source proof | PASS | Historical applicable / unchanged relevant source; correction105 native PASS at ac9, overall cleanup failed (retained). |
| F07 | Preserve both #111 corrections (#112 and #114) | UNAFFECTED / source proof | PASS | Historical applicable / unchanged relevant source; correction105 native PASS at ac9, overall cleanup failed (retained). |
| G01 | Portrait smoke | UNAFFECTED / source proof | PASS | Historical applicable / unchanged relevant source; correction105 native PASS at ac9, overall cleanup failed (retained). |
| G02 | Landscape/recreation smoke | UNAFFECTED / source proof | PASS | Historical applicable / unchanged relevant source; correction105 native PASS at ac9, overall cleanup failed (retained). |
| G03 | Font scale130% | AFFECTED / fresh6-method subset | PASS | API24 actual in-app font1.3, native6/6, driver0/cleanup verified at8d69708. First wrapper restoration FAIL retained; exact raw settings independently repaired/verified, no native rerun for repair. |
| G04 | Restore task emulator settings and cleanup | AFFECTED / verified repair | PASS | EXACT-RESTORATION-REPAIR.json and FINAL-G03-VERIFICATION.json: exact raw null/1/null, effective font1.0, all owned files/rows/directory absent; initial mismatch remains failed. |

Do not relabel original750 / correction1136 artifacts or native105 as fresh here. Only six affected native methods ran once (plus failed setup before instrumentation);21 host controls include prior18, not additional native tests. G03 is a per-criterion composite of native behavioral PASS, verified media cleanup and exact restoration repair, not one overall-green wrapper. Old font/native/ADB255 failures remain retained. EG179-01 is still PENDING_REVIEWER_VERIFICATION.

<details>
<summary>Pre-G03 correction matrix (historical attribution)</summary>

# R179-01 correction: original37-ID impact and acceptance matrix

Main `d192bb7d29933afa9ce1a78589745bc5bc9ba0bf`. No Android production/native assertion change. Original750 evidence is preserved.

| ID | Original requirement | Impact / rerun | Verdict | Evidence / limitation |
|---|---|---|---|---|
| A01 | Exact source, original workspace preservation, clean execution checkout | UNAFFECTED / source proof | PASS | Current source/environment/hash audit; production/native source identity verified. |
| A02 | #105/#110 and #112/#114 corrections on main | UNAFFECTED / source proof | PASS | Current source/environment/hash audit; production/native source identity verified. |
| A03 | Tool/model/input provenance | UNAFFECTED / source proof | PASS | Current source/environment/hash audit; production/native source identity verified. |
| A04 | Complete acceptance source dependency | UNAFFECTED / source proof | PASS | Integrated #177 preserved; unchanged7 cancellation methods PASS in correction native105. R179/EG reviewer gates separately pending. |
| B01 | Actual system picker PNG selection and preview | AFFECTED / rerun attempted | PASS | Fresh API24 picker6/6 at e9b96d0; driver exit0 + verified cleanup; later raw-exec path transport covered by18 host controls. |
| B02 | Actual system picker JPEG selection and preview | AFFECTED / rerun attempted | PASS | Fresh API24 picker6/6 at e9b96d0; driver exit0 + verified cleanup; later raw-exec path transport covered by18 host controls. |
| B03 | Picker cancel preserves Empty and prior Ready selection | AFFECTED / rerun attempted | PASS | Fresh API24 picker6/6 at e9b96d0; driver exit0 + verified cleanup; later raw-exec path transport covered by18 host controls. |
| B04 | Replace then clear selected image | AFFECTED / rerun attempted | PASS | Fresh API24 picker6/6 at e9b96d0; driver exit0 + verified cleanup; later raw-exec path transport covered by18 host controls. |
| B05 | Portrait/landscape and Activity recreation retain preview | AFFECTED / rerun attempted | PASS | Fresh API24 picker6/6 at e9b96d0; driver exit0 + verified cleanup; later raw-exec path transport covered by18 host controls. |
| B06 | Lost URI permission and invalid/oversize image recovery | UNAFFECTED / source proof | PASS | Historical applicable / unchanged relevant source; correction105 native PASS at ac9, overall cleanup failed (retained). |
| B07 | Held source returns after clear/reselect | UNAFFECTED / source proof | PASS | Historical applicable / unchanged relevant source; correction105 native PASS at ac9, overall cleanup failed (retained). |
| B08 | One picker launcher and no broad-storage permission | UNAFFECTED / source proof | PASS | Current source/environment/hash audit; production/native source identity verified. |
| C01 | Real OCR machine prediction separate from reviewed values | UNAFFECTED / source proof | PASS | Historical applicable / unchanged relevant source; correction105 native PASS at ac9, overall cleanup failed (retained). |
| C02 | Explicit null delete -> save -> reload | UNAFFECTED / source proof | PASS | Historical applicable / unchanged relevant source; correction105 native PASS at ac9, overall cleanup failed (retained). |
| C03 | Unreviewed/restore differs from explicit null | UNAFFECTED / source proof | PASS | Historical applicable / unchanged relevant source; correction105 native PASS at ac9, overall cleanup failed (retained). |
| C04 | Empty string differs from null and unreviewed | UNAFFECTED / source proof | PASS | Historical applicable / unchanged relevant source; correction105 native PASS at ac9, overall cleanup failed (retained). |
| C05 | Numeric zero save/reload/export | UNAFFECTED / source proof | PASS | Historical applicable / unchanged relevant source; correction105 native PASS at ac9, overall cleanup failed (retained). |
| C06 | Required invalid/null field blocks confirm | UNAFFECTED / source proof | PASS | Historical applicable / unchanged relevant source; correction105 native PASS at ac9, overall cleanup failed (retained). |
| D01 | Two editors produce actual HTTP409 | UNAFFECTED / source proof | PASS | Historical applicable / unchanged relevant source; correction105 native PASS at ac9, overall cleanup failed (retained). |
| D02 | Local draft/manual comparison/no auto replay | UNAFFECTED / source proof | PASS | Historical applicable / unchanged relevant source; correction105 native PASS at ac9, overall cleanup failed (retained). |
| D03 | Rotation/recreation retains owner-correct local draft | UNAFFECTED / source proof | PASS | Historical applicable / unchanged relevant source; correction105 native PASS at ac9, overall cleanup failed (retained). |
| D04 | Owner/run/revision/status changes gate confirm/export | UNAFFECTED / source proof | PASS | Historical applicable / unchanged relevant source; correction105 native PASS at ac9, overall cleanup failed (retained). |
| E01 | Actual DocumentsUI cancel and verified-owner rebind | UNAFFECTED / source proof | PASS | Historical applicable / unchanged relevant source; correction105 native PASS at ac9, overall cleanup failed (retained). |
| E02 | Actual DocumentsUI save persisted server JSON | UNAFFECTED / source proof | PASS | Historical applicable / unchanged relevant source; correction105 native PASS at ac9, overall cleanup failed (retained). |
| E03 | One export only and numeric zero/identity | UNAFFECTED / source proof | PASS | Historical applicable / unchanged relevant source; correction105 native PASS at ac9, overall cleanup failed (retained). |
| E04 | Logout retains user-created export file | UNAFFECTED / source proof | PASS | Historical applicable / unchanged relevant source; correction105 native PASS at ac9, overall cleanup failed (retained). |
| F01 | Result-before-RESUMED is held pending | UNAFFECTED / source proof | PASS | Historical applicable / unchanged relevant source; correction105 native PASS at ac9, overall cleanup failed (retained). |
| F02 | STARTED with early session verification remains gated | UNAFFECTED / source proof | PASS | Historical applicable / unchanged relevant source; correction105 native PASS at ac9, overall cleanup failed (retained). |
| F03 | Fresh read checks owner/document/run/input/revision/status | UNAFFECTED / source proof | PASS | Historical applicable / unchanged relevant source; correction105 native PASS at ac9, overall cleanup failed (retained). |
| F04 | Stale owner or revision never writes | UNAFFECTED / source proof | PASS | Historical applicable / unchanged relevant source; correction105 native PASS at ac9, overall cleanup failed (retained). |
| F05 | Cancel and duplicate callback do not replay | UNAFFECTED / source proof | PASS | Historical applicable / unchanged relevant source; correction105 native PASS at ac9, overall cleanup failed (retained). |
| F06 | Read-only refresh does not export or replay writes | UNAFFECTED / source proof | PASS | Historical applicable / unchanged relevant source; correction105 native PASS at ac9, overall cleanup failed (retained). |
| F07 | Preserve both #111 corrections (#112 and #114) | UNAFFECTED / source proof | PASS | Historical applicable / unchanged relevant source; correction105 native PASS at ac9, overall cleanup failed (retained). |
| G01 | Portrait smoke | UNAFFECTED / source proof | PASS | Historical applicable / unchanged relevant source; correction105 native PASS at ac9, overall cleanup failed (retained). |
| G02 | Landscape/recreation smoke | UNAFFECTED / source proof | PASS | Historical applicable / unchanged relevant source; correction105 native PASS at ac9, overall cleanup failed (retained). |
| G03 | Font scale130% | AFFECTED / rerun attempted | BLOCKED | Historical API24 font6/6 remains reference. Correction font attempts fail after host ADB255/stale request; fresh font completion blocked. No false PASS. |
| G04 | Restore task emulator settings and cleanup | AFFECTED / rerun attempted | PASS | FINAL-DEVICE-CLEANUP.json verifies owned file/row absence and exact raw settings; earlier failed cleanup receipts retained. |

Summary:36 PASS /0 FAIL /1 BLOCKED /0 NOT_RUN /0 NOT_APPLICABLE. G03 is an environment/harness execution gate, not a newly demonstrated production defect. Independent review and raw handoff remain pending.


<details>
<summary>Pre-correction matrix (historical attribution)</summary>

# API24 acceptance matrix — Issue176, synchronized main

Late-main update: PR162 merged while CI ran. Latest synchronized main is `3295f9cbe82ba6a498d98a45afaeb75c178a80d0` (frontend upload UI only, four paths); a second merge preserves all history. Android/backend/pipeline/contracts/scripts/data/workflow trees match clean execution `d2c1240abd97b3ac158b603a2d91c8c45a00f5b2` exactly. Runtime results remain attributed to the earlier execution, verified applicable here; they are not a new native run at latest main. Five source/inventory criteria are VERIFIED_FRESH;32 runtime criteria are VERIFIED_HISTORICAL_APPLICABLE to this late checkpoint. All37 per-criterion verdicts remain PASS, pending independent review.

Frozen main: `c67a15540ad6805aaba19fdebca3f18468540247`; clean execution head: `d2c1240abd97b3ac158b603a2d91c8c45a00f5b2`.
Previous main `8ed424c15cd90bdcad88d254b5a2ceffbfb3bc38` and previous head `751aee32e7323dce13c463c5251e95b87936adeb` are historical.
All original37 IDs/requirements retained. Current per-criterion result: **37 PASS /0 FAIL /0 BLOCKED**, with final checkpoint attribution above after source reconciliation. This is author technical evidence, pending independent review and Leader acceptance.

Native execution is **76 completed PASS before a host ADB255 interruption +29 remaining PASS**, covering105 unique methods; **not one full105/105 green run**. Font130 subset6/6 overlaps. Do not add subsets or historical API36 results. One unchanged API36-only NativeOfflineRecoveryTest is outside this API24 run, not counted PASS. The seven cancellation controls passed unchanged, including held-writer POLLERR and1500ms. A04 is now verified after PR178 integration.

Private evidence: `runtime/pr179-main-sync-20261216/`; original packet preserved under `runtime/issue176-api24-ui-export/`. Final branch head and exact-headCI are recorded by PR179 publication/readback; later managed changes are documentation only relative to execution source. No raw artifacts committed or public-uploaded.

| ID | Original requirement | Impact | Check/evidence | Current verdict | Classification |
|---|---|---|---|---|---|
| A01 | Exact source, original workspace preservation, clean execution checkout | AFFECTED | SOURCE-IDENTITY.json / MODEL-HASHES.json / DEVICE-CLEANUP.json | PASS / VERIFIED_FRESH | static/inventory |
| A02 | #105/#110 and #112/#114 corrections on main | AFFECTED | SOURCE-IDENTITY.json / MODEL-HASHES.json / DEVICE-CLEANUP.json | PASS / VERIFIED_FRESH | static/inventory |
| A03 | Tool/model/input provenance | AFFECTED | SOURCE-IDENTITY.json / MODEL-HASHES.json / DEVICE-CLEANUP.json | PASS / VERIFIED_FRESH | static/inventory |
| A04 | Complete acceptance source dependency | AFFECTED | UploadInputCancellationTest seven unchanged controls + host rollback | PASS / VERIFIED_HISTORICAL_APPLICABLE | static/inventory |
| B01 | Actual system picker PNG selection and preview | AFFECTED | NativeSystemPickerTest / PostIntegrationPickerTest / selection controls | PASS / VERIFIED_HISTORICAL_APPLICABLE | B01-B05 actual API24 ACTION_OPEN_DOCUMENT/DocumentsUI; B06-B07 controlled provider; B08 source/APK |
| B02 | Actual system picker JPEG selection and preview | AFFECTED | NativeSystemPickerTest / PostIntegrationPickerTest / selection controls | PASS / VERIFIED_HISTORICAL_APPLICABLE | B01-B05 actual API24 ACTION_OPEN_DOCUMENT/DocumentsUI; B06-B07 controlled provider; B08 source/APK |
| B03 | Picker cancel preserves Empty and prior Ready selection | UNAFFECTED_DIRECT_SOURCE | NativeSystemPickerTest / PostIntegrationPickerTest / selection controls | PASS / VERIFIED_HISTORICAL_APPLICABLE | B01-B05 actual API24 ACTION_OPEN_DOCUMENT/DocumentsUI; B06-B07 controlled provider; B08 source/APK |
| B04 | Replace then clear selected image | UNAFFECTED_DIRECT_SOURCE | NativeSystemPickerTest / PostIntegrationPickerTest / selection controls | PASS / VERIFIED_HISTORICAL_APPLICABLE | B01-B05 actual API24 ACTION_OPEN_DOCUMENT/DocumentsUI; B06-B07 controlled provider; B08 source/APK |
| B05 | Portrait/landscape and Activity recreation retain preview | UNAFFECTED_DIRECT_SOURCE | NativeSystemPickerTest / PostIntegrationPickerTest / selection controls | PASS / VERIFIED_HISTORICAL_APPLICABLE | B01-B05 actual API24 ACTION_OPEN_DOCUMENT/DocumentsUI; B06-B07 controlled provider; B08 source/APK |
| B06 | Lost URI permission and invalid/oversize image recovery | AFFECTED | NativeSystemPickerTest / PostIntegrationPickerTest / selection controls | PASS / VERIFIED_HISTORICAL_APPLICABLE | B01-B05 actual API24 ACTION_OPEN_DOCUMENT/DocumentsUI; B06-B07 controlled provider; B08 source/APK |
| B07 | Held source returns after clear/reselect | AFFECTED | NativeSystemPickerTest / PostIntegrationPickerTest / selection controls | PASS / VERIFIED_HISTORICAL_APPLICABLE | B01-B05 actual API24 ACTION_OPEN_DOCUMENT/DocumentsUI; B06-B07 controlled provider; B08 source/APK |
| B08 | One picker launcher and no broad-storage permission | UNAFFECTED_DIRECT_SOURCE | NativeSystemPickerTest / PostIntegrationPickerTest / selection controls | PASS / VERIFIED_FRESH | B01-B05 actual API24 ACTION_OPEN_DOCUMENT/DocumentsUI; B06-B07 controlled provider; B08 source/APK |
| C01 | Real OCR machine prediction separate from reviewed values | AFFECTED | PostIntegrationReviewValuesTest / NativeReviewUiTest / NativeDocumentsUiTest | PASS / VERIFIED_HISTORICAL_APPLICABLE | native Activity/real HTTP, SQLite and native Tesseract; controlled input provider |
| C02 | Explicit null delete -> save -> reload | AFFECTED | PostIntegrationReviewValuesTest / NativeReviewUiTest / NativeDocumentsUiTest | PASS / VERIFIED_HISTORICAL_APPLICABLE | native Activity/real HTTP, SQLite and native Tesseract; controlled input provider |
| C03 | Unreviewed/restore differs from explicit null | UNAFFECTED_DIRECT_SOURCE | PostIntegrationReviewValuesTest / NativeReviewUiTest / NativeDocumentsUiTest | PASS / VERIFIED_HISTORICAL_APPLICABLE | native Activity/real HTTP, SQLite and native Tesseract; controlled input provider |
| C04 | Empty string differs from null and unreviewed | UNAFFECTED_DIRECT_SOURCE | PostIntegrationReviewValuesTest / NativeReviewUiTest / NativeDocumentsUiTest | PASS / VERIFIED_HISTORICAL_APPLICABLE | native Activity/real HTTP, SQLite and native Tesseract; controlled input provider |
| C05 | Numeric zero save/reload/export | UNAFFECTED_DIRECT_SOURCE | PostIntegrationReviewValuesTest / NativeReviewUiTest / NativeDocumentsUiTest | PASS / VERIFIED_HISTORICAL_APPLICABLE | native Activity/real HTTP, SQLite and native Tesseract; controlled input provider |
| C06 | Required invalid/null field blocks confirm | UNAFFECTED_DIRECT_SOURCE | PostIntegrationReviewValuesTest / NativeReviewUiTest / NativeDocumentsUiTest | PASS / VERIFIED_HISTORICAL_APPLICABLE | native Activity/real HTTP, SQLite and native Tesseract; controlled input provider |
| D01 | Two editors produce actual HTTP409 | AFFECTED | PostIntegrationCasEvidenceTest / NativeExportResultTest | PASS / VERIFIED_HISTORICAL_APPLICABLE | actual backend CAS409 and explicit manual comparison; native recreation/owner controls |
| D02 | Local draft/manual comparison/no auto replay | AFFECTED | PostIntegrationCasEvidenceTest / NativeExportResultTest | PASS / VERIFIED_HISTORICAL_APPLICABLE | actual backend CAS409 and explicit manual comparison; native recreation/owner controls |
| D03 | Rotation/recreation retains owner-correct local draft | UNAFFECTED_DIRECT_SOURCE | PostIntegrationCasEvidenceTest / NativeExportResultTest | PASS / VERIFIED_HISTORICAL_APPLICABLE | actual backend CAS409 and explicit manual comparison; native recreation/owner controls |
| D04 | Owner/run/revision/status changes gate confirm/export | UNAFFECTED_DIRECT_SOURCE | PostIntegrationCasEvidenceTest / NativeExportResultTest | PASS / VERIFIED_HISTORICAL_APPLICABLE | actual backend CAS409 and explicit manual comparison; native recreation/owner controls |
| E01 | Actual DocumentsUI cancel and verified-owner rebind | AFFECTED | NativeDocumentsUiTest / server-export-bytes exact comparison | PASS / VERIFIED_HISTORICAL_APPLICABLE | actual API24 CREATE_DOCUMENT/DocumentsUI; real saved bytes and passive HTTP body capture |
| E02 | Actual DocumentsUI save persisted server JSON | AFFECTED | NativeDocumentsUiTest / server-export-bytes exact comparison | PASS / VERIFIED_HISTORICAL_APPLICABLE | actual API24 CREATE_DOCUMENT/DocumentsUI; real saved bytes and passive HTTP body capture |
| E03 | One export only and numeric zero/identity | AFFECTED | NativeDocumentsUiTest / server-export-bytes exact comparison | PASS / VERIFIED_HISTORICAL_APPLICABLE | actual API24 CREATE_DOCUMENT/DocumentsUI; real saved bytes and passive HTTP body capture |
| E04 | Logout retains user-created export file | UNAFFECTED_DIRECT_SOURCE | NativeDocumentsUiTest / server-export-bytes exact comparison | PASS / VERIFIED_HISTORICAL_APPLICABLE | actual API24 CREATE_DOCUMENT/DocumentsUI; real saved bytes and passive HTTP body capture |
| F01 | Result-before-RESUMED is held pending | UNAFFECTED_DIRECT_SOURCE | NativeExportResultTest / ReviewLifecycleTest / review coordinator controls | PASS / VERIFIED_HISTORICAL_APPLICABLE | controlled lifecycle/result/provider; real Activity/backend and counted destination; separate actual E cases |
| F02 | STARTED with early session verification remains gated | UNAFFECTED_DIRECT_SOURCE | NativeExportResultTest / ReviewLifecycleTest / review coordinator controls | PASS / VERIFIED_HISTORICAL_APPLICABLE | controlled lifecycle/result/provider; real Activity/backend and counted destination; separate actual E cases |
| F03 | Fresh read checks owner/document/run/input/revision/status | UNAFFECTED_DIRECT_SOURCE | NativeExportResultTest / ReviewLifecycleTest / review coordinator controls | PASS / VERIFIED_HISTORICAL_APPLICABLE | controlled lifecycle/result/provider; real Activity/backend and counted destination; separate actual E cases |
| F04 | Stale owner or revision never writes | UNAFFECTED_DIRECT_SOURCE | NativeExportResultTest / ReviewLifecycleTest / review coordinator controls | PASS / VERIFIED_HISTORICAL_APPLICABLE | controlled lifecycle/result/provider; real Activity/backend and counted destination; separate actual E cases |
| F05 | Cancel and duplicate callback do not replay | UNAFFECTED_DIRECT_SOURCE | NativeExportResultTest / ReviewLifecycleTest / review coordinator controls | PASS / VERIFIED_HISTORICAL_APPLICABLE | controlled lifecycle/result/provider; real Activity/backend and counted destination; separate actual E cases |
| F06 | Read-only refresh does not export or replay writes | UNAFFECTED_DIRECT_SOURCE | NativeExportResultTest / ReviewLifecycleTest / review coordinator controls | PASS / VERIFIED_HISTORICAL_APPLICABLE | controlled lifecycle/result/provider; real Activity/backend and counted destination; separate actual E cases |
| F07 | Preserve both #111 corrections (#112 and #114) | UNAFFECTED_DIRECT_SOURCE | NativeExportResultTest / ReviewLifecycleTest / review coordinator controls | PASS / VERIFIED_HISTORICAL_APPLICABLE | controlled lifecycle/result/provider; real Activity/backend and counted destination; separate actual E cases |
| G01 | Portrait smoke | UNAFFECTED_DIRECT_SOURCE | PostIntegrationUiSmokeTest / font130 subset / cleanup receipts | PASS / VERIFIED_HISTORICAL_APPLICABLE | automated API24 orientation/font smoke; not human QA or screen-reader conformance |
| G02 | Landscape/recreation smoke | UNAFFECTED_DIRECT_SOURCE | PostIntegrationUiSmokeTest / font130 subset / cleanup receipts | PASS / VERIFIED_HISTORICAL_APPLICABLE | automated API24 orientation/font smoke; not human QA or screen-reader conformance |
| G03 | Font scale130% | UNAFFECTED_DIRECT_SOURCE | PostIntegrationUiSmokeTest / font130 subset / cleanup receipts | PASS / VERIFIED_HISTORICAL_APPLICABLE | automated API24 orientation/font smoke; not human QA or screen-reader conformance |
| G04 | Restore task emulator settings and cleanup | AFFECTED | PostIntegrationUiSmokeTest / font130 subset / cleanup receipts | PASS / VERIFIED_FRESH | automated API24 orientation/font smoke; not human QA or screen-reader conformance |

Actual ACTION_OPEN_DOCUMENT/CREATE_DOCUMENT uses com.android.documentsui on API24 Google x86_64 revision27. Controlled provider, injected lifecycle/callback and actualHTTP/Tesseract evidence remain separate. No screen-reader/humanQA/real-device/OCR-quality certification. Some raw screenshots capture transition/rotation frames; do not treat each as settled visual acceptance. Assertions, hierarchies, byte/hash and history/counter observations remain primary. Independent reviewer assesses the retained host-aborted attempt alongside continuation evidence.

</details>


</details>
