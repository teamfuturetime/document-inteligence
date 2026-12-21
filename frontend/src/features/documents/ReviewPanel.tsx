import { PredictionValue } from '../../components/PredictionValue';
import { Icon } from '../../components/Icon';
import { useContext, useEffect, useId, useLayoutEffect, useRef, useState } from 'react';
import type { KeyboardEvent, ReactNode } from 'react';
import { ReviewIdentityContext, reviewDraftPrefix } from '../../lib/reviewDrafts';
import { getSessionSnapshot } from '../../lib/session';
import { APIError, downloadExport, jsonRequest, request, statusLabels } from './api';
import type { DocumentDetail, ProductFieldId, ReviewRequest } from './api';
import { ExportControls } from './ExportControls';
import type { ExportFormat } from './exportFormats';

import { InvoiceEditor, InvoiceGroup } from './InvoiceEditor';
type Changes = Partial<Record<ProductFieldId, ReviewRequest['fields'][string]>> &
  Pick<ReviewRequest, 'invoice_edits'>;

function isFieldReviewed(
  key: ProductFieldId,
  changes: Changes,
  review: DocumentDetail['review'],
): boolean {
  if (!review) return false;
  return changes[key]?.is_reviewed ?? review.fields[key]?.is_reviewed ?? false;
}

// Bounded recovery of changed review fields; never restores server authority.
function draftPrefix(document: DocumentDetail, identity: string) {
  return reviewDraftPrefix(identity, document.document_id, document.run.run_id);
}
function recover(document: DocumentDetail, identity: string): Changes {
  try {
    const prefix = draftPrefix(document, identity);
    const legacyKey = prefix.slice(0, -1);
    const legacy = sessionStorage.getItem(legacyKey);
    if (legacy) {
      // Keep the old entry unless durable storage has accepted the copy.
      localStorage.setItem(prefix + 'legacy', legacy);
      sessionStorage.removeItem(legacyKey);
    }
    const candidates = Object.keys(localStorage).filter((key) => key.startsWith(prefix));
    const values = candidates.map((key) => {
      try {
        const raw = localStorage.getItem(key) ?? 'null';
        const parsed = JSON.parse(raw);
        if (!parsed || !Number.isFinite(parsed.at) || Date.now() - parsed.at > 86_400_000) {
          localStorage.removeItem(key);
          return null;
        }
        return { ...parsed, key, raw };
      } catch {
        return null;
      }
    });
    const value = values
      .filter((item) => item && Number.isFinite(item.at) && Date.now() - item.at <= 86_400_000)
      .sort((a, b) => b.at - a.at)[0];
    if (
      !value ||
      !Number.isFinite(value.at) ||
      Date.now() - value.at > 86_400_000 ||
      !value.fields ||
      typeof value.fields !== 'object'
    )
      return {};
    const result: Changes = {};
    for (const definition of document.definitions) {
      const field = value.fields[definition.field_id];
      if (
        field &&
        typeof field.is_reviewed === 'boolean' &&
        (field.reviewed_value === null || typeof field.reviewed_value === 'string')
      )
        result[definition.field_id] = field;
    }
    const invoice = value.fields.invoice_edits;
    if (
      document.run.invoice &&
      invoice?.header &&
      Array.isArray(invoice.rows) &&
      invoice.rows.length <= 200 &&
      invoice.rows.every(
        (row: { row_id?: string; cells?: unknown }) =>
          row?.cells && typeof row.row_id === 'string' && /^[a-f0-9]{32}$/.test(row.row_id),
      )
    )
      result.invoice_edits = invoice;
    return result;
  } catch {
    return {};
  }
}

function GeneralFields({
  collapsible,
  hasData,
  children,
}: {
  collapsible: boolean;
  hasData: boolean;
  children: ReactNode;
}) {
  if (collapsible) {
    return (
      <InvoiceGroup id="general" title="Thông tin chung" hasData={hasData}>
        <div className="product-fields">{children}</div>
      </InvoiceGroup>
    );
  }
  return (
    <div
      className="product-fields"
      data-section="general"
      tabIndex={-1}
      role="group"
      aria-label="Thông tin chung"
    >
      {children}
    </div>
  );
}

