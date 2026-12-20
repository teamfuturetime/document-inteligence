import { resolve } from 'node:path';
import { recordExportEvidence } from './export-evidence';
import { expect, type Download, type Page, type Response, type TestInfo } from '@playwright/test';
import { execFileSync } from 'node:child_process';
import { createHash } from 'node:crypto';
import { readFile, writeFile } from 'node:fs/promises';
import { fileURLToPath } from 'node:url';
import type { components } from '../src/lib/api.generated';

type Artifact = components['schemas']['ProductExportArtifact'];
const root = resolve(
  process.env.DOCINTEL_ACCEPTANCE_APP_ROOT || fileURLToPath(new URL('../..', import.meta.url)),
);
const readReport = `
import json, sys
from pathlib import Path
from zipfile import ZipFile
from docx import Document
from docintel.domain.documents import DEFINITIONS
from docintel.exporting.docx import INVOICE_HEADERS, ITEM_FIELDS
from docintel.exporting.text import encode_text
artifact = json.loads(Path(sys.argv[2]).read_text(encoding="utf8"))
document = Document(sys.argv[1])
def logical(cell):
    return "\\n".join("".join(r.text for r in p.runs if r.style.name != "Export Soft Break") for p in cell.paragraphs)
def rows(table):
    result = []
    for row in table.rows[1:]:
        label,value = (logical(c) for c in row.cells)
        if label.endswith(" (tiếp)"):
            assert result[-1][0] == label.removesuffix(" (tiếp)")
            result[-1][1] += value
        else: result.append([label,value])
    return result
def expected(mapping,data):
    result=[]
    for key,label in mapping:
        value=data[key]
        if value is None: result.append([label+" (chưa có giá trị)",""])
        elif value == "": result.append([label+" (chuỗi rỗng)",""])
        else: result.append([label,encode_text(str(value))])
    return result
v2 = artifact["schema_version"] == "2.0.0"
mapping = tuple((f.field_id,f.label) for f in DEFINITIONS[artifact["document_type"]]) + (INVOICE_HEADERS if v2 else ())
assert rows(document.tables[0]) == expected(mapping,artifact["data"])
items = artifact["data"].get("items",[]) if v2 else []
assert len(document.tables) == 2+len(items)
for table,item in zip(document.tables[1:-1],items,strict=True):
    assert rows(table) == expected(ITEM_FIELDS,item)
meta = [v for _,v in rows(document.tables[-1])]
assert len(meta)==9
assert meta[:6] == [str(artifact[k]) for k in ("document_type","schema_version","document_id","run_id","revision","review_status")]
assert meta[7:] == [artifact["provenance"]["data_origin"],artifact["provenance"]["prediction_source"]]
with ZipFile(sys.argv[1]) as package: assert package.testzip() is None
print(json.dumps({"fields":len(mapping),"items":len(items),"metadata":meta,"readback":"passed"},ensure_ascii=True))
`;

/** Browser/native backend bytes; inference provenance belongs to the calling test. */
export async function checkDocxDownload(
  page: Page,
  testInfo: TestInfo,
  artifact: Artifact,
  sample = 'confirmed',
  existing?: { response: Response; download: Download },
) {
  if (!existing) await page.getByRole('combobox', { name: 'Định dạng xuất' }).selectOption('docx');
  const button = page.getByRole('button', { name: 'Xuất Word (DOCX) đã xác nhận', exact: true });
  await expect(button).toBeEnabled();
  const { response, download } =
    existing ||
    (await (async () => {
      const responseEvent = page.waitForResponse((r) =>
        new URL(r.url()).pathname.endsWith('/export/docx'),
      );
      const downloadEvent = page.waitForEvent('download');
      await button.click();
      const [response, download] = await Promise.all([responseEvent, downloadEvent]);
      return { response, download };
    })());
  expect(response.status()).toBe(200);
  expect(response.headers()['content-type']).toBe(
    'application/vnd.openxmlformats-officedocument.wordprocessingml.document',
  );
  expect(response.headers()['cache-control']).toBe('no-store');
  expect(response.headers()['x-content-type-options']).toBe('nosniff');
  expect(response.headers()['x-request-id']).toBeTruthy();
  const url = new URL(response.url());
  expect(url.searchParams.get('run_id')).toBe(artifact.run_id);
  expect(url.searchParams.get('revision')).toBe(String(artifact.revision));
  expect(download.suggestedFilename()).toBe(
    `document-${artifact.document_id}-r${artifact.revision}.docx`,
  );
  const path = testInfo.outputPath(`${sample}-download.docx`);
  const source = testInfo.outputPath(`${sample}-docx-persisted.json`);
  await download.saveAs(path);
  await writeFile(source, JSON.stringify(artifact));
  const report = JSON.parse(
    execFileSync(
      process.platform === 'win32' ? 'uv.exe' : 'uv',
      ['run', '--project', 'backend', '--locked', 'python', '-c', readReport, path, source],
      { cwd: root, encoding: 'utf8', windowsHide: true },
    ),
  );
  // A manual DOCX may precede its canonical JSON request; compare its own request interval.
  expect(Date.parse(report.metadata[6])).toBeGreaterThanOrEqual(
    response.request().timing().startTime - 1000,
  );
  expect(Date.parse(report.metadata[6])).toBeLessThanOrEqual(Date.now() + 1000);
  await writeFile(
    testInfo.outputPath(`${sample}-docx-roundtrip.json`),
    JSON.stringify(
      {
        document_id: artifact.document_id,
        run_id: artifact.run_id,
        revision: artifact.revision,
        filename: download.suggestedFilename(),
        request_id: response.headers()['x-request-id'],
        sha256: createHash('sha256')
          .update(await readFile(path))
          .digest('hex'),
        ...report,
      },
      null,
      2,
    ),
  );
  await recordExportEvidence(page, testInfo, artifact, 'docx', response, download, sample);
  await expect(button).toBeFocused();
}
