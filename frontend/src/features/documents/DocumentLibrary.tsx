import { DocumentSkeleton } from './DocumentSkeleton';
import { Icon } from '../../components/Icon';
import { DocumentTable } from './DocumentTable';
import { Panel } from '../../components/Panel';
import { statusLabels, type DocumentList } from './api';

export function DocumentLibrary({
  list,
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
  list: DocumentList | null;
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
  const normalizedQuery = searchQuery.trim().toLowerCase();
  const visibleItems = list
    ? normalizedQuery
      ? list.items.filter((item) => item.filename.toLowerCase().includes(normalizedQuery))
      : list.items
    : [];
  return (
    <Panel className="document-list">
      <div className="panel-heading">
        <h2>Tài liệu của bạn</h2>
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
        <DocumentSkeleton />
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
          <p>Không tìm thấy tài liệu khớp với &ldquo;{searchQuery.trim()}&rdquo; trên trang này.</p>
          <button type="button" onClick={() => setSearchQuery('')}>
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
  );
}
