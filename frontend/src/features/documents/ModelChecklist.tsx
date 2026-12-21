import { useEffect, useId, useRef, useState } from 'react';
import { Icon } from '../../components/Icon';

export function formatRunSource(metadata?: Record<string, unknown> | null): string {
  if (metadata?.provider !== 'gemini') return 'Local';
  const model = typeof metadata.model === 'string' && metadata.model ? metadata.model : null;
  const primary =
    typeof metadata.primary_model === 'string' && metadata.primary_model
      ? metadata.primary_model
      : null;
  if (model && primary && primary !== model) {
    return `Server · ${model} (dự phòng từ ${primary})`;
  }
  if (model) {
    return `Server · ${model}`;
  }
  return 'Server';
}

export interface ModelChecklistProps {
  models: string[];
  defaultModel: string | null;
  fallbackModel?: string | null;
  value: string | null;
  onChange: (model: string | null) => void;
  disabled?: boolean;
  label?: string;
}

export function ModelChecklist({
  models,
  defaultModel,
  fallbackModel = null,
  value,
  onChange,
  disabled = false,
  label = 'Chọn model xử lý',
}: ModelChecklistProps) {
  const [open, setOpen] = useState(false);
  const [wasDisabled, setWasDisabled] = useState(disabled);
  const containerRef = useRef<HTMLDivElement>(null);
  const triggerRef = useRef<HTMLButtonElement>(null);
  const listId = useId();
  const groupName = useId();

  if (disabled !== wasDisabled) {
    setWasDisabled(disabled);
    if (disabled) setOpen(false);
  }

  const isOpen = open && !disabled;

  useEffect(() => {
    if (!isOpen) return;

    function handleMouseDown(event: MouseEvent) {
      const target = event.target as Node | null;
      if (target && containerRef.current && !containerRef.current.contains(target)) {
        setOpen(false);
      }
    }

    function handleKeyDown(event: KeyboardEvent) {
      if (event.key === 'Escape') {
        event.preventDefault();
        setOpen(false);
        triggerRef.current?.focus();
      }
    }

    document.addEventListener('mousedown', handleMouseDown);
    document.addEventListener('keydown', handleKeyDown);
    return () => {
      document.removeEventListener('mousedown', handleMouseDown);
      document.removeEventListener('keydown', handleKeyDown);
    };
  }, [isOpen]);

  if (models.length === 0) return null;

  const autoSelected = value === null;
  const autoMeta =
    defaultModel && fallbackModel && fallbackModel !== defaultModel
      ? `${defaultModel} · dự phòng ${fallbackModel}`
      : defaultModel
        ? `${defaultModel} · mặc định`
        : 'Mặc định';

  function select(next: string | null) {
    onChange(next);
    setOpen(false);
    triggerRef.current?.focus();
  }

  return (
    <div className="model-checklist" ref={containerRef}>
      <button
        ref={triggerRef}
        type="button"
        className="model-checklist-trigger"
        disabled={disabled}
        aria-expanded={isOpen}
        aria-controls={listId}
        aria-haspopup="true"
        onClick={() => setOpen((current) => !current)}
      >
        <span className="model-checklist-trigger-text">
          {autoSelected ? 'Model: Tự động (auto)' : `Model: ${value}`}
        </span>
        <Icon name="chevronDown" size={14} className="model-checklist-chevron" />
      </button>

      {isOpen && (
        <div id={listId} className="model-checklist-panel" role="radiogroup" aria-label={label}>
          <label className="model-checklist-item" data-selected={autoSelected ? 'true' : 'false'}>
            <input
              type="radio"
              className="model-checklist-input"
              name={groupName}
              value=""
              checked={autoSelected}
              onChange={() => select(null)}
            />
            <span className="model-checklist-check" aria-hidden="true">
              {autoSelected && <Icon name="check" size={14} />}
            </span>
            <span className="model-checklist-copy">
              <span className="model-checklist-name">Tự động (auto)</span>
              <span className="model-checklist-meta">{autoMeta}</span>
            </span>
          </label>

          {models.map((model) => {
            const selected = value === model;
            return (
              <label
                key={model}
                className="model-checklist-item"
                data-selected={selected ? 'true' : 'false'}
              >
                <input
                  type="radio"
                  className="model-checklist-input"
                  name={groupName}
                  value={model}
                  checked={selected}
                  onChange={() => select(model)}
                />
                <span className="model-checklist-check" aria-hidden="true">
                  {selected && <Icon name="check" size={14} />}
                </span>
                <span className="model-checklist-copy">
                  <code className="model-checklist-name">{model}</code>
                  <span className="model-checklist-meta">Không dự phòng</span>
                </span>
              </label>
            );
          })}
        </div>
      )}
    </div>
  );
}
