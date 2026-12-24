# Google selection and consent UI (#221)

Uses #218 provider readiness; invoice-only Google and backend model display. Local
is the default and application remains Local. An unavailable Google selection can
always be switched to Local when context is not busy. No automatic fallback.

Sample rights and Google send permission are independent checkbox decisions.
The warning names Google, one possible fallback-model send, and possible costs.
After both decisions, “Đồng ý, chuẩn bị” prepares the selected image in memory.
Only a separate tap on “Gửi ảnh đến Google” starts [transport](google-upload.md).
Selecting Google, confirming the dialog and reopening the screen send no image.

## Explicit send (#326)

`UploadUiState.pendingGoogle` holds `GoogleUploadIntent` only in process RAM.
It captures the original SessionClient.Lease, SelectedImage identity, and
revocable UploadConsent (owner/selection revisions, type, data origin, provider,
backend model). `intent.verify(client, currentImage, currentContext)` checks the
original lease through SessionClient and exact image identity/context. Never
serialize, log, copy approval into a new context, or treat readiness as consent.

On Send, UploadWorkspace checks the current session, image, model and admission.
UploadViewModel verifies the intent and transfers it to the active operation.
Transport checks the same revocable approval before sending and during transfer.
After a lost acknowledgement, confirm again and press Send to reuse the request
key. After an acknowledgement, resuming only polls the accepted document.

Owner/backend/image/type/origin/provider/model/access/availability changes revoke
approval. Opening a new confirmation, disposal/recreation and ON_STOP revoke it.
No Bundle, preferences, persistent image cache, API key or additional permission.
The Local upload operation and its recovery remain separate from pending choice.
Explicit cancel revokes a pending choice. Repeated preparation of the same
approval is idempotent and preserves the original intent; stale dialog callbacks
cannot manufacture a new approval after disposal.

Tests: UploadConsentTest (JVM), GoogleConsentPanelTest (native Compose controlled
UI), GoogleSendIntegrationTest (Compose through ProductHttp with a simulated connection). These are not Google live, OCR, or full backend upload acceptance.
