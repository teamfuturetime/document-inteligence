import type { components } from '../lib/api.generated';
import { details, items, total } from './demoInvoice';

const [seller, number, date] = details;
const vnd = (amount: string) => Number(amount.replaceAll('.', '').replace(' đ', ''));

const data: components['schemas']['DetailedInvoice'] = {
  invoice_number: number.value,
  invoice_date: date.value.split('/').reverse().join('-'),
  invoice_time: null,
  seller_name: seller.value,
  seller_address: null,
  seller_phone: null,
  seller_tax_id: null,
  buyer_name: null,
  buyer_address: null,
  buyer_tax_id: null,
  items: items.map((item, index) => ({
    line_no: index + 1,
    product_name: item.name,
    product_code: null,
    unit: null,
    quantity: String(item.quantity),
    unit_price: vnd(item.price),
    discount_amount: null,
    line_amount: vnd(item.amount),
  })),
  subtotal: null,
  discount_amount: null,
  tax_amount: null,
  tax_included: null,
  tax_rate: null,
  service_fee: null,
  payment_method: null,
  cash_received: null,
  change_amount: null,
  currency: 'VND',
  total_amount: vnd(total.value),
};

// A synthetic sample, separate from the server's confirmed export envelope.
const sample = { sample_id: 'may-mart-demo', data_origin: 'synthetic', confirmed: false, data };
export const demoDownload = {
  download: `demo-may-mart-${data.invoice_number}.json`,
  href:
    'data:application/json;charset=utf-8,' + encodeURIComponent(JSON.stringify(sample, null, 2)),
};
