# Local invoice cell editor (#223)

`InvoiceDraft` transforms immutable `InvoiceEdits` values by `InvoiceAddress`.
An absent cell override restores machine data; `InvoiceEdit(null)` explicitly
clears it; empty text and `"0"` remain distinct raw edits. No financial value is
calculated or normalized in the editor. Persisted effective values remain visible
beside machine values; the input shows the raw local override.

Rows retain stable lowercase UUID hex identities and order. New rows start with
no machine cells/evidence. Removing a row does not modify the machine snapshot.
Limits are 200 rows and 2048 Unicode code points per override; rejected edits keep
the previous draft and identify the rejected input with an inline error. Input
limits count Unicode code points, not UTF-16 units. No value is silently truncated.

## Interface for #224

`ReviewUiState.invoiceDraft` is nullable: null means unchanged, otherwise it holds
the complete header overrides and ordered rows. It is RAM-only in ReviewViewModel,
included in `dirty`, cleared by discard/context replacement and retained across
pause/configuration recreation. Legacy save/confirm/export remain closed for v2.
No request serialization or v2 persistence is provided here.

The five shared invoice fields remain in `ReviewUiState.draft` as raw
`ReviewDecision` values. The additional 16 header fields and seven cells per row
are in `invoiceDraft`. Both stores contribute to the same dirty guard and discard
action. #224 must consume both when constructing its typed request; the editor
does not coerce monetary text into legacy integer fields.

Reload is disabled while this local draft exists so a new server snapshot cannot
silently discard it. The user can discard then reload. #224 must add explicit
revision/CAS reconciliation before allowing v2 save; it must not reuse v1 request
builders. Existing busy/conflict/export gates apply to editing. UI callbacks capture
the binding and exact snapshot guard and cannot edit a replacement owner/run or
adopted revision. Dirty v2 reload is disabled for either kind of draft.

Rows are virtualized within a bounded viewport. An evidence focus request first
reveals the matching stable row ID, then focuses its input. Focus/IME layout changes
bring the input into view; neither navigation nor focus marks a value reviewed.

Historical runs retain the existing read-only presentation. Source spans remain
server-owned; editing a value does not create evidence or mutate source metadata.
