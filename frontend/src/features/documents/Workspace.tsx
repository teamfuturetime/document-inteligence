import { SelectedFile } from '../../components/SelectedFile';
import { Icon } from '../../components/Icon';
import { DocumentLibrary } from './DocumentLibrary';
import { Toolbar } from '../../components/Toolbar';
import { Panel } from '../../components/Panel';
import { useCallback, useEffect, useId, useRef, useState } from 'react';
import type { Capabilities } from '../../lib/api';
import { HistoryPanel } from './HistoryPanel';
import { ModelChecklist, formatRunSource } from './ModelChecklist';
import { OcrErrorGuidance } from './OcrErrorGuidance';
import { ReviewPanel } from './ReviewPanel';
import { SourcePreview } from './SourcePreview';
import { APIError, jsonRequest, request, statusLabels } from './api';
import type { DocumentDetail, ProductSchema } from './api';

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
  const uploadId = useId();
  const [expandUpload, setExpandUpload] = useState(false);
  const providerGroup = useId();
  const reprocessProviderGroup = useId();
  const [schemas, setSchemas] = useState<ProductSchema[]>([]);

  const [document, setDocument] = useState<DocumentDetail | null>(null);
  const [type, setType] = useState('hoa_don');
  const [choice, setChoice] = useState<'local' | 'gemini' | null>(null);
  const [uploadModel, setUploadModel] = useState<string | null>(null);
  const serverReady = !!capabilities?.gemini_model;
  const geminiModels = capabilities?.gemini_models ?? [];
  // Only a deliberate Auto choice may omit the model on a Server request.
  function modelWarning(model: string | null) {
    if (model === null || geminiModels.includes(model)) return null;
    return (
      `Model ${model} không còn khả dụng. ` +
      (serverReady && geminiModels.length
        ? 'Hãy chọn model khác hoặc Tự động.'
        : 'Vui lòng chờ danh sách model được cập nhật.')
    );
  }
  const uploadWarning = modelWarning(uploadModel);
  // Use the first capabilities response as the default. Recovery must never switch modes.
  if (choice === null && capabilities) setChoice(serverReady ? 'gemini' : 'local');
  const remote = type === 'hoa_don' && choice === 'gemini';
  const available = remote ? serverReady && !uploadWarning : !!capabilities?.ocr_ready;
  const retryRemote = document?.run.metadata?.provider === 'gemini';
  const currentRunKey = document ? `${document.document_id}:${document.run.run_id}` : null;
  const [reprocessRunKey, setReprocessRunKey] = useState<string | null>(null);
  const [reprocessChoice, setReprocessChoice] = useState<'local' | 'gemini'>('local');
  const [reprocessModel, setReprocessModel] = useState<string | null>(null);
  if (currentRunKey !== reprocessRunKey) {
    setReprocessRunKey(currentRunKey);
    const meta = document?.run.metadata as
      { provider?: string; model?: string; model_selection?: string } | undefined;
    const isGeminiRun = document?.document_type === 'hoa_don' && meta?.provider === 'gemini';
    setReprocessChoice(isGeminiRun ? 'gemini' : 'local');
    setReprocessModel(
      isGeminiRun && meta?.model_selection === 'explicit' && typeof meta.model === 'string'
        ? meta.model
        : null,
    );
  }
  const reprocessRemote = document?.document_type === 'hoa_don' && reprocessChoice === 'gemini';
  const reprocessWarning = modelWarning(reprocessModel);
  const retryReady = reprocessRemote ? serverReady && !reprocessWarning : !!capabilities?.ocr_ready;
  const [origin, setOrigin] = useState('synthetic');
  const [file, setFile] = useState<File | null>(null);
  const showUpload = !document || !!file || expandUpload;
  const [dragActive, setDragActive] = useState(false);
  const [fileAnnouncement, setFileAnnouncement] = useState('');
  const [selection, setSelection] = useState<{ key: string; label?: string }>({
    key: 'invoice_number',
  });
  function setActive(key: string, label?: string) {
    setSelection({ key, label });
  }
  const [library, setLibrary] = useState(false);
  const heading = useRef<HTMLHeadingElement>(null);
  const previousPage = useRef(library);
  useEffect(() => {
    if (previousPage.current !== library) {
      heading.current?.focus();
      previousPage.current = library;
    }
  }, [library]);
  const [lastOpened, setLastOpened] = useState<string>();
  const [filter, setFilter] = useState('');
  const [searchQuery, setSearchQuery] = useState('');
  const [offset, setOffset] = useState(0);
  const [busy, setBusy] = useState(false);
  const [dirty, setDirty] = useState(false);
  const [blocked, setBlocked] = useState(false);
  const [error, setError] = useState('');
  const [retryError, setRetryError] = useState<{ code: string; requestId?: string } | null>(null);
  const [pollErrorRunId, setPollErrorRunId] = useState<string | null>(null);
  const [uploadError, setUploadError] = useState<string | null>(null);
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
  const uploadAttempt = useRef<{
    file: File;
    type: string;
    origin: string;
    model: string | null;
    key: string;
  } | null>(null);
  const onDirtyChange = useCallback(
    (value: boolean) => {
      setDirty(value);
      if (!value) setBlocked(false);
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
  const documentId = document?.document_id;
  const runId = document?.run.run_id;
  const processing = isProcessing(document?.run.status);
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
    setLastOpened(value.document_id);
    setDocument(value);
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
      setLastOpened(result.document_id);
      setLibrary(false);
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
    if (!backendReady || !available || busy || !file) return;
    const signal = operations.current.signal;
    if (dirty) {
      setError('Hãy lưu hoặc bỏ chỉnh sửa trước khi tải tài liệu khác.');
      return;
    }
    const maximum = capabilities?.max_upload_bytes ?? 5_242_880;
    if (file.size > maximum) {
      setUploadError(`Tệp vượt giới hạn ${maxUploadMiB} MiB.`);
      return;
    }
    const effectiveModel = remote ? uploadModel : null;
    let attempt = uploadAttempt.current;
    if (
      !attempt ||
      attempt.file !== file ||
      attempt.type !== type + remote ||
      attempt.origin !== origin ||
      attempt.model !== effectiveModel
    ) {
      attempt = {
        file,
        type: type + remote,
        origin,
        model: effectiveModel,
        key: crypto.randomUUID(),
      };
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
        if (uploadModel !== null) {
          query.set('model', uploadModel);
        }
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
      setExpandUpload(false);
      uploadAttempt.current = null;
      setFile(null);
      setFileAnnouncement('');
      if (fileInput.current) fileInput.current.value = '';
    } catch (reason) {
      if (signal.aborted || sequence !== operationRevision.current) return;
      setUploadError(
        reason instanceof APIError
          ? reason.message
          : 'Mất kết nối khi tải tệp. Bấm Xử lý để thử lại.',
      );
    } finally {
      if (sequence === operationRevision.current) setBusy(false);
    }
  }
  async function retryOCR() {
    if (!backendReady || busy || dirty || processing || !document?.is_latest_run || !retryReady)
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
          ...(reprocessRemote
            ? {
                provider: 'gemini',
                send_to_google: true,
                ...(reprocessModel !== null ? { model: reprocessModel } : {}),
              }
            : {}),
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
          <h1 ref={heading} tabIndex={-1}>
            {library ? 'Tài liệu của tôi' : 'Xử lý tài liệu'}
          </h1>
          <p>
            {library
              ? 'Tìm và mở lại tài liệu để kiểm tra kết quả hoặc xem lịch sử.'
              : document
                ? 'Đối chiếu với bản gốc, xác nhận rồi xuất kết quả.'
                : 'Chọn tệp, bấm Xử lý rồi kiểm tra kết quả trước khi xuất.'}
          </p>
        </div>
        <button
          className={library ? 'primary' : undefined}
          disabled={busy}
          onClick={() => {
            if (dirty) {
              setBlocked(true);
              return;
            }
            setError('');
            setExpandUpload(false);
            setLibrary(!library);
            setDocument(null);
            setRetryError(null);
            setPollErrorRunId(null);
          }}
        >
          <Icon name={library ? 'upload' : 'document'} />
          {library ? 'Tài liệu mới' : 'Tài liệu của tôi'}
        </button>
      </section>
      {blocked && (
        <p role="alert" className="notice">
          Hãy lưu nháp hoặc bỏ chỉnh sửa trước khi chuyển trang.
        </p>
      )}
      {error && (
        <p className="notice" role="alert">
          {error}
        </p>
      )}
      {library ? (
        <DocumentLibrary
          recovery={recovery}
          filter={filter}
          setFilter={setFilter}
          offset={offset}
          setOffset={setOffset}
          searchQuery={searchQuery}
          setSearchQuery={setSearchQuery}
          selectedId={lastOpened}
          backendReady={backendReady}
          busy={busy}
          selectDocument={selectDocument}
        />
      ) : (
        <>
          {document && !file && (
            <button
              aria-expanded={showUpload}
              aria-controls={uploadId}
              onClick={() => setExpandUpload((old) => !old)}
            >
              <Icon name="upload" />
              {showUpload ? 'Thu gọn' : 'Thêm tài liệu'}
            </button>
          )}
          <Panel
            id={uploadId}
            hidden={!showUpload}
            className="upload-panel"
            aria-label="Tải tài liệu"
            aria-busy={busy}
          >
            <div className="panel-heading upload-heading">
              <h2>
                <Icon name="upload" /> Thêm tài liệu
              </h2>
              {type === 'hoa_don' && capabilities && (
                <div className="provider-controls">
                  <div className="provider-choice" role="radiogroup" aria-label="Nơi xử lý">
                    {(['local', 'gemini'] as const).map((mode) => (
                      <label key={mode}>
                        <input
                          type="radio"
                          name={providerGroup}
                          value={mode}
                          disabled={busy || (mode === 'gemini' && !serverReady)}
                          checked={mode === choice}
                          onChange={() => {
                            setChoice(mode);
                            setUploadError(null);
                          }}
                        />
                        <span>{mode === 'local' ? 'Local' : 'Server'}</span>
                      </label>
                    ))}
                  </div>
                  {remote && serverReady && geminiModels.length > 0 && (
                    <ModelChecklist
                      models={geminiModels}
                      defaultModel={capabilities?.gemini_model ?? null}
                      fallbackModel={capabilities?.gemini_fallback_model ?? null}
                      value={uploadModel}
                      disabled={busy}
                      onChange={(next) => {
                        setUploadModel(next);
                        setUploadError(null);
                      }}
                    />
                  )}
                </div>
              )}
            </div>
            {type === 'hoa_don' &&
              !remote &&
              capabilities?.gemini_error &&
              capabilities.gemini_error !== 'GEMINI_DISABLED' && (
                <p className="subtle">Chưa thể xử lý trên server.</p>
              )}
            <div className="upload-grid">
              <label className="upload-type">
                Loại tài liệu
                <select
                  value={type}
                  disabled={busy}
                  onChange={(event) => {
                    setType(event.target.value);
                    setUploadError(null);
                  }}
                >
                  {schemas.map((schema) => (
                    <option key={schema.document_type} value={schema.document_type}>
                      {schema.document_type === 'hoa_don' ? 'Hóa đơn' : 'Đơn đề nghị'}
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
                  <option value="synthetic">Mẫu tự tạo</option>
                  <option value="sample">Mẫu được phép sử dụng</option>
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
                  {dragActive
                    ? 'Thả tệp tại đây'
                    : file
                      ? 'Chọn tệp khác'
                      : 'Kéo thả hoặc chọn tệp'}
                </span>
                <span className="file-picker-subtitle" aria-hidden="true">
                  PNG, JPEG{pdfEnabled && ', PDF 1 trang'} · Tối đa {maxUploadMiB} MiB
                </span>
                <input
                  ref={fileInput}
                  className="native-file-input"
                  aria-label={uploadLabel}
                  aria-describedby={uploadHintId}
                  type="file"
                  accept={
                    pdfEnabled
                      ? 'image/png,image/jpeg,application/pdf,.pdf'
                      : 'image/png,image/jpeg'
                  }
                  disabled={busy}
                  onChange={(event) => {
                    const chosen = event.target.files?.[0] ?? null;
                    setFile(chosen);
                    setUploadError(null);
                    setFileAnnouncement(chosen ? `Đã chọn tệp ${chosen.name}` : '');
                  }}
                />
              </label>
              <button
                className="primary"
                disabled={!backendReady || busy || !file || !available}
                aria-describedby={uploadHintId}
                onClick={() => void upload()}
              >
                {busy ? 'Đang xử lý…' : 'Xử lý'}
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
                {uploadError}
              </p>
            )}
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
              <span className="visually-hidden">Tối đa {maxUploadMiB} MiB. </span>
              Chỉ dùng tài liệu mẫu không chứa thông tin cá nhân.
              {remote &&
                available &&
                (uploadModel
                  ? ` Tệp sẽ được gửi đến dịch vụ bên ngoài bằng ${uploadModel} và có thể phát sinh phí.`
                  : ' Tệp sẽ được gửi đến dịch vụ bên ngoài và có thể phát sinh phí.')}
            </p>
            {!available && (
              <p role="status" className="upload-unavailable">
                {remote && uploadWarning
                  ? uploadWarning
                  : remote && capabilities?.ocr_ready
                    ? 'Server tạm thời không khả dụng. Bạn có thể chọn Local để xử lý tệp này.'
                    : 'Chưa thể xử lý tài liệu. Vui lòng thử lại sau.'}
              </p>
            )}
          </Panel>
          {document && (
            <section className="document-detail">
              <div className="panel-heading">
                <div>
                  <p className="eyebrow">Kết quả trích xuất</p>
                  <h2>{document.filename}</h2>
                  <p className="subtle">
                    {formatRunSource(document.run.metadata)} · {statusLabels[document.run.status]}
                    {(retryError || document.run.error_code) && (
                      <span> · Run {document.run.run_id.slice(0, 12)}</span>
                    )}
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
                    Xử lý lại
                  </button>
                </Toolbar>
              </div>
              {document.document_type === 'hoa_don' && document.is_latest_run && capabilities ? (
                <div className="reprocess-panel" aria-label="Tùy chọn xử lý lại">
                  <div className="reprocess-panel-row">
                    <div className="provider-controls">
                      <div className="provider-choice" role="radiogroup" aria-label="Nơi xử lý lại">
                        {(['local', 'gemini'] as const).map((mode) => (
                          <label key={mode}>
                            <input
                              type="radio"
                              name={reprocessProviderGroup}
                              value={mode}
                              disabled={
                                busy ||
                                dirty ||
                                processing ||
                                (mode === 'gemini' ? !serverReady : !capabilities.ocr_ready)
                              }
                              checked={mode === reprocessChoice}
                              onChange={() => {
                                setReprocessChoice(mode);
                                setRetryError(null);
                              }}
                            />
                            <span>{mode === 'local' ? 'Local' : 'Server'}</span>
                          </label>
                        ))}
                      </div>
                      {reprocessRemote && serverReady && geminiModels.length > 0 && (
                        <ModelChecklist
                          label="Chọn model xử lý lại"
                          models={geminiModels}
                          defaultModel={capabilities.gemini_model ?? null}
                          fallbackModel={capabilities.gemini_fallback_model ?? null}
                          value={reprocessModel}
                          disabled={busy || dirty || processing}
                          onChange={(next) => {
                            setReprocessModel(next);
                            setRetryError(null);
                          }}
                        />
                      )}
                    </div>
                    {reprocessRemote && reprocessWarning ? (
                      <p className="reprocess-panel-hint" role="status">
                        {reprocessWarning}
                      </p>
                    ) : (
                      <p className="reprocess-panel-hint">
                        {reprocessRemote
                          ? serverReady
                            ? reprocessModel
                              ? `Khi xử lý lại, tệp sẽ được gửi đến dịch vụ bên ngoài bằng ${reprocessModel} và có thể phát sinh phí.`
                              : 'Khi xử lý lại, tệp sẽ được gửi đến dịch vụ bên ngoài và có thể phát sinh phí.'
                            : 'Server tạm thời không khả dụng. Bạn có thể chuyển sang Local để xử lý lại.'
                          : capabilities.ocr_ready
                            ? 'Xử lý lại trực tiếp trên máy bằng OCR Local.'
                            : 'OCR Local chưa sẵn sàng.'}
                      </p>
                    )}
                  </div>
                </div>
              ) : (
                retryRemote && (
                  <p className="subtle">
                    {document.is_latest_run && retryReady
                      ? 'Khi xử lý lại, tệp sẽ được gửi đến dịch vụ bên ngoài và có thể phát sinh phí.'
                      : 'Server'}
                  </p>
                )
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
                  active={selection.key}
                  activeLabel={selection.label}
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
            </section>
          )}
        </>
      )}
    </div>
  );
}
