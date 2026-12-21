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

## Revision interface (#224)

`ReviewUiState.invoiceDraft` is nullable: null means unchanged, otherwise it holds
the complete header overrides and ordered rows. It is RAM-only in ReviewViewModel,
included in `dirty`, cleared by discard/context replacement and retained across
pause/configuration recreation. Legacy request builders and v2 export remain
closed; persistence uses the separate typed invoice gateway operations.

The five shared invoice fields remain in `ReviewUiState.draft` as raw
`ReviewDecision` values. The additional 16 header fields and seven cells per row
are in `invoiceDraft`. Both stores contribute to the same dirty guard and discard
action. `InvoiceReviewRequests.save` consumes both in its typed request; the editor
does not coerce monetary text into legacy integer fields.

Normal reload is disabled while this local draft exists so a new server snapshot
cannot silently discard it. After 409 or uncertain write delivery, GET recovery is
allowed but requires manual comparison. Existing busy/conflict/export gates apply
to editing. UI callbacks capture
the binding and exact snapshot guard and cannot edit a replacement owner/run or
adopted revision. A stale dialog cannot authorize a write on a replacement snapshot.

Save sends run/revision/status CAS, changed flat fields (possibly `{}`), and the
complete header overrides and ordered rows when `invoiceDraft` changed. An unchanged
invoice replacement is omitted. Raw null, empty text, zero and removed overrides
remain distinct; machine predictions are immutable. The encoded UTF-8 body must
fit 65,536 bytes including JSON escaping. Admission failure sends nothing and
retains the draft; there is no truncation or partial request.

Only a matching typed acknowledgement clears both draft stores. 422 preserves
editable input. Unknown ACK, pause during a write and 409 block further writes
until GET/manual comparison; no PUT/confirmation is replayed. Keeping local edits
retains the complete local table, not an automatic cell merge. If only flat fields
changed locally, the latest server table is retained. Adopting the server clears
both local stores. A new run cannot receive the previous run's draft.

Confirmation uses only a clean persisted revision, rejects field/invoice errors
and missing invoice validation, and displays warnings separately. Reopening a
confirmed revision requires its explicit dialog and expected status. #225 receives
the canonical `ReviewSnapshot` with verified revision/status, raw edits and effective
values; export remains blocked until its dedicated verification is implemented.

Rows are virtualized within a bounded viewport. An evidence focus request first
reveals the matching stable row ID, then focuses its input. Focus/IME layout changes
bring the input into view; neither navigation nor focus marks a value reviewed.

Historical runs retain the existing read-only presentation. Source spans remain
server-owned; editing a value does not create evidence or mutate source metadata.