export function ReviewPanel({
  document,
  onUpdated,
  onDirtyChange,
  onFieldChange,
  backendReady = true,
}: {
  document: DocumentDetail;
  onUpdated: (value: DocumentDetail) => void;
  onDirtyChange: (value: boolean) => void;
  onFieldChange: (value: string, label?: string) => void;
  backendReady?: boolean;
}) {
  const identity = useContext(ReviewIdentityContext);
  const [sessionRevision] = useState(() => getSessionSnapshot().revision);
  const [base, setBase] = useState(document);
  const [changes, updateChanges] = useState<Changes>(() => recover(document, identity));
  const changesRef = useRef(changes);
  const baseRef = useRef(base);
  const mounted = useRef(true);
  const inFlight = useRef(false);
  const [saving, setSaving] = useState(false);
  const [storageError, setStorageError] = useState(false);
  const [storageKey] = useState(() => {
    try {
      // sessionStorage is cloned by window.open/duplicate-tab. Each mounted
      // editor needs its own key, including when its opener has pending edits.
      return draftPrefix(document, identity) + crypto.randomUUID();
    } catch {
      return null;
    }
  });
  function setChanges(next: Changes | ((old: Changes) => Changes)) {
    const value = typeof next === 'function' ? next(changesRef.current) : next;
    changesRef.current = value;
    updateChanges(value);
    if (getSessionSnapshot().revision !== sessionRevision) return;
    try {
      if (!storageKey) throw new Error('Storage unavailable');
      if (Object.keys(value).length)
        localStorage.setItem(storageKey, JSON.stringify({ at: Date.now(), fields: value }));
      else {
        localStorage.removeItem(storageKey);
        // Recovery never transfers ownership of another editor's key.
      }
      setStorageError(false);
    } catch {
      setStorageError(true);
    }
  }
  const [busy, setBusy] = useState(false);
  const actionLock = useRef(false);
  const [actionKind, setActionKind] = useState<'other' | 'export' | 'compare'>('other');
  const [exportFormat, setExportFormat] = useState<ExportFormat>('json');
  const [message, setMessage] = useState('');
  const [error, setError] = useState<Error | null>(() =>
    Object.keys(changes).length
      ? new APIError(
          409,
          'RECOVERED_DRAFT',
          'Đã khôi phục bản nháp. Hãy đối chiếu máy chủ trước khi lưu.',
        )
      : null,
  );
  const [conflict, setConflict] = useState<DocumentDetail | null>(null);
  const operations = useRef(new AbortController());
  const operationRevision = useRef(0);
  useEffect(() => {
    const controller = new AbortController();
    operations.current = controller;
    ++operationRevision.current;
    inFlight.current = false;
    actionLock.current = false;
    setSaving(false);
    setBusy(false);
    return () => {
      ++operationRevision.current;
      controller.abort();
    };
  }, [backendReady]);
  const headingId = useId();
  const shortcutGuideId = useId();
  const [showShortcuts, setShowShortcuts] = useState(false);
  const panelRef = useRef<HTMLElement>(null);
  const titleRef = useRef<HTMLHeadingElement>(null);
  const errorRef = useRef<HTMLDivElement>(null);
  const conflictRef = useRef<HTMLDivElement>(null);
  const exportRef = useRef<HTMLButtonElement>(null);
  const confirmFocusOrigin = useRef<Element | null>(null);
  const exportFocusOrigin = useRef<Element | null>(null);
  const [editorFocus, setEditorFocus] = useState<{ origin: Element | null } | null>(null);
  function mayRestoreFocus(origin: Element | null, wasDisabled = false) {
    if (!origin) return false;
    const active = window.document.activeElement;
    const lostOrigin = wasDisabled || !origin.isConnected || origin.matches(':disabled');
    return active === origin || (active === window.document.body && lostOrigin);
  }
  function focusEditor(origin = window.document.activeElement) {
    setEditorFocus({ origin });
  }
  useLayoutEffect(() => {
    if (!editorFocus || getSessionSnapshot().revision !== sessionRevision) return;
    if (!mayRestoreFocus(editorFocus.origin)) return;
    const target =
      editorFocus.origin instanceof HTMLElement &&
      editorFocus.origin.matches('[id^="field-"]:not(:disabled)')
        ? editorFocus.origin
        : panelRef.current?.querySelector<HTMLElement>('[id^="field-"]:not(:disabled)');
    const group = target?.closest<HTMLDetailsElement>('details.invoice-group');
    if (group) group.open = true;
    target?.focus();
  }, [editorFocus, sessionRevision]);
  useEffect(() => {
    titleRef.current?.focus();
  }, []);
  useEffect(() => {
    // Background autosave must not interrupt someone still typing.
    if (error && !['INPUT', 'TEXTAREA'].includes(window.document.activeElement?.tagName ?? ''))
      errorRef.current?.focus();
  }, [error]);
  useEffect(() => {
    if (conflict) conflictRef.current?.focus();
  }, [conflict]);
  useEffect(() => {
    mounted.current = true;
    return () => {
      mounted.current = false;
    };
  }, []);
  useEffect(() => {
    if (document === baseRef.current) return;
    // Parent refreshes must never discard local edits or race a save ACK.
    if (inFlight.current || Object.keys(changesRef.current).length) return;
    baseRef.current = document;
    setBase(document);
    setConflict(null);
  }, [document]);
  const dirty = Object.keys(changes).length > 0 || saving;
  const [resumeRequired, setResumeRequired] = useState(false);
  useEffect(() => {
    if (!backendReady && dirty) setResumeRequired(true);
  }, [backendReady, dirty]);
  useEffect(() => {
    onDirtyChange(dirty);
  }, [dirty, onDirtyChange]);
  useEffect(() => {
    if (!dirty) return;
    const warn = (event: BeforeUnloadEvent) => {
      event.preventDefault();
    };
    window.addEventListener('beforeunload', warn);
    return () => window.removeEventListener('beforeunload', warn);
  }, [dirty]);
  const review = base.review;
  useEffect(() => {
    if (busy || review?.review_status !== 'confirmed') return;
    const origin = confirmFocusOrigin.current;
    confirmFocusOrigin.current = null;
    if (getSessionSnapshot().revision === sessionRevision && mayRestoreFocus(origin))
      exportRef.current?.focus();
  }, [busy, review?.review_status, sessionRevision]);
  useEffect(() => {
    if (busy || actionKind !== 'export') return;
    const origin = exportFocusOrigin.current;
    exportFocusOrigin.current = null;
    if (
      backendReady &&
      !error &&
      getSessionSnapshot().revision === sessionRevision &&
      mayRestoreFocus(origin, true)
    )
      exportRef.current?.focus();
  }, [busy, actionKind, error, backendReady, sessionRevision]);
  const editable = base.is_latest_run && !!review && !busy;
  useEffect(() => {
    if (
      !dirty ||
      !backendReady ||
      resumeRequired ||
      saving ||
      busy ||
      error ||
      conflict ||
      !base.is_latest_run ||
      base.review?.review_status !== 'draft'
    )
      return;
    const timer = setTimeout(() => {
      void save();
    }, 800);
    return () => clearTimeout(timer);
  });
  const values = review?.effective_data ?? {};
  const issues = review?.validation_issues ?? [];
  const totalFields = base.definitions.length;
  const reviewedCount = base.definitions.filter((definition) =>
    isFieldReviewed(definition.field_id, changes, review),
  ).length;
  const invalidCount = new Set(issues.map((issue) => issue.field_path)).size;
  const progressPercent = totalFields > 0 ? Math.round((reviewedCount / totalFields) * 100) : 0;
  const isAllReviewed = totalFields > 0 && reviewedCount === totalFields;
  function valueOf(key: ProductFieldId): string {
    const changed = changes[key];
    if (changed?.is_reviewed) return String(changed.reviewed_value ?? '');
    if (changed)
      return String(
        (base.run.fields ?? []).find((field) => field.field_id === key)?.normalized_value ?? '',
      );
    return String(values[key] ?? '');
  }
  function change(key: ProductFieldId, value: string | null, reviewed = true) {
    setChanges((old) => ({ ...old, [key]: { is_reviewed: reviewed, reviewed_value: value } }));
    setMessage('Có thay đổi chưa lưu.');
    // Failed/ambiguous requests require explicit retry; 409 requires comparison.
  }
  async function act(
    operation: (signal: AbortSignal) => Promise<void>,
    kind: 'other' | 'export' | 'compare' = 'other',
  ) {
    if (!backendReady || busy || saving || actionLock.current) return;
    actionLock.current = true;
    const sequence = ++operationRevision.current;
    const signal = AbortSignal.any([operations.current.signal, AbortSignal.timeout(15000)]);
    const current = () => mounted.current && sequence === operationRevision.current;
    setBusy(true);
    setActionKind(kind);
    setMessage('');
    try {
      await operation(signal);
      if (current()) setError(null);
    } catch (reason) {
      // A failed/canceled comparison never grants permission to save a
      // recovered/conflicted draft before the user actually compares it.
      if (current() && !(kind === 'compare' && error instanceof APIError && error.status === 409))
        setError(reason as Error);
    } finally {
      if (current()) {
        actionLock.current = false;
        setBusy(false);
      }
    }
  }
  function exportFile(format: ExportFormat) {
    if (
      !base.is_latest_run ||
      base.run.status !== 'succeeded' ||
      !review ||
      review.review_status !== 'confirmed' ||
      dirty ||
      issues.length > 0 ||
      !!review.invoice_errors?.length
    )
      return;
    void act(async (signal) => {
      setExportFormat(format);
      exportFocusOrigin.current =
        window.document.activeElement === exportRef.current ? exportRef.current : null;
      await downloadExport(base, signal, format);
      signal.throwIfAborted();
      setMessage('Đã gửi tệp xuất từ bản xác nhận đến trình duyệt.');
    }, 'export');
  }
  async function save(manual = false) {
    if (
      !review ||
      !backendReady ||
      (!manual && resumeRequired) ||
      getSessionSnapshot().revision !== sessionRevision ||
      inFlight.current ||
      busy ||
      !editable ||
      conflict ||
      !Object.keys(changesRef.current).length ||
      (error instanceof APIError && error.status === 409)
    )
      return;
    setResumeRequired(false);
    const sequence = ++operationRevision.current;
    const signal = AbortSignal.any([operations.current.signal, AbortSignal.timeout(15000)]);
    const current = () => mounted.current && sequence === operationRevision.current;
    const focusOrigin = window.document.activeElement;
    const snapshot = changesRef.current;
    const { invoice_edits, ...fields } = snapshot;
    inFlight.current = true;
    setSaving(true);
    setActionKind('other');
    setError(null);
    try {
      const result = await jsonRequest<DocumentDetail>(
        `/documents/${base.document_id}/review`,
        'PUT',
        {
          run_id: base.run.run_id,
          expected_revision: review.revision,
          expected_status: review.review_status,
          fields,
          invoice_edits,
        },
        signal,
      );
      if (!current() || signal.aborted) return;
      baseRef.current = result;
      setBase(result);
      setChanges(
        (latest) =>
          Object.fromEntries(
            Object.entries(latest).filter(
              ([key, value]) => value !== snapshot[key as ProductFieldId],
            ),
          ) as Changes,
      );
      onUpdated(result);
      setMessage('Đã lưu nháp trên máy chủ.');
      if (manual) focusEditor(focusOrigin);
    } catch (reason) {
      if (current()) setError(reason as Error);
    } finally {
      if (current()) {
        inFlight.current = false;
        setSaving(false);
      }
    }
  }
  function handlePanelKeyDown(event: KeyboardEvent<HTMLElement>) {
    if (event.nativeEvent.isComposing || event.keyCode === 229) return;
    if (
      (event.ctrlKey || event.metaKey) &&
      !event.altKey &&
      !event.shiftKey &&
      event.key.toLowerCase() === 's'
    ) {
      if (
        backendReady &&
        editable &&
        dirty &&
        !saving &&
        !conflict &&
        Object.keys(changesRef.current).length > 0 &&
        !(error instanceof APIError && error.status === 409)
      ) {
        event.preventDefault();
        void save(true);
      }
      return;
    }
    if (
      event.altKey &&
      !event.ctrlKey &&
      !event.metaKey &&
      !event.shiftKey &&
      (event.key === 'ArrowDown' || event.key === 'ArrowUp')
    ) {
      const fields = Array.from(
        panelRef.current?.querySelectorAll<HTMLElement>('[id^="field-"]:not(:disabled)') ?? [],
      );
      if (!fields.length) return;
      const group = fields[0].closest<HTMLDetailsElement>('details.invoice-group');
      if (group) group.open = true;
      event.preventDefault();
      const currentIndex = fields.findIndex((field) => field === window.document.activeElement);
      const nextIndex =
        event.key === 'ArrowDown'
          ? currentIndex === -1
            ? 0
            : Math.min(fields.length - 1, currentIndex + 1)
          : currentIndex === -1
            ? fields.length - 1
            : Math.max(0, currentIndex - 1);
      fields[nextIndex].focus();
    }
  }
  const sections = [
    ['general', 'Thông tin chung'],
    ...(base.run.invoice && review?.invoice_edits
      ? [
          ['invoice-parties', 'Hai bên'],
          ['invoice-items', 'Hàng hóa'],
          ['invoice-payment', 'Thanh toán'],
        ]
      : []),
    ['finish', 'Xác nhận và xuất'],
  ];
  function jumpTo(key: string) {
    const panel = panelRef.current;
    const target =
      key === 'source'
        ? panel?.closest('.review-workspace')?.querySelector<HTMLElement>('.source-panel')
        : panel?.querySelector<HTMLElement>(
            `:scope > [data-section="${key}"], :scope > .invoice-group [data-section="${key}"], :scope > .invoice-details [data-section="${key}"]`,
          );
    const group = target?.closest<HTMLDetailsElement>('details.invoice-group');
    if (group) group.open = true;
    target?.focus({ preventScroll: true });
    if (key === 'finish') {
      panel?.querySelector('.review-export')?.scrollIntoView({ block: 'center' });
    } else {
      target?.scrollIntoView({ block: 'start' });
    }
  }
  return (
    <section
      ref={panelRef}
      className="review-panel"
      data-review-state={saving ? 'saving' : dirty ? 'dirty' : (review?.review_status ?? 'pending')}
      aria-label="Kiểm tra và sửa kết quả"
      onKeyDown={handlePanelKeyDown}
    >
      <div className="panel-heading">
        <div>
          <h2 ref={titleRef} tabIndex={-1} id={headingId}>
            <Icon name="check" /> Kiểm tra dữ liệu
          </h2>
          <p className="subtle">
            {review
              ? `Bản lưu ${review.revision} · ${statusLabels[review.review_status]}`
              : statusLabels[base.run.status]}
          </p>
        </div>
        <div className="review-header-actions">
          <button
            type="button"
            className="text-button shortcut-toggle"
            aria-expanded={showShortcuts}
            aria-controls={shortcutGuideId}
            onClick={() => setShowShortcuts((open) => !open)}
          >
            <Icon name="keyboard" size={16} /> Phím tắt
          </button>
          <span className="pill">
            {base.document_type === 'hoa_don' ? 'HÓA ĐƠN' : 'ĐƠN ĐỀ NGHỊ'}
          </span>
        </div>
      </div>
      {showShortcuts && (
        <div
          id={shortcutGuideId}
          className="shortcut-guide"
          role="region"
          aria-label="Hướng dẫn phím tắt"
        >
          <div className="shortcut-item">
            <span className="shortcut-keys">
              <kbd>Ctrl</kbd> / <kbd>Cmd</kbd> + <kbd>S</kbd>
            </span>
            <span>Lưu nháp</span>
          </div>
          <div className="shortcut-item">
            <span className="shortcut-keys">
              <kbd>Alt</kbd> + <kbd>↓</kbd> / <kbd>↑</kbd>
            </span>
            <span>Chuyển giữa các trường</span>
          </div>
        </div>
      )}
      {totalFields > 0 && (
        <div className="review-progress">
          <div className="review-progress-meta">
            <span className="review-progress-summary">
              Đã đối chiếu{' '}
              <strong>
                {reviewedCount}/{totalFields}
              </strong>{' '}
              trường
            </span>
            <div className="review-progress-badges">
              {invalidCount > 0 ? (
                <span className="review-progress-badge is-invalid">{invalidCount} trường lỗi</span>
              ) : isAllReviewed ? (
                <span className="review-progress-badge is-complete">Đã đối chiếu đủ</span>
              ) : null}
            </div>
          </div>
          <div
            className="review-progress-track"
            role="progressbar"
            aria-label="Tiến độ đối chiếu trường"
            aria-valuemin={0}
            aria-valuemax={totalFields}
            aria-valuenow={reviewedCount}
            aria-valuetext={`${reviewedCount} trên ${totalFields} trường đã đối chiếu`}
          >
            <div
              className="review-progress-fill"
              data-complete={isAllReviewed && invalidCount === 0}
              style={{ width: `${progressPercent}%` }}
            />
          </div>
        </div>
      )}
      <p className="confidence-note">
        Đối chiếu với ảnh gốc trước khi xác nhận. Điểm OCR chỉ để tham khảo.
      </p>
      {!base.is_latest_run && (
        <p className="fixture-banner">
          Đang xem lần xử lý cũ, chỉ đọc. Chọn lần mới nhất để tiếp tục review.
        </p>
      )}
      {error && (
        <div
          ref={errorRef}
          tabIndex={-1}
          role="alert"
          aria-label={actionKind === 'export' ? 'Lỗi xuất tệp' : 'Lỗi lưu bản rà soát'}
          aria-atomic="true"
          className="notice"
        >
          <strong>
            {actionKind === 'export' &&
            (exportFormat === 'docx' || exportFormat === 'png') &&
            error instanceof APIError &&
            error.code === 'EXPORT_TOO_LARGE'
              ? exportFormat === 'png'
                ? 'Nội dung quá dài để xuất PNG.'
                : 'Không xuất được báo cáo Word.'
              : error.message}
          </strong>
          {error instanceof APIError && (
            <p>
              Mã: {error.code}
              {error.requestId ? ` · Yêu cầu: ${error.requestId}` : ''}
            </p>
          )}
          {actionKind === 'export' &&
            exportFormat === 'docx' &&
            error instanceof APIError &&
            error.status !== 401 &&
            error.status !== 403 &&
            error.status !== 404 &&
            error.status !== 409 && (
              <p>
                Thử xuất lại Word hoặc chọn JSON trong Định dạng xuất để tải dữ liệu thủ công. Giữ
                mã yêu cầu khi cần hỗ trợ.
              </p>
            )}
          {actionKind === 'export' &&
            exportFormat === 'png' &&
            error instanceof APIError &&
            error.status === 422 &&
            error.code === 'EXPORT_TOO_LARGE' && (
              <p>
                Chọn Word (DOCX) hoặc Excel (XLSX) trong Định dạng xuất, rồi bấm Xuất định dạng đã
                chọn để tải đầy đủ dữ liệu.
              </p>
            )}
          {actionKind === 'export' &&
            exportFormat === 'xlsx' &&
            error instanceof APIError &&
            error.status === 422 &&
            error.code === 'EXPORT_TOO_LARGE' && (
              <p>
                Excel không chứa được toàn bộ nội dung. Chọn JSON trong Định dạng xuất, rồi bấm Xuất
                JSON đã xác nhận để tải đầy đủ dữ liệu.
              </p>
            )}
          {error instanceof APIError && error.status === 409 && (
            <button
              disabled={!backendReady || busy}
              onClick={() =>
                void act(async (signal) => {
                  const result = await request<DocumentDetail>(`/documents/${base.document_id}`, {
                    signal,
                  });
                  signal.throwIfAborted();
                  setConflict(result);
                }, 'compare')
              }
            >
              Đối chiếu bản mới
            </button>
          )}
        </div>
      )}
      {storageError && (
        <p role="alert">
          Không thể giữ bản nháp trong trình duyệt. Hãy lưu hoặc sao chép chỉnh sửa trước khi rời
          trang.
        </p>
      )}
      {review?.review_status === 'confirmed' && (
        <p>Bản đã xác nhận không tự động lưu. Chỉnh sửa rồi bấm Lưu nháp để mở lại review.</p>
      )}
      {conflict && (
        <div
          ref={conflictRef}
          tabIndex={-1}
          role="region"
          aria-label="Đối chiếu chỉnh sửa với máy chủ"
          className="conflict-box"
        >
          <h3>Bản trên máy chủ và chỉnh sửa của bạn</h3>
          <p>Chỉnh sửa của bạn vẫn được giữ. Kiểm tra từng trường trước khi dùng revision mới.</p>
          <div className="table-scroll">
            <table>
              <thead>
                <tr>
                  <th>Trường</th>
                  <th>Bạn đang sửa</th>
                  <th>Máy chủ</th>
                </tr>
              </thead>
              <tbody>
                {base.definitions.map((definition) => {
                  const localValue = valueOf(definition.field_id);
                  const serverRaw = conflict.review?.effective_data[definition.field_id];
                  const serverValue = serverRaw == null ? '' : String(serverRaw);
                  const differs = localValue !== serverValue;
                  return (
                    <tr key={definition.field_id} data-differs={differs}>
                      <th scope="row">
                        <span className="conflict-field-label">{definition.label}</span>
                        {differs && <span className="conflict-diff-badge">Khác</span>}
                      </th>
                      <td className="conflict-local">
                        {localValue === '' ? '(trống)' : localValue}
                      </td>
                      <td className="conflict-server">
                        {serverValue === '' ? '(trống)' : serverValue}
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
          {changes.invoice_edits && conflict.run.invoice && conflict.review?.invoice_edits && (
            <details>
              <summary>Bảng hàng trên máy chủ · giữ chỉnh sửa sẽ thay toàn bộ bảng này</summary>
              <InvoiceEditor
                machine={conflict.run.invoice}
                edits={conflict.review.invoice_edits}
                disabled
                onFocus={onFieldChange}
                onChange={() => {}}
              />
            </details>
          )}
          <div className="conflict-actions">
            {conflict.run.run_id === base.run.run_id && conflict.review && (
              <button
                onClick={() => {
                  setBase(conflict);
                  baseRef.current = conflict;
                  setConflict(null);
                  setError(null);
                  setMessage('Đã đối chiếu. Chỉnh sửa vẫn chưa lưu; hãy lưu lại nếu muốn áp dụng.');
                  focusEditor();
                }}
              >
                Giữ chỉnh sửa, dùng revision mới
              </button>
            )}
            <button
              onClick={() => {
                onUpdated(conflict);
                baseRef.current = conflict;
                setBase(conflict);
                setConflict(null);
                setError(null);
                setChanges({});
                focusEditor();
              }}
            >
              Bỏ chỉnh sửa, tải bản máy chủ
            </button>
          </div>
        </div>
      )}
      {issues.length > 0 && (
        <div
          className="validation-summary"
          role="status"
          aria-label="Kiểm tra tính hợp lệ"
          aria-atomic="true"
        >
          <strong>
            <Icon name="alert" size={16} /> {issues.length} trường cần kiểm tra
          </strong>
          <p>Bản nháp được phép lưu khi còn thiếu hoặc sai. Cần sửa các lỗi trước khi xác nhận.</p>
        </div>
      )}
      {review && (
        <nav className="review-jumps" aria-label="Đi đến phần trích xuất">
          <button
            type="button"
            className="text-button jump-source"
            onClick={() => jumpTo('source')}
          >
            <Icon name="eye" size={16} />
            Ảnh gốc
          </button>
          <select aria-label="Đi đến mục" value="" onChange={(event) => jumpTo(event.target.value)}>
            <option value="" disabled>
              Đi đến mục…
            </option>
            {sections.map(([key, label]) => (
              <option key={key} value={key}>
                {label}
              </option>
            ))}
          </select>
          <div className="jump-links">
            {sections.map(([key, label]) => (
              <button type="button" className="text-button" key={key} onClick={() => jumpTo(key)}>
                {label}
              </button>
            ))}
          </div>
        </nav>
      )}
      <GeneralFields
        collapsible={!!(base.run.invoice && review?.invoice_edits)}
        hasData={base.definitions.some(({ field_id }) => valueOf(field_id).trim() !== '')}
      >
        {base.definitions.map((definition) => {
          const key = definition.field_id;
          const prediction = (base.run.fields ?? []).find((field) => field.field_id === key);
          const fieldIssues = issues.filter((issue) => issue.field_path === key);
          const score = prediction?.confidence.ocr_score;
          const scorePercent =
            score == null ? null : Math.max(0, Math.min(100, Math.round(score * 100)));
          const scoreTone =
            scorePercent == null
              ? 'unknown'
              : scorePercent >= 80
                ? 'high'
                : scorePercent >= 50
                  ? 'medium'
                  : 'low';
          const reviewed = isFieldReviewed(key, changes, review);
          return (
            <article
              key={key}
              className="product-field"
              data-field={key}
              data-has-errors={fieldIssues.length > 0}
              data-reviewed={reviewed}
              onFocus={() => onFieldChange(key)}
            >
              <div className="field-label-row">
                <label htmlFor={`field-${key}`}>{definition.label} *</label>
                <div className="field-label-actions">
                  {reviewed && (
                    <span className="field-reviewed-badge">
                      <Icon name="check" size={14} /> Đã đối chiếu
                    </span>
                  )}
                  <button
                    className="text-button"
                    aria-label={`Xem vùng nguồn: ${definition.label}`}
                    onClick={() => {
                      onFieldChange(key);
                      if (window.matchMedia?.('(max-width: 1100px)').matches) jumpTo('source');
                    }}
                    type="button"
                  >
                    Xem vùng nguồn
                  </button>
                </div>
              </div>
              {key === 'request_content' ? (
                <textarea
                  id={`field-${key}`}
                  rows={4}
                  value={valueOf(key)}
                  disabled={!editable}
                  aria-invalid={fieldIssues.length > 0}
                  aria-describedby={`help-${key}`}
                  onChange={(event) => change(key, event.target.value || null)}
                />
              ) : (
                <input
                  id={`field-${key}`}
                  value={valueOf(key)}
                  disabled={!editable}
                  inputMode={definition.value_type === 'integer' ? 'numeric' : undefined}
                  aria-invalid={fieldIssues.length > 0}
                  aria-describedby={`help-${key}`}
                  onChange={(event) => change(key, event.target.value || null)}
                />
              )}
              <div id={`help-${key}`} className="field-help">
                <PredictionValue value={prediction?.normalized_value} />
                <div className="evidence-row" data-score-tone={scoreTone}>
                  <span
                    className="evidence-score"
                    data-score={score == null ? 'unknown' : 'measured'}
                  >
                    {score == null
                      ? 'Chưa có điểm OCR'
                      : `OCR nhỏ nhất: ${(score * 100).toFixed(0)}/100`}
                  </span>
                  {scorePercent != null && (
                    <span className="evidence-meter" aria-hidden="true">
                      <span className="evidence-meter-fill" style={{ width: `${scorePercent}%` }} />
                    </span>
                  )}
                </div>
                {prediction?.confidence.reason_codes?.includes('AMBIGUOUS_CANDIDATES') && (
                  <span>Nhiều ứng viên mâu thuẫn; máy đã để trống.</span>
                )}
                {prediction?.confidence.reason_codes?.includes('LOW_OCR_EVIDENCE') && (
                  <span>Điểm OCR thấp; máy đã để trống để bạn đối chiếu.</span>
                )}
                {fieldIssues.map((issue) => (
                  <span className="field-error" key={issue.code}>
                    {issue.message}
                  </span>
                ))}
              </div>
              {review && (
                <div className="field-controls">
                  <label>
                    <input
                      type="checkbox"
                      disabled={!editable}
                      checked={reviewed}
                      onChange={(event) =>
                        change(
                          key,
                          event.target.checked ? valueOf(key) || null : null,
                          event.target.checked,
                        )
                      }
                    />
                    Đã đối chiếu trường này
                  </label>
                  <div className="field-reset-actions">
                    <button
                      className="clear-field text-button"
                      type="button"
                      disabled={!editable}
                      onClick={() => change(key, null)}
                    >
                      Xóa giá trị
                    </button>
                    <button
                      type="button"
                      className="text-button"
                      disabled={!editable}
                      onClick={() => change(key, null, false)}
                    >
                      Dùng dự đoán máy
                    </button>
                  </div>
                </div>
              )}
            </article>
          );
        })}
      </GeneralFields>
      {base.run.invoice && review?.invoice_edits && (
        <>
          <InvoiceEditor
            machine={base.run.invoice}
            edits={changes.invoice_edits ?? review.invoice_edits}
            disabled={!editable}
            onFocus={onFieldChange}
            onChange={(invoice_edits) => setChanges((old) => ({ ...old, invoice_edits }))}
          />
          {review.invoice_errors?.map((message) => (
            <p role="alert" key={message}>
              {message}
            </p>
          ))}
          {review.invoice_warnings?.map((message) => (
            <p className="notice" key={message}>
              {message}
            </p>
          ))}
        </>
      )}
      <div
        className="review-actions"
        data-section="finish"
        tabIndex={-1}
        role="group"
        aria-label="Lưu và xác nhận"
      >
        <button
          className="primary"
          disabled={
            !backendReady ||
            !editable ||
            !dirty ||
            saving ||
            (error instanceof APIError && error.status === 409)
          }
          onClick={() => void save(true)}
        >
          {busy ? 'Đang xử lý…' : 'Lưu nháp'}
        </button>
        <button
          className="text-button"
          disabled={!editable || !dirty || saving}
          onClick={() => {
            setChanges({});
            setMessage('Đã bỏ chỉnh sửa chưa lưu.');
            focusEditor();
          }}
        >
          Bỏ chỉnh sửa
        </button>
        <button
          className="confirm-action"
          disabled={
            !editable ||
            !backendReady ||
            saving ||
            dirty ||
            issues.length > 0 ||
            !!review?.invoice_errors?.length ||
            review?.review_status === 'confirmed'
          }
          onClick={() => {
            const focusOrigin = window.document.activeElement;
            void act(async (signal) => {
              const result = await jsonRequest<DocumentDetail>(
                `/documents/${base.document_id}/confirm`,
                'POST',
                {
                  run_id: base.run.run_id,
                  expected_revision: review!.revision,
                },
                signal,
              );
              signal.throwIfAborted();
              confirmFocusOrigin.current = focusOrigin;
              onUpdated(result);
              setMessage('Đã xác nhận bản lưu. Có thể xuất tệp.');
            });
          }}
        >
          Xác nhận bản lưu
        </button>
      </div>
      <p
        role="status"
        aria-label="Trạng thái lưu"
        aria-live="polite"
        aria-atomic="true"
        className="save-status"
      >
        {!backendReady
          ? 'Mất kết nối hoặc backend chưa sẵn sàng. Chỉnh sửa vẫn được giữ.'
          : resumeRequired && dirty
            ? 'Đã kết nối lại. Hãy bấm Lưu nháp hoặc đối chiếu trước khi tiếp tục; không tự gửi lại.'
            : saving
              ? 'Đang lưu nháp…'
              : error
                ? actionKind === 'export'
                  ? 'Xuất tệp thất bại. Hãy thử xuất lại hoặc đối chiếu bản mới khi xung đột.'
                  : 'Lưu thất bại. Chỉnh sửa được giữ; hãy thử Lưu nháp hoặc đối chiếu khi xung đột.'
                : busy
                  ? 'Đang trao đổi với máy chủ…'
                  : dirty
                    ? 'Chưa lưu. Tự động lưu sau khi ngừng nhập.'
                    : message || 'Không có thay đổi chưa lưu.'}
      </p>
      <div className="review-export">
        <ExportControls
          buttonRef={exportRef}
          disabled={
            !backendReady ||
            !editable ||
            saving ||
            dirty ||
            issues.length > 0 ||
            !!review?.invoice_errors?.length ||
            base.run.status !== 'succeeded' ||
            review?.review_status !== 'confirmed'
          }
          downloading={busy && actionKind === 'export'}
          failed={!!error && actionKind === 'export'}
          onExport={exportFile}
          onFormatChange={() => {
            if (actionKind === 'export') {
              setError(null);
              setMessage('');
            }
          }}
        />
      </div>
    </section>
  );
}
