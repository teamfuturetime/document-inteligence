import { useState, type ReactNode } from 'react';
import { Icon } from '../../components/Icon';
import type { DocumentDetail, ReviewRequest } from './api';
import './invoice.css';

type Machine = NonNullable<DocumentDetail['run']['invoice']>;
type Edits = NonNullable<ReviewRequest['invoice_edits']>;
type Cells = Edits['header'];

const labels: Record<string, string> = {
  invoice_time: 'Giờ (HH:mm)',
  seller_address: 'Địa chỉ bên bán',
  seller_tax_id: 'MST bên bán',
  seller_phone: 'Số điện thoại',
  buyer_name: 'Tên bên mua',
  buyer_address: 'Địa chỉ bên mua',
  buyer_tax_id: 'MST bên mua',
  subtotal: 'Tổng tiền hàng',
  discount_amount: 'Giảm giá toàn đơn',
  tax_rate: 'Thuế suất (%)',
  tax_amount: 'Tiền thuế',
  tax_included: 'Giá đã gồm thuế',
  service_fee: 'Phí dịch vụ',
  payment_method: 'Thanh toán bằng',
  cash_received: 'Tiền khách đưa',
  change_amount: 'Tiền thừa',
};
const parties = [
  'invoice_time',
  'seller_tax_id',
  'seller_phone',
  'seller_address',
  'buyer_name',
  'buyer_tax_id',
  'buyer_address',
];
const payment = [
  'subtotal',
  'discount_amount',
  'service_fee',
  'tax_rate',
  'tax_amount',
  'tax_included',
  'payment_method',
  'cash_received',
  'change_amount',
];

const columns: Record<string, string> = {
  product_code: 'Mã hàng',
  product_name: 'Tên hàng',
  unit: 'Đơn vị',
  quantity: 'Số lượng',
  unit_price: 'Đơn giá',
  discount_amount: 'Giảm giá',
  line_amount: 'Thành tiền',
};

export function InvoiceGroup({
  title,
  id,
  hasData,
  children,
}: {
  title: string;
  id: string;
  hasData: boolean;
  children: ReactNode;
}) {
  // Only set the initial state. Clearing the last input must not hide it while typing.
  const [initiallyOpen] = useState(hasData);
  return (
    <details className="invoice-group" open={initiallyOpen}>
      <summary>
        <h3 data-section={id} tabIndex={-1}>
          {title}
          <Icon name="chevronDown" size={18} />
        </h3>
      </summary>
      {children}
    </details>
  );
}

export function InvoiceEditor({
  machine,
  edits,
  disabled,
  onChange,
  onFocus,
}: {
  machine: Machine;
  edits: Edits;
  disabled: boolean;
  onChange: (value: Edits) => void;
  onFocus: (id: string, label: string) => void;
}) {
  const source = new Map(machine.rows.map((row) => [row.row_id, row.cells]));
  function cellValue(edit: Cells[string] | undefined, field?: Machine['header'][string]) {
    return edit?.is_reviewed ? edit.reviewed_value : field?.normalized_value;
  }
  function input(key: string, label: string, index?: number) {
    const row = index === undefined ? null : edits.rows[index];
    const field = row ? source.get(row.row_id)?.[key] : machine.header[key];
    const changes = row ? row.cells : edits.header;
    const value = cellValue(changes[key], field);
    function update(text: string | undefined) {
      const next: Cells = { ...changes };
      if (text === undefined) delete next[key];
      else next[key] = { is_reviewed: true, reviewed_value: text === '' ? null : text };
      if (row)
        onChange({
          ...edits,
          rows: edits.rows.map((r) => (r.row_id === row.row_id ? { ...r, cells: next } : r)),
        });
      else onChange({ ...edits, header: next });
    }
    const attrs = {
      'aria-label': label,
      'data-source-key': (row?.row_id ?? 'header') + ':' + key,
      disabled,
      value: String(value ?? ''),
      onFocus: () => onFocus((row?.row_id ?? 'header') + ':' + key, label),
    };
    return (
      <div className="invoice-cell" data-edited={!!changes[key]}>
        {key === 'tax_included' ? (
          <select {...attrs} onChange={(e) => update(e.target.value)}>
            <option value="">Chưa rõ</option>
            <option value="yes">Đã gồm thuế</option>
            <option value="no">Thuế cộng ngoài</option>
          </select>
        ) : (
          <input
            {...attrs}
            maxLength={2048}
            placeholder="—"
            onChange={(e) => update(e.target.value)}
          />
        )}
        {changes[key] && (
          <button
            type="button"
            disabled={disabled}
            aria-label={'Khôi phục ' + label}
            title={'Dự đoán máy: ' + (field?.raw_value ?? '—')}
            onClick={() => update(undefined)}
          >
            ↶
          </button>
        )}
      </div>
    );
  }
  function group(title: string, keys: string[], id: string) {
    return (
      <InvoiceGroup
        title={title}
        id={id}
        hasData={keys.some(
          (key) => String(cellValue(edits.header[key], machine.header[key]) ?? '').trim() !== '',
        )}
      >
        <div className="invoice-header">
          {keys.map((key) => (
            <div key={key} data-column={key}>
              <span>{labels[key]}</span>
              {input(key, labels[key])}
            </div>
          ))}
        </div>
      </InvoiceGroup>
    );
  }
  return (
    <section className="invoice-details" aria-label="Chi tiết hóa đơn">
      {group('Bên bán và bên mua', parties, 'invoice-parties')}
      <InvoiceGroup
        title={edits.rows.length ? `Hàng hóa · ${edits.rows.length} dòng` : 'Hàng hóa'}
        id="invoice-items"
        hasData={edits.rows.length > 0}
      >
        <p className="subtle">
          Tiền VND · Để trống nếu không đọc được. Nhập 0 khi trên phiếu ghi 0.
        </p>
        <ol className="invoice-products" aria-label="Danh sách hàng hóa">
          {edits.rows.map((row, i) => (
            <li key={row.row_id}>
              <div className="product-line-title">
                <strong>Dòng {i + 1}</strong>
                <button
                  disabled={disabled}
                  type="button"
                  className="text-button"
                  aria-label={'Xóa dòng ' + (i + 1)}
                  onClick={() =>
                    onChange({
                      ...edits,
                      rows: edits.rows.filter((r) => r.row_id !== row.row_id),
                    })
                  }
                >
                  Xóa dòng
                </button>
              </div>
              <div className="product-line-inputs">
                {Object.entries(columns).map(([key, label]) => (
                  <div key={key} data-column={key}>
                    <span>{label}</span>
                    {input(key, label + ' dòng ' + (i + 1), i)}
                  </div>
                ))}
              </div>
            </li>
          ))}
        </ol>
        <button
          type="button"
          disabled={disabled || edits.rows.length >= 200}
          onClick={() =>
            onChange({
              ...edits,
              rows: [...edits.rows, { row_id: crypto.randomUUID().replaceAll('-', ''), cells: {} }],
            })
          }
        >
          + Thêm dòng
        </button>
      </InvoiceGroup>
      {group('Thanh toán và thuế', payment, 'invoice-payment')}
    </section>
  );
}
