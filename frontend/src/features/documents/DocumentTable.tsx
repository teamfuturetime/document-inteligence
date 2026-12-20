import { Icon } from '../../components/Icon';
import { StatusPill, statusTone } from '../../components/StatusPill';
import { statusLabels, type DocumentList } from './api';
export function DocumentTable({
  visibleItems,
  selectedId,
  disabled,
  selectDocument,
}: {
  visibleItems: DocumentList['items'];
  selectedId?: string;
  disabled: boolean;
  selectDocument: (id: string) => void;
}) {
  return (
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
                <StatusPill tone={statusTone(item.status)}>{statusLabels[item.status]}</StatusPill>
              </td>
              <td role="cell" data-label="Bản lưu">
                <StatusPill tone={statusTone(item.review_status)}>
                  {item.review_status ? statusLabels[item.review_status] : 'Chưa có'}
                </StatusPill>
              </td>
              <td role="cell" data-label="Thao tác">
                <button disabled={disabled} onClick={() => void selectDocument(item.document_id)}>
                  Mở tài liệu
                </button>
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
