# Issue122 failures, corrections and limits

No confirmed production defect was reproduced in this packet. The following failed/insufficient
attempts are retained, not removed from the history or converted into PASS.

| Attempt | Observation | Classification and correction |
| --- | --- | --- |
| Early screenshot captures | Semantics/hierarchy had scrolled, but UiAutomation screenshot still showed an earlier frame | Test-artifact synchronization defect. Frame-commit callback and PixelCopy for app windows; actual system windows remain UiAutomation. Original images retained; rendered JPEG preview checked visually after correction. |
| `smoke-precommit` | 2 tests:1PASS/1FAIL. Repeated Back used stale external-window state; MainActivity destroyed, then cleanup masked original context | New test harness defect. Gate Back on actual IME disappearance and MainActivity RESUMED; preserve primary exception with cleanup suppressed. Same assertions/deadlines retained. Corrected focused2PASS, followed by clean full/font executions. |
| Initial Ruff format check | One new Python-test expression formatted under old/root config | Test formatting/setup. Canonical checkout Ruff formatting fixed; original log retained, corrected whole-tree format/check PASS,14 controls PASS. |
| Early repository check | Interpreter editable install resolved old checkout ROOT and reported118Markdown | Invalid verification scope, not acceptance evidence. Set process-local PYTHONPATH to fixed checkout; repeated actual checker155/156/157Markdown as task docs evolved. |
| Host CIM read in sandbox | Access denied; apparent disk0 from restricted view | Environment permission diagnostic. Read-only inventory with appropriate access recorded actual CPU/RAM/free disk; no system setting changed. |
| Fixture evaluator | Generated two tracked evaluation receipt files | Expected tool side effect, outside task diff. Copies/diffs retained under runtime; exact original Git bytes restored. No evaluation result committed as new benchmark. |
| First full95 collector | Native XML95PASS and GradleSUCCESS, but capture archive bad checksum | Reviewer orchestration error: font phase started before capture completed and cleared shared task cache. Original XML/log/bad archive retained; not a product failure or complete evidence packet. Finish font/restore first, then sequential full95 attempt2 with capture mutex and fail-closed error receipt. No test/assertion/deadline change. |
| Initial final-packet assembly | Required `launcher-audit.json` had not yet been written, so assembly rejected the missing evidence | Fail-closed packet construction, not a product failure. Perform actual static launcher call-graph audit, write the proof and rebuild; all37 cases keep their original IDs. |

Paths above are relative to `runtime/issue122-postintegration-20261211/execution-cca2a65/logs/`.
Runtime command/receipt files record dirty precommit test execution separately from clean committed
full/font runs. Main baseline execution is distinct from all test-branch executions.

## Verification boundaries

- Actual MediaProvider/system Photo Picker covers PNG/JPEG, raw grant bytes, preview, cancel,
  replace/clear and selection recreation/rotation. Negative permission/input/provider cases are
  controlled providers; do not claim actual user grant-revocation across all Android providers.
- Existing native UI and real backend tests plus new history/value supplements cover persisted
  null/empty/unreviewed/omission/0, invalid confirmation, actual409/manual comparison and no replay.
  Some stale/duplicate callback/owner ordering evidence is explicitly JVM or controlled callback.
- Actual DocumentsUI cancel/save is separate from controlled destination tests. Saved bytes are
  compared with the same export receipt; no second export timestamp is normalized away to force equality.
- Font1.3/portrait/landscape are automated API36 emulator smoke with named screenshots/hierarchies,
  not a complete visual audit, human QA, accessibility certification or TalkBack conformance.
- Historical PR108/SystemUI ANR/20-second save timeout/stress results remain historical. A passing
  run does not prove all intermittency eliminated. No deadline/assertion was relaxed.
- No API24, real-device, production signing/release, OCR accuracy/quality, holdout or cloud acceptance.
  No OCR model/config/rules/gold/split change. Fixture evaluator is a contract check.
- Issue121/PR124 session/recovery implementation and final100 aggregation remain Tri's scope.
  A same-SHA proposal is not an agreement. Compare both packet baselines and rerun affected paths.
- Packet checker verifies membership/roles/path containment/actual hashes; it cannot attest source
  execution authenticity, native behavior or independent reviewer approval from metadata alone.
- Independent review by congtri2103 and Leader acceptance remain pending. No issue/PR is closed or merged.
