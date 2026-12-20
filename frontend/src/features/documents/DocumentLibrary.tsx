import { Icon } from '../../components/Icon';
import { StatusPill, statusTone } from '../../components/StatusPill';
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
          <p>Không tìm thấy tài liệu khớp với &ldquo;{searchQuery.trim()}&rdquo; trên trang này.</p>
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
                  aria-selected={item.document_id === selectedId}
                  key={item.document_id}
                  className={item.document_id === selectedId ? 'selected-document' : ''}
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
  );
}
