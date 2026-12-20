import { demoDownload } from './demoDownload';
import { useState } from 'react';
import { details, invoiceImage, items, total } from './demoInvoice';
import { StatusPill } from '../components/StatusPill';

export default function DocumentDemo() {
  const [active, setActive] = useState(details[1]);
  const [x, y, width, height] = active.box;
  function entry(field: typeof active) {
    return (
      <button
        key={field.label}
        type="button"
        aria-pressed={active.label === field.label}
        onClick={() => setActive(field)}
      >
        <span>{field.label}</span>
        <strong>{field.value}</strong>
      </button>
    );
  }
  return (
    <>
      <p className="lead">
        Chọn thông tin hoặc mặt hàng để xem vị trí trên hóa đơn. Dữ liệu minh họa đã được nhập sẵn.
      </p>
      <div className="review-grid demo-invoice">
        <section className="source-panel">
          <div className="panel-heading">
            <h2>Hóa đơn mẫu</h2>
            <StatusPill tone="info">Dữ liệu mẫu</StatusPill>
          </div>
          <div className="image-stage">
            <img {...invoiceImage} />
            <svg
              viewBox={`0 0 ${invoiceImage.width} ${invoiceImage.height}`}
              role="img"
              aria-label={'Vùng đang chọn: ' + active.label}
            >
              <rect x={x} y={y} width={width} height={height} rx={7} />
            </svg>
          </div>
        </section>
        <section className="fields-panel">
          <h2>Thông tin hóa đơn</h2>
          {details.map(entry)}
          <h3>Hàng hóa · {items.length} dòng</h3>
          {items.map((item) => (
            <button
              type="button"
              key={item.name}
              aria-pressed={active.label === item.name}
              onClick={() =>
                setActive({ label: item.name, value: item.amount, box: [16, item.top, 1220, 70] })
              }
            >
              <span>
                {item.name}
                <small>
                  {item.quantity} × {item.price} đ
                </small>
              </span>
              <strong>{item.amount} đ</strong>
            </button>
          ))}
          {entry(total)}
          <a
            className="ui-button primary demo-download"
            {...demoDownload}
            aria-describedby="demo-download-note"
          >
            Xuất JSON
          </a>
          <p id="demo-download-note" className="subtle">
            Tệp mẫu chưa xác nhận, gồm {items.length} mặt hàng.
          </p>
        </section>
      </div>
    </>
  );
}
