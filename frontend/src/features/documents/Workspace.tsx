import { SelectedFile } from '../../components/SelectedFile';
import { Icon } from '../../components/Icon';
import { StatusPill, statusTone } from '../../components/StatusPill';
import { Toolbar } from '../../components/Toolbar';
import { Panel } from '../../components/Panel';
import { useCallback, useEffect, useId, useRef, useState } from 'react';
import type { Capabilities } from '../../lib/api';
import { HistoryPanel } from './HistoryPanel';
import { OcrErrorGuidance } from './OcrErrorGuidance';
import { ReviewPanel } from './ReviewPanel';
import { SourcePreview } from './SourcePreview';
import { APIError, jsonRequest, request, statusLabels } from './api';
import type { DocumentDetail, DocumentList, ProductInsights, ProductSchema } from './api';

const POLL_INTERVAL_MS = 1200;
const MAX_POLL_INTERVAL_MS = 9600;
const POLL_TIMEOUT_MS = 8000;

function isProcessing(status: DocumentDetail['run']['status'] | undefined) {
  return status === 'queued' || status === 'running';
}

export function Workspace({
  capabilities,
  onUnsavedChange,
  backendReady = true,
  recovery = 0,
}: {
  capabilities: Capabilities | null;
  onUnsavedChange: (value: boolean) => void;
  backendReady?: boolean;
  recovery?: number;
}) {
  const pdfEnabled = capabilities?.upload_media_types?.includes('application/pdf') ?? false;
  const uploadLabel = pdfEnabled ? 'PNG/JPG/PDF một trang' : 'Ảnh PNG/JPG một trang';
  const maxUploadMiB = ((capabilities?.max_upload_bytes ?? 5_242_880) / 1024 / 1024).toFixed(0);
  const uploadHintId = useId();
  const [schemas, setSchemas] = useState<ProductSchema[]>([]);
  const [list, setList] = useState<DocumentList | null>(null);
  const [document, setDocument] = useState<DocumentDetail | null>(null);
  const [insights, setInsights] = useState<ProductInsights | null>(null);
  const [type, setType] = useState('hoa_don');
  const [choice, setChoice] = useState<'local' | 'gemini' | null>(null);
  const [consent, setConsent] = useState(false);
  const remote =
    type === 'hoa_don' &&
    (choice ?? (capabilities?.gemini_model ? 'gemini' : 'local')) === 'gemini';
  const available = remote ? !!capabilities?.gemini_model : !!capabilities?.ocr_ready;
  const retryRemote = document?.run.metadata?.provider === 'gemini';
  const retryReady = retryRemote ? !!capabilities?.gemini_model : !!capabilities?.ocr_ready;
  const [origin, setOrigin] = useState('synthetic');
  const [acknowledged, setAcknowledged] = useState(false);
  const [file, setFile] = useState<File | null>(null);
  const [dragActive, setDragActive] = useState(false);
  const [fileAnnouncement, setFileAnnouncement] = useState('');
  const [active, setActive] = useState('invoice_number');
  const [filter, setFilter] = useState('');
  const [searchQuery, setSearchQuery] = useState('');
  const [offset, setOffset] = useState(0);
  const [refresh, setRefresh] = useState(0);
  const [busy, setBusy] = useState(false);
  const [dirty, setDirty] = useState(false);
  const [error, setError] = useState('');
  const [retryError, setRetryError] = useState<{ code: string; requestId?: string } | null>(null);
  const [pollErrorRunId, setPollErrorRunId] = useState<string | null>(null);
  const [uploadError, setUploadError] = useState<{ message: string; retryable: boolean } | null>(
    null,
  );
  const fileInput = useRef<HTMLInputElement>(null);
  const dragDepth = useRef(0);
  const operations = useRef(new AbortController());
  const operationRevision = useRef(0);
  useEffect(() => {
    const controller = new AbortController();
    operations.current = controller;
    ++operationRevision.current;
    setBusy(false);
    dragDepth.current = 0;
    setDragActive(false);
    return () => {
      ++operationRevision.current;
      controller.abort();
    };
  }, [backendReady]);
  const uploadAttempt = useRef<{ file: File; type: string; origin: string; key: string } | null>(
    null,
  );
  const onDirtyChange = useCallback(
    (value: boolean) => {
      setDirty(value);
      onUnsavedChange(value);
    },
    [onUnsavedChange],
  );
  useEffect(() => {
    if (!backendReady) return;
    const controller = new AbortController();
    request<ProductSchema[]>('/document-schemas', { signal: controller.signal })
      .then((value) => {
        if (!controller.signal.aborted) setSchemas(value);
      })
      .catch((reason: Error) => {
        if (!controller.signal.aborted) setError(reason.message);
      });
    return () => controller.abort();
  }, [backendReady, recovery]);
  useEffect(() => {
    if (!backendReady) return;
    const controller = new AbortController();
    const query = new URLSearchParams({ limit: '10', offset: String(offset) });
    if (filter) query.set('status', filter);
    request<DocumentList>(`/documents?${query}`, { signal: controller.signal })
      .then((value) => {
        if (!controller.signal.aborted) setList(value);
      })
      .catch((reason: Error) => {
        if (!controller.signal.aborted) setError(reason.message);
      });
    request<ProductInsights>('/insights', { signal: controller.signal })
      .then((value) => {
        if (!controller.signal.aborted) setInsights(value);
      })
      .catch((reason: Error) => {
        if (!controller.signal.aborted) setError(reason.message);
      });
    return () => controller.abort();
  }, [filter, offset, refresh, backendReady, recovery]);
  const documentId = document?.document_id;
  const runId = document?.run.run_id;
  const processing = isProcessing(document?.run.status);
  const normalizedQuery = searchQuery.trim().toLowerCase();
  const visibleItems = list
    ? normalizedQuery
      ? list.items.filter((item) => item.filename.toLowerCase().includes(normalizedQuery))
      : list.items
    : [];
  useEffect(() => {
    if (!backendReady || !documentId || !runId || !processing || busy) return;
    const controller = new AbortController();
    const query = new URLSearchParams({ run_id: runId });
    let delay = POLL_INTERVAL_MS;
    let timer: number;

    const poll = async () => {
      try {
        const result = await request<DocumentDetail>(`/documents/${documentId}?${query}`, {
          signal: AbortSignal.any([controller.signal, AbortSignal.timeout(POLL_TIMEOUT_MS)]),
        });
        if (controller.signal.aborted) return;
        setPollErrorRunId(null);
        setDocument((current) =>
          current && current.run.run_id === runId && isProcessing(current.run.status)
            ? result
            : current,
        );
        if (!isProcessing(result.run.status)) {
          setRefresh((old) => old + 1);
          return;
        }
        delay = POLL_INTERVAL_MS;
      } catch {
        if (controller.signal.aborted) return;
        setPollErrorRunId(runId);
        delay = Math.min(delay * 2, MAX_POLL_INTERVAL_MS);
      }
      timer = window.setTimeout(poll, delay);
    };

    timer = window.setTimeout(poll, delay);
    return () => {
      controller.abort();
      window.clearTimeout(timer);
    };
  }, [documentId, runId, processing, busy, backendReady]);
  function updated(value: DocumentDetail) {
    setRetryError(null);
    setDocument(value);
    setRefresh((old) => old + 1);
  }
  async function selectDocument(id: string, run?: string) {
    if (!backendReady) return;
    if (dirty) {
      setError('Hãy lưu nháp hoặc bỏ chỉnh sửa trước khi chuyển tài liệu/lần xử lý.');
      return;
    }
    const sequence = ++operationRevision.current;
    const signal = operations.current.signal;
    setBusy(true);
    setRetryError(null);
    setError('');
    try {
      const query = run ? `?run_id=${encodeURIComponent(run)}` : '';
      const result = await request<DocumentDetail>(`/documents/${id}${query}`, { signal });
      if (signal.aborted || sequence !== operationRevision.current) return;
      setDocument(result);
      setPollErrorRunId(null);
      setActive(result.definitions[0].field_id);
    } catch (reason) {
      if (!signal.aborted && sequence === operationRevision.current)
        setError((reason as Error).message);
    } finally {
      if (sequence === operationRevision.current) setBusy(false);
    }
  }
  async function upload() {
    if (!backendReady || !available || (remote && !consent) || busy || !file || !acknowledged)
      return;
    const signal = operations.current.signal;
    if (dirty) {
      setError('Hãy lưu hoặc bỏ chỉnh sửa trước khi tải tài liệu khác.');
      return;
    }
    const maximum = capabilities?.max_upload_bytes ?? 5_242_880;
    if (file.size > maximum) {
      setUploadError({
        message: `Tệp vượt giới hạn ${(maximum / 1024 / 1024).toFixed(0)} MiB.`,
        retryable: false,
      });
      return;
    }
    let attempt = uploadAttempt.current;
    if (
      !attempt ||
      attempt.file !== file ||
      attempt.type !== type + remote ||
      attempt.origin !== origin
    ) {
      attempt = { file, type: type + remote, origin, key: crypto.randomUUID() };
      uploadAttempt.current = attempt;
    }
    setBusy(true);
    const sequence = ++operationRevision.current;
    setError('');
    setUploadError(null);
    try {
      const query = new URLSearchParams({
        document_type: type,
        data_origin: origin,
        filename: file.name,
      });
      if (remote) {
        query.set('provider', 'gemini');
        query.set('send_to_google', 'true');
        setConsent(false);
      }
      const result = await request<DocumentDetail>(`/documents?${query}`, {
        method: 'POST',
        signal,
        body: file,
        headers: {
          'Content-Type': 'application/octet-stream',
          'Idempotency-Key': attempt.key,
        },
      });
      if (signal.aborted || sequence !== operationRevision.current) return;
      updated(result);
      setActive(result.definitions[0].field_id);
      uploadAttempt.current = null;
      setFile(null);
      setFileAnnouncement('');
      if (fileInput.current) fileInput.current.value = '';
    } catch (reason) {
      if (signal.aborted || sequence !== operationRevision.current) return;
      setUploadError(
        reason instanceof APIError
          ? {
              message: reason.message,
              retryable: reason.status === 408 || reason.status === 429 || reason.status >= 500,
            }
          : {
              message: 'Mất kết nối khi tải tệp. Bạn có thể gửi lại tệp đang chọn.',
              retryable: true,
            },
      );
    } finally {
      if (sequence === operationRevision.current) setBusy(false);
    }
  }
  async function retryOCR() {
    if (!backendReady || busy || dirty || processing || !document?.is_latest_run || !retryReady)
      return;
    if (
      retryRemote &&
      !window.confirm(
        'Gửi lại ảnh hóa đơn cho Google để nhận dạng? Có thể dùng model dự phòng và phát sinh phí.',
      )
    )
      return;
    const signal = operations.current.signal;
    const sequence = ++operationRevision.current;
    setBusy(true);
    setRetryError(null);
    setError('');
    try {
      const result = await jsonRequest<DocumentDetail>(
        `/documents/${document.document_id}/runs`,
        'POST',
        {
          expected_run_id: document.latest_run_id,
          ...(retryRemote ? { provider: 'gemini', send_to_google: true } : {}),
        },
        signal,
      );
      if (!signal.aborted && sequence === operationRevision.current) updated(result);
    } catch (reason) {
      if (!signal.aborted && sequence === operationRevision.current)
        setRetryError(
          reason instanceof APIError
            ? { code: reason.code, requestId: reason.requestId }
            : { code: 'UNKNOWN' },
        );
    } finally {
      if (sequence === operationRevision.current) setBusy(false);
    }
  }
  return (
    <div className="product-workspace">
      <section className="workspace-heading">
        <div>
          <p className="eyebrow">KHÔNG GIAN LÀM VIỆC</p>
          <h1>Từ ảnh nguồn đến dữ liệu đã kiểm tra.</h1>
          <p>Nhận dạng thật, giữ bằng chứng và xuất đúng bản bạn xác nhận.</p>
        </div>
        <span className="pill">
          {backendReady && available ? 'OCR SẴN SÀNG' : 'OCR CHƯA SẴN SÀNG'}
        </span>
      </section>
      {error && (
        <div className="notice" role="alert">
          <p>{error}</p>
          <button
            onClick={() => {
              setError('');
              setRefresh((old) => old + 1);
            }}
          >
            Tải lại danh sách
          </button>
        </div>
      )}
      {insights && (
        <section className="insight-grid" aria-label="Thống kê vận hành">
          <article className="insight-card" data-tone="accent">
            <div className="insight-card-header">
              <span className="insight-card-icon" aria-hidden="true">
                <Icon name="document" size={18} />
              </span>
              <span className="insight-card-label">Tài liệu</span>
            </div>
            <strong>{insights.documents}</strong>
          </article>
          <article className="insight-card" data-tone="info">
            <div className="insight-card-header">
              <span className="insight-card-icon" aria-hidden="true">
                <Icon name="layers" size={18} />
              </span>
              <span className="insight-card-label">Lần xử lý thành công</span>
            </div>
            <strong>{insights.completed_runs}</strong>
          </article>
          <article className="insight-card" data-tone="success">
            <div className="insight-card-header">
              <span className="insight-card-icon" aria-hidden="true">
                <Icon name="check" size={18} />
              </span>
              <span className="insight-card-label">Tài liệu đã xác nhận</span>
            </div>
            <strong>{insights.confirmed_documents}</strong>
          </article>
          <article className="insight-card" data-tone="warning">
            <div className="insight-card-header">
              <span className="insight-card-icon" aria-hidden="true">
                <Icon name="sparkles" size={18} />
              </span>
              <span className="insight-card-label">Trường đã sửa</span>
            </div>
            <strong>{insights.corrected_fields}</strong>
          </article>
          <p className="subtle">{insights.notice}</p>
        </section>
      )}
      <Panel className="upload-panel" aria-label="Tải tài liệu" aria-busy={busy}>
        <div className="panel-heading upload-heading">
          <div>
            <p className="eyebrow">Bước 01 · Tài liệu đầu vào</p>
            <h2>
              <Icon name="upload" /> Thêm tài liệu
            </h2>
          </div>
          <StatusPill tone="info">{pdfEnabled ? 'PNG · JPEG · PDF' : 'PNG · JPEG'}</StatusPill>
        </div>
        {type === 'hoa_don' && capabilities?.gemini_model && (
          <label className="data-ack">
            Nhận dạng bằng
            <select
              aria-label="Chế độ OCR"
              disabled={busy}
              value={remote ? 'gemini' : 'local'}
              onChange={(e) => {
                setChoice(e.target.value === 'gemini' ? 'gemini' : 'local');
                setConsent(false);
                setUploadError(null);
              }}
            >
              <option value="gemini">Google · {capabilities.gemini_model}</option>
              <option value="local">Local · Tesseract</option>
            </select>
          </label>
        )}
        {type === 'hoa_don' &&
          capabilities?.gemini_error &&
          capabilities.gemini_error !== 'GEMINI_DISABLED' && (
            <p className="subtle">
              Gemini chưa sẵn sàng. Kiểm tra khóa và model trong .env.gemini.
            </p>
          )}
        <div className="upload-grid">
          <label className="upload-type">
            Loại tài liệu
            <select
              value={type}
              disabled={busy}
              onChange={(event) => {
                setConsent(false);
                setType(event.target.value);
                setUploadError(null);
              }}
            >
              {schemas.map((schema) => (
                <option key={schema.document_type} value={schema.document_type}>
                  {schema.document_type === 'hoa_don'
                    ? remote
                      ? 'Hóa đơn · gồm bảng hàng'
                      : 'Hóa đơn · 5 trường'
                    : 'Đơn đề nghị · 7 trường'}
                </option>
              ))}
            </select>
          </label>
          <label>
            Nguồn dữ liệu
            <select
              value={origin}
              disabled={busy}
              onChange={(event) => {
                setOrigin(event.target.value);
                setUploadError(null);
              }}
            >
              <option value="synthetic">Tự tạo · danh tính hư cấu</option>
              <option value="sample">Sample có quyền sử dụng</option>
            </select>
          </label>
          <label
            className="file-picker"
            data-drag-active={dragActive ? 'true' : 'false'}
            onDragEnter={(event) => {
              event.preventDefault();
              event.stopPropagation();
              if (busy) return;
              dragDepth.current += 1;
              setDragActive(true);
            }}
            onDragOver={(event) => {
              event.preventDefault();
              event.stopPropagation();
              if (busy) return;
              if (event.dataTransfer) event.dataTransfer.dropEffect = 'copy';
              if (!dragActive) setDragActive(true);
            }}
            onDragLeave={(event) => {
              event.preventDefault();
              event.stopPropagation();
              dragDepth.current = Math.max(0, dragDepth.current - 1);
              if (dragDepth.current === 0) setDragActive(false);
            }}
            onDrop={(event) => {
              event.preventDefault();
              event.stopPropagation();
              dragDepth.current = 0;
              setDragActive(false);
              if (busy) return;
              const dropped = event.dataTransfer?.files?.[0] ?? null;
              if (!dropped) return;
              setConsent(false);
              setFile(dropped);
              setUploadError(null);
              setFileAnnouncement(`Đã chọn tệp ${dropped.name}`);
              if (fileInput.current) fileInput.current.value = '';
            }}
          >
            <span className="file-picker-icon" aria-hidden="true">
              <Icon name="upload" size={22} />
            </span>
            <span className="file-picker-title">
              {dragActive ? 'Thả tệp vào đây để tải lên' : uploadLabel}
            </span>
            <span className="file-picker-subtitle">
              {dragActive
                ? 'Thả để chọn tệp đầu vào cho phiên nhận dạng'
                : 'Kéo thả tệp vào khung này hoặc chọn trực tiếp từ thiết bị'}
            </span>
            <span className="file-select-action">{file ? 'Chọn tệp khác' : 'Chọn tệp từ máy'}</span>
            <span className="upload-format-hints" aria-hidden="true">
              <span className="upload-format-chip">PNG</span>
              <span className="upload-format-chip">JPEG</span>
              {pdfEnabled && <span className="upload-format-chip">PDF 1 trang</span>}
              <span className="upload-format-chip">Tối đa {maxUploadMiB} MiB</span>
            </span>
            <input
              ref={fileInput}
              className="native-file-input"
              aria-label={uploadLabel}
              aria-describedby={uploadHintId}
              type="file"
              accept={
                pdfEnabled ? 'image/png,image/jpeg,application/pdf,.pdf' : 'image/png,image/jpeg'
              }
              disabled={busy}
              onChange={(event) => {
                const chosen = event.target.files?.[0] ?? null;
                setConsent(false);
                setFile(chosen);
                setUploadError(null);
                setFileAnnouncement(chosen ? `Đã chọn tệp ${chosen.name}` : '');
              }}
            />
          </label>
          <button
            className="primary"
            disabled={
              !backendReady || busy || !file || !acknowledged || !available || (remote && !consent)
            }
            onClick={() => void upload()}
          >
            {busy ? 'Đang gửi…' : uploadError?.retryable ? 'Thử tải lại' : 'Tải lên và nhận dạng'}
          </button>
        </div>
        {file && (
          <SelectedFile
            maxBytes={capabilities?.max_upload_bytes}
            file={file}
            disabled={busy}
            onClear={() => {
              setFile(null);
              setUploadError(null);
              setFileAnnouncement('Đã bỏ tệp đã chọn');
              if (fileInput.current) fileInput.current.value = '';
            }}
          />
        )}
        {uploadError && (
          <p className="notice" role="alert">
            {uploadError.message}
          </p>
        )}
        {remote && (
          <label className="data-ack">
            <input
              type="checkbox"
              checked={consent}
              disabled={busy || !file}
              onChange={(event) => setConsent(event.target.checked)}
            />
            Tôi đồng ý gửi ảnh này đến Google. Có thể gọi thêm model dự phòng khi lỗi và phát sinh
            phí. Chỉ dùng dữ liệu được phép chia sẻ.
          </label>
        )}
        <label className="data-ack">
          <input
            type="checkbox"
            checked={acknowledged}
            disabled={busy}
            onChange={(event) => setAcknowledged(event.target.checked)}
          />
          Tôi xác nhận đây là dữ liệu synthetic/sample hợp lệ, không chứa hồ sơ cá nhân thật.
        </label>
        <p
          className="visually-hidden"
          role="status"
          aria-label="Trạng thái chọn tệp"
          aria-live="polite"
          aria-atomic="true"
        >
          {fileAnnouncement}
        </p>
        <p id={uploadHintId} className="subtle">
          Tối đa {maxUploadMiB} MiB · một trang ·{' '}
          {pdfEnabled ? 'PNG, JPG hoặc PDF' : 'PNG hoặc JPG'} · tài liệu đánh máy.
        </p>
        {!available && (
          <p role="status" className="upload-unavailable">
            OCR chưa sẵn sàng. Xem hướng dẫn thiết lập Tesseract/model trong README; không có kết
            quả giả thay thế.
          </p>
        )}
      </Panel>
      <Panel className="document-list">
        <div className="panel-heading">
          <h2>Tài liệu trong không gian của bạn</h2>
          <div className="document-controls">
            <div className="document-search">
              <span className="document-search-icon" aria-hidden="true">
                <Icon name="search" size={16} />
              </span>
              <input
                type="search"
                aria-label="Tìm theo tên tệp trong trang này"
                placeholder="Tìm trong trang…"
                value={searchQuery}
                onChange={(event) => setSearchQuery(event.target.value)}
              />
              {searchQuery && (
                <button
                  type="button"
                  className="text-button document-search-clear"
                  aria-label="Xóa tìm kiếm"
                  onClick={() => setSearchQuery('')}
                >
                  <Icon name="close" size={16} />
                </button>
              )}
            </div>
            <label>
              Trạng thái
              <select
                value={filter}
                onChange={(event) => {
                  setFilter(event.target.value);
                  setOffset(0);
                }}
              >
                <option value="">Tất cả</option>
                {['queued', 'running', 'succeeded', 'failed', 'unavailable'].map((value) => (
                  <option key={value} value={value}>
                    {statusLabels[value]}
                  </option>
                ))}
              </select>
            </label>
          </div>
        </div>
        <div className="status-filter-chips" role="group" aria-label="Lọc nhanh theo trạng thái">
          {[
            { value: '', label: 'Tất cả' },
            ...['queued', 'running', 'succeeded', 'failed', 'unavailable'].map((value) => ({
              value,
              label: statusLabels[value],
            })),
          ].map((option) => (
            <button
              key={option.value || 'all'}
              type="button"
              className={filter === option.value ? 'filter-chip is-active' : 'filter-chip'}
              aria-pressed={filter === option.value}
              onClick={() => {
                setFilter(option.value);
                setOffset(0);
              }}
            >
              {option.label}
            </button>
          ))}
        </div>
        {normalizedQuery && <p className="subtle">Chỉ lọc tên tệp trong trang hiện tại.</p>}
        {!list ? (
          <div
            className="document-skeleton-group"
            role="status"
            aria-label="Đang tải danh sách tài liệu"
          >
            <p className="document-skeleton-status">
              <span className="activity-indicator" aria-hidden="true" />
              Đang tải danh sách…
            </p>
            <div className="document-skeleton-rows" aria-hidden="true">
              {[0, 1, 2, 3].map((rowIndex) => (
                <div key={rowIndex} className="document-skeleton-row">
                  <div className="document-skeleton-cell is-primary">
                    <span className="document-skeleton-box is-icon" />
                    <div className="document-skeleton-lines">
                      <span className="document-skeleton-bar is-title" />
                      <span className="document-skeleton-bar is-subtitle" />
                    </div>
                  </div>
                  <span className="document-skeleton-bar is-medium" />
                  <span className="document-skeleton-bar is-pill" />
                  <span className="document-skeleton-bar is-pill" />
                  <span className="document-skeleton-bar is-action" />
                </div>
              ))}
            </div>
          </div>
        ) : !list.items.length ? (
          <div className="list-state empty-documents">
            <Icon name="document" size={32} />
            <p>Chưa có tài liệu phù hợp. Hãy tải ảnh sample đầu tiên.</p>
            {filter && (
              <button
                type="button"
                onClick={() => {
                  setFilter('');
                  setOffset(0);
                }}
              >
                Xóa bộ lọc trạng thái
              </button>
            )}
          </div>
        ) : !visibleItems.length ? (
          <div className="list-state empty-documents">
            <Icon name="search" size={32} />
            <p>
              Không tìm thấy tài liệu khớp với &ldquo;{searchQuery.trim()}&rdquo; trên trang này.
            </p>
            <button type="button" onClick={() => setSearchQuery('')}>
              Xóa từ khóa tìm kiếm
            </button>
          </div>
        ) : (
          <div className="table-scroll">
            <table role="table" aria-label="Danh sách tài liệu">
              <thead role="rowgroup">
                <tr role="row">
                  <th scope="col" role="columnheader">
                    Tài liệu
                  </th>
                  <th scope="col" role="columnheader">
                    Loại
                  </th>
                  <th scope="col" role="columnheader">
                    Trạng thái
                  </th>
                  <th scope="col" role="columnheader">
                    Bản lưu
                  </th>
                  <th scope="col" role="columnheader">
                    Thao tác
                  </th>
                </tr>
              </thead>
              <tbody role="rowgroup">
                {visibleItems.map((item) => (
                  <tr
                    role="row"
                    aria-selected={item.document_id === document?.document_id}
                    key={item.document_id}
                    className={
                      item.document_id === document?.document_id ? 'selected-document' : ''
                    }
                  >
                    <td role="cell" data-label="Tài liệu">
                      <div className="document-filename">
                        <span className="document-file-icon">
                          <Icon name="document" />
                        </span>
                        <span>
                          <strong>{item.filename}</strong>
                          <small>{new Date(item.created_at).toLocaleString('vi-VN')}</small>
                        </span>
                      </div>
                    </td>
                    <td role="cell" data-label="Loại">
                      {item.document_type === 'hoa_don' ? 'Hóa đơn' : 'Đơn đề nghị'}
                    </td>
                    <td role="cell" data-label="Trạng thái">
                      <StatusPill tone={statusTone(item.status)}>
                        {statusLabels[item.status]}
                      </StatusPill>
                    </td>
                    <td role="cell" data-label="Bản lưu">
                      <StatusPill tone={statusTone(item.review_status)}>
                        {item.review_status ? statusLabels[item.review_status] : 'Chưa có'}
                      </StatusPill>
                    </td>
                    <td role="cell" data-label="Thao tác">
                      <button
                        disabled={!backendReady || busy}
                        onClick={() => void selectDocument(item.document_id)}
                      >
                        Mở tài liệu
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
        {list && list.total > 0 && (
          <nav className="pagination" aria-label="Phân trang tài liệu">
            <button disabled={offset === 0} onClick={() => setOffset(Math.max(0, offset - 10))}>
              Trang trước
            </button>
            <span role="status" aria-label="Trang tài liệu" aria-live="polite">
              {offset + 1}–{Math.min(offset + 10, list.total)} / {list.total}
            </span>
            <button disabled={offset + 10 >= list.total} onClick={() => setOffset(offset + 10)}>
              Trang sau
            </button>
          </nav>
        )}
      </Panel>
      {document && (
        <section className="document-detail">
          <div className="panel-heading">
            <div>
              <p className="eyebrow">ĐANG ĐỐI CHIẾU</p>
              <h2>{document.filename}</h2>
              <p className="subtle">
                Run {document.run.run_id.slice(0, 12)} · {statusLabels[document.run.status]} · SHA{' '}
                {document.input_sha256.slice(0, 12)}
              </p>
            </div>
            <Toolbar className="inline-actions">
              <button
                disabled={!backendReady || busy || dirty}
                onClick={() => void selectDocument(document.document_id)}
              >
                Tải bản mới nhất
              </button>
              <button
                disabled={
                  !backendReady ||
                  busy ||
                  dirty ||
                  processing ||
                  !document.is_latest_run ||
                  !retryReady
                }
                onClick={() => void retryOCR()}
              >
                Chạy OCR lại
              </button>
            </Toolbar>
          </div>
          {retryRemote && (
            <p className="subtle">
              Google · {String(document.run.metadata?.model)}
              {document.run.metadata?.primary_error
                ? ' · Đã dùng dự phòng sau lỗi ' + String(document.run.metadata.primary_error)
                : ''}
            </p>
          )}
          {processing && (
            <p className="processing-state" role="status" data-processing={document.run.status}>
              <span className="activity-indicator" aria-hidden="true" />
              {document.run.status === 'queued'
                ? 'Tài liệu đang chờ xử lý.'
                : 'OCR đang nhận dạng tài liệu.'}{' '}
              Bạn có thể mở lại tài liệu sau để xem kết quả.
            </p>
          )}
          {processing && pollErrorRunId === runId && (
            <p className="notice" role="alert">
              Chưa cập nhật được trạng thái OCR. Hệ thống sẽ tự thử lại.
            </p>
          )}
          {(retryError || document.run.error_code) && (
            <OcrErrorGuidance
              code={retryError?.code ?? document.run.error_code}
              requestId={retryError?.requestId}
            />
          )}
          <div className="review-workspace">
            <SourcePreview
              key={document.document_id}
              document={document}
              active={active}
              onSelectField={setActive}
            />
            <ReviewPanel
              key={`${document.document_id}-${document.run.run_id}`}
              document={document}
              backendReady={backendReady}
              onUpdated={updated}
              onDirtyChange={onDirtyChange}
              onFieldChange={setActive}
            />
          </div>
          <HistoryPanel
            document={document}
            onSelectRun={(run) => void selectDocument(document.document_id, run)}
          />
          {document.run.metadata && (
            <details className="run-metadata">
              <summary>Phiên bản và thông tin lần chạy</summary>
              <pre>{JSON.stringify(document.run.metadata, null, 2)}</pre>
            </details>
          )}
        </section>
      )}
    </div>
  );
}
