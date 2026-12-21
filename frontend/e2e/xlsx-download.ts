import { resolve } from 'node:path';
import { recordExportEvidence } from './export-evidence';
import { expect } from '@playwright/test';
import type { Page, TestInfo } from '@playwright/test';
import { execFileSync } from 'node:child_process';
import { writeFile } from 'node:fs/promises';
import { fileURLToPath } from 'node:url';
import type { components } from '../src/lib/api.generated';

type Artifact = components['schemas']['ProductExportArtifact'];
type Value = string | number | null;
type Sheet = { values: Value[][]; types: string[][] };
type Book = { sheets: string[]; data: Sheet; items: Sheet | null; metadata: Record<string, Value> };
const root = resolve(
  process.env.DOCINTEL_ACCEPTANCE_APP_ROOT || fileURLToPath(new URL('../..', import.meta.url)),
);
const baseKeys = ['invoice_number', 'invoice_date', 'seller_name', 'total_amount', 'currency'];
const headerKeys = [
  'invoice_time',
  'seller_address',
  'seller_tax_id',
  'seller_phone',
  'buyer_name',
  'buyer_address',
  'buyer_tax_id',
  'subtotal',
  'discount_amount',
  'tax_rate',
  'tax_amount',
  'tax_included',
  'service_fee',
  'payment_method',
  'cash_received',
  'change_amount',
];
const itemKeys = [
  'line_no',
  'product_code',
  'product_name',
  'unit',
  'quantity',
  'unit_price',
  'discount_amount',
  'line_amount',
];
const applicationKeys = [
  'full_name',
  'student_id',
  'date_of_birth',
  'class_name',
  'faculty',
  'request_content',
  'request_date',
];
const money = new Set([
  'total_amount',
  'subtotal',
  'discount_amount',
  'tax_amount',
  'service_fee',
  'cash_received',
  'change_amount',
  'unit_price',
  'line_amount',
]);
const readWorkbook = `
import json, re, sys
from io import BytesIO
from pathlib import Path
from openpyxl import load_workbook
book = load_workbook(BytesIO(Path(sys.argv[1]).read_bytes()), data_only=False)
def decode(value):
    if not isinstance(value, str): return value
    return re.sub(r"\\\\(\\\\|u[0-9A-F]{4})", lambda m: "\\\\" if m[1] == "\\\\" else chr(int(m[1][1:],16)), value)
def sheet(name):
    return {"values": [[decode(c.value) for c in row] for row in book[name]],
            "types": [[c.data_type for c in row] for row in book[name]]}
print(json.dumps({"sheets": book.sheetnames, "data": sheet("Du lieu"),
    "items": sheet("Hang hoa") if "Hang hoa" in book else None,
    "metadata": {r[0]: r[1] for r in list(book["Thong tin"].values)[1:]}}, ensure_ascii=True))
book.close()
`;

/** Real browser/server bytes, read only with the pinned backend openpyxl dependency. */
export async function checkXlsxDownload(page: Page, testInfo: TestInfo, artifact: Artifact) {
  const formats = page.getByRole('combobox', { name: 'Định dạng xuất' });
  await formats.selectOption('xlsx');
  const button = page.getByRole('button', { name: 'Xuất Excel (XLSX) đã xác nhận', exact: true });
  await expect(button).toBeEnabled();
  const requestedAt = Date.now();
  const responseEvent = page.waitForResponse((response) =>
    new URL(response.url()).pathname.endsWith('/export/xlsx'),
  );
  const downloadEvent = page.waitForEvent('download');
  await button.click();
  const [response, download] = await Promise.all([responseEvent, downloadEvent]);
  expect(response.status()).toBe(200);
  const headers = response.headers();
  expect(headers['content-type']).toBe(
    'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
  );
  expect(headers['cache-control']).toBe('no-store');
  expect(headers['x-content-type-options']).toBe('nosniff');
  expect(headers['x-request-id']).toBeTruthy();
  const query = new URL(response.url()).searchParams;
  expect(query.get('run_id')).toBe(artifact.run_id);
  expect(query.get('revision')).toBe(String(artifact.revision));
  expect(download.suggestedFilename()).toBe(
    `document-${artifact.document_id}-r${artifact.revision}.xlsx`,
  );
  const path = testInfo.outputPath('confirmed-download.xlsx');
  await download.saveAs(path);
  const book: Book = JSON.parse(
    execFileSync(
      process.platform === 'win32' ? 'uv.exe' : 'uv',
      ['run', '--project', 'backend', '--locked', 'python', '-c', readWorkbook, path],
      { cwd: root, encoding: 'utf8', windowsHide: true },
    ),
  );
  const v2 = artifact.schema_version === '2.0.0';
  expect(book.sheets).toEqual(v2 ? ['Du lieu', 'Thong tin', 'Hang hoa'] : ['Du lieu', 'Thong tin']);
  expect(book.metadata).toMatchObject({
    document_type: artifact.document_type,
    'provenance.data_origin': artifact.provenance.data_origin,
    'provenance.prediction_source': artifact.provenance.prediction_source,
    document_id: artifact.document_id,
    run_id: artifact.run_id,
    revision: artifact.revision,
    schema_version: artifact.schema_version,
    review_status: 'confirmed',
  });
  expect(Date.parse(String(book.metadata.exported_at))).toBeGreaterThanOrEqual(requestedAt - 1000);
  expect(Date.parse(String(book.metadata.exported_at))).toBeLessThanOrEqual(Date.now() + 1000);
  const data = artifact.data as unknown as Record<string, unknown>;
  const keys =
    artifact.document_type === 'don_de_nghi'
      ? applicationKeys
      : [...baseKeys, ...(v2 ? headerKeys : [])];
  expect(book.data.values).toHaveLength(2);
  expect(book.data.values[0]).toHaveLength(keys.length);
  const check = (
    sheet: Sheet,
    row: number,
    column: number,
    value: unknown,
    path: string,
    key: string,
  ) => {
    const actual =
      book.metadata['xlsx.empty_text.' + path] === 'true' ? '' : sheet.values[row][column];
    expect(actual, path).toBe(value);
    if (value !== null)
      expect(sheet.types[row][column], path).toBe(typeof value === 'string' ? 's' : 'n');
    if (v2 && value === null) expect(book.metadata['xlsx.null.' + path], path).toBe('true');
    if (typeof value === 'number' && money.has(key))
      expect(book.metadata[path + '_exact'], path).toBe(String(value));
  };
  keys.forEach((key, column) => check(book.data, 1, column, data[key], 'data.' + key, key));
  if (v2) {
    const rows = data.items as Record<string, unknown>[];
    expect(book.items!.values).toHaveLength(rows.length + 1);
    expect(book.items!.values[0]).toHaveLength(8);
    rows.forEach((item, row) =>
      itemKeys.forEach((key, column) =>
        check(book.items!, row + 1, column, item[key], `data.items[${row}].${key}`, key),
      ),
    );
  }
  await writeFile(
    testInfo.outputPath('xlsx-roundtrip.json'),
    JSON.stringify({ artifact, workbook: book }, null, 2),
  );
  await recordExportEvidence(page, testInfo, artifact, 'xlsx', response, download);
  await expect(button).toBeFocused();
}
