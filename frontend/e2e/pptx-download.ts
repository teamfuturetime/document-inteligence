import { resolve } from 'node:path';
import { recordExportEvidence } from './export-evidence';
import { expect, type Page, type TestInfo } from '@playwright/test';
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
import importlib.metadata, json, platform, sys
from datetime import datetime
from pathlib import Path
from zipfile import ZipFile
from pptx import Presentation
from docintel.domain.documents import DEFINITIONS
from docintel.exporting.docx import INVOICE_HEADERS, ITEM_FIELDS
from docintel.exporting.text import encode_text
artifact = json.loads(Path(sys.argv[2]).read_text(encoding="utf8"))
report = Presentation(sys.argv[1])
assert (report.slide_width, report.slide_height) == (12192000,6858000)
sections = {}
for slide in report.slides:
    section = next(s.name.removeprefix("section:") for s in slide.shapes if s.name.startswith("section:"))
    rows = sections.setdefault(section,[])
    for shape in slide.shapes:
        assert 0 <= shape.left < shape.left+shape.width <= report.slide_width
        assert 0 <= shape.top < shape.top+shape.height <= report.slide_height
        if not shape.has_table: continue
        for row in shape.table.rows:
            label,value = (c.text.replace("\\v", "") for c in row.cells)
            if label.endswith(" (tiếp)"):
                assert rows[-1][0] == label.removesuffix(" (tiếp)")
                rows[-1][1] += value
            else: rows.append([label,value])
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
items = artifact["data"].get("items",[]) if v2 else []
assert list(sections) == ["metadata","data"] + ([f"item:{i}" for i in range(1,len(items)+1)] if items else (["items"] if v2 else []))
assert sections["data"] == expected(mapping,artifact["data"])
for index,item in enumerate(items,1): assert sections[f"item:{index}"] == expected(ITEM_FIELDS,item)
meta = [value for _,value in sections["metadata"]]
assert len(meta)==9
assert meta[:6] == [encode_text(str(artifact[k])) for k in ("document_type","schema_version","document_id","run_id","revision","review_status")]
assert meta[7:] == [encode_text(artifact["provenance"][k]) for k in ("data_origin","prediction_source")]
datetime.fromisoformat(meta[6])
with ZipFile(sys.argv[1]) as package:
    assert package.testzip() is None
    assert not any(p.startswith(("ppt/media/","ppt/fonts/")) for p in package.namelist())
print(json.dumps({"fields":len(mapping),"items":len(items),"slides":len(report.slides),"metadata":meta,"readback":"passed","python":platform.python_version(),"python_pptx":importlib.metadata.version("python-pptx")}))
`;

/** UI/HTTP/SQLite/python-pptx are real; the calling suite defines inference provenance. */
export async function checkPptxDownload(
  page: Page,
  testInfo: TestInfo,
  artifact: Artifact,
  sample = 'confirmed',
) {
  const requests: string[] = [];
  const record = (request: import('@playwright/test').Request) => {
    if (new URL(request.url()).pathname.includes('/export')) requests.push(request.url());
  };
  page.on('request', record);
  try {
    await page.getByRole('combobox', { name: 'Định dạng xuất' }).selectOption('pptx');
    await expect(page.getByText(/PowerPoint là báo cáo chỉnh sửa được/)).toBeVisible();
    expect(requests).toEqual([]);
    const button = page.getByRole('button', {
      name: 'Xuất PowerPoint (PPTX) đã xác nhận',
      exact: true,
    });
    const responseEvent = page.waitForResponse(
      (r) => new URL(r.url()).pathname.endsWith('/export/pptx'),
      { timeout: 20_000 },
    );
    const downloadEvent = page.waitForEvent('download');
    await button.click();
    const [response, download] = await Promise.all([responseEvent, downloadEvent]).catch(
      async (reason: unknown) => {
        console.error('PPTX export observation failed', {
          sample,
          requests,
          backend: await page.getByRole('status', { name: 'Trạng thái backend' }).allTextContents(),
          alerts: await page.getByRole('alert').allTextContents(),
          controls: await page.getByRole('group', { name: 'Xuất tệp' }).innerText(),
        });
        throw reason;
      },
    );
    expect(response.status()).toBe(200);
    expect(response.headers()['content-type']).toBe(
      'application/vnd.openxmlformats-officedocument.presentationml.presentation',
    );
    expect(response.headers()['cache-control']).toBe('no-store');
    expect(response.headers()['x-content-type-options']).toBe('nosniff');
    expect(response.headers()['x-request-id']).toBeTruthy();
    const url = new URL(response.url());
    expect(url.pathname).toBe(`/api/v1/documents/${artifact.document_id}/export/pptx`);
    expect(url.searchParams.toString()).toBe(
      new URLSearchParams({
        run_id: artifact.run_id,
        revision: String(artifact.revision),
      }).toString(),
    );
    const filename = `document-${artifact.document_id}-r${artifact.revision}.pptx`;
    expect(download.suggestedFilename()).toBe(filename);
    expect(response.headers()['content-disposition']).toBe(`attachment; filename="${filename}"`);
    const path = testInfo.outputPath(`${sample}-download.pptx`);
    const source = testInfo.outputPath(`${sample}-pptx-persisted.json`);
    await download.saveAs(path);
    await writeFile(source, JSON.stringify(artifact, null, 2));
    const report = JSON.parse(
      execFileSync(
        process.platform === 'win32' ? 'uv.exe' : 'uv',
        ['run', '--project', 'backend', '--locked', 'python', '-c', readReport, path, source],
        { cwd: root, encoding: 'utf8', windowsHide: true },
      ),
    );
    // JSON and PPTX are separate exports: compare persisted data exactly, timestamps by interval.
    expect(Date.parse(report.metadata[6])).toBeGreaterThanOrEqual(Date.parse(artifact.exported_at));
    expect(Date.parse(report.metadata[6])).toBeLessThanOrEqual(Date.now() + 1000);
    const history = await (
      await page.request.get(`/api/v1/documents/${artifact.document_id}/history`)
    ).json();
    const receipts = history.events.filter(
      (event: { action: string; run_id: string; revision: number; changes: { format?: string } }) =>
        event.action === 'exported' &&
        event.run_id === artifact.run_id &&
        event.revision === artifact.revision &&
        event.changes.format === 'pptx',
    );
    expect(receipts).toHaveLength(1);
    await writeFile(
      testInfo.outputPath(`${sample}-pptx-readback.json`),
      JSON.stringify(
        {
          source_sha: execFileSync('git', ['rev-parse', 'HEAD'], {
            cwd: root,
            encoding: 'utf8',
          }).trim(),
          source_dirty: Boolean(
            execFileSync('git', ['status', '--porcelain'], { cwd: root, encoding: 'utf8' }).trim(),
          ),
          node: process.versions.node,
          document_id: artifact.document_id,
          run_id: artifact.run_id,
          revision: artifact.revision,
          filename,
          request_id: response.headers()['x-request-id'],
          sha256: createHash('sha256')
            .update(await readFile(path))
            .digest('hex'),
          ...report,
          receipt: receipts[0],
        },
        null,
        2,
      ),
    );
    expect(requests).toHaveLength(1);
    await recordExportEvidence(page, testInfo, artifact, 'pptx', response, download, sample);
    await expect(button).toBeFocused();
    return report as { slides: number };
  } finally {
    page.off('request', record);
  }
}
