export function DocumentSkeleton() {
  return (
    <div className="document-skeleton-group" role="status" aria-label="Đang tải danh sách tài liệu">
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
  );
}
