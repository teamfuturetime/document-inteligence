import { Icon } from '../../components/Icon';
import { type KeyboardEvent, type PointerEvent, useId, useRef, useState } from 'react';
import type { DocumentDetail } from './api';

const ZOOM_PRESETS = [0.75, 1, 1.25, 1.5, 2, 2.5] as const;
const MIN_ZOOM = ZOOM_PRESETS[0];
const MAX_ZOOM = ZOOM_PRESETS[ZOOM_PRESETS.length - 1];

interface PanState {
  pointerId: number;
  startX: number;
  startY: number;
  startScrollLeft: number;
  startScrollTop: number;
  moved: boolean;
}

function stepZoomIn(current: number): number {
  return ZOOM_PRESETS.find((preset) => preset > current) ?? MAX_ZOOM;
}

function stepZoomOut(current: number): number {
  for (let index = ZOOM_PRESETS.length - 1; index >= 0; index -= 1) {
    if (ZOOM_PRESETS[index] < current) return ZOOM_PRESETS[index];
  }
  return MIN_ZOOM;
}

export function SourcePreview({
  document,
  active,
  activeLabel,
  onSelectField,
}: {
  document: DocumentDetail;
  active: string;
  activeLabel?: string;
  onSelectField?: (fieldId: string) => void;
}) {
  const [zoom, setZoom] = useState(1);
  const [imageError, setImageError] = useState(false);
  const [attempt, setAttempt] = useState(0);
  const [isPanning, setIsPanning] = useState(false);
  const [showEvidence, setShowEvidence] = useState(true);
  const descriptionId = useId();
  const previewRef = useRef<HTMLElement>(null);
  const scrollRef = useRef<HTMLDivElement>(null);
  const panStateRef = useRef<PanState | null>(null);
  const suppressClickRef = useRef(false);
  const spans = document.run.spans ?? [];
  const spansById = new Map(spans.map((span) => [span.span_id, span]));
  const labelsByField = new Map<string, string>(
    document.definitions.map((definition) => [definition.field_id, definition.label]),
  );
  const label = activeLabel ?? labelsByField.get(active) ?? active;
  const field = (document.run.fields ?? []).find((item) => item.field_id === active);
  const [row, column] = active.split(':');
  const invoice = document.run.invoice;
  const cell =
    row === 'header'
      ? invoice?.header[column]
      : invoice?.rows.find((r) => r.row_id === row)?.cells[column];
  const activeSpanIds = new Set(field?.evidence_span_ids ?? cell?.evidence_span_ids ?? []);
  const evidence = spans.filter((span) => activeSpanIds.has(span.span_id));
  const inactiveEvidence: Array<{
    fieldId: string;
    fieldLabel: string;
    span: (typeof spans)[number];
  }> = [];
  for (const item of document.run.fields ?? []) {
    if (item.field_id === active) continue;
    const fieldLabel = labelsByField.get(item.field_id) ?? item.field_id;
    for (const spanId of item.evidence_span_ids ?? []) {
      if (activeSpanIds.has(spanId)) continue;
      const span = spansById.get(spanId);
      if (span) inactiveEvidence.push({ fieldId: item.field_id, fieldLabel, span });
    }
  }
  const canPan = zoom > 1;

  function applyZoom(next: number | ((current: number) => number)) {
    setZoom((current) => {
      const resolved = typeof next === 'function' ? next(current) : next;
      if (resolved <= 1) {
        panStateRef.current = null;
        setIsPanning(false);
      }
      return resolved;
    });
  }

  function resetToFit() {
    applyZoom(1);
    if (scrollRef.current) {
      scrollRef.current.scrollLeft = 0;
      scrollRef.current.scrollTop = 0;
    }
  }

  function handlePointerDown(event: PointerEvent<HTMLDivElement>) {
    suppressClickRef.current = false;
    if (!canPan || event.pointerType === 'touch') return;
    if (event.pointerType === 'mouse' && event.button !== 0) return;
    const container = scrollRef.current;
    if (!container) return;
    panStateRef.current = {
      pointerId: event.pointerId,
      startX: event.clientX,
      startY: event.clientY,
      startScrollLeft: container.scrollLeft,
      startScrollTop: container.scrollTop,
      moved: false,
    };
  }

  function handlePointerMove(event: PointerEvent<HTMLDivElement>) {
    const pan = panStateRef.current;
    const container = scrollRef.current;
    if (!pan || !container || pan.pointerId !== event.pointerId) return;
    const dx = event.clientX - pan.startX;
    const dy = event.clientY - pan.startY;
    if (!pan.moved) {
      // Capturing earlier redirects clicks away from the evidence rect.
      if (Math.hypot(dx, dy) <= 4) return;
      pan.moved = true;
      container.setPointerCapture?.(event.pointerId);
      setIsPanning(true);
    }
    container.scrollLeft = pan.startScrollLeft - dx;
    container.scrollTop = pan.startScrollTop - dy;
  }

  function endPan(event: PointerEvent<HTMLDivElement>) {
    const pan = panStateRef.current;
    if (!pan || pan.pointerId !== event.pointerId) return;
    if (pan.moved) {
      suppressClickRef.current = true;
      window.setTimeout(() => {
        suppressClickRef.current = false;
      }, 0);
    }
    panStateRef.current = null;
    setIsPanning(false);
  }

  function handleSelectField(fieldId: string) {
    if (suppressClickRef.current) {
      suppressClickRef.current = false;
      return;
    }
    onSelectField?.(fieldId);
  }

  function handleScrollKeyDown(event: KeyboardEvent<HTMLDivElement>) {
    if (
      event.nativeEvent.isComposing ||
      event.keyCode === 229 ||
      event.metaKey ||
      event.ctrlKey ||
      event.altKey
    ) {
      return;
    }
    const target = event.target;
    if (
      target instanceof HTMLInputElement ||
      target instanceof HTMLTextAreaElement ||
      target instanceof HTMLSelectElement
    ) {
      return;
    }
    if (event.key === '+' || event.key === '=') {
      event.preventDefault();
      applyZoom(stepZoomIn);
    } else if (event.key === '-' || event.key === '_') {
      event.preventDefault();
      applyZoom(stepZoomOut);
    } else if (event.key === '0') {
      event.preventDefault();
      resetToFit();
    }
  }

  return (
    <section
      ref={previewRef}
      tabIndex={-1}
      className="source-panel"
      aria-label="Đối chiếu ảnh nguồn"
      aria-describedby={descriptionId}
    >
      <div className="panel-heading">
        <div>
          <h2>
            <Icon name="eye" /> Ảnh nguồn
          </h2>
        </div>
        <button
          type="button"
          className="text-button return-review"
          onClick={() => {
            const panel = previewRef.current
              ?.closest('.review-workspace')
              ?.querySelector('.review-panel');
            const target =
              Array.from(panel?.querySelectorAll<HTMLElement>('[data-source-key]') ?? []).find(
                (el) => el.dataset.sourceKey === active,
              ) ??
              window.document.getElementById('field-' + active) ??
              panel?.querySelector<HTMLElement>('h2');
            const group = target?.closest<HTMLDetailsElement>('details.invoice-group');
            if (group) group.open = true;
            target?.focus({ preventScroll: true });
            target?.scrollIntoView({ block: 'center' });
          }}
        >
          Về kết quả
        </button>
        <div className="source-tools">
          <div className="zoom-stepper" role="group" aria-label="Điều khiển thu phóng">
            <button
              type="button"
              className="zoom-step"
              aria-label="Thu nhỏ ảnh"
              title="Thu nhỏ ảnh (-)"
              onClick={() => applyZoom(stepZoomOut)}
              disabled={zoom <= MIN_ZOOM}
            >
              <Icon name="zoomOut" size={16} />
            </button>
            <label className="zoom-control">
              <span className="visually-hidden">Thu phóng</span>
              <select value={zoom} onChange={(event) => applyZoom(Number(event.target.value))}>
                {ZOOM_PRESETS.map((preset) => (
                  <option key={preset} value={preset}>
                    {Math.round(preset * 100)}%
                  </option>
                ))}
              </select>
            </label>
            <button
              type="button"
              className="zoom-step"
              aria-label="Phóng to ảnh"
              title="Phóng to ảnh (+)"
              onClick={() => applyZoom(stepZoomIn)}
              disabled={zoom >= MAX_ZOOM}
            >
              <Icon name="zoomIn" size={16} />
            </button>
          </div>
          <button
            type="button"
            className="zoom-fit"
            aria-label="Vừa chiều rộng"
            title="Vừa chiều rộng"
            onClick={resetToFit}
          >
            <Icon name="fit" size={16} />
            <span className="visually-hidden">Vừa khung</span>
          </button>
          <button type="button" className="text-button" onClick={() => applyZoom(1)}>
            Về 100%
          </button>
          <button
            type="button"
            className={`evidence-toggle${showEvidence ? ' is-active' : ''}`}
            title={showEvidence ? 'Ẩn vùng bằng chứng' : 'Hiện vùng bằng chứng'}
            aria-pressed={showEvidence}
            onClick={() => setShowEvidence((current) => !current)}
          >
            <Icon name="layers" size={16} />
            <span className="visually-hidden">
              {showEvidence ? 'Ẩn vùng bằng chứng' : 'Hiện vùng bằng chứng'}
            </span>
          </button>
        </div>
      </div>
      <div className="evidence-focus">
        <span className="evidence-swatch" aria-hidden="true" />
        <span>
          Đang đối chiếu: <strong>{label}</strong>
        </span>
      </div>
      {imageError && (
        <div role="alert" className="source-error">
          <p>Không tải được ảnh nguồn.</p>
          <button
            type="button"
            onClick={() => {
              setAttempt((old) => old + 1);
              setImageError(false);
              previewRef.current?.focus();
            }}
          >
            Thử tải lại ảnh
          </button>
        </div>
      )}
      <div
        ref={scrollRef}
        className="source-scroll"
        tabIndex={0}
        role="region"
        aria-label="Vùng cuộn ảnh nguồn"
        aria-describedby={descriptionId}
        aria-keyshortcuts="+ - 0"
        data-pan-ready={canPan ? 'true' : undefined}
        data-panning={isPanning ? 'true' : undefined}
        onPointerDown={handlePointerDown}
        onPointerMove={handlePointerMove}
        onPointerLeave={(event) => {
          if (!panStateRef.current?.moved) endPan(event);
        }}
        onPointerUp={endPan}
        onPointerCancel={endPan}
        onKeyDown={handleScrollKeyDown}
      >
        <div className="source-canvas" style={{ width: `${zoom * 100}%` }}>
          <img
            src={`${document.image_url}?retry=${attempt}`}
            alt={`Ảnh nguồn ${document.filename}`}
            aria-describedby={descriptionId}
            draggable={false}
            onError={() => setImageError(true)}
          />
          {showEvidence && inactiveEvidence.length > 0 && (
            <svg
              className="evidence-layer-inactive"
              viewBox={`0 0 ${document.image_width} ${document.image_height}`}
              aria-label="Bằng chứng các trường khác"
            >
              {inactiveEvidence.map(({ fieldId, fieldLabel, span }) => (
                <rect
                  key={`${fieldId}-${span.span_id}`}
                  className="evidence-box-inactive"
                  data-field-id={fieldId}
                  x={span.box[0]}
                  y={span.box[1]}
                  width={span.box[2] - span.box[0]}
                  height={span.box[3] - span.box[1]}
                  role={onSelectField ? 'button' : undefined}
                  tabIndex={onSelectField ? 0 : undefined}
                  aria-label={onSelectField ? `Chọn trường ${fieldLabel}` : undefined}
                  onClick={onSelectField ? () => handleSelectField(fieldId) : undefined}
                  onKeyDown={
                    onSelectField
                      ? (event) => {
                          if (event.key === 'Enter' || event.key === ' ') {
                            event.preventDefault();
                            // The selected SVG rect disappears when its field becomes active.
                            const editor = event.currentTarget.ownerDocument.getElementById(
                              `field-${fieldId}`,
                            );
                            onSelectField(fieldId);
                            if (editor && !editor.matches(':disabled')) editor.focus();
                            else scrollRef.current?.focus();
                          }
                        }
                      : undefined
                  }
                />
              ))}
            </svg>
          )}
          {showEvidence && (
            <svg
              className="evidence-layer-active"
              viewBox={`0 0 ${document.image_width} ${document.image_height}`}
              role="img"
              aria-label={`Bằng chứng OCR: ${label}`}
              aria-describedby={descriptionId}
            >
              {evidence.map((span) => (
                <rect
                  key={span.span_id}
                  className={
                    onSelectField ? 'evidence-box-active is-interactive' : 'evidence-box-active'
                  }
                  x={span.box[0]}
                  y={span.box[1]}
                  width={span.box[2] - span.box[0]}
                  height={span.box[3] - span.box[1]}
                  onClick={onSelectField ? () => handleSelectField(active) : undefined}
                />
              ))}
            </svg>
          )}
        </div>
      </div>
      <p id={descriptionId} className="subtle evidence-description">
        {evidence.length
          ? `${evidence.length} vùng chữ được dùng làm bằng chứng.`
          : 'Trường này chưa có bằng chứng nguồn; hãy đối chiếu trực tiếp.'}
      </p>
      <details className="source-meta">
        <summary>Thông tin tệp</summary>{' '}
        <dl className="source-facts">
          <div>
            <dt>Kích thước nguồn</dt>
            <dd>
              {document.image_width} × {document.image_height} px
            </dd>
          </div>
          <div>
            <dt>Tệp</dt>
            <dd>{document.filename}</dd>
          </div>
          <div>
            <dt>Mã lần xử lý</dt>
            <dd>{document.run.run_id.slice(0, 12)}</dd>
          </div>
          <div>
            <dt>SHA-256</dt>
            <dd>{document.input_sha256.slice(0, 12)}…</dd>
          </div>
        </dl>
      </details>
    </section>
  );
}
