# Google selection and consent UI (#221)

Uses #218 provider readiness; invoice-only Google and backend model display. Local
is the default and application remains Local. An unavailable Google selection can
always be switched to Local when context is not busy. No automatic fallback.

Sample rights and Google send permission are independent checkbox decisions.
The warning names Google, one possible fallback-model send, and possible costs.
The confirmation button prepares state only; the UI explicitly says no image has
been sent. The existing Local start/retry path is unchanged.

## Handoff to #222 / Draft PR254

PR #254 now merges current main, preserving this preparation-only UI alongside
the [consent-bound transport](google-upload.md). Coexistence in one source tree
does not connect `pendingGoogle` to an upload operation. The API36 controlled CI
job exercises UI/intent and transport boundaries separately; it does not prove
an end-to-end UI-to-POST flow or authorize enabling real Google sends.

`UploadUiState.pendingGoogle` holds `GoogleUploadIntent` only in process RAM.
It captures the original SessionClient.Lease, SelectedImage identity, and
revocable UploadConsent (owner/selection revisions, type, data origin, provider,
backend model). `intent.verify(client, currentImage, currentContext)` checks the
original lease through SessionClient and exact image identity/context. Never
serialize, log, copy approval into a new context, or treat readiness as consent.

A future integration must verify this intent immediately before explicitly
starting transport, then use #222 GoogleUploadConsent.confirm with its captured
lease/image/type/origin and both decisions. Keep revocation linked during send;
do not merely copy booleans and leave the transport token alive. #221 deliberately
does not import or duplicate #222 transport, set send_to_google, or POST Google.
Do not enable real sending until transport, editor safety and independent review
are integrated. Preparing or retrying consent is not starting a request.

Owner/backend/image/type/origin/provider/model/access/availability changes revoke
approval. Opening a new confirmation, disposal/recreation and ON_STOP revoke it.
No Bundle, preferences, persistent image cache, API key or additional permission.
The Local upload operation and its recovery remain separate from pending choice.
Explicit cancel revokes a pending choice. Repeated preparation of the same
approval is idempotent and preserves the original intent; stale dialog callbacks
cannot manufacture a new approval after disposal.

Tests: UploadConsentTest (JVM), GoogleConsentPanelTest (native Compose controlled
UI). These are not Google live, OCR, or full backend upload acceptance.
