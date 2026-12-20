import { DocumentSkeleton } from './DocumentSkeleton';
import { Icon } from '../../components/Icon';
import { DocumentTable } from './DocumentTable';
import { Panel } from '../../components/Panel';
import { filenameKey, PAGE_SIZE, statusOptions } from './documentQuery';
import { useState, useEffect, useRef } from 'react';
import { request, type DocumentList } from './api';

export function DocumentLibrary({
  recovery,
  filter,
  setFilter,
  offset,
  setOffset,
  searchQuery,
  setSearchQuery,
  selectedId,
  backendReady,
  busy,
  selectDocument,
}: {
  recovery: number;
  filter: string;
  setFilter: (value: string) => void;
  offset: number;
  setOffset: (value: number) => void;
  searchQuery: string;
  setSearchQuery: (value: string) => void;
  selectedId?: string;
  backendReady: boolean;
  busy: boolean;
  selectDocument: (id: string) => void;
}) {
  const [list, setList] = useState<DocumentList | null>(null);
  const [error, setError] = useState('');
  const [attempt, retry] = useState(0);
  useEffect(() => {
    if (!backendReady) return;
    setList(null);
    setError('');
    const controller = new AbortController();
    const query = new URLSearchParams({ limit: String(PAGE_SIZE), offset: String(offset) });
    if (filter) query.set('status', filter);
    request<DocumentList>(`/documents?${query}`, { signal: controller.signal })
      .then((value) => {
        if (controller.signal.aborted) return;
        if (offset > 0 && offset >= value.total) {
          setOffset(Math.max(0, Math.ceil(value.total / PAGE_SIZE) - 1) * PAGE_SIZE);
          return;
        }
        setList(value);
      })
      .catch((reason: Error) => {
        if (!controller.signal.aborted) setError(reason.message);
      });
    return () => controller.abort();
  }, [filter, offset, attempt, backendReady, recovery, setOffset]);
  const search = useRef<HTMLInputElement>(null);
  function clearSearch() {
    setSearchQuery('');
    search.current?.focus();
  }
  const normalizedQuery = filenameKey(searchQuery);
  const visibleItems = list
    ? normalizedQuery
      ? list.items.filter((item) => filenameKey(item.filename).includes(normalizedQuery))
      : list.items
    : [];
  return (
    <Panel className="document-list">
      <div className="panel-heading">
        <h2 aria-live="polite">
          {backendReady && list
            ? `${list.total.toLocaleString('vi-VN')} tài liệu${filter ? ' phù hợp' : ''}`
            : 'Danh sách tài liệu'}
        </h2>
        <div className="document-controls">
          <button disabled={!backendReady || busy || !list} onClick={() => retry((n) => n + 1)}>
            Làm mới
          </button>
          <div className="document-search">
            <span className="document-search-icon" aria-hidden="true">
              <Icon name="search" size={16} />
            </span>
            <input
              ref={search}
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
                onClick={clearSearch}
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
              {statusOptions.map(({ value, label }) => (
                <option key={value} value={value}>
                  {label}
                </option>
              ))}
            </select>
          </label>
        </div>
      </div>
      <div className="status-filter-chips" role="group" aria-label="Lọc nhanh theo trạng thái">
        {statusOptions.map((option) => (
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
      {normalizedQuery && list && backendReady && (
        <p role="status" className="subtle">
          {visibleItems.length} / {list.items.length} tên tệp khớp trên trang này.
        </p>
      )}
      {!backendReady ? (
        <p role="status" className="notice">
          Chờ kết nối để tải danh sách tài liệu.
        </p>
      ) : error ? (
        <div role="alert" className="notice">
          {error} <button onClick={() => retry((n) => n + 1)}>Tải lại danh sách</button>
        </div>
      ) : !list ? (
        <DocumentSkeleton />
      ) : !list.items.length ? (
        <div className="list-state empty-documents">
          <Icon name="document" size={32} />
          <p>{filter ? 'Không có tài liệu ở trạng thái này.' : 'Bạn chưa tải lên tài liệu nào.'}</p>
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
          <p>Không tìm thấy tài liệu khớp với &ldquo;{searchQuery.trim()}&rdquo; trên trang này.</p>
          <button type="button" onClick={clearSearch}>
            Xóa từ khóa tìm kiếm
          </button>
        </div>
      ) : (
        <DocumentTable
          visibleItems={visibleItems}
          selectedId={selectedId}
          disabled={!backendReady || busy}
          selectDocument={selectDocument}
        />
      )}
      {backendReady && list && list.total > 0 && (
        <nav className="pagination" aria-label="Phân trang tài liệu">
          <button
            disabled={offset === 0}
            onClick={() => setOffset(Math.max(0, offset - PAGE_SIZE))}
          >
            Trang trước
          </button>
          <span role="status" aria-label="Trang tài liệu" aria-live="polite">
            {offset + 1}–{Math.min(offset + PAGE_SIZE, list.total)} / {list.total}
          </span>
          <button
            disabled={offset + PAGE_SIZE >= list.total}
            onClick={() => setOffset(offset + PAGE_SIZE)}
          >
            Trang sau
          </button>
        </nav>
      )}
    </Panel>
  );
}
